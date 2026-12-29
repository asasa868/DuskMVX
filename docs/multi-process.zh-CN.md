# DuskMVX 多进程边界与默认存储隔离

> 适用版本：2.12.0。本文描述框架默认存储与加密 Cookie 会话的进程边界；未列出的跨进程共享能力不属于框架合同。

## 核心约定

- **主进程兼容不变。** 主进程或无法判定进程名时，默认 DataStore 仍写入 `filesDir/dusk/<name>.preferences_pb`，加密会话密钥集仍使用 `${name}_keyset`，既有宿主数据可无缝读取。
- **非主进程默认隔离。** 明确识别为非主进程后，框架默认 DataStore 使用独立子目录，加密会话密钥集、偏好文件和 Keystore 主密钥别名同时按进程隔离。
- **不共享同一份 DataStore/Cookie。** Android `DataStore` 是单进程组件，框架不提供跨进程共享同一 DataStore 文件、内存 Cookie 快照或 `SharedPreferences` 文件的能力。
- **宿主自定义存储自行负责。** 宿主注入的 `dataStoreFactory`、`keyValueStoreFactory` 或自定义 `KeyValueStore` 不会被框架改写；跨进程隔离、锁与一致性由宿主负责。

## 进程识别

框架内部按以下顺序识别当前进程：

1. API 28 及以上读取 `Application.getProcessName()`。
2. API 26–27，或上一步不可用时，通过 `ActivityManager.runningAppProcesses` 匹配 `Process.myPid()`。
3. 仍不可用时读取 `/proc/self/cmdline`，且只有结果属于本应用（应用包名或 `包名:后缀`）时才采信，避免把 JVM 测试宿主等外部进程误判为子进程。
4. 所有来源都失败或为空时，按主进程处理并记录一条警告日志，保证旧宿主不因检测失败丢失数据。

进程名等于 `applicationInfo.processName` 或应用 `packageName` 时视为主进程；明确为其他本应用进程名（如 `com.example.app:remote`）时视为非主进程。识别结果只在当前主库进程内使用，不跨进程缓存。

## 默认 DataStore 与键值存储路径

| 当前进程 | 默认路径 |
| --- | --- |
| 主进程 | `filesDir/dusk/<name>.preferences_pb` |
| 无法判定（回退主进程） | `filesDir/dusk/<name>.preferences_pb` |
| 明确非主进程 | `filesDir/dusk/process-<sanitized>/<name>.preferences_pb` |

`<sanitized>` 的生成规则固定且稳定：把原始进程名中的非法文件字符替换为下划线，转成小写 ASCII 前缀（最长 48 个字符），再追加原始进程名 SHA-256 的前 16 位十六进制哈希，最终形式如 `com_example_app_remote-1a2b3c4d5e6f7890`。实际目录名再加 `process-` 前缀，总长度不超过 73 个字符。该规则阻止路径穿越、非法文件名和截断碰撞，两个不同非主进程不会因为替换字符相同而共用目录。

DataStore 缓存键同时包含宿主上下文、名称、工厂来源和进程隔离段，因此同一进程同名实例继续复用，不同进程隔离段不会错误复用同一实例。`keyValueStore` 未配置自定义工厂时复用同一套默认路径。

`DuskStorageRuntime.dataStore` 在首次取用时才计算路径并创建实例，插件安装阶段仍不打开 DataStore。

## 加密 Cookie 会话与密钥集

`DuskSession.encrypted` 默认同时隔离 Cookie 密文与密钥集：

| 项目 | 主进程 | 明确非主进程 |
| --- | --- | --- |
| Cookie DataStore | `filesDir/dusk/<name>.preferences_pb` | `filesDir/dusk/process-<sanitized>/<name>.preferences_pb` |
| 密钥集名称 | `${name}_keyset` | `<sanitized>_${name}_keyset` |
| 密钥集偏好文件 | `dusk_crypto_prefs` | `dusk_crypto_prefs_<sanitized>` |
| Keystore 主密钥 URI | `android-keystore://dusk_master_key` | `android-keystore://dusk_master_key_<sanitized>` |

主进程三项命名保持 2.11 及更早版本的兼容值；非主进程分离偏好文件和主密钥别名，避免多个进程并发写同一 `SharedPreferences` 文件或争用同一 Keystore 条目。Cookie 密文仍通过 Tink AEAD 落盘，内存中只有当前进程的 `DuskCookieJar` 快照。

