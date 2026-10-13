import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}

val releaseStoreFilePath = System.getenv("WOAILEPAO_KEYSTORE_PATH")
    ?: keystoreProperties.getProperty("keystore.file")
val releaseStorePassword = System.getenv("WOAILEPAO_KEYSTORE_PASSWORD")
    ?: keystoreProperties.getProperty("keystore.password")
val releaseKeyAlias = System.getenv("WOAILEPAO_KEY_ALIAS")
    ?: keystoreProperties.getProperty("key.alias")
val releaseKeyPassword = System.getenv("WOAILEPAO_KEY_PASSWORD")
    ?: keystoreProperties.getProperty("key.password")

val hasValidReleaseSigning = !releaseStoreFilePath.isNullOrBlank() &&
        !releaseStorePassword.isNullOrBlank() &&
        !releaseKeyAlias.isNullOrBlank() &&
        !releaseKeyPassword.isNullOrBlank() &&
        rootProject.file(releaseStoreFilePath).exists()

android {
    namespace = "com.woailepao.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.woailepao.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 7
        versionName = "1.0.0-beta.rc3"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            if (hasValidReleaseSigning) {
                storeFile = rootProject.file(releaseStoreFilePath!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (hasValidReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures {
        compose = true
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = false
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

// 不允许在缺失密钥/密码时悄然打出未签名 Release。
// 仅约束发行任务，不妨碍不持有密钥的贡献者运行 Debug 与单元测试。
tasks.configureEach {
    if (name in setOf("validateSigningRelease", "packageRelease", "bundleRelease", "assembleRelease")) {
        doFirst {
            if (!hasValidReleaseSigning) {
                throw GradleException("Release signing is not configured. Set private keystore.properties or environment variables.")
            }
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.navigation.compose)

    testImplementation(libs.junit)
    testImplementation(libs.androidx.junit)
    testImplementation("androidx.test:core:1.7.0")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation(libs.androidx.ui.test.junit4)
    testImplementation(platform(libs.androidx.compose.bom))

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}
