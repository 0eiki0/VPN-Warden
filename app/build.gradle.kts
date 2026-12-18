import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore/keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "de.vpnwaechter"
    // Neuere AndroidX-Bibliotheken verlangen die Unterversion 37.2 der Android-APIs.
    // Nur zum Kompilieren – das Verhalten auf dem Handy bestimmt targetSdk.
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "de.vpnwaechter"
        minSdk = 31
        targetSdk = 36
        // In GitHub Actions kommen Version und Build-Nummer aus dem Git-Tag (siehe .github/workflows)
        versionCode = (project.findProperty("versionCode") as String?)?.toInt() ?: 10800
        versionName = (project.findProperty("versionName") as String?) ?: "1.8.0"
        ndk { abiFilters += listOf("arm64-v8a") }
    }
    androidResources {
        // Nur deutsche und englische Texte der Bibliotheken mitliefern
        localeFilters += listOf("de", "en")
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
            // R8: entfernt ungenutzten Code der Bibliotheken und optimiert den Rest
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystoreProps.isNotEmpty()) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    lint { checkReleaseBuilds = false }
    packaging { jniLibs { useLegacyPackaging = true } }
}

dependencies {
    implementation("com.wireguard.android:tunnel:1.0.20260102")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    // QR-Scanner: ZXing, freie Software (Apache 2.0) – ohne Google-Play-Dienste
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")

    testImplementation("junit:junit:4.13.2")
    // org.json ist in Android eingebaut, in Unit-Tests (JVM) aber nur ein leerer Platzhalter
    testImplementation("org.json:json:20261213")
}

// Seit dem Android-Gradle-Plugin 9 ist Kotlin eingebaut; nur das Bytecode-Ziel wird hier festgelegt
kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}
