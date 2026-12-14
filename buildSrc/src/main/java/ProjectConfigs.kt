/**
 * @projectName
 * @author Lzq
 * @date : Created by Lzq on 2024/1/8 17:55
 * @version
 * @description: 工程相关配置的值
 */

object ProjectConfigs {
    const val minSdk = 26
    const val compileSdk = 37
    const val compileSdkMinor = 2
    const val targetSdk = 37
    const val versionCode = 4
    // 单独读取受版本控制的值，避免 JitPack 的命令行哈希覆盖运行时语义版本。
    fun versionName(rootDir: java.io.File): String {
        val properties = java.util.Properties()
        rootDir.resolve("gradle.properties").inputStream().use { properties.load(it) }
        return properties.getProperty("PUBLISH_VERSION").also {
            require(it != null && it.matches(Regex("""[0-9]+\.[0-9]+\.[0-9]+(?:[-+][A-Za-z0-9.+-]+)?"""))) {
                "根 gradle.properties 缺少有效的 PUBLISH_VERSION"
            }
        }
    }

    const val applicationId = "com.lzq.dusk"
    const val namespace = "com.lzq.dusk"
    const val resourcePrefix = "dusk_"
    const val testRunner = "androidx.test.runner.AndroidJUnitRunner"
    const val consumerRules = "consumer-rules.pro"
    const val proguardRules = "proguard-rules.pro"
    const val proguardName = "proguard-android-optimize.txt"
    const val jvmTarget = "17"
    const val ndkVersion = "30.0.16248370"
    const val buildToolsVersion = "37.0.0"
    const val javaSrc = "src/main/java"
    const val ktSrc = "src/main/kotlin"
    const val libs = "libs"
    const val jniLibs = "jniLibs"
}
