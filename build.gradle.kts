plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}

// Build intermediates stay outside the source tree when GKS_BUILD_OUTPUT_DIR is set
// (local development redirects them to E:\...\gks-build; CI can leave it unset).
val externalBuildDir = System.getenv("GKS_BUILD_OUTPUT_DIR")
if (!externalBuildDir.isNullOrBlank()) {
    layout.buildDirectory.set(file("$externalBuildDir/root"))
    subprojects {
        layout.buildDirectory.set(file("$externalBuildDir/${project.name}"))
    }
}
