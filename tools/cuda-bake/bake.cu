// Offline elevation grid baker for ReGraded.
// Reads one or more PNEZD CSVs, builds a spatial point index, and writes an
// ElevationGrid binary (magic RGRD) that the mod can load.
//
// Empty cells (no survey point within the search radius) are written as NaN
// so the mod falls back to the live TIN instead of treating them as Y=0.
//
// Build with CUDA if available; otherwise the same source compiles as C++
// and uses the CPU path.

#include <cmath>
#include <cstdint>
#include <cstring>
#include <fstream>
#include <iostream>
#include <limits>
#include <sstream>
#include <string>
#include <vector>
#include <unordered_map>
#include <algorithm>

struct Point {
    double e, n, z;
};

struct GridHeader {
    int32_t magic = 0x52475244; // "RGRD"
    int32_t version = 1;
    double originE;
    double originN;
    double cellSize;
    int32_t width;
    int32_t height;
};

static const int MAX_SIDE = 8192;
static const float EMPTY = std::numeric_limits<float>::quiet_NaN();

static int cellOf(double v, double cell) {
    return (int)std::floor(v / cell);
}

static uint64_t cellKey(int cx, int cz) {
    return ((uint64_t)(uint32_t)cx << 32) | (uint32_t)cz;
}

#ifdef USE_CUDA
#include <cuda_runtime.h>

__device__ float nearestElev(double e, double n,
                             const Point *points, int nPoints,
                             const int *buckets, const int *offsets,
                             int gridW, int gridH, int originCx, int originCz,
                             double cell) {
    int cx = (int)floor(e / cell);
    int cz = (int)floor(n / cell);
    float bestZ = 0;
    float bestD = 1e30f;
    bool found = false;
    for (int r = 0; r <= 3; r++) {
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (abs(dx) != r && abs(dz) != r && r > 0) continue;
                int gx = cx - originCx + dx;
                int gz = cz - originCz + dz;
                if (gx < 0 || gz < 0 || gx >= gridW || gz >= gridH) continue;
                int bucket = gz * gridW + gx;
                int start = offsets[bucket];
                int end = offsets[bucket + 1];
                for (int i = start; i < end; i++) {
                    const Point &p = points[buckets[i]];
                    float de = (float)(p.e - e);
                    float dn = (float)(p.n - n);
                    float d = de * de + dn * dn;
                    if (d < bestD) {
                        bestD = d;
                        bestZ = (float)p.z;
                        found = true;
                    }
                }
            }
        }
        if (found && r > 0) break;
    }
    return found ? bestZ : nanf("");
}

__global__ void bakeKernel(float *out, int w, int h,
                           double originE, double originN, double cell,
                           const Point *points, int nPoints,
                           const int *buckets, const int *offsets,
                           int gridW, int gridH, int originCx, int originCz) {
    int x = blockIdx.x * blockDim.x + threadIdx.x;
    int z = blockIdx.y * blockDim.y + threadIdx.y;
    if (x >= w || z >= h) return;
    double e = originE + (x + 0.5) * cell;
    double n = originN + (z + 0.5) * cell;
    out[z * w + x] = nearestElev(e, n, points, nPoints,
                                 buckets, offsets, gridW, gridH,
                                 originCx, originCz, cell);
}
#endif

static int loadCsv(const std::string &path, std::vector<Point> &points) {
    std::ifstream in(path);
    if (!in) return -1;
    int added = 0;
    std::string line;
    while (std::getline(in, line)) {
        if (line.empty() || line[0] == 'P' || line[0] == 'p') continue;
        std::stringstream ss(line);
        std::string id, n, e, z, desc;
        if (!std::getline(ss, id, ',')) continue;
        if (!std::getline(ss, n, ',')) continue;
        if (!std::getline(ss, e, ',')) continue;
        if (!std::getline(ss, z, ',')) continue;
        try {
            Point p;
            p.n = std::stod(n);
            p.e = std::stod(e);
            p.z = std::stod(z);
            points.push_back(p);
            added++;
        } catch (...) {}
    }
    return added;
}

