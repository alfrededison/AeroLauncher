import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

val appVersion = Properties().apply { rootProject.file("version.properties").reader().use(::load) }

// Để trống khi build từ mã nguồn không kèm lịch sử git, ví dụ file ZIP tải từ GitHub
val commitSha = providers.exec {
    commandLine("git", "rev-parse", "--short", "HEAD")
    isIgnoreExitValue = true
}.standardOutput.asText.get().trim()

android {
    namespace = "com.alfrededison.aerolauncher"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.alfrededison.aerolauncher"
        minSdk = 31
        targetSdk = 37
        versionCode = appVersion.getProperty("versionCode").trim().toInt()
        versionName = appVersion.getProperty("versionName").trim()
        buildConfigField("String", "COMMIT_SHA", "\"$commitSha\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Lấy khóa ở ~/.android/debug.keystore. Bản phát hành dùng khóa cố định, xem release.yml
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    // Cho chọn ngôn ngữ riêng cho launcher trong cài đặt của máy, từ Android 13
    androidResources {
        generateLocaleConfig = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        // Ảnh chụp đi qua đúng đường vẽ phần cứng như trên máy thật
        unitTests.all {
            it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
            // Mỗi tiến trình chạy một class. Chừa một nhân cho lint và Gradle
            it.maxParallelForks = (Runtime.getRuntime().availableProcessors() - 1).coerceIn(1, 4)
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.foundation)
    // Ghi baseline profile ra máy. Muốn có tác dụng ngay thì biên dịch:
    // adb shell cmd package compile -f -m speed-profile com.alfrededison.aerolauncher
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)

    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.json)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
