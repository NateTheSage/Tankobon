plugins {
    id("com.android.application") version ("9.4.0") apply false
    id("com.mikepenz.aboutlibraries.plugin") version "14.1.0" apply false
}

allprojects {
    repositories {
        google()
        mavenCentral()
        maven { url=uri("https://jitpack.io") } // AppIntro
    }
}