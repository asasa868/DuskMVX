# Room 多库、迁移与加密边界（1.7.0）

> **适用范围**：`com.github.asasa868:DuskMVX:1.5.0` 及以上版本 `com.lzq.dawn.room`；本文代码块全部同源绑定至可编译源码片段。

## 目标读者

需要使用 `DawnRoom` 管理单库或同名类多实例、配置版本升级 `Migration`、调优事务与线程安全，或评估 SQLCipher 等加密接入方案的开发者。

## 覆盖公开成员清单

- `DawnRoom`：`register<T>`、`get<T>()`、`get<T>(name)`、`prewarm<T>()`、`clear(cls)`、`clear(cls, name)`、`status(cls, name)`、`merge`、`DawnRoomStatus`
- `DawnRoomBuilder` / `DatabaseConfig`：`name`、`inMemory`、`migrations`、`enforceReleaseSafety`、`allowMainThreadQueries`、`destructiveMigration`、`journalMode`、`callback`、`queryExecutor`、`transactionExecutor`、`enableMultiInstanceInvalidation`、`autoCloseTimeoutMs`、`autoCloseTimeUnit`、`queryCallback`、`queryCallbackExecutor`、`toConfig()`
- `DawnDatabaseManager`：`registerMigrations`、`get`、`clear`
- `DawnRoomDatabase`：`version()`、`clear()`、`inTransaction<T>`
- `BaseDao<T>`：`insert`、`insertAll`、`delete`、`update`

## 1. 实体、通用 DAO 与数据库基类

继承 `DawnRoomDatabase` 即可获得 `version()`、`clear()` 与 `inTransaction<T>`；业务 DAO 继承 `BaseDao<T>` 默认拥有挂起增删改方法（默认冲突策略 `OnConflictStrategy.ABORT`，可在子接口中覆盖）。

<!-- snippet:begin id=room.multidb.entity-dao source=examples/wanandroid/usage/src/main/java/com/example/duskmvx/wanandroid/usage/snippets/RoomMultidbSnippets.kt -->
```kotlin
@Entity
data class SnippetNote(
    @PrimaryKey val id: Int,
    val title: String,
    val cipherNote: String = "",
)

@Dao
interface SnippetNoteDao : BaseDao<SnippetNote> {
    @Query("SELECT * FROM SnippetNote ORDER BY id")
    suspend fun queryAll(): List<SnippetNote>
}

@Database(entities = [SnippetNote::class], version = 1, exportSchema = false)
abstract class SnippetNoteDatabase : DawnRoomDatabase() {
    abstract fun noteDao(): SnippetNoteDao
}
```
<!-- snippet:end id=room.multidb.entity-dao -->

## 2. 多实例注册、升级迁移与事务操作

`DawnDatabaseManager` 以 `(dbClass, name)` 为复合缓存键，支持为同一 `DawnRoomDatabase` 子类注册多个隔离名称（例如登录态独立库与访客内存库）；完整生命周期需在关闭/退出账号时调用 `DawnRoom.clear`。

<!-- snippet:begin id=room.multidb.register-and-use source=examples/wanandroid/usage/src/main/java/com/example/duskmvx/wanandroid/usage/snippets/RoomMultidbSnippets.kt -->
```kotlin
/** 注册同名类的多个隔离实例（磁盘库与内存库共存），并演示事务与状态查询。 */
suspend fun registerAndOperateMultiDb(): String {
    val m1To2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE SnippetNote ADD COLUMN cipherNote TEXT NOT NULL DEFAULT ''")
        }
    }

    DawnRoom.register<SnippetNoteDatabase> {
        name = "snippet_primary.db"
        inMemory = true
        migrations(m1To2)
        journalMode = RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING
        enforceReleaseSafety = true
        callback = object : RoomDatabase.Callback() {}
    }
    DawnRoom.register<SnippetNoteDatabase> {
        name = "snippet_guest.db"
        inMemory = true
    }

    try {
        // 多实例场景必须显式传入 name 获取，不能使用无参 get()
        val primary = DawnRoom.get<SnippetNoteDatabase>("snippet_primary.db")
        val guest = DawnRoom.get<SnippetNoteDatabase>("snippet_guest.db")

        primary.noteDao().insert(SnippetNote(1, "主实例笔记"))
        primary.noteDao().insertAll(listOf(SnippetNote(2, "批量插入")))
        primary.noteDao().update(SnippetNote(1, "已更新笔记"))
        primary.noteDao().delete(SnippetNote(2, "批量插入"))

        primary.inTransaction<SnippetNoteDatabase> { db ->
            check(db.version() >= 1)
        }
        val status: DawnRoom.DawnRoomStatus = DawnRoom.status(SnippetNoteDatabase::class.java, "snippet_primary.db")
        guest.clear()
        return "库=${status.name}, 版本=${status.version}, 迁移数=${status.migrationsCount}, 已初始化=${status.initialized}"
    } finally {
        DawnRoom.clear(SnippetNoteDatabase::class.java, "snippet_guest.db")
        DawnRoom.clear(SnippetNoteDatabase::class.java)
    }
}
```
<!-- snippet:end id=room.multidb.register-and-use -->

## 3. 进阶执行器、查询回调与底层管理器

