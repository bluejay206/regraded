# regraded-bake (OpenCL)

Offline elevation grid baker. Reads one or more PNEZD CSVs, builds a spatial
index, and writes an RGRD binary the mod can load.

## Build

```
mkdir build && cd build
cmake ..
cmake --build .
```

Requires an OpenCL ICD. On Windows the GPU driver usually provides one.
On Linux install `ocl-icd-opencl-dev` (or the vendor package).

## Use

```
regraded-bake input.csv output.elev.bin [cellSize]
regraded-bake a.csv b.csv combined.elev.bin 1.0
```

Empty cells are NaN. The mod falls back to the live TIN for those cells.
The binary format matches the existing CUDA baker, so no mod change is needed.