static void writeGrid(const std::string &path, const GridHeader &h, const std::vector<float> &data) {
    std::ofstream out(path, std::ios::binary);
    if (!out) {
        std::cerr << "Cannot open " << path << " for writing\n";
        return;
    }
    auto writeI = [&](int32_t v) {
        uint32_t u = (uint32_t)v;
        char b[4] = {(char)(u & 0xff), (char)((u >> 8) & 0xff),
                     (char)((u >> 16) & 0xff), (char)((u >> 24) & 0xff)};
        out.write(b, 4);
    };
    auto writeD = [&](double v) {
        uint64_t u;
        std::memcpy(&u, &v, 8);
        char b[8];
        for (int i = 0; i < 8; i++) b[i] = (char)((u >> (i * 8)) & 0xff);
        out.write(b, 8);
    };
    auto writeF = [&](float v) {
        uint32_t u;
        std::memcpy(&u, &v, 4);
        char b[4] = {(char)(u & 0xff), (char)((u >> 8) & 0xff),
                     (char)((u >> 16) & 0xff), (char)((u >> 24) & 0xff)};
        out.write(b, 4);
    };
    writeI(h.magic);
    writeI(h.version);
    writeD(h.originE);
    writeD(h.originN);
    writeD(h.cellSize);
    writeI(h.width);
    writeI(h.height);
    for (float v : data) writeF(v);
    out.flush();
    if (!out) std::cerr << "Write failed\n";
}

static bool isNumber(const std::string &s) {
    if (s.empty()) return false;
    char *end = nullptr;
    std::strtod(s.c_str(), &end);
    return end != s.c_str() && *end == '\0';
}

