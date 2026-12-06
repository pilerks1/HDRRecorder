import com.android.build.api.artifact.SingleArtifact

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val appVersionCode = 1
val appVersionName = "Alpha 1.0"

android {
    namespace = "com.pilerks1.hdrrecorder"
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "com.pilerks1.hdrrecorder"
        minSdk = 30         // CameraX offers 10-bit HDR only on API 33+; older devices record 8-bit SDR
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName
        buildConfigField("String", "CAMERAX_VERSION", "\"${libs.versions.cameraX.get()}\"")
    }

    buildTypes {
        release {
            // This is for your final app uploaded to the Play Store
            isMinifyEnabled = true
            isShrinkResources = true // Shrinks code and resources
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    jvmToolchain(17)
}

// Keep symbols outside build/ so clean does not remove diagnostics for shipped versions.
androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        val archiveMapping = tasks.register<Copy>("archiveReleaseMapping") {
            from(variant.artifacts.get(SingleArtifact.OBFUSCATION_MAPPING_FILE))
            into(rootProject.layout.projectDirectory.dir("release-diagnostics/$appVersionCode-$appVersionName"))
        }
        tasks.named { it == "assembleRelease" || it == "bundleRelease" }.configureEach {
            dependsOn(archiveMapping)
        }
    }
}

dependencies {

    // AndroidX Core & Lifecycle
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    // Jetpack Compose UI
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.compose.material.icons.core)
    debugImplementation(libs.androidx.ui.tooling)

    // CameraX & Permissions
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.video)
    implementation(libs.androidx.camera.compose)
    implementation(libs.kotlinx.coroutines.guava)

}
