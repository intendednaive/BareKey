plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "com.example.barekeys"
    compileSdk = 34
    defaultConfig { applicationId = "com.example.barekeys"; minSdk = 29; targetSdk = 34; versionCode = 11; versionName = "1.10" }
    signingConfigs {
        getByName("debug") {
            val key = file("release.p12")
            if (key.exists()) {
                storeFile = key; storeType = "pkcs12"
                storePassword = "barekeys"; keyAlias = "barekeys"; keyPassword = "barekeys"
            }
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
