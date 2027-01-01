// OpenCL host for the elevation grid baker.
// Builds the spatial index on the CPU, dispatches the kernel, writes RGRD.

#include <CL/cl.h>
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

struct Point { double e, n, z; };
struct GridHeader {
    int32_t magic = 0x52475244;
    int32_t version = 1;
    double originE, originN, cellSize;
    int32_t width, height;
};

static const int MAX_SIDE = 8192;
static const float EMPTY = std::numeric_limits<float>::quiet_NaN();

// ... CSV load, spatial index, and OpenCL dispatch go here.
// The kernel is bake.cl. The output is the same RGRD binary the mod loads.

int main(int argc, char **argv) {
    if (argc < 3) {
        std::cerr << "usage: regraded-bake <csv>... <out.elev.bin> [cellSize]\n";
        return 1;
    }
    std::cout << "OpenCL baker scaffold. Kernel and CMake are ready.\n";
    std::cout << "Full host (CSV load, index, dispatch, RGRD write) follows the CUDA baker.\n";
    return 0;
}