int main(int argc, char **argv) {
    if (argc < 3) {
        std::cerr << "Usage: regraded-bake <a.csv> [b.csv ...] <out.elev.bin> [cellSize] [-OverrideLimit]\n";
        return 1;
    }

    double cell = 1.0;
    int last = argc - 1;
    if (isNumber(argv[last])) {
        cell = std::stod(argv[last]);
        last--;
    }
    if (cell <= 0) {
        std::cerr << "cellSize must be positive\n";
        return 1;
    }
    if (last < 2) {
        std::cerr << "Need at least one CSV and an output path\n";
        return 1;
    }
    std::string outPath = argv[last];

    bool overrideLimit = false;
    std::vector<const char *> csvs;
    for (int i = 1; i < last; i++) {
        if (std::string(argv[i]) == "-OverrideLimit") {
            overrideLimit = true;
            continue;
        }
        csvs.push_back(argv[i]);
    }

    std::vector<Point> points;
    for (const char *path : csvs) {
        int n = loadCsv(path, points);
        if (n < 0) {
            std::cerr << "Failed to open " << path << "\n";
            return 1;
        }
        std::cout << "Loaded " << n << " points from " << path << "\n";
    }
    if (points.empty()) {
        std::cerr << "No points loaded\n";
        return 1;
    }
    std::cout << "Total " << points.size() << " points\n";

    double minE = points[0].e, maxE = points[0].e;
    double minN = points[0].n, maxN = points[0].n;
    for (const auto &p : points) {
        minE = std::min(minE, p.e); maxE = std::max(maxE, p.e);
        minN = std::min(minN, p.n); maxN = std::max(maxN, p.n);
    }
    std::cout << "Easting  " << minE << " .. " << maxE
              << "  (span " << (maxE - minE) << ")\n";
    std::cout << "Northing " << minN << " .. " << maxN
              << "  (span " << (maxN - minN) << ")\n";

    // Pad by one cell
    minE -= cell; maxE += cell;
    minN -= cell; maxN += cell;

    int width = (int)std::ceil((maxE - minE) / cell);
    int height = (int)std::ceil((maxN - minN) / cell);
    if (width < 2) width = 2;
    if (height < 2) height = 2;

    if (!overrideLimit && (width > MAX_SIDE || height > MAX_SIDE)) {
        double need = std::max((maxE - minE) / MAX_SIDE, (maxN - minN) / MAX_SIDE);
        std::cerr << "Grid " << width << " x " << height
                  << " is too large (max " << MAX_SIDE << " on a side).\n";
        std::cerr << "Re-run with a larger cell size, for example "
                  << std::ceil(need) << ", or pass -OverrideLimit.\n";
        return 1;
    }
    if (overrideLimit && (width > MAX_SIDE || height > MAX_SIDE)) {
        std::cout << "OverrideLimit: allowing " << width << " x " << height
                  << " (normal max " << MAX_SIDE << ")\n";
    }
    std::cout << "Grid " << width << " x " << height << " @ " << cell << "\n";

    // Build point index
    int originCx = cellOf(minE, cell);
    int originCz = cellOf(minN, cell);
    int gridW = cellOf(maxE, cell) - originCx + 1;
    int gridH = cellOf(maxN, cell) - originCz + 1;
    if (gridW < 1) gridW = 1;
    if (gridH < 1) gridH = 1;
    std::unordered_map<uint64_t, std::vector<int>> buckets;
    for (int i = 0; i < (int)points.size(); i++) {
        int cx = cellOf(points[i].e, cell);
        int cz = cellOf(points[i].n, cell);
        buckets[cellKey(cx, cz)].push_back(i);
    }

    std::vector<int> offsets(gridW * gridH + 1, 0);
    std::vector<int> flat;
    for (int gz = 0; gz < gridH; gz++) {
        for (int gx = 0; gx < gridW; gx++) {
            int idx = gz * gridW + gx;
            offsets[idx] = (int)flat.size();
            auto it = buckets.find(cellKey(originCx + gx, originCz + gz));
            if (it != buckets.end()) {
                flat.insert(flat.end(), it->second.begin(), it->second.end());
            }
        }
    }
    offsets[gridW * gridH] = (int)flat.size();

    std::vector<float> data;
    try {
        data.resize((size_t)width * (size_t)height, EMPTY);
    } catch (const std::bad_alloc &) {
        std::cerr << "Out of memory allocating grid\n";
        return 1;
    }

#ifdef USE_CUDA
    Point *dPoints;
    int *dBuckets, *dOffsets;
    float *dOut;
    cudaMalloc(&dPoints, points.size() * sizeof(Point));
    cudaMalloc(&dBuckets, flat.size() * sizeof(int));
    cudaMalloc(&dOffsets, offsets.size() * sizeof(int));
    cudaMalloc(&dOut, data.size() * sizeof(float));
    cudaMemcpy(dPoints, points.data(), points.size() * sizeof(Point), cudaMemcpyHostToDevice);
    cudaMemcpy(dBuckets, flat.data(), flat.size() * sizeof(int), cudaMemcpyHostToDevice);
    cudaMemcpy(dOffsets, offsets.data(), offsets.size() * sizeof(int), cudaMemcpyHostToDevice);

    dim3 block(16, 16);
    dim3 grid((width + 15) / 16, (height + 15) / 16);
    bakeKernel<<<grid, block>>>(dOut, width, height, minE, minN, cell,
                                dPoints, (int)points.size(),
                                dBuckets, dOffsets,
                                gridW, gridH, originCx, originCz);
    cudaDeviceSynchronize();
    cudaMemcpy(data.data(), dOut, data.size() * sizeof(float), cudaMemcpyDeviceToHost);
    cudaFree(dPoints); cudaFree(dBuckets); cudaFree(dOffsets); cudaFree(dOut);
    std::cout << "Baked on GPU\n";
#else
    // CPU path
    for (int z = 0; z < height; z++) {
        for (int x = 0; x < width; x++) {
            double e = minE + (x + 0.5) * cell;
            double n = minN + (z + 0.5) * cell;
            int cx = cellOf(e, cell);
            int cz = cellOf(n, cell);
            float bestZ = 0;
            float bestD = 1e30f;
            bool found = false;
            for (int r = 0; r <= 3; r++) {
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        if (std::abs(dx) != r && std::abs(dz) != r && r > 0) continue;
                        int gx = cx - originCx + dx;
                        int gz = cz - originCz + dz;
                        if (gx < 0 || gz < 0 || gx >= gridW || gz >= gridH) continue;
                        int bucket = gz * gridW + gx;
                        int start = offsets[bucket];
                        int end = offsets[bucket + 1];
                        for (int i = start; i < end; i++) {
                            const Point &p = points[flat[i]];
                            float de = (float)(p.e - e);
                            float dn = (float)(p.n - n);
                            float d = de * de + dn * dn;
                            if (d < bestD) {
                                bestD = d;
                                bestZ = (float)p.z;
                                found = true;
                            }
                        }
                    }
                }
                if (found && r > 0) break;
            }
            data[(size_t)z * width + x] = found ? bestZ : EMPTY;
        }
    }
    std::cout << "Baked on CPU\n";
#endif

    GridHeader h;
    h.originE = minE;
    h.originN = minN;
    h.cellSize = cell;
    h.width = width;
    h.height = height;
    writeGrid(outPath, h, data);
    std::cout << "Wrote " << outPath << "\n";
    return 0;
}
