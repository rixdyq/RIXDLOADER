plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "com.rixdloader.app"
    compileSdk = (findProperty("compileSdk") as String? ?: "34").toInt()
    findProperty("buildTools")?.let { buildToolsVersion = it as String }
    defaultConfig {
        applicationId = "com.rixdloader.app"
        minSdk = 26; targetSdk = 34; versionCode = 14; versionName = "1.4"
        ndk { abiFilters += "arm64-v8a" }
    }
    buildTypes { release { signingConfig = signingConfigs.getByName("debug") } }
    packaging { jniLibs.useLegacyPackaging = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    lint { checkReleaseBuilds = false }
}
dependencies {
    implementation("io.github.junkfood02.youtubedl-android:library:0.18.1")
    implementation("io.github.junkfood02.youtubedl-android:ffmpeg:0.18.1")
}
