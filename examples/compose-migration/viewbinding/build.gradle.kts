plugins { alias(libs.plugins.android.application) }
val sharedBindingSources = tasks.register<Sync>("stageBindingSources") {
    from("../../modules/app/src/main/java")
    include("**/ContentBindingActivity.kt")
    into(layout.buildDirectory.dir("generated/shared-binding"))
}
android {
    namespace = "com.lzq.dusk"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "com.example.duskmvx.migration.binding"
        minSdk = 26; targetSdk = 37; versionCode = 1; versionName = "1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures { viewBinding = true }
    buildTypes { release {
        isMinifyEnabled = true
        signingConfig = signingConfigs.getByName("debug")
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "../consumer-rules.pro")
    } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    sourceSets.named("main") {
        java.srcDir("../shared/src/main/java")
        kotlin.directories += "../shared/src/main/java"
        java.srcDir("build/generated/shared-binding")
        kotlin.directories += "build/generated/shared-binding"
    }
    sourceSets.named("androidTest") {
        java.srcDir("../shared/src/androidTest/java")
        kotlin.directories += "../shared/src/androidTest/java"
    }
}
dependencies {
    implementation(project(":business"))
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
}

tasks.named("preBuild") { dependsOn(sharedBindingSources) }
