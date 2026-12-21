plugins {
    id("com.android.application") version ("9.4.0") apply false
    id("com.mikepenz.aboutlibraries.plugin") version "14.1.0" apply false
}

allprojects {
    repositories {
        google()
        mavenCentral()
        // Tankobon : no JitPack. Everything comes from Google's Maven repository or Maven Central;
        // the few libraries only published on JitPack are built from source (app/appintro,
        // app/searchpreference, app/jpegli-coder). See docs/tankobon/supply-chain.md
    }
}
