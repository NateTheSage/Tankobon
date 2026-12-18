# jpegli-coder (built from source)

The JPEGLI encoder option of the Transform screen. Upstream is
[awxkee/jpegli-coder](https://github.com/awxkee/jpegli-coder) at tag `1.0.2`
(commit `2ad97f45cc4349c576a0f384d29788813c39ec76`), Apache-2.0 / BSD-3-Clause (`LICENSE-APACHE.md`,
`LICENSE.md`). It is only published on JitPack, and its build links prebuilt
`libjpegli-static.a` files, which F-Droid doesn't accept.

| Part | Source |
|---|---|
| `src/main/java` (Kotlin API) | upstream `1.0.2`, unchanged |
| `src/main/cpp/*.cpp`, `*.h`, `*.hpp` (JNI and pixel conversion) | upstream `1.0.2`, unchanged |
| `src/main/cpp/CMakeLists.txt` | upstream's, linking the targets below in place of the prebuilt library and the bundled copy of Highway |
| `src/main/cpp/jpegli.cmake` | new: builds jpegli's encoder with jpegli's own source list and compile flags |
| `third_party/jpegli` | submodule, [google/jpegli](https://github.com/google/jpegli) `c7d342c` (BSD-3-Clause) |
| `third_party/highway` | submodule, [google/highway](https://github.com/google/highway) `271a9a0`, the commit jpegli pins (Apache-2.0 / BSD-3-Clause) |
| `third_party/libjpeg-turbo` | submodule, `8ecba36`, the commit jpegli pins; only `jpeglib.h`, `jmorecfg.h` and `jconfig.h.in` are used (IJG / BSD-3-Clause) |

Not copied from upstream: `src/main/cpp/lib/` (the prebuilt libraries) and `src/main/cpp/hwy/`,
`src/main/cpp/jpegli/` (copies of headers and sources now taken from the submodules).
`HardwareBitmap.cpp` and `HardwareBuffersCompat.cpp` are kept, but, as upstream, aren't compiled.

Upstream doesn't say which jpegli version its prebuilt libraries came from. They use the same
`jpegli_*` API. The resulting `libjpeglicoder.so` exports the same JNI function and needs the same
system libraries.

## About "XYB"

The app encodes with `IccStrategy.XYB`, which calls `jpegli_set_xyb_mode()`. In jpegli, that only
selects XYB-tuned sampling and quantisation for an RGB JPEG. It doesn't convert the pixels or
write an ICC profile. Upstream's prebuilt library has no code for that either. The output is
an ordinary RGB JPEG that any decoder shows with the right colours, which was checked by
encoding a test image with a host build of `jpegli.cmake` and decoding it with Pillow.

## Updating

```bash
git submodule update --init app/jpegli-coder/src/main/cpp/third_party/jpegli
```

When moving `third_party/jpegli` to a newer commit, move `highway` and `libjpeg-turbo` to the
commits that jpegli's own `third_party/` pins at that commit.
