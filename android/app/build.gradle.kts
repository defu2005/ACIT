plugins {
    id("com.android.application") version "8.9.2"
    id("org.jetbrains.kotlin.android") version "2.1.20"
}

android {
    namespace = "org.acit"
    sourceSets["debug"].java.srcDir("../test-support/src/debug/java")
    sourceSets["androidTest"].java.srcDir("../test-support/src/main/java")
    sourceSets["androidTest"].assets.srcDir(layout.buildDirectory.dir("generated/benchmark-assets"))
    compileSdk = 35
    ndkVersion = "27.2.12479018"

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin.compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)

    defaultConfig {
        applicationId = "org.acit"
        minSdk = 29
        targetSdk = 35
        testInstrumentationRunner = "org.acit.FrameDeliveryInstrumentation"
        versionCode = 1
        versionName = "0.1.0"
        ndk {
            abiFilters += setOf("arm64-v8a", "x86_64")
        }
        externalNativeBuild {
            cmake {
                arguments += "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON"
                targets += "acit_android"
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("../../CMakeLists.txt")
            version = "3.22.1"
        }
    }
}
