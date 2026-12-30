cmake_minimum_required(VERSION 3.22.1)
project(cityline_native LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(
    cityline_native
    SHARED
    jni_bridge.cpp
)

target_compile_options(
    cityline_native
    PRIVATE
    -O3
    -ffast-math
    -fno-exceptions
    -fno-rtti
    -Wall
    -Wextra
    -Wno-unused-parameter
)

find_library(log-lib log)
find_library(gles3-lib GLESv3)

target_link_libraries(
    cityline_native
    PRIVATE
    ${gles3-lib}
    ${log-lib}
)
