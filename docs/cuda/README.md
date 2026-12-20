# Offline CUDA pre-process

Large surveys (thousands of points over a mile) can be turned into a dense
elevation grid once, outside Minecraft. The mod then samples the grid instead
of querying the live TIN for every bit.

## What the tool does

1. Reads a PNEZD CSV (same format the mod already imports).
2. Builds the Delaunay triangulation and spatial index on the CPU
   (the existing Java `Delaunay` class, or a native port).
3. Uploads points, triangles, and the index to the GPU.
4. Launches a kernel with one thread per output cell.
   Each thread runs the same barycentric (or nearest-point) query the mod uses.
5. Writes the result as the binary format read by `ElevationGrid`.

## File format

See `ElevationGrid.java`. Little-endian, magic `RGRD`, version 1,
origin, cell size, dimensions, then float32 elevations row-major.

## Kernel sketch (CUDA)

```cuda
__global__ void bake(float *out, int w, int h,
                     double originE, double originN, double cell,
                     /* points, triangles, index */ ) {
    int x = blockIdx.x * blockDim.x + threadIdx.x;
    int z = blockIdx.y * blockDim.y + threadIdx.y;
    if (x >= w || z >= h) return;
    double e = originE + (x + 0.5) * cell;
    double n = originN + (z + 0.5) * cell;
    out[z * w + x] = (float) elevationAt(e, n);
}
```

## Integration

The mod already has `ElevationGrid.load`. When a matching `.elev.bin` sits
next to the imported CSV, `TinSurface` can prefer the grid and fall back to
the live TIN only when the sample is outside the baked region.

The actual CUDA binary is not part of the Minecraft jar. It is a separate
command-line tool that runs once per survey.
