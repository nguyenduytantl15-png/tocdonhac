import java.io.InputStream
import java.io.OutputStream
import java.net.URL

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Số lần build trên GitHub -> dùng làm số phiên bản (luôn tăng) và để app tự cập nhật
val runNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 0
val updateRepo = System.getenv("GITHUB_REPOSITORY") ?: ""

android {
    namespace = "com.tan.tocdonhac"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.tan.tocdonhac"
        minSdk = 26
        targetSdk = 34
        versionCode = 1000 + runNumber
        versionName = "1.4.$runNumber"
        buildConfigField("int", "BUILD_RUN", "$runNumber")
        buildConfigField("String", "UPDATE_REPO", "\"$updateRepo\"")
    }

    // Khóa ký cố định -> cài bản mới đè lên bản cũ không cần gỡ
    signingConfigs {
        getByName("debug") {
            storeFile = file("tan-debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-session:1.4.1")
    implementation("com.google.guava:guava:33.2.1-android")
}

// ===== Tự tải font Be Vietnam Pro (hỗ trợ tiếng Việt) khi build =====
val fontDir = file("src/main/assets/fonts")
val downloadFonts by tasks.registering {
    doLast {
        fontDir.mkdirs()
        listOf("Regular", "Medium", "SemiBold", "Bold").forEach { w ->
            val out = File(fontDir, "BeVietnamPro-$w.ttf")
            if (out.exists() && out.length() > 10_000) return@forEach
            val urls = listOf(
                "https://raw.githubusercontent.com/google/fonts/main/ofl/bevietnampro/BeVietnamPro-$w.ttf",
                "https://cdn.jsdelivr.net/gh/google/fonts@main/ofl/bevietnampro/BeVietnamPro-$w.ttf",
                "https://raw.githubusercontent.com/bettergui/BeVietnamPro/main/fonts/ttf/BeVietnamPro-$w.ttf"
            )
            for (u in urls) {
                try {
                    URL(u).openStream().use { input: InputStream ->
                        out.outputStream().use { output: OutputStream -> input.copyTo(output) }
                    }
                    if (out.length() > 10_000) {
                        println("Đã tải font: $u")
                        break
                    }
                    out.delete()
                } catch (e: Exception) {
                    out.delete()
                    println("Không tải được font: $u")
                }
            }
        }
    }
}
tasks.named("preBuild") { dependsOn(downloadFonts) }
