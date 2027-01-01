plugins {
    alias(libs.plugins.kotlin.jvm)
}

// 这里只编译配置常量与发布工具，不声明或发布构建插件。
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}
repositories {
    google()
    mavenCentral()
    maven("https://maven.aliyun.com/repository/public")
}

dependencies {
    // 仅构建时读取归档中央目录并保留权限和条目注释。
    implementation(libs.commons.compress)
    // 发布入口逻辑只在本机 mock 服务上验证，不连接 Central。
    testImplementation(libs.junit4)
}

