plugins {
    alias(libs.plugins.android.library)
    // 搜索入口模型（SearchEngineConfig / AggregatedImageSearchEngineConfig）下沉到这里，
    // 它们是 @Serializable；缺这个插件会在编译期报 "Serializer has not been found"。
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.slideindex.app.common"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_25
        targetCompatibility = JavaVersion.VERSION_25
    }
}

dependencies {
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.core.ktx)
    implementation(libs.tinypinyin)
    implementation(libs.zxing.core)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}
