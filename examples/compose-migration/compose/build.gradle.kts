plugins { alias(libs.plugins.android.application); alias(libs.plugins.compose.compiler) }
val sharedComposeSources = tasks.register<Sync>("stageComposeSources") {
    from("../../modules/main-compose/src/main/java")
    exclude("**/ContentListViewModel.kt", "**/ContentPresentation.kt", "**/ContentFragmentRecipe.kt")
    into(layout.buildDirectory.dir("generated/shared-compose"))
}
android {
    namespace = "com.example.main_compose"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "com.example.duskmvx.migration.compose"
        minSdk = 26; targetSdk = 37; versionCode = 1; versionName = "1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures { compose = true }
    buildTypes { release {
        isMinifyEnabled = true
        signingConfig = signingConfigs.getByName("debug")
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "../consumer-rules.pro")
    } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    sourceSets.named("main") {
        java.srcDir("../shared/src/main/java")
        kotlin.directories += "../shared/src/main/java"
        java.srcDir("build/generated/shared-compose")
        kotlin.directories += "build/generated/shared-compose"
        res.srcDir("../../modules/main-compose/src/main/res")
    }
    sourceSets.named("androidTest") {
        java.srcDirs("../../modules/main-compose/src/androidTest/java", "../shared/src/androidTest/java")
        kotlin.directories += listOf("../../modules/main-compose/src/androidTest/java", "../shared/src/androidTest/java")
    }
}
dependencies {
    implementation(project(":business"))
    implementation(libs.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.material3)
    implementation(libs.ui.tooling.preview)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    debugImplementation(libs.ui.test.manifest)
}

tasks.named("preBuild") { dependsOn(sharedComposeSources) }
