import groovy.json.JsonSlurper

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.secrets)
}

@Suppress("UNCHECKED_CAST")
val versionMetadata: Map<String, Any?> = rootProject.file("version.json").let { file ->
    JsonSlurper().parse(file) as Map<String, Any?>
}
val requestedChannel: String = ((project.findProperty("versionChannel") as? String)
    ?: System.getenv("VERSION_CHANNEL")
    ?: (versionMetadata["activeChannel"] as? String)
    ?: "stable").lowercase()

@Suppress("UNCHECKED_CAST")
val channelVersionMap: Map<String, Any?> = versionMetadata[requestedChannel] as? Map<String, Any?>
    ?: error("Channel '$requestedChannel' not found in version.json")

val appVersionCode: Int = (channelVersionMap["versionCode"] as Number).toInt()
val appVersionName: String = channelVersionMap["versionName"] as String
val minSupportedCode: Int = (versionMetadata["minimumSupportedVersionCode"] as Number).toInt()

@Suppress("UNCHECKED_CAST")
val workflowMetadata: Map<String, Any?> = rootProject.file("workflow-version.json").let { file ->
    JsonSlurper().parse(file) as Map<String, Any?>
}
val workflowVersionStr: String = (workflowMetadata["workflowVersion"] as? String) ?: "1.0.0"

android {
    namespace = "com.nexo.cloud.an"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.nexo.cloud.an"
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
        }

        buildConfigField("String", "RELEASE_CHANNEL", "\"$requestedChannel\"")
        buildConfigField("int", "MIN_SUPPORTED_VERSION_CODE", minSupportedCode.toString())
        buildConfigField("String", "WORKFLOW_VERSION", "\"$workflowVersionStr\"")
    }

    signingConfigs {
        val debugKeystoreFile = rootProject.file("debug.keystore")
        if (debugKeystoreFile.exists()) {
            getByName("debug") {
                storeFile = debugKeystoreFile
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
        val releaseKeystorePath = System.getenv("RELEASE_KEYSTORE_PATH")
        if (!releaseKeystorePath.isNullOrBlank() && file(releaseKeystorePath).exists()) {
            create("release") {
                storeFile = file(releaseKeystorePath)
                storePassword = System.getenv("RELEASE_STORE_PASSWORD") ?: ""
                keyAlias = System.getenv("RELEASE_KEY_ALIAS") ?: "upload"
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD") ?: ""
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfigs.findByName("release")?.let {
                signingConfig = it
            }
        }
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

secrets {
    propertiesFileName = ".env"
    defaultPropertiesFileName = ".env.example"
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    debugImplementation(libs.androidx.ui.tooling)

    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.coil.compose)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)

    implementation(libs.tdlib.core)
    implementation(libs.tdlib.ktx)

    implementation(libs.androidx.biometric)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.documentfile)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}
