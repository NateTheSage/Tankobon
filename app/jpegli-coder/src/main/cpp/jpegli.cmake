# Hendroid : builds the jpegli encoder (libjpegli-static) from source.
# Upstream jpegli-coder linked prebuilt static libraries instead (lib/<abi>/libjpegli-static.a).
#
# Mirrors the jpegli-static target of third_party/jpegli/lib/jpegli.cmake, using jpegli's own
# source list. Only Highway and two libjpeg-turbo headers are needed for it, so jpegli's own
# third_party submodules (test data, googletest, lcms, libpng...) aren't.

set(JPEGLI_DIR "${CMAKE_CURRENT_SOURCE_DIR}/third_party/jpegli")
set(LIBJPEG_TURBO_DIR "${CMAKE_CURRENT_SOURCE_DIR}/third_party/libjpeg-turbo")

# Highway, configured as jpegli's third_party/CMakeLists.txt does
set(HWY_SYSTEM_GTEST ON CACHE INTERNAL "")
set(HWY_FORCE_STATIC_LIBS ON CACHE INTERNAL "")
set(HWY_ENABLE_CONTRIB OFF CACHE INTERNAL "")
set(HWY_ENABLE_EXAMPLES OFF CACHE INTERNAL "")
set(HWY_ENABLE_TESTS OFF CACHE INTERNAL "")
set(HWY_ENABLE_INSTALL OFF CACHE INTERNAL "")
set(BUILD_TESTING OFF CACHE BOOL "" FORCE)
add_subdirectory("${CMAKE_CURRENT_SOURCE_DIR}/third_party/highway" highway EXCLUDE_FROM_ALL)
set_property(TARGET hwy PROPERTY POSITION_INDEPENDENT_CODE ON)

# libjpeg API headers, as in jpegli.cmake (libjpeg 6.2 API)
set(BITS_IN_JSAMPLE 8)
set(MEM_SRCDST_SUPPORTED 1)
set(JPEG_LIB_VERSION 62)
set(JPEGLI_GENERATED_INCLUDE "${CMAKE_CURRENT_BINARY_DIR}/jpegli-include")
configure_file("${LIBJPEG_TURBO_DIR}/jconfig.h.in" "${JPEGLI_GENERATED_INCLUDE}/jpegli/jconfig.h")
configure_file("${LIBJPEG_TURBO_DIR}/jpeglib.h" "${JPEGLI_GENERATED_INCLUDE}/jpegli/jpeglib.h" COPYONLY)
configure_file("${LIBJPEG_TURBO_DIR}/jmorecfg.h" "${JPEGLI_GENERATED_INCLUDE}/jpegli/jmorecfg.h" COPYONLY)

# Sources : jpegli's own list
include("${JPEGLI_DIR}/lib/jpegli_lists.cmake")
list(TRANSFORM JPEGLI_INTERNAL_JPEGLI_SOURCES PREPEND "${JPEGLI_DIR}/lib/")

add_library(jpegli-static STATIC ${JPEGLI_INTERNAL_JPEGLI_SOURCES})
set_property(TARGET jpegli-static PROPERTY POSITION_INDEPENDENT_CODE ON)
set_property(TARGET jpegli-static PROPERTY CXX_STANDARD 17)
# Non-warning flags of jpegli's build (lib/CMakeLists.txt and the top-level CMakeLists.txt)
target_compile_options(jpegli-static PRIVATE
        -fmerge-all-constants
        -fno-builtin-fwrite
        -fno-builtin-fread
        -fmath-errno
        -fnew-alignment=8
        -fno-exceptions
        -fno-rtti
        -fsized-deallocation
        -fno-slp-vectorize
        -fno-vectorize
        -Wno-builtin-macro-redefined
        "-D__DATE__=\"redacted\""
        "-D__TIMESTAMP__=\"redacted\""
        "-D__TIME__=\"redacted\"")
target_include_directories(jpegli-static PRIVATE "${JPEGLI_DIR}")
target_include_directories(jpegli-static PUBLIC
        "${JPEGLI_GENERATED_INCLUDE}/jpegli"
        # "jpegli/jpeglib.h" and "jpegli/encode.h", as the wrapper includes them
        "${JPEGLI_GENERATED_INCLUDE}"
        "${JPEGLI_DIR}/lib"
        "${JPEGLI_DIR}")
target_link_libraries(jpegli-static PUBLIC hwy)
