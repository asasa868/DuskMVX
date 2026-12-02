package com.example.duskmvx.catalog.room

import com.lzq.dawn.room.DatabaseConfig
import com.lzq.dawn.room.DawnDatabaseManager
import com.lzq.dawn.room.DawnRoom
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.UUID

/**
 * 独立消费者对管理器与门面生命周期公开签名的定向复验。
 *
 * 本次只复验此前整体输入过期、未纳入定向复验的公开签名：
 * - `DawnDatabaseManager#registerMigrations`
 * - `DawnDatabaseManager#clear(Class)`
 * - `DawnDatabaseManager#clear(Class, String)`
 * - `DawnDatabaseManager#get(Class, String)`（作为上述场景的真实取库入口）
 * - `DawnRoom#prewarm`
 * - `DawnRoom#clear(Class)`
 *
 * 每个用例只通过公开入口创建、使用并清理自有命名数据库，不读取单例私有状态，
 * 不直接改共享容器，也不代表任何设备专属分支。应用上下文、唯一命名与清理由
 * [RoomTestScope] 统一提供，测试结束后恢复自有数据库状态。
 */
@RunWith(RobolectricTestRunner::class)
class RoomManagerLifecycleConsumerTest : RoomTestScope() {

    /** 本类自有的持久化库名；只用于文件库，测试后显式关闭并删除。 */
    private val ownedFileNames = mutableSetOf<String>()

    /**
     * 生成短唯一文件名。
     *
     * Robolectric 每个测试方法的临时数据目录包含“类名_方法名+随机数”，
     * 位于 `C:\Users\<用户>\AppData\Local\Temp\` 之下；若沿用 51 字符的
     * `task27-room-<uuid>.db`，SQLite 打开文件时生成的 `-journal`/`-wal`
     * 附属文件会超过 Windows 260 字符路径上限并抛出 SQLITE_CANTOPEN。
     * 这里只缩短自有持久化库名，保持真实文件库与命名隔离不变。
     */
    private fun shortFileName(): String =
        ("r-" + UUID.randomUUID().toString().replace("-", "").take(12) + ".db")
            .also { ownedFileNames.add(it) }

    /** 先按类型关闭本类可能仍打开的实例，再删除自有短名文件，避免 Windows 文件锁残留。 */
    @After
    fun deleteOwnedFileDatabases() {
        DawnRoom.clear(RoomCatalogDatabase::class.java)
        DawnRoom.clear(RoomMigrationDatabase::class.java)
        DawnRoom.clear(RoomFrozenDatabase::class.java)
        DawnRoom.clear(RoomLegacyDatabase::class.java)
        ownedFileNames.forEach { application.deleteDatabase(it) }
    }

    /**
     * `registerMigrations`：首次构建前登记的迁移路径必须生效，同一迁移重复登记按集合去重。
     *
     * 公开调用：`DawnDatabaseManager.registerMigrations(RoomMigrationDatabase::class.java, ...)`
     * + `DawnDatabaseManager.get(RoomMigrationDatabase::class.java, name)`
     * 独立断言：真实旧版文件被迁移到第二版，且原有行无损保留、新增列取默认值。
     */
    @Test
    fun registerMigrationsAppliesRegisteredPathBeforeFirstConstruction() {
        val name = shortFileName()
        seedVersionOne(name, 7, "必须保留")
        DawnDatabaseManager.registerMigrations(
            RoomMigrationDatabase::class.java,
            ROOM_MIGRATION_1_2,
            ROOM_MIGRATION_1_2,
        )

        val db = DawnDatabaseManager.get(RoomMigrationDatabase::class.java, name)

        background {
            assertEquals(2, db.version())
            assertEquals(listOf(RoomCatalogNote(7, "必须保留", 0)), db.notes().all())
        }
    }

    /**
     * `clear(Class, name)`：只关闭指定名称实例，同类其他名称实例保持打开；
     * 清理后重新取库得到新实例，持久化文件中的行仍然存在。
     *
     * 公开调用：`DawnDatabaseManager.clear(RoomCatalogDatabase::class.java, firstName)`
     * 独立断言：被清理实例已关闭、另一命名实例仍打开、重开实例身份不同且数据保留。
     */
    @Test
    fun namedClearClosesOnlyThatInstanceAndReopenKeepsPersistedRows() {
        val firstName = shortFileName()
        val secondName = shortFileName()
        val first = DawnDatabaseManager.get(RoomCatalogDatabase::class.java, DatabaseConfig(firstName))
        val second = DawnDatabaseManager.get(RoomCatalogDatabase::class.java, DatabaseConfig(secondName))
        background {
            first.notes().insertInTransaction(1, "命名清理前", 1)
            second.notes().insertInTransaction(2, "另一个库", 2)
            assertEquals(2, first.version())
            assertEquals(2, second.version())
        }

        DawnDatabaseManager.clear(RoomCatalogDatabase::class.java, firstName)

        assertFalse(first.isOpen)
        assertTrue(second.isOpen)
        val reopened = DawnDatabaseManager.get(RoomCatalogDatabase::class.java, firstName)
        assertNotSame(first, reopened)
        background {
            assertEquals(listOf(RoomCatalogNote(1, "命名清理前", 1)), reopened.notes().all())
        }

        DawnDatabaseManager.clear(RoomCatalogDatabase::class.java)
        assertFalse(reopened.isOpen)
        assertFalse(second.isOpen)
    }

