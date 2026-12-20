cmake_minimum_required(VERSION 3.18)
project(regraded-bake LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)

find_package(CUDAToolkit QUIET)

if(CUDAToolkit_FOUND)
    enable_language(CUDA)
    add_executable(regraded-bake bake.cu)
    target_compile_definitions(regraded-bake PRIVATE USE_CUDA)
    set_target_properties(regraded-bake PROPERTIES CUDA_SEPARABLE_COMPILATION ON)
else()
    message(STATUS "CUDA toolkit not found; building CPU-only bake tool")
    add_executable(regraded-bake bake.cu)
    set_source_files_properties(bake.cu PROPERTIES LANGUAGE CXX)
endif()
