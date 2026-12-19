cmake_minimum_required(VERSION 3.22.1)

project("jpeglicoder")

# Hendroid : reproducible builds. Keep the checkout, build and NDK paths out of the library
# (__FILE__ in asserts, OpenMP source locations), so builds in different directories match.
add_compile_options(
    "-ffile-prefix-map=${CMAKE_SOURCE_DIR}=src"
    "-ffile-prefix-map=${CMAKE_BINARY_DIR}=build"
    "-ffile-prefix-map=${ANDROID_NDK}=ndk")

# Hendroid : jpegli and Highway are built from the pinned sources in third_party/
# (upstream linked prebuilt libjpegli-static.a files and bundled a copy of Highway's sources)
include(jpegli.cmake)

add_library(${CMAKE_PROJECT_NAME} SHARED
        JPEGEncoder.cpp
        Rgb565.cpp
        half.cpp
        RgbaToRgb.cpp
        RgbaF16ToRgb.cpp
        Rgb1010102.cpp
        JniException.cpp
        coder.cpp)

target_link_options(jpeglicoder PRIVATE "-Wl,-z,max-page-size=16384")

target_include_directories(jpeglicoder PRIVATE ${CMAKE_SOURCE_DIR})

target_link_libraries(${CMAKE_PROJECT_NAME}
        jpegli-static
        hwy
        android
        -ljnigraphics
        log)

if (CMAKE_BUILD_TYPE STREQUAL "Debug")
    add_definitions(-DHWY_COMPILE_ONLY_STATIC)
endif ()
