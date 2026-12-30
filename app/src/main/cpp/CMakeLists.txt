cmake_minimum_required(VERSION 3.22.1)
project(sim CXX)
add_library(sim SHARED engine.cpp)
target_link_libraries(sim m)
target_compile_options(sim PRIVATE -O3)  # the debug APK would otherwise build the solver unoptimised
