# AI upscaler (built from source)

Tankobon builds the AI upscaler used by the Transform screen from source,
in place of the prebuilt `ai-upscale/ai-upscale.aar` that upstream Hentoid ships.

It upscales a picture 2x with the [Real-CUGAN](https://github.com/nihui/realcugan-ncnn-vulkan)
model on top of [ncnn](https://github.com/Tencent/ncnn) with Vulkan compute.

## Where each part comes from

| Path | Origin | License |
|---|---|---|
| `src/main/java/me/robb/ai_upscale/AiUpscaler.kt`, `src/main/cpp/ai_upscaler.cpp` | [RobbWatershed/ai_upscale](https://github.com/RobbWatershed/ai_upscale) at `d3597f6` (Jul 2025), the source of upstream's AAR. The same code was part of Hentoid itself until commit `c943a3091` (Sep 2024). | Apache-2.0 (as part of Hentoid) |
| `src/main/cpp/upscale_engine.*`, `realcugan.*`, `*.comp.hex.h`, `Utils.h`, `filesystem_utils.h`, `webp_image.h` | Same as above; adapted from [RealSR-NCNN-Android](https://github.com/tumuyan/RealSR-NCNN-Android) v1.8.3 and [realcugan-ncnn-vulkan](https://github.com/nihui/realcugan-ncnn-vulkan) | MIT |
| `src/main/cpp/*.comp.hex.h` | GLSL compute shaders from realcugan-ncnn-vulkan, stored as hex-encoded **source text** (compiled to SPIR-V at runtime by ncnn) | MIT |
| `src/main/cpp/stb_image*.h` | [stb](https://github.com/nothings/stb) | MIT / public domain |
| `src/main/assets/realsr/models-nose/up2x-no-denoise.*` | Real-CUGAN model weights, as distributed with realcugan-ncnn-vulkan | MIT (realcugan-ncnn-vulkan); the license of the original model from bilibili/ailab is still to be confirmed |
| `src/main/cpp/third_party/ncnn` | git submodule, [Tencent/ncnn](https://github.com/Tencent/ncnn) tag `20241226` (the version upstream's AAR was built with), with its `glslang` submodule | BSD-3-Clause |
| `src/main/cpp/third_party/libwebp` | git submodule, [webmproject/libwebp](https://github.com/webmproject/libwebp) tag `v1.6.0` | BSD-3-Clause |

The only change from upstream's sources is the build: ncnn and libwebp are compiled from
source and linked statically into `libai_upscale.so`, instead of linking a prebuilt
`libncnn.so` and a vendored libwebp 1.3.2.

## Building

```bash
git submodule update --init --recursive
```

Needs the Android NDK and CMake versions named in `build.gradle.kts`.
Only `arm64-v8a` is built, as upstream.
