cmake_minimum_required(VERSION 3.22.1)
project(sim CXX)
add_library(sim SHARED engine.cpp)
target_link_libraries(sim m)
