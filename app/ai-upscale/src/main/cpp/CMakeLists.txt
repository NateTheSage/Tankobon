# Tankobon : builds the AI upscaler entirely from source.
# ncnn and libwebp are git submodules under third_party/ (see app/ai-upscale/README.md)
cmake_minimum_required(VERSION 3.22.1)
project("ai_upscale")

# Tankobon : reproducible builds. Keep the checkout, build and NDK paths out of the library
# (__FILE__ in asserts, OpenMP source locations), so builds in different directories match.
add_compile_options(
    "-ffile-prefix-map=${CMAKE_SOURCE_DIR}=src"
    "-ffile-prefix-map=${CMAKE_BINARY_DIR}=build"
    "-ffile-prefix-map=${ANDROID_NDK}=ndk"
    # With debug info, clang writes each OpenMP region's absolute source path into the code
    # (the prefix maps don't apply to it). The APK's libraries are stripped of debug info anyway.
    "-g0")

set(THIRD_PARTY ${CMAKE_CURRENT_SOURCE_DIR}/third_party)
if(NOT EXISTS "${THIRD_PARTY}/ncnn/CMakeLists.txt" OR NOT EXISTS "${THIRD_PARTY}/libwebp/CMakeLists.txt")
    message(FATAL_ERROR "Submodules missing. Run: git submodule update --init --recursive")
endif()

# ncnn : static, with Vulkan compute; only the library itself
set(NCNN_VULKAN ON CACHE BOOL "" FORCE)
set(NCNN_SHARED_LIB OFF CACHE BOOL "" FORCE)
set(NCNN_INSTALL_SDK OFF CACHE BOOL "" FORCE)
set(NCNN_BUILD_TOOLS OFF CACHE BOOL "" FORCE)
set(NCNN_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(NCNN_BUILD_BENCHMARK OFF CACHE BOOL "" FORCE)
set(NCNN_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(NCNN_PYTHON OFF CACHE BOOL "" FORCE)
add_subdirectory(${THIRD_PARTY}/ncnn ${CMAKE_CURRENT_BINARY_DIR}/ncnn EXCLUDE_FROM_ALL)

# libwebp : decoder/encoder library only
set(WEBP_ENABLE_SIMD ON CACHE BOOL "" FORCE)
foreach(opt WEBP_BUILD_ANIM_UTILS WEBP_BUILD_CWEBP WEBP_BUILD_DWEBP WEBP_BUILD_GIF2WEBP
        WEBP_BUILD_IMG2WEBP WEBP_BUILD_VWEBP WEBP_BUILD_WEBPINFO WEBP_BUILD_WEBPMUX
        WEBP_BUILD_EXTRAS WEBP_BUILD_WEBP_JS WEBP_NEAR_LOSSLESS WEBP_ENABLE_SWAP_16BIT_CSP)
    set(${opt} OFF CACHE BOOL "" FORCE)
endforeach()
add_subdirectory(${THIRD_PARTY}/libwebp ${CMAKE_CURRENT_BINARY_DIR}/libwebp EXCLUDE_FROM_ALL)

add_library(ai_upscale SHARED ai_upscaler.cpp upscale_engine.cpp realcugan.cpp)
target_include_directories(ai_upscale PRIVATE ${THIRD_PARTY}/libwebp/src)

find_library(liblog log)
find_library(android-lib android)
find_library(libjnigraphics jnigraphics)

target_link_libraries(ai_upscale webp ncnn ${android-lib} ${libjnigraphics} ${liblog})

# 16 KB page size support (Android 15+)
target_link_options(ai_upscale PRIVATE "-Wl,-z,max-page-size=16384")
