plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}

val localPropsFile = rootProject.file("local.properties")
val customBuildRoot: String? = if (localPropsFile.exists()) {
    java.util.Properties().apply {
        localPropsFile.inputStream().use { load(it) }
    }.getProperty("build.dir.root")?.takeIf { it.isNotBlank() }
} else {
    null
}

if (customBuildRoot != null) {
    val baseDir = java.io.File(customBuildRoot)
    layout.buildDirectory.set(java.io.File(baseDir, "root"))
    subprojects {
        val relPath = project.path.trimStart(':').replace(':', java.io.File.separatorChar)
        layout.buildDirectory.set(java.io.File(baseDir, relPath))
    }
}
