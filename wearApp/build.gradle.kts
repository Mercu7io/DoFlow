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

val baseVersionCode = System.getenv("DOFLOW_VERSION_CODE")?.trim()?.toIntOrNull()
    ?: versionProps.getProperty("versionCode")?.trim()?.toIntOrNull()
    ?: 1
// Play Store requires unique versionCodes when phone and Wear OS AABs share applicationId.
val wearVersionCodeOffset = 1_000_000
val resolvedWearVersionCode = baseVersionCode + wearVersionCodeOffset

val resolvedVersionName = System.getenv("DOFLOW_VERSION_NAME")?.trim()?.takeIf { it.isNotEmpty() }
    ?: versionProps.getProperty("versionName")?.trim()?.takeIf { it.isNotEmpty() }
    ?: "1.0.0"

android {
    namespace = "com.redpandaium.doflow.wear"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.redpandaium.doflow"
        minSdk = 30
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = resolvedWearVersionCode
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
    implementation(libs.compose.ui)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.wear.compose.material)
    implementation(libs.androidx.wear.compose.foundation)
    implementation(libs.androidx.wear.compose.navigation)
    implementation(libs.androidx.wear.tiles)
    implementation(libs.androidx.wear.protolayout)
    implementation(libs.androidx.wear.protolayout.material)
    implementation(libs.androidx.wear.protolayout.expression)
    implementation(libs.androidx.wear.watchface.complications)
    implementation(libs.androidx.wear.input)
    implementation(libs.play.services.wearable)
    implementation(libs.androidx.concurrent.futures.ktx)
    implementation(libs.koin.android)
    implementation(libs.koin.compose)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
}