    /**
     * `clear(Class)`：关闭该数据库类下的全部名称实例。
     *
     * 公开调用：`DawnDatabaseManager.clear(RoomCatalogDatabase::class.java)`
     * 独立断言：两个已打开实例同时关闭，之后重新取库得到全新实例。
     */
    @Test
    fun classClearClosesEveryInstanceOfThatType() {
        val firstName = uniqueName()
        val secondName = uniqueName()
        val first = DawnDatabaseManager.get(RoomCatalogDatabase::class.java, DatabaseConfig(firstName, inMemory = true))
        val second = DawnDatabaseManager.get(RoomCatalogDatabase::class.java, DatabaseConfig(secondName, inMemory = true))
        background {
            first.notes().all()
            second.notes().all()
        }
        assertTrue(first.isOpen)
        assertTrue(second.isOpen)

        DawnDatabaseManager.clear(RoomCatalogDatabase::class.java)

        assertFalse(first.isOpen)
        assertFalse(second.isOpen)
        val rebuilt = DawnDatabaseManager.get(RoomCatalogDatabase::class.java, firstName)
        assertNotSame(first, rebuilt)
        background { assertEquals(2, rebuilt.version()) }
    }

    /**
     * `registerMigrations` 在类型首次构建后冻结：按名称清理不解冻，按类型清理后才允许重新登记。
     *
     * 公开调用：`registerMigrations`、`clear(Class, name)`、`clear(Class)` 组合。
     * 独立断言：冻结期间登记被忽略，旧版文件因缺少迁移而打开失败；按类型清理后重新登记，
     * 同一旧版文件升级成功且行数据保留。这里的失败断言用于证明“登记被忽略”这一真实状态转移，
     * 不作为公开调用的替代。
     */
    @Test
    fun registerMigrationsFreezesAfterFirstBuildAndClassClearThaws() {
        val memoryName = uniqueName()
        val legacyName = shortFileName()
        val frozen = DawnDatabaseManager.get(
            RoomFrozenDatabase::class.java,
            DatabaseConfig(memoryName, inMemory = true),
        )
        assertFalse(frozen.isOpen)

        DawnDatabaseManager.registerMigrations(RoomFrozenDatabase::class.java, ROOM_MIGRATION_1_2)
        DawnDatabaseManager.clear(RoomFrozenDatabase::class.java, memoryName)
        seedVersionOne(legacyName)

        val blocked = DawnDatabaseManager.get(RoomFrozenDatabase::class.java, legacyName)
        val failure = background {
            assertThrows(IllegalStateException::class.java) { blocked.version() }
        }
        assertTrue(
            "实际迁移异常：" + failure.stackTraceToString(),
            failure.message!!.startsWith("A migration from 1 to 2 was required but not found."),
        )

        DawnDatabaseManager.clear(RoomFrozenDatabase::class.java)
        DawnDatabaseManager.registerMigrations(RoomFrozenDatabase::class.java, ROOM_MIGRATION_1_2)
        val migrated = DawnDatabaseManager.get(RoomFrozenDatabase::class.java, legacyName)
        background {
            assertEquals(2, migrated.version())
            assertEquals(listOf(RoomCatalogNote(7, "迁移前", 0)), migrated.notes().all())
        }
    }

    /**
     * `prewarm`：只构建已注册实例，不保证底层连接已打开；首次真实查询后才打开。
     *
     * 公开调用：`DawnRoom.prewarm<RoomCatalogDatabase>()`
     * 独立断言：预热与无参取库返回同一实例，预热后未打开；真实读取版本后打开。
     */
    @Test
    fun prewarmBuildsRegisteredInstanceWithoutOpeningIt() {
        val dbName = uniqueName()
        DawnRoom.register<RoomCatalogDatabase> {
            this.name = dbName
            inMemory = true
        }

        DawnRoom.prewarm<RoomCatalogDatabase>()
        val db = DawnRoom.get<RoomCatalogDatabase>()

        assertSame(db, DawnRoom.get<RoomCatalogDatabase>(dbName))
        assertFalse("预热只构建实例，不保证已经打开数据库文件", db.isOpen)
        background { assertEquals(2, db.version()) }
        assertTrue(db.isOpen)
    }

    /**
     * `DawnRoom#clear(Class)`：关闭该类全部名称实例，并移除门面配置与初始化标记。
     *
     * 公开调用：`DawnRoom.clear(RoomCatalogDatabase::class.java)`
     * 独立断言：实例全部关闭，配置与初始化集合不再包含该类，未注册取库抛出明确异常。
     */
    @Test
    fun facadeClassClearRemovesConfigsAndInitializedForAllNames() {
        val firstName = uniqueName()
        val secondName = uniqueName()
        DawnRoom.register<RoomCatalogDatabase> { this.name = firstName; inMemory = true }
        DawnRoom.register<RoomCatalogDatabase> { this.name = secondName; inMemory = true }
        val first = DawnRoom.get<RoomCatalogDatabase>(firstName)
        val second = DawnRoom.get<RoomCatalogDatabase>(secondName)
        assertTrue(DawnRoom.configs.containsKey(RoomCatalogDatabase::class.java to firstName))
        assertTrue(DawnRoom.configs.containsKey(RoomCatalogDatabase::class.java to secondName))
        assertTrue(DawnRoom.initialized.contains(RoomCatalogDatabase::class.java to firstName))
        assertTrue(DawnRoom.initialized.contains(RoomCatalogDatabase::class.java to secondName))
        background {
            first.notes().all()
            second.notes().all()
        }

        DawnRoom.clear(RoomCatalogDatabase::class.java)

        assertFalse(first.isOpen)
        assertFalse(second.isOpen)
        assertFalse(DawnRoom.configs.keys.any { it.first == RoomCatalogDatabase::class.java })
        assertFalse(DawnRoom.initialized.any { it.first == RoomCatalogDatabase::class.java })
        assertThrows(IllegalStateException::class.java) { DawnRoom.get<RoomCatalogDatabase>() }
    }
}
