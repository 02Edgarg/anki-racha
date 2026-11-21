import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

// Llave de firma del APK release (Fase 7). keystore.properties y el .jks NO van al repo;
// tools/crear_llave.sh los crea. Sin ellos, assembleRelease falla con un mensaje claro.
// Versión: solo se edita appVersion. versionCode sale de ella (1.2.3 → 10203), así siempre
// sube junto con la versión y Android acepta la actualización. Cada parte va de 0 a 99.
val appVersion = "1.0.2"
val appVersionCode = appVersion.split(".").map(String::toInt).let { (major, minor, patch) ->
    require(minor in 0..99 && patch in 0..99) { "Versión inválida: $appVersion (menor y parche de 0 a 99)" }
    major * 10_000 + minor * 100 + patch
}

val keystoreFile = rootProject.file("keystore.properties")
val keystore = Properties().apply {
    if (keystoreFile.exists()) keystoreFile.inputStream().use { load(it) }
}

android {
    namespace = "dev.ankiracha"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "dev.ankiracha"
        minSdk = 26
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersion

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            if (keystoreFile.exists()) {
                storeFile = rootProject.file(keystore.getProperty("storeFile"))
                storePassword = keystore.getProperty("storePassword")
                keyAlias = keystore.getProperty("keyAlias")
                keyPassword = keystore.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // R8 solo sobre androidx y kotlin: el código propio, Room, WorkManager, Lottie y
            // zstd-jni (JNI) se quedan con sus nombres, así no hacen falta reglas de keep.
            optimization {
                enable = false
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
            if (keystoreFile.exists()) signingConfig = signingConfigs.getByName("release")
        }
        debug {
            // Paquete aparte: la versión debug y la normal pueden estar instaladas a la vez.
            // Nombre e ícono distintos en src/debug/res.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

}

room {
    schemaDirectory("$projectDir/schemas")
}


dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.lottie.compose)
    // Importador (Fase 5): .aar con las bibliotecas nativas de Android; en las pruebas de la
    // JVM, el .jar con las de escritorio (así lo indica el README de zstd-jni).
    implementation(libs.zstd.jni) { artifact { type = "aar" } }
    testImplementation(libs.zstd.jni)

    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.turbine)
}
// Sin llave, avisar antes de compilar en vez de dejar un APK sin firmar que no se instala.
// (Copia local para la caché de configuración: la acción no puede tocar el script.)
val hasReleaseKey = keystoreFile.exists()
tasks.matching { it.name in setOf("assembleRelease", "installRelease", "bundleRelease") }
    .configureEach {
        val ok = hasReleaseKey
        doFirst {
            check(ok) { "Falta keystore.properties en la raíz del proyecto. Créalo con: bash tools/crear_llave.sh" }
        }
    }
