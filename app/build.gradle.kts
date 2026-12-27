import java.io.File
import java.io.StringReader
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

val keystorePropertiesText = providers
    .fileContents(rootProject.layout.projectDirectory.file("keystore.properties"))
    .asText
    .orNull
val keystoreProps = Properties().apply {
    if (!keystorePropertiesText.isNullOrBlank()) {
        load(StringReader(keystorePropertiesText))
    }
}

fun resolveSigningValue(envName: String, propName: String, trim: Boolean = false): String {
    val raw = providers.environmentVariable(envName).orNull
        ?.takeIf { it.isNotBlank() }
        ?: keystoreProps.getProperty(propName)
        ?: ""
    return if (trim) raw.trim() else raw
}

val signingKeystorePath = resolveSigningValue("SIGNING_KEYSTORE_PATH", "storeFile", trim = true)
val signingStorePassword = resolveSigningValue("SIGNING_STORE_PASSWORD", "storePassword")
val signingKeyAlias = resolveSigningValue("SIGNING_KEY_ALIAS", "keyAlias", trim = true)
val signingKeyPassword = resolveSigningValue("SIGNING_KEY_PASSWORD", "keyPassword")

val resolvedKeystoreFile = signingKeystorePath
    .takeIf { it.isNotEmpty() }
    ?.let { path ->
        val candidate = File(path)
        if (candidate.isAbsolute) candidate else File(rootProject.projectDir, path)
    }

val hasReleaseSigning = resolvedKeystoreFile != null &&
    resolvedKeystoreFile.isFile &&
    signingStorePassword.isNotEmpty() &&
    signingKeyAlias.isNotEmpty() &&
    signingKeyPassword.isNotEmpty()

android {
    namespace = "com.personal.LessScreen"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "io.github.deybdandygo_lgtm.scrollout"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = resolvedKeystoreFile
                storePassword = signingStorePassword
                keyAlias = signingKeyAlias
                keyPassword = signingKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

val releaseVersionName = android.defaultConfig.versionName ?: "1.0.0"
val releaseApkSuffix = if (hasReleaseSigning) "" else "-unsigned"

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        variant.outputs.forEach { output ->
            output.outputFileName.set(
                output.versionName.map { ver ->
                    val resolvedVersion = ver.orEmpty().ifBlank { releaseVersionName }
                    "ScrollOut-v${resolvedVersion}${releaseApkSuffix}.apk"
                },
            )
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}