plugins { id("com.android.application"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.plugin.compose") }
android {
    namespace = "dev.appleuikit.demo"
    compileSdk = 36
    defaultConfig { applicationId = "dev.appleuikit.demo"; minSdk = 28; targetSdk = 36; versionCode = 12; versionName = "0.1.11" }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
kotlin { jvmToolchain(17) }
dependencies { implementation(project(":glassui")); implementation("androidx.activity:activity-compose:1.11.0") }
