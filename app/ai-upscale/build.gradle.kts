// Hendroid : AI upscaler built from source, replacing the prebuilt ai-upscale.aar.
// Sources come from https://github.com/RobbWatershed/ai_upscale (see README.md)
plugins {
    id("com.android.library")
}

android {
    namespace = "me.robb.ai_upscale"
    compileSdk {
        version = release(37)
    }
    ndkVersion = "28.2.13676358"

    defaultConfig {
        minSdk = 26
        externalNativeBuild {
            cmake {
                arguments += listOf("-DANDROID_STL=c++_static")
            }
        }
        ndk {
            abiFilters.clear()
            abiFilters.add("arm64-v8a") // Same as upstream
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.31.6"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
