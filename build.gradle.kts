plugins {
    id("com.android.application") version ("9.4.0") apply false
    id("io.objectbox") version "5.4.2" apply false
    // Kept for ObjectBox while they still use kapt (see https://github.com/objectbox/objectbox-java/issues/1075)
    id("com.android.legacy-kapt") version ("9.4.0") apply false
    id("com.mikepenz.aboutlibraries.plugin") version "14.1.0" apply false
}

allprojects {
    repositories {
        google()
        mavenCentral()
        maven { url=uri("https://jitpack.io") } // AppIntro
    }
}