import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.compose")
}

val bridge = rootDir.resolve("../target/bridge")

kotlin {
    androidLibrary {
        namespace = "de.girocrab.wallet.shared"
        compileSdk { version = release(37) { minorApiLevel = 2 } }
        minSdk = 26
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
        androidResources { enable = true }
    }
    // Runs the shared tests on the desktop, against the real Rust core. Not shipped.
    jvm { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "CashFolioShared"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation("org.jetbrains.compose.runtime:runtime:1.13.0")
            implementation("org.jetbrains.compose.foundation:foundation:1.13.0")
            implementation("org.jetbrains.compose.material3:material3:1.13.0")
            implementation("org.jetbrains.compose.ui:ui:1.13.0")
            implementation("org.jetbrains.compose.ui:ui-backhandler:1.13.0")
            implementation("org.jetbrains.compose.material:material-icons-extended:1.7.3")
            implementation("org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
            implementation("org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
            api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
            api("org.jetbrains.kotlinx:kotlinx-datetime:0.9.1")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
            implementation("io.ktor:ktor-client-core:3.6.3")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
        }
        androidMain {
            // UniFFI bindings built by scripts/build-rust-android.sh
            kotlin.srcDir("../app/src/main/generated")
            dependencies {
                implementation("net.java.dev.jna:jna:5.17.0@aar")
                implementation("io.ktor:ktor-client-okhttp:3.6.3")
            }
        }
        jvmMain.dependencies {
            implementation("io.ktor:ktor-client-okhttp:3.6.3")
        }
        jvmTest {
            // Compares the Android and iOS core adapters on the real Rust library.
            // Included once scripts/build-bridge-host.sh has built it.
            if (bridge.resolve("kotlin").isDirectory) {
                kotlin.srcDirs(bridge.resolve("kotlin"), "src/androidMain/kotlin/de/girocrab/wallet/core", "src/bridgeTest/kotlin")
            }
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation("net.java.dev.jna:jna:5.17.0")
                implementation(kotlin("reflect"))
                implementation("org.jetbrains.compose.ui:ui-test:1.13.0")
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
            }
        }
        iosMain.dependencies {
            implementation("io.ktor:ktor-client-darwin:3.6.3")
        }
    }
}

tasks.withType<Test>().configureEach {
    systemProperty("jna.library.path", bridge.resolve("debug").path)
    inputs.files(bridge.resolve("debug/libgirocrab_core.so")).withPropertyName("bridgeLibrary")
}

// Kotlin 2.4.21 fails incrementally here ("FqNames can't be derived from DirtyData")
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().matching { it.name == "compileTestKotlinJvm" }.configureEach {
    incremental = false
}
