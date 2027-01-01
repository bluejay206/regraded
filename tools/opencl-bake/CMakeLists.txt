cmake_minimum_required(VERSION 3.18)
project(regraded-bake LANGUAGES CXX)
set(CMAKE_CXX_STANDARD 17)

find_package(OpenCL REQUIRED)

add_executable(regraded-bake host.cpp)
target_link_libraries(regraded-bake PRIVATE OpenCL::OpenCL)
target_compile_definitions(regraded-bake PRIVATE USE_OPENCL)
