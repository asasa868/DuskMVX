// @projectName DuskMVX.consumer27
// @author Lzq
// @date Created by Lzq on 2026/12/16
// @version 2.7.0
// @description 旧宿主公开契约消费夹具
// 2.7 外部消费夹具：从候选仓库解析主库与可选 UI 两个坐标，不使用复合构建或处理器分类器。
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        // Dusk 双坐标只允许来自本地演练仓库或显式指定的候选仓库，防止被其他仓库的同名模块掩盖。
        // UI POM 可能把主库依赖声明成 JitPack 的模块坐标 com.github.asasa868.DuskMVX:dusk，
        // 该坐标同样必须从同一来源解析。
        exclusiveContent {
            forRepository {
                val repository = providers.gradleProperty("duskRepository").orNull
                if (repository.isNullOrBlank()) {
                    mavenLocal()
                } else {
                    maven { url = uri(repository) }
                }
            }
            filter {
                includeModule("com.github.asasa868", "DuskMVX")
                includeModule("com.github.asasa868.DuskMVX", "ui")
                includeModule("com.github.asasa868.DuskMVX", "dusk")
            }
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "DuskConsumer27"
