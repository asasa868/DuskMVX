import java.security.MessageDigest

plugins { alias(libs.plugins.android.library); alias(libs.plugins.android.ksp) }
val sharedBusinessSources = tasks.register<Sync>("stageBusinessSources") {
    from("../../modules/main-compose/src/main/java")
    include("**/ContentListViewModel.kt", "**/ContentPresentation.kt")
    into(layout.buildDirectory.dir("generated/shared-business"))
}
android {
    namespace = "com.example.duskmvx.migration.business"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig { minSdk = 26 }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    sourceSets.named("main") {
        java.srcDir("build/generated/shared-business")
        kotlin.directories += "build/generated/shared-business"
    }
}
val coordinate = providers.gradleProperty("dawnCoordinate").getOrElse("com.github.asasa868:DuskMVX:1.4.0")
val resolvedAar by configurations.creating { isTransitive = false }
dependencies {
    api(coordinate)
    ksp("com.github.asasa868:DuskMVX:1.4.0:ksp")
    add(resolvedAar.name, "$coordinate@aar")
}
tasks.register("verifyDawnIdentity") {
    doLast {
        val file = resolvedAar.singleFile
        val hash = MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
        val expected = providers.gradleProperty("dawnSha256").orNull
        if (expected != null) check(hash == expected) { "归档摘要与验收身份不一致" }
        val identity = layout.buildDirectory.file("reports/dawn-identity.txt").get().asFile
        identity.parentFile.mkdirs(); identity.writeText("coordinate=$coordinate\nsha256=$hash\nfile=${file.absolutePath}\n")
        println(identity.readText())
    }
}

tasks.named("preBuild") { dependsOn(sharedBusinessSources) }
