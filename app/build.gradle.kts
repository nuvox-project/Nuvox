import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// ---------------------------------------------------------------------------
// Firma de release (S-14)
//
// La ruta se toma de -PnuvoxKeystore, de NUVOX_KEYSTORE o de nuvoxKeystore
// en el local.properties de la raíz, en ese orden. Ejemplo de configuración:
//
//   keytool -genkeypair -v -keystore nuvox-release.jks -alias nuvox \
//     -keyalg RSA -keysize 4096 -validity 10000
//
//   $env:NUVOX_KEYSTORE          = "C:\ruta\segura\nuvox-release.jks"
//   $env:NUVOX_KEY_ALIAS         = "nuvox"
//   $env:NUVOX_KEYSTORE_PASSWORD = "..."
//   $env:NUVOX_KEY_PASSWORD      = "..."
//   .\gradlew.bat :app:assembleRelease
//
// Si no hay keystore configurada, el release se genera SIN firmar (útil para
// probar R8 en CI). Las credenciales también se pueden pasar como
// -PnuvoxKeystore=... -PnuvoxKeyAlias=... etc.
// ---------------------------------------------------------------------------
val localKeystorePath = providers.fileContents(rootProject.layout.projectDirectory.file("local.properties"))
    .asText.map { contents ->
        Properties().apply { contents.reader().use { load(it) } }.getProperty("nuvoxKeystore", "")
    }
val releaseKeystorePath: String? = providers.gradleProperty("nuvoxKeystore")
    .orElse(providers.environmentVariable("NUVOX_KEYSTORE"))
    .orElse(localKeystorePath)
    .orNull
    ?.trim()
    ?.takeIf { it.isNotEmpty() }
val releaseKeystorePassword: String? = providers.gradleProperty("nuvoxKeystorePassword")
    .orElse(providers.environmentVariable("NUVOX_KEYSTORE_PASSWORD"))
    .orNull
val releaseKeyAlias: String? = providers.gradleProperty("nuvoxKeyAlias")
    .orElse(providers.environmentVariable("NUVOX_KEY_ALIAS"))
    .orNull
val releaseKeyPassword: String? = providers.gradleProperty("nuvoxKeyPassword")
    .orElse(providers.environmentVariable("NUVOX_KEY_PASSWORD"))
    .orNull
val hasReleaseSigning: Boolean = releaseKeystorePath != null &&
    file(releaseKeystorePath).exists() &&
    !releaseKeystorePassword.isNullOrEmpty() &&
    !releaseKeyAlias.isNullOrEmpty()

android {
    sourceSets.getByName("main").kotlin.directories.add("../android-shared/src/main/kotlin")
    sourceSets.getByName("main").kotlin.directories.add("../shared-ui/src/main/kotlin")

    namespace = "com.marco.nuvox"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.marco.nuvox"
        minSdk = 24
        targetSdk = 37
        versionCode = 28
        versionName = "3.0.8"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Opt-in for standalone APK distribution. The default remains a universal APK.
    if (providers.gradleProperty("nuvoxAbiApks").orNull == "true") {
        splits {
            abi {
                isEnable = true
                reset()
                include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
                isUniversalApk = true
            }
        }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseKeystorePath!!)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword ?: releaseKeystorePassword
            }
        }
    }

    buildTypes {
        if (providers.gradleProperty("nuvoxV2Preview").orNull == "true") {
            create("v2preview") {
                initWith(getByName("debug"))
                applicationIdSuffix = ".v2preview"
                versionNameSuffix = "-v2-preview"
                matchingFallbacks += "debug"
            }
        }
        if (providers.gradleProperty("nuvoxPrueba").orNull == "true") {
            create("prueba") {
                initWith(getByName("debug"))
                applicationIdSuffix = ".prueba"
                versionNameSuffix = "-prueba"
                matchingFallbacks += "debug"
            }
        }
        release {
            // R8: ofusca, elimina código y recursos sin usar. Sin esto el APK
            // era trivial de analizar y modificar (hallazgo S-14).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // null => APK unsigned cuando no hay keystore configurada.
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        buildConfig = true
        compose = true
    }
}

dependencies {
    // Módulo compartido (Kotlin/JVM puro) que también usará la versión de PC.
    implementation(project(":core"))

    implementation("androidx.work:work-runtime-ktx:2.12.0")
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    // collectAsStateWithLifecycle y LocalLifecycleOwner (ahorro de batería en segundo plano). Requiere 2.8.0+
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("androidx.datastore:datastore-preferences:1.3.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

    // --- LIBRERÍAS DE NUVOX ---
    // Navegación entre pantallas
    implementation("androidx.navigation:navigation-compose:2.7.7")

    // Media3 (El corazón del reproductor y audio en segundo plano)
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-datasource:1.11.1")
    implementation("androidx.media3:media3-database:1.11.1")
    implementation("androidx.media3:media3-session:1.11.1")
    implementation("androidx.media3:media3-common:1.11.1")
    implementation("androidx.media3:media3-ui:1.11.1")

    // Coil (Para cargar las portadas de los álbumes rápido)
    implementation("io.coil-kt:coil-compose:2.7.0")

    // Palette (Extrae el color dominante de la carátula para el fondo del reproductor)
    implementation("androidx.palette:palette-ktx:1.1.0")

    // Iconos de Material Design (Play, Pausa, Siguiente, etc.)
    // Sin versión: la maneja el BOM de Compose.
    implementation("androidx.compose.material:material-icons-extended")
    // ---------------------------

    implementation("com.github.teamnewpipe:NewPipeExtractor:v0.26.5")

    implementation("com.google.mlkit:translate:17.0.3")
    implementation("com.google.mlkit:language-id:17.0.6")

    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation("com.squareup.okhttp3:okhttp-tls:4.12.0")
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
