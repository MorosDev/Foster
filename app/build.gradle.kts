plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// La llave de firma llega desde GitHub Actions (secretos del repo).
// Sin estas variables, la APK de release sale sin firmar.
val keystorePath: String? = System.getenv("FOSTER_KEYSTORE_PATH")

android {
    namespace = "dev.moros.onix"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.moros.onix"
        minSdk = 26
        targetSdk = 35
        versionCode = (System.getenv("FOSTER_VERSION_CODE") ?: System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "4.49.0"
        // Lo que es solo para probar (copiar para Claude, volver a ver la bienvenida…) se apaga aquí y el
        // compilador lo quita del Foster normal: no depende de revisar el nombre del paquete en cada pantalla.
        buildConfigField("boolean", "LAB", "false")

        // yt-dlp trae Python y ffmpeg nativos: solo arm64 (los celulares actuales) para no inflar la APK.
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    packaging {
        // youtubedl-android necesita sus .so extraídos en disco para correr Python y ffmpeg.
        jniLibs {
            useLegacyPackaging = true
        }
    }

    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("FOSTER_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("FOSTER_KEY_ALIAS")
                keyPassword = System.getenv("FOSTER_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (keystorePath != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    // Edición privada: mismo código, identidad y datos independientes.
    buildTypes {
        create("lab") {
            initWith(getByName("release"))
            applicationIdSuffix = ".lab"
            versionNameSuffix = "-lab"
            buildConfigField("boolean", "LAB", "true")
            matchingFallbacks += listOf("release")
        }
    }

    compileOptions {
        // NewPipe Extractor usa APIs de Java nuevas: con esto funcionan en Android 8-12 también.
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    // Instala los perfiles de arranque (los de Compose y el de Ónix, en src/main/baseline-prof.txt) aunque la APK
    // no venga de la Play Store: Android precompila ese código y la app deja de ir "en frío" las primeras veces.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    // El Grimorio arma su página cada mañana aunque no abras Ónix.
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    implementation("androidx.media3:media3-transformer:1.6.1")
    implementation("androidx.media3:media3-exoplayer:1.6.1")
    implementation("androidx.media3:media3-session:1.6.1")
    implementation("androidx.media3:media3-datasource:1.6.1")
    // Radios en vivo que transmiten en HLS (.m3u8).
    implementation("androidx.media3:media3-exoplayer-hls:1.6.1")
    implementation("androidx.media3:media3-database:1.6.1")
    implementation("com.google.guava:guava:33.3.1-android")
    // Recorta a quien sale en la portada (la letra «Detrás»). Los modelos van en assets/recorte.
    implementation("com.google.ai.edge.litert:litert:1.2.0")

    // NewPipe Extractor: consultas a YouTube rápidas y sin Python (buscar, radios, playlists, fotos, links de audio).
    // Versión fija a propósito (no "la última"). yt-dlp queda de respaldo y para descargar.
    implementation("com.github.teamnewpipe:NewPipeExtractor:v0.27.1")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.3")

    // Descargador: yt-dlp + ffmpeg dentro de la app
    val ytdl = "0.17.4"
    implementation("io.github.junkfood02.youtubedl-android:library:$ytdl")
    implementation("io.github.junkfood02.youtubedl-android:ffmpeg:$ytdl")
}