<!-- snippet:begin id=room.multidb.advanced-config source=examples/wanandroid/usage/src/main/java/com/example/duskmvx/wanandroid/usage/snippets/RoomMultidbSnippets.kt -->
```kotlin
/** 进阶调优配置：查询回调与自动关闭时间均需成对设置。 */
fun buildAdvancedRoomConfig(): DatabaseConfig {
    val ioExecutor = Executors.newSingleThreadExecutor()
    val builder = DawnRoom.run {
        val b = com.lzq.dawn.room.DawnRoomBuilder()
        b.name = "snippet_tuned.db"
        b.inMemory = true
        b.queryExecutor = ioExecutor
        b.transactionExecutor = ioExecutor
        b.enableMultiInstanceInvalidation = true
        b.autoCloseTimeoutMs = 30_000L
        b.autoCloseTimeUnit = TimeUnit.MILLISECONDS
        b.queryCallback = RoomDatabase.QueryCallback { sqlQuery, _ -> check(sqlQuery.isNotBlank()) }
        b.queryCallbackExecutor = ioExecutor
        b.toConfig()
    }
    return builder
}

fun directManagerExample(config: DatabaseConfig) {
    // 也可直接通过 DawnDatabaseManager 管理（单实例预热可直接用 DawnRoom.prewarm）
    DawnDatabaseManager.registerMigrations(SnippetNoteDatabase::class.java)
    val db = DawnDatabaseManager.get(SnippetNoteDatabase::class.java, config)
    check(db.version() >= 1)
    DawnDatabaseManager.clear(SnippetNoteDatabase::class.java)
}
```
<!-- snippet:end id=room.multidb.advanced-config -->

## 4. 失败边界与加密接入边界

<!-- snippet:begin id=room.multidb.failure-boundaries source=examples/wanandroid/usage/src/main/java/com/example/duskmvx/wanandroid/usage/snippets/RoomMultidbSnippets.kt -->
```kotlin
/** 失败边界：多实例无参歧义异常、安全守卫覆盖开关与列级加密替代方案。 */
fun verifyRoomBoundaries(aesKey16Bytes: ByteArray): Boolean {
    DawnRoom.register<SnippetNoteDatabase> { name = "db_a"; inMemory = true }
    DawnRoom.register<SnippetNoteDatabase> {
        name = "db_b"
        inMemory = true
        // enforceReleaseSafety 默认为 true 会无条件关闭以下两项；仅显式 false 时放行
        enforceReleaseSafety = false
        allowMainThreadQueries = true
        destructiveMigration = true
    }

    return try {
        val ambiguousThrown = try {
            DawnRoom.get<SnippetNoteDatabase>()
            false
        } catch (_: IllegalStateException) {
            true
        }
        check(ambiguousThrown) { "多库场景调用无参 get() 必须抛出 IllegalStateException" }

        // DawnRoom 无 openHelperFactory 注入点；需要加密时在应用层做敏感列加密（此处展示 AES/ECB/PKCS5Padding 工具调用）
        val plain = "敏感正文".toByteArray(Charsets.UTF_8)
        val cipherHex = EncryptUtils.encryptAES2HexString(plain, aesKey16Bytes, "AES/ECB/PKCS5Padding", null)
        val restored = EncryptUtils.decryptHexStringAES(cipherHex, aesKey16Bytes, "AES/ECB/PKCS5Padding", null)
        String(restored ?: ByteArray(0), Charsets.UTF_8) == "敏感正文"
    } finally {
        DawnRoom.clear(SnippetNoteDatabase::class.java)
    }
}
```
<!-- snippet:end id=room.multidb.failure-boundaries -->

1. **未初始化应用空指针**：`DawnDatabaseManager.get()` 内部直接访问 `DawnBridge.app`（非空断言）；未执行 `DuskMVX.initialize(...)` 或 `DawnBridge.init(app)` 即构建磁盘/内存库会抛出 `NullPointerException`。
2. **未注册与多库无参歧义**：未注册调用 `DawnRoom.get<T>()` 抛 `IllegalStateException("Room not registered ...")`；同一 `dbClass` 注册了 2 个以上名称时再调无参 `DawnRoom.get<T>()` 抛 `IllegalStateException("Multiple names registered ...")`，此时必须改传 `DawnRoom.get<T>(name)`。
3. **首次建库即冻结迁移注册**：任一 `dbClass` 的首个实例完成 `get()` 后，该类进入 `initializedClasses` 冻结集合，后续对同一类追加 `register<T>` 或 `registerMigrations` **会被静默忽略**。注意 `clear(cls, name)` 只关闭单实例而不解冻类；需要重建迁移配置必须调用 `clear(cls)`。
4. **`enforceReleaseSafety` 无条件屏蔽危险选项**：`DatabaseConfig.enforceReleaseSafety` 默认为 `true`，源码**不判定 `BuildConfig.DEBUG`**，会无条件覆盖并关闭 `allowMainThreadQueries` 与 `destructiveMigration`。即使在单元测试中需要主线程读写，也必须显式声明 `enforceReleaseSafety = false`。
5. **成对参数与主线程阻塞**：`queryCallback`/`queryCallbackExecutor` 及 `autoCloseTimeoutMs`/`autoCloseTimeUnit` 任一为 `null` 时静默跳过生效；`DawnRoom.status(cls, name)` 会立即打开 `writableDatabase` 获取版本号，不可在主线程对磁盘库首次调用。
6. **整库加密边界（重要）**：`DawnRoom`、`DatabaseConfig` 与 `DawnDatabaseManager` **不提供 `SupportSQLiteOpenHelper.Factory` 注入点**，因此不原生承载 SQLCipher 整库文件加密。若业务强制要求整库加密，请绕过 `DawnRoom` 直接使用官方 `Room.databaseBuilder(...).openHelperFactory(...)`；若保留 `DawnRoom` 多库管理，可在应用层结合 Android Keystore 与 [加密工具](public-encrypt-time.zh-CN.md) 对敏感列字段做独立加解密。
