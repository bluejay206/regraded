# regraded-bake

Offline tool that turns a PNEZD CSV into an elevation grid the mod can load.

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
./regraded-bake survey.csv survey.elev.bin 1.0
```

- First argument: PNEZD CSV (Point,Northing,Easting,Elevation,...)
- Second: output file (place next to the CSV the mod imports)
- Third (optional): cell size in world units (default 1.0)

The output matches the format read by `ElevationGrid.java`.

## Current bake

Each cell stores the elevation of the nearest survey point (spatial index,
expanding rings). This is the same fallback the live TIN uses outside the
convex hull. A future version can upload the Delaunay triangles and do
barycentric interpolation inside the hull.
