# regraded-bake

Offline tool that turns one or more PNEZD CSVs into a single elevation grid
the mod can load.

## Build

```bash
mkdir build && cd build
cmake ..
cmake --build .
```

If the CUDA toolkit is installed, the binary uses the GPU kernel.
Otherwise it builds and runs the identical CPU path.

## Run

```bash
./regraded-bake a.csv b.csv combined.elev.bin 1.0
```

- One or more PNEZD CSVs (Point,Northing,Easting,Elevation,...)
- Output file (place next to the CSV the mod imports, matching its base name)
- Optional trailing number: cell size in world units (default 1.0)

All input files are combined before the bake, so the grid covers the union
of their points. The output matches the format read by `ElevationGrid.java`.

## Current bake

Each cell stores the elevation of the nearest survey point (spatial index,
expanding rings). This is the same fallback the live TIN uses outside the
convex hull. A future version can upload the Delaunay triangles and do
barycentric interpolation inside the hull.
