plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.kapt")
}
val signingPath = providers.environmentVariable("QALAM_KEYSTORE_PATH").orNull
val signingPassword = providers.environmentVariable("QALAM_KEYSTORE_PASSWORD").orNull
val signingAlias = providers.environmentVariable("QALAM_KEY_ALIAS").orNull
val signingKeyPassword = providers.environmentVariable("QALAM_KEY_PASSWORD").orNull
val signingValues = listOf(signingPath, signingPassword, signingAlias, signingKeyPassword)
require(signingValues.all { it.isNullOrBlank() } || signingValues.none { it.isNullOrBlank() }) {
    "Provide all Qalam release signing settings or none."
}
android {
    namespace = "com.qalam.privatejournal"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.qalam.privatejournal"
        minSdk = 29
        targetSdk = 35
        versionCode = 4
        versionName = "0.4.0-dev"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    if (signingValues.none { it.isNullOrBlank() }) {
        signingConfigs.create("production") {
            storeFile = file(requireNotNull(signingPath))
            storePassword = signingPassword
            keyAlias = signingAlias
            keyPassword = signingKeyPassword
        }
    }
    buildTypes { release {
        isMinifyEnabled = true
        isShrinkResources = true
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        signingConfigs.findByName("production")?.let { signingConfig = it }
    } }
    if (providers.gradleProperty("qalamProfile").isPresent) {
        buildTypes.create("profile") {
            initWith(buildTypes.getByName("release"))
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.getByName("debug")
        }
        testBuildType = "profile"
    }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.05.01"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.fragment:fragment-ktx:1.8.8")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.datastore:datastore-preferences:1.1.7")
    implementation("androidx.media3:media3-exoplayer:1.6.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.navigation:navigation-compose:2.9.0")
    implementation("androidx.room:room-runtime:2.7.1")
    implementation("androidx.room:room-ktx:2.7.1")
    kapt("androidx.room:room-compiler:2.7.1")
    implementation("net.zetetic:sqlcipher-android:4.9.0")
    implementation("androidx.sqlite:sqlite:2.5.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("com.google.crypto.tink:tink-android:1.18.0")
    implementation("org.bouncycastle:bcprov-jdk15to18:1.87")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation(platform("androidx.compose:compose-bom:2025.05.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
