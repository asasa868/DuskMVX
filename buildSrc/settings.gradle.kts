// 允许独立运行 buildSrc 的自动化测试；作为被包含构建时行为不变。
rootProject.name = "buildSrc"

// 复用根版本目录，避免 buildSrc 内出现第二份依赖版本。
dependencyResolutionManagement {
    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
        }
    }
}