`DuskCookieJar` 线程安全，但进程边界是“进程内共享”：同一进程内可安全复用实例；两个进程各自创建实例时互不感知，也不自动同步刷新、删除或过期清理。需要跨进程共享登录态时，应让一个进程独占 Cookie 容器并通过 IPC 路由请求，而不是让多个进程打开同一文件。

## Room 与 WorkManager

`DuskRoomFactory` / `DuskStorageRuntime.configureRoom` 只负责日志模式、Release 安全守卫和 `SQLiteDriver` 扩展，不会把 Room 变成跨进程共享组件。Room 多进程访问需要宿主自行选择唯一写入进程、配置适用的多实例失效策略，或通过 IPC 把数据库访问路由到同一进程。框架不擅自调用宿主级的 `enableMultiInstanceInvalidation()`，避免改变现有数据库生命周期和线程模型。

WorkManager 的组件与服务运行在其清单或 `Configuration` 声明的进程中。Dusk 的系统任务初始化入口只在主进程执行，非主进程不会抢先初始化 WorkManager。如果宿主把 Worker 或其他组件明确放到独立进程，框架默认存储仍按实际进程隔离；跨进程共享 WorkManager 数据库、任务状态或 Cookie 需要宿主遵循 WorkManager 自身的进程与存储约束，并通过 IPC 或单写方方案访问。

## 宿主自定义存储责任

- 设置 `StorageConfig.dataStoreFactory` 时，框架把原始名称不变地传给工厂，不自动添加 `process-<sanitized>` 目录。工厂返回的 DataStore 若在多进程指向同一文件，属于宿主的并发与一致性责任。
- 设置 `StorageConfig.keyValueStoreFactory` 时，框架不包装、不改写其路径或锁策略。
- 直接构造 `DuskCookieJar` 并注入自定义 `KeyValueStore` 时，加密密钥集由调用方提供；若要跨进程使用，调用方必须自行保证每进程隔离存储与密钥。
- `DuskSession.encrypted` 总是通过存储运行时获取 DataStore，因此宿主的 `dataStoreFactory` 同样影响会话密文路径；密钥集命名由会话层继续按进程隔离。
- 自定义 `RoomDatabase.Builder` 的数据库文件位置、多实例失效和跨进程访问策略均由宿主负责。

## 跨进程共享方案

框架不支持把同一份 DataStore 当作跨进程共享内存，推荐按需求选择：

1. **路由到主进程**：通过 Binder/AIDL、`Messenger`、`ContentProvider` 或独立服务把读写请求发到主进程，由主进程的唯一 `DataStore` / `DuskCookieJar` 完成读写，再把结果回传。
2. **宿主自有共享存储**：使用宿主自行设计的 SQLite 配置、带明确锁和版本机制的文件存储，或服务端会话；再通过自定义 `KeyValueStore` 适配给 Dusk。不要把普通 Preferences DataStore 文件直接放在共享目录。
3. **按进程保持独立**：后台分析、推送或独立页面进程只保存自己的偏好与会话，不要求与主进程实时同步；需要汇总时通过主进程的 IPC 接口提交。

需要跨进程共享登录态时，主进程应作为唯一 Cookie 所有者。子进程不直接读取主进程密文文件，而是把请求或 Cookie 变更交给主进程处理。

## 明确不支持

- 不支持多个进程同时打开同一个 Preferences DataStore 文件。
- 不支持多个进程直接共享同一个 `DuskCookieJar` 内存快照。
- 不支持跨进程同步 `SharedPreferences` / Tink 偏好文件。
- 不自动把宿主自定义 `dataStoreFactory`、`keyValueStoreFactory` 或 Room 数据库改造成多进程安全实现。
- 不提供跨进程锁、事务协调、变更广播或冲突合并。
- 不保证真实设备上的第三方 ROM 进程名策略差异由框架兜底；检测失败只会保守回退主进程并记录警告。

## 兼容与迁移

- 主进程旧 DataStore、会话密钥集与偏好文件名称保持不变，升级后无需迁移。
- 无法识别进程名时回退主进程，优先保证旧宿主兼容。
- 2.11 及更早版本中，如果非主进程曾与主进程打开同一份默认 DataStore 或 Cookie 密钥集，2.12.0 会将其改为进程独立目录。已有非主进程用户需要从旧共享文件迁移到 IPC/自定义存储，或在宿主侧显式提供跨进程安全的自定义工厂。
- 新增的进程识别、路径选择、缓存隔离和加密读写由 Robolectric 单元测试覆盖；真实多进程设备上的 IPC、自定义存储和厂商 ROM 差异需宿主按实际组件配置补充设备验证。
