import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Núcleo C++ compartido con la versión de PC. Orden de búsqueda:
//   1. la propiedad vtvCoreDir (gradle.properties o -PvtvCoreDir=…)
//   2. el submódulo de git external/PintaTV/core (git submodule update --init)
//   3. la carpeta hermana ../PC/core (espacio de trabajo con todos los proyectos)
val vtvCoreDir: String = ((project.findProperty("vtvCoreDir") as String?)?.let { rootProject.file(it) }
    ?: rootProject.file("external/PintaTV/core").takeIf { it.resolve("CMakeLists.txt").exists() }
    ?: rootProject.file("../PC/core"))
    .absolutePath.replace('\\', '/')

// Firma de la versión release. Los datos están en keystore.properties (fuera de git):
//   storeFile=C:/ruta/a/donatellatech-release.jks
//   storePassword=…   keyAlias=…   keyPassword=…
// Sin ese archivo, assembleRelease genera un APK sin firmar.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

// Versión de la app: un solo sitio (versionName y nombre del APK).
val appVersion = "1.0.0"

base {
    archivesName.set("PintaTVMobile-$appVersion")    // p. ej. PintaTVMobile-1.0.0-release.apk
}

android {
    namespace = "com.donatellatech.pintatvmobile"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.donatellatech.pintatvmobile"
        minSdk = 24          // getifaddrs() existe desde Android 7.0
        targetSdk = 35
        versionCode = 1
        versionName = appVersion

        externalNativeBuild {
            cmake {
                arguments += listOf("-DVTV_CORE_DIR=$vtvCoreDir")
            }
        }
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    sourceSets {
        getByName("main") {
            // remote.html (control web) sale de la misma carpeta que en PC.
            assets.srcDir("$vtvCoreDir/web")
        }
    }

    signingConfigs {
        if (keystoreProps.isNotEmpty()) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (keystoreProps.isNotEmpty()) signingConfig = signingConfigs.getByName("release")
        }
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    val media3 = "1.5.1"
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
    implementation("androidx.media3:media3-exoplayer-dash:$media3")
    implementation("androidx.media3:media3-exoplayer-rtsp:$media3")
    implementation("androidx.media3:media3-ui:$media3")
}
