plugins {
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.0.21" apply false
    id("com.google.devtools.ksp") version "2.0.21-1.0.28" apply false
}

// Redirect build outputs to a pure-ASCII local directory outside OneDrive
// to prevent Windows AAPT2/CJK path issues and OneDrive file-locking.
val localBuildRoot = File(
    System.getenv("LOCALAPPDATA") ?: System.getProperty("java.io.tmpdir"),
    "TravelLogBuild"
)
allprojects {
    layout.buildDirectory.set(File(localBuildRoot, project.name))
}
