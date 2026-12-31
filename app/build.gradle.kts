import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}

val envKeystorePath = System.getenv("JOURNAL_KEYSTORE_PATH")
val envKeystorePassword = System.getenv("JOURNAL_KEYSTORE_PASSWORD")
val envKeyAlias = System.getenv("JOURNAL_KEY_ALIAS")
val envKeyPassword = System.getenv("JOURNAL_KEY_PASSWORD")

val hasEnvSigning = !envKeystorePath.isNullOrBlank() &&
    !envKeystorePassword.isNullOrBlank() &&
    !envKeyAlias.isNullOrBlank() &&
    !envKeyPassword.isNullOrBlank() &&
    file(envKeystorePath).exists()

val localKeystorePath = keystoreProperties.getProperty("storeFile")
val hasLocalSigning = !localKeystorePath.isNullOrBlank() &&
    rootProject.file(localKeystorePath).exists() &&
    !keystoreProperties.getProperty("storePassword").isNullOrBlank() &&
    !keystoreProperties.getProperty("keyAlias").isNullOrBlank() &&
    !keystoreProperties.getProperty("keyPassword").isNullOrBlank()

android {
    namespace = "my.journal"
    compileSdk = 35

    defaultConfig {
        applicationId = "my.journal"
        minSdk = 31
        targetSdk = 35
        versionCode = 4
        versionName = "1.4"

        resourceConfigurations += listOf("ru")

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }

        val updateRepo = (project.findProperty("journal.updateRepo") as String?)?.trim().orEmpty()
        buildConfigField("String", "UPDATE_REPO", "\"$updateRepo\"")

        vectorDrawables {
            useSupportLibrary = false
        }
    }

    base {
        archivesName.set("Journal-${defaultConfig.versionName}")
    }

    signingConfigs {
        if (hasEnvSigning) {
            create("release") {
                storeFile = file(envKeystorePath!!)
                storePassword = envKeystorePassword
                keyAlias = envKeyAlias
                keyPassword = envKeyPassword
                storeType = "PKCS12"
            }
        } else if (hasLocalSigning) {
            create("release") {
                storeFile = rootProject.file(localKeystorePath!!)
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
                storeType = "PKCS12"
            }
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            vcsInfo {
                include = false
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = when {
                hasEnvSigning || hasLocalSigning -> signingConfigs.getByName("release")
                else -> null
            }
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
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

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    packaging {
        resources {
            excludes += listOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/*.version",
                "/META-INF/com/**",
                "META-INF/com/**",
                "/kotlin-tooling-metadata.json",
                "kotlin-tooling-metadata.json",
                "/META-INF/version-control-info.textproto",
                "/META-INF/*.kotlin_module",
                "DebugProbesKt.bin",
                "/kotlin/**",
                "**/*.kotlin_builtins",
            )
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("com.google.zxing:core:3.5.3")
    debugImplementation("androidx.compose.ui:ui-tooling-preview")

    debugImplementation("androidx.compose.ui:ui-tooling")

    // Юнит-тесты точной математики и адаптивности — гоняются в CI на каждом пуше
    testImplementation("junit:junit:4.13.2")
}
