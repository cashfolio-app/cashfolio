import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import java.util.Properties

abstract class RustlsPlatformVerifierVersion : ValueSource<String, RustlsPlatformVerifierVersion.Params> {
    interface Params : ValueSourceParameters {
        val lockFile: RegularFileProperty
    }

    override fun obtain(): String {
        val lines = parameters.lockFile.get().asFile.readLines()
        val nameIdx = lines.indexOfFirst { it.trim() == "name = \"rustls-platform-verifier-android\"" }
        val version = if (nameIdx < 0) {
            null
        } else {
            lines.drop(nameIdx + 1)
                .firstOrNull { it.trimStart().startsWith("version = ") }
                ?.substringAfter('"', "")
                ?.substringBefore('"', "")
                ?.takeIf { it.isNotEmpty() }
        }
        return version ?: error("rustls-platform-verifier-android not found in Cargo.lock")
    }
}

val rustlsPlatformVerifierVersion =
    providers.of(RustlsPlatformVerifierVersion::class) {
        parameters { lockFile.set(layout.projectDirectory.file("../../Cargo.lock")) }
    }

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "de.girocrab.wallet"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "de.cashfolio.app"
        minSdk = 26
        targetSdk = 36
        versionCode = System.getenv("CASHFOLIO_VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = System.getenv("CASHFOLIO_VERSION_NAME")?.takeIf { it.isNotBlank() } ?: "1.0.0"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    val keystoreProperties = Properties().apply {
        val propsFile = rootProject.file("keystore.properties")
        if (propsFile.isFile) {
            propsFile.inputStream().use { load(it) }
        }
    }
    val releaseStoreFilePath = keystoreProperties.getProperty("storeFile")
        ?: System.getenv("CASHFOLIO_STORE_FILE")
    val releaseStorePassword = keystoreProperties.getProperty("storePassword")
        ?: System.getenv("CASHFOLIO_STORE_PASSWORD")
    val releaseKeyAlias = keystoreProperties.getProperty("keyAlias")
        ?: System.getenv("CASHFOLIO_KEY_ALIAS")
    val releaseKeyPassword = keystoreProperties.getProperty("keyPassword")
        ?: System.getenv("CASHFOLIO_KEY_PASSWORD")
    val releaseKeystoreFile = releaseStoreFilePath
        ?.takeIf { it.isNotBlank() }
        ?.let { rootProject.file(it) }
        ?.takeIf { it.isFile }
    val hasReleaseSigning = releaseKeystoreFile != null &&
        !releaseStorePassword.isNullOrBlank() &&
        !releaseKeyAlias.isNullOrBlank() &&
        !releaseKeyPassword.isNullOrBlank()

    if (hasReleaseSigning) {
        signingConfigs {
            create("release") {
                storeFile = releaseKeystoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty(
                "cashfolio.screenshots",
                System.getProperty("cashfolio.screenshots") ?: "false",
            )
        }
    }

    sourceSets["main"].apply {
        // Rust core .so built by scripts/build-rust-android.sh; the bindings are part of :shared
        jniLibs.srcDir("src/main/jniLibs")
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":shared"))
    implementation("androidx.compose.ui:ui:1.13.0")

    implementation("androidx.activity:activity-compose:1.12.2")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.work:work-runtime:2.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    // UniFFI Kotlin bindings load libgirocrab_core.so via JNA
    implementation("net.java.dev.jna:jna:5.17.0@aar")

    // Rust TLS verifier Android component
    implementation("org.rustls:rustls-platform-verifier:${rustlsPlatformVerifierVersion.get()}")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    // The store screenshots draw their own frames around the shared screens
    testImplementation("androidx.compose.material3:material3:1.5.0")
    testImplementation("androidx.compose.material:material-icons-extended:1.7.8")
    testImplementation("org.jetbrains.kotlinx:kotlinx-datetime:0.9.1")
    testImplementation("androidx.compose.ui:ui-test-junit4:1.13.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest:1.13.0")
}
