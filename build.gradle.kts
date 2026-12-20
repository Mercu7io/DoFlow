plugins {
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidLibrary) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinAndroid) apply false
    alias(libs.plugins.kotlinSerialization) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.sqldelight) apply false
}

allprojects {
    configurations
        .matching { cfg ->
            val cfgName = cfg.name
            (cfgName.endsWith("CompileClasspath") || cfgName.endsWith("RuntimeClasspath")) &&
                !cfgName.contains("UnitTest", ignoreCase = true) &&
                !cfgName.contains("AndroidTest", ignoreCase = true) &&
                !cfgName.contains("HotReload", ignoreCase = true) &&
                !cfgName.contains("Dev", ignoreCase = true)
        }
        .configureEach {
            resolutionStrategy.activateDependencyLocking()
        }
}
