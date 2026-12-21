#!/usr/bin/env bash
# Tankobon : build libarchive-jni for the machine running the unit tests (Linux x86_64),
# so that ArchiveHelperTest can exercise the real archive code instead of being skipped.
#
#   docs/tankobon/build-host-libarchive.sh /some/work/dir
#   ./gradlew :app:testDebugUnitTest --tests '*ArchiveHelperTest*' \
#       -Ptankobon.libarchiveHostDir=/some/work/dir/hostlib
#
# Needs git, cmake, gcc, a JDK (JAVA_HOME) and the zlib, bzip2 and liblzma headers.
# The versions below must match the libarchive-android dependency in app/build.gradle.
set -euo pipefail

WORK="${1:?usage: $0 <work dir>}"
BINDING_TAG="v1.1.7"
# libarchive commit pinned by libarchive-android $BINDING_TAG (libarchive 3.8.8)
LIBARCHIVE_COMMIT="7219b0134d771dc4b51bf86b4d01761b87398b1b"
JAVA_HOME="${JAVA_HOME:?set JAVA_HOME}"

mkdir -p "$WORK"
cd "$WORK"

[ -d libarchive-android ] || git clone -q --depth 1 --branch "$BINDING_TAG" \
    https://github.com/zhanghai/libarchive-android.git
if [ ! -d libarchive ]; then
    mkdir libarchive
    git -C libarchive init -q
    git -C libarchive remote add origin https://github.com/libarchive/libarchive.git
    git -C libarchive fetch -q --depth 1 origin "$LIBARCHIVE_COMMIT"
    git -C libarchive checkout -q FETCH_HEAD
    # Same patch as the Android build (adds the user data / charset accessors the JNI uses)
    (cd libarchive/libarchive && patch -p0 -s -i ../../libarchive-android/library/src/main/jni/libarchive.patch)
fi

cmake -S libarchive -B libarchive/hostbuild -DCMAKE_BUILD_TYPE=Release \
    -DCMAKE_POSITION_INDEPENDENT_CODE=ON -DBUILD_SHARED_LIBS=OFF -DENABLE_TEST=OFF \
    -DENABLE_TAR=OFF -DENABLE_CPIO=OFF -DENABLE_CAT=OFF -DENABLE_UNZIP=OFF \
    -DENABLE_OPENSSL=OFF -DENABLE_LIBXML2=OFF -DENABLE_EXPAT=OFF -DENABLE_ICONV=OFF \
    -DENABLE_ACL=OFF -DENABLE_XATTR=OFF -DENABLE_LZ4=OFF -DENABLE_ZSTD=OFF \
    -DENABLE_LIBB2=OFF -DENABLE_CNG=OFF -DENABLE_MBEDTLS=OFF -DENABLE_NETTLE=OFF > /dev/null
cmake --build libarchive/hostbuild --target archive_static -j"$(nproc)" > /dev/null

# The JNI glue logs through Android's liblog; send that to stderr instead
mkdir -p stub/android hostlib
cat > stub/android/log.h <<'EOF'
#pragma once
#include <stdio.h>
enum { ANDROID_LOG_VERBOSE = 2, ANDROID_LOG_DEBUG, ANDROID_LOG_INFO, ANDROID_LOG_WARN, ANDROID_LOG_ERROR };
#define __android_log_print(prio, tag, ...) (fprintf(stderr, __VA_ARGS__), fputc('\n', stderr))
EOF

gcc -shared -fPIC -O1 -o hostlib/libarchive-jni.so \
    libarchive-android/library/src/main/jni/archive-jni.c \
    -Istub -Ilibarchive/libarchive -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" \
    libarchive/hostbuild/libarchive/libarchive.a -lz -lbz2 -llzma -Wl,--no-undefined

echo "Built $WORK/hostlib/libarchive-jni.so"
