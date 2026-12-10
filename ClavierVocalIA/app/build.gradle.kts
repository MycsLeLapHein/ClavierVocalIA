plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.claviervocalia.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.claviervocalia.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 11
        versionName = "1.1.0"
    }

    // Signature de l'APK release : la clé n'est JAMAIS dans le dépôt.
    // GitHub Actions la reconstruit à partir des Secrets du dépôt
    // (CLAVIER_KEYSTORE_BASE64 et CLAVIER_KEYSTORE_PASSWORD) et transmet
    // son chemin via les variables d'environnement ci-dessous.
    val releaseStoreFile = System.getenv("CLAVIER_KEYSTORE_FILE").orEmpty()
    val releaseStorePassword = System.getenv("CLAVIER_KEYSTORE_PASSWORD").orEmpty()
    val releaseKeyAlias = System.getenv("CLAVIER_KEY_ALIAS").orEmpty().ifEmpty { "claviervocalia" }
    val hasReleaseSigning = releaseStoreFile.isNotEmpty() &&
        releaseStorePassword.isNotEmpty() &&
        file(releaseStoreFile).exists()

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseStoreFile)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseStorePassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isDebuggable = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
                println("ClavierVocalIA: APK release signé avec la clé privée (Secrets GitHub).")
            } else {
                println("ClavierVocalIA: aucune clé de signature fournie, APK release NON signé.")
            }
        }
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
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}
