import java.io.File

plugins {
    kotlin("jvm")
    id("com.google.devtools.ksp")
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
    @OptIn(org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation::class)
    abiValidation()
}
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    implementation(libs.ksp.api)
    implementation(libs.auto.service.annotations)
    testImplementation("junit:junit:4.13.2")
    testImplementation(gradleTestKit())
}

val fixtureProcessorJar = tasks.register<Jar>("fixtureProcessorJar") {
    archiveClassifier.set("test-fixture-processor")
    from(sourceSets.test.get().output)
}

tasks.test {
    dependsOn(tasks.jar, fixtureProcessorJar)
    maxParallelForks = 1
    systemProperty("processor.jar", tasks.jar.get().archiveFile.get().asFile.absolutePath)
    systemProperty("fixture.processor.jar", fixtureProcessorJar.get().archiveFile.get().asFile.absolutePath)
    systemProperty("fixture.gradle.home", gradle.gradleHomeDir!!.absolutePath)
    // JitPack 会扫描项目目录内的 *.pom，并把精确命中的依赖重写为项目坐标；
    // TestKit 的 Gradle 缓存与夹具构建都必须落在项目树之外。
    val testKitRoot = File(gradle.gradleUserHomeDir, "duskmvx-testkit")
    systemProperty("fixture.testkit.dir", testKitRoot.absolutePath)
    systemProperty("fixture.output", File(testKitRoot, "fixtures").absolutePath)
    doFirst {
        val runtimeJars = configurations.runtimeClasspath.get().files
        systemProperty("annotations.jar", runtimeJars.single { it.name.startsWith("auto-service-annotations-") }.absolutePath)
        systemProperty("ksp.api.jar", runtimeJars.single { it.name.startsWith("symbol-processing-api-") }.absolutePath)
    }
}
