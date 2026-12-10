import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

val desktopVersionName: String = run {
    val envVer = System.getenv("DOFLOW_VERSION_NAME")?.trim()?.takeIf { it.isNotEmpty() }
    if (envVer != null) return@run envVer
    val props = Properties()
    val vf = rootProject.file("version.properties")
    if (vf.exists()) vf.inputStream().use { props.load(it) }
    props.getProperty("versionName")?.trim()?.takeIf { it.isNotEmpty() } ?: "1.0.0"
}

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    sourceSets {
        val desktopMain by getting {
            dependencies {
                implementation(projects.shared)
                implementation(libs.compose.desktop.windows.x64)
                implementation(libs.compose.runtime)
                implementation(libs.compose.foundation)
                implementation(libs.compose.material3)
                implementation(libs.compose.ui)
                implementation(libs.compose.components.resources)
                implementation(libs.compose.material.icons.extended)
                implementation(libs.kotlinx.coroutines.swing)
                implementation(libs.koin.core)
                implementation(libs.koin.compose)
                implementation(libs.jna.platform)
            }
        }

        val desktopTest by getting {
            dependencies {
                implementation(libs.kotlin.test)
                implementation(libs.kotlinx.coroutines.test)
            }
        }
    }
}

compose.desktop {
    application {
        mainClass = "com.redpandaium.doflow.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "DoFlow"
            packageVersion = desktopVersionName
            description = "DoFlow - Fast, clutter-free task manager powered by OpenTodo"
            vendor = "RedPandaium"
            copyright = "Copyright (c) 2026 RedPandaium"
            includeAllModules = true

            windows {
                iconFile.set(project.file("src/main/resources/doflow.ico"))
                menuGroup = "DoFlow"
                shortcut = true
                perUserInstall = true
                upgradeUuid = "8a9e37c4-5d22-4f19-a69f-09c41f14e310"
            }
        }
    }
}
