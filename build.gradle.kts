plugins {
    id("com.android.application") version ("9.4.0") apply false
    id("com.mikepenz.aboutlibraries.plugin") version "14.1.0" apply false
}

allprojects {
    repositories {
        google()
        mavenCentral()
        // Hendroid : JitPack builds artifacts on demand from GitHub, so it only serves the
        // modules that aren't published anywhere else, and those modules only come from it
        exclusiveContent {
            forRepository { maven { url = uri("https://jitpack.io") } }
            filter {
                includeModule("com.github.AppIntro", "AppIntro")
                includeModule("com.github.ByteHamster", "SearchPreference")
                includeModule("com.github.awxkee", "jpegli-coder")
                includeModule("com.github.nekocode", "Badge")
                // Through dev.skomlach:biometric; gone once the biometric-androidx branch is in
                includeModule("com.github.tozny", "java-aes-crypto")
            }
        }
    }
}