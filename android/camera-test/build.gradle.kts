plugins {
    id("com.android.application") version "8.9.2"
    id("org.jetbrains.kotlin.android") version "2.1.20"
}

val cameraNoticeDirectory = layout.buildDirectory.dir("generated/camera-runtime-notices")
val cameraRuntimeNotices = tasks.register<Sync>("prepareCameraRuntimeNotices") {
    into(cameraNoticeDirectory)
    from(rootProject.file("docs/licenses")) {
        into("licenses")
        include("Apache-2.0.txt", "LLVM-libcxx.txt")
    }
    from(project(":android:app").file("src/main/assets/licenses/kotlin")) {
        into("licenses/kotlin")
        include("COPYRIGHT.txt", "LICENSE.txt", "boost_LICENSE.txt", "threetenbp_license.txt")
    }
    from(project(":android:app").file("src/main/assets/licenses/libyuv")) {
        into("licenses/libyuv")
        include("LICENSE", "PATENTS")
    }
}

android {
    namespace = "org.acit.cameratest"
    compileSdk = 36
    ndkVersion = "27.2.12479018"
    sourceSets["main"].assets.srcDir(cameraNoticeDirectory)
    sourceSets["debug"].java.srcDir("../test-support/src/debug/java")
    sourceSets["androidTest"].java.srcDir("../test-support/src/main/java")

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin.compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)

    defaultConfig {
        applicationId = "org.acit.cameratest"
        minSdk = 29
        targetSdk = 35
        testInstrumentationRunner = "org.acit.cameratest.CameraInstrumentation"
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        externalNativeBuild {
            cmake {
                arguments += "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON"
                targets += "acit_camera_test"
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
}

tasks.named("preBuild") { dependsOn(cameraRuntimeNotices) }

tasks.register("verifyCameraLicenseInventory") {
    description = "Check the packaged component inventory against the debug runtime artifacts."
    doLast {
        val recorded = file("src/main/assets/licenses/runtime-components.txt").readLines()
        val resolved = configurations.getByName("debugRuntimeClasspath")
            .resolvedConfiguration.resolvedArtifacts.map { it.moduleVersion.id.toString() }.toSortedSet()
        check(recorded == resolved.toList()) {
            "Update the runtime notice inventory. Missing: ${resolved - recorded.toSet()}. " +
                "Obsolete: ${recorded.toSet() - resolved}."
        }
    }
}

dependencies {
    implementation("androidx.activity:activity:1.10.1")
    implementation("androidx.camera:camera-camera2:1.5.3")
    implementation("androidx.camera:camera-lifecycle:1.5.3")
    implementation("androidx.camera:camera-video:1.5.3")
    implementation("androidx.camera:camera-view:1.5.3")
}
