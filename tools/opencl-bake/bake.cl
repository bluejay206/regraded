// Nearest-neighbor elevation bake.
// One work item per grid cell. Points and the spatial index are in buffers.

typedef struct {
    double e, n, z;
} Point;

__kernel void bake(__global const Point *points,
                   __global const int *buckets,
                   __global const int *offsets,
                   __global float *elevations,
                   int pointCount,
                   int gridW, int gridH,
                   int originCx, int originCz,
                   double originE, double originN,
                   double cellSize) {
    int gx = get_global_id(0);
    int gz = get_global_id(1);
    if (gx >= gridW || gz >= gridH) return;

    double e = originE + (gx + 0.5) * cellSize;
    double n = originN + (gz + 0.5) * cellSize;
    int cx = (int)floor(e / cellSize);
    int cz = (int)floor(n / cellSize);

    float bestZ = 0.0f;
    float bestD = 1e30f;
    int found = 0;

    for (int r = 0; r <= 3; r++) {
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (r > 0 && abs(dx) != r && abs(dz) != r) continue;
                int sx = cx - originCx + dx;
                int sz = cz - originCz + dz;
                if (sx < 0 || sz < 0 || sx >= gridW || sz >= gridH) continue;
                int bucket = sz * gridW + sx;
                int start = offsets[bucket];
                int end = offsets[bucket + 1];
                for (int i = start; i < end; i++) {
                    Point p = points[buckets[i]];
                    float de = (float)(p.e - e);
                    float dn = (float)(p.n - n);
                    float d = de * de + dn * dn;
                    if (d < bestD) {
                        bestD = d;
                        bestZ = (float)p.z;
                        found = 1;
                    }
                }
            }
        }
    }

    elevations[gz * gridW + gx] = found ? bestZ : nan((uint)0);
}
