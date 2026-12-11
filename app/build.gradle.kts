plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.mh4u.database"
    // Compose BOM 2026.12.00: incluye Foundation 1.13.1, con la corrección estable para gestos anidados Pager/Lazy. targetSdk sigue en 35.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.projectmoga.mh3db"
        minSdk = 24
        targetSdk = 35
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()?.let { 200 + it } ?: 201
        versionName = System.getenv("APP_VERSION_NAME")?.takeIf { it.isNotBlank() } ?: "2.0.1"
    }
    signingConfigs {
        create("release") {
            storeFile = file(System.getenv("SIGNING_STORE_FILE") ?: "../../packaging/android/oceantri.keystore")
            storePassword = System.getenv("SIGNING_STORE_PASSWORD") ?: "oceantrikey"
            keyAlias = System.getenv("SIGNING_KEY_ALIAS") ?: "oceantri"
            keyPassword = System.getenv("SIGNING_KEY_PASSWORD") ?: "oceantrikey"
        }
    }
    buildTypes {
        debug {
            // Sin esto, cada ejecución de GitHub Actions crea una clave Debug nueva y ninguna Debug se puede
            // actualizar encima de la anterior. Con la clave fija (solo si está en el entorno), Debug y Release
            // comparten firma y applicationId: se instalan una encima de otra y conservan los datos.
            if (System.getenv("SIGNING_STORE_FILE") != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        release {
            // R8 optimiza el código. No se encogen los recursos: las imágenes se buscan por nombre desde la base.
            isMinifyEnabled = true
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    androidResources { noCompress += "zip" }
}

// Kotlin integrado de AGP 9: sustituye a kotlinOptions { jvmTarget = "17" }.
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    // Provee Icons y los iconos filled/automirrored usados por la interfaz.
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.navigation:navigation-compose:2.10.2")
    implementation("androidx.core:core-ktx:1.19.1")
    // Instala los perfiles de arranque que traen las librerías de Compose. El proyecto aún no genera un Baseline Profile propio
    // (no hay módulo de perfiles): esa mejora queda para una fase específica.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
}
