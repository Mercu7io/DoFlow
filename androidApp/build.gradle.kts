import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.kotlinAndroid)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

fun signingProp(propKey: String, envKey: String): String? =
    keystoreProperties.getProperty(propKey)?.trim()?.takeIf { it.isNotEmpty() }
        ?: System.getenv(envKey)?.trim()?.takeIf { it.isNotEmpty() }

val releaseStoreFile = signingProp("storeFile", "DOFLOW_KEYSTORE_PATH")
val releaseStorePassword = signingProp("storePassword", "DOFLOW_KEYSTORE_PASSWORD")
val releaseKeyAlias = signingProp("keyAlias", "DOFLOW_KEY_ALIAS")
val releaseKeyPassword = signingProp("keyPassword", "DOFLOW_KEY_PASSWORD")
val hasReleaseSigning = releaseStoreFile != null &&
    releaseStorePassword != null &&
    releaseKeyAlias != null &&
    releaseKeyPassword != null

val versionFile = rootProject.file("version.properties")
val versionProps = Properties().apply {
    if (versionFile.exists()) {
        versionFile.inputStream().use { load(it) }
    }
}

val envVersionCode = System.getenv("DOFLOW_VERSION_CODE")?.trim()?.toIntOrNull()
val envVersionName = System.getenv("DOFLOW_VERSION_NAME")?.trim()?.takeIf { it.isNotEmpty() }
val skipVersionBump = project.hasProperty("skipVersionBump")

val isAndroidReleaseRequested = gradle.startParameter.taskNames.any { name ->
    name.contains("assembleRelease", ignoreCase = true) ||
        name.contains("bundleRelease", ignoreCase = true)
}

val resolvedVersionCode: Int = if (envVersionCode != null) {
    envVersionCode
} else {
    val currentCode = versionProps.getProperty("versionCode")?.trim()?.toIntOrNull() ?: 1
    if (isAndroidReleaseRequested && !skipVersionBump) {
        val nextCode = currentCode + 1
        versionProps.setProperty("versionCode", nextCode.toString())
        if (!versionProps.containsKey("versionName")) {
            versionProps.setProperty("versionName", "1.0.0")
        }
        versionFile.outputStream().use { out ->
            versionProps.store(out, "Auto-incremented on Android release build")
        }
        nextCode
    } else {
        currentCode
    }
}

val resolvedVersionName: String = envVersionName
    ?: versionProps.getProperty("versionName")?.trim()?.takeIf { it.isNotEmpty() }
    ?: "1.0.0"

android {
    namespace = "com.redpandaium.doflow"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.redpandaium.doflow"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = resolvedVersionCode
        versionName = resolvedVersionName
    }

    if (hasReleaseSigning) {
        signingConfigs {
            create("release") {
                val rawStorePath = releaseStoreFile!!
                val candidate = File(rawStorePath)
                storeFile = if (candidate.isAbsolute) candidate else rootProject.file(rawStorePath)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }
}

dependencies {
    implementation(projects.shared)
    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.compose.components.resources)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    implementation(libs.play.services.wearable)
    implementation(libs.koin.android)
    implementation(libs.koin.compose)
    implementation(libs.kotlinx.coroutines.android)
}
