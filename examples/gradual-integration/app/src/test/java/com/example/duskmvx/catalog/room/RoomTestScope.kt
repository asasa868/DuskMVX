package com.example.duskmvx.catalog.room

import android.app.Application
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.room.DawnRoom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** 每个测试仅创建、关闭和删除自己命名的数据库，不重置全局单例。 */
@Config(sdk = [34])
@LooperMode(LooperMode.Mode.PAUSED)
abstract class RoomTestScope {
    protected lateinit var application: Application
    private val ownedNames = mutableSetOf<String>()
    private val ownedExecutors = mutableListOf<ExecutorService>()
    private val ownedTypes: List<Class<out RoomDatabase>> = listOf(
        RoomCatalogDatabase::class.java, RoomMigrationDatabase::class.java,
        RoomFrozenDatabase::class.java, RoomSafetyDatabase::class.java,
        RoomAutoCloseDatabase::class.java, RoomLegacyDatabase::class.java,
    )

    /** 普通应用只需显式初始化上下文，不必继承框架应用类型。 */
    @Before
    fun initializeApplication() {
        application = ApplicationProvider.getApplicationContext()
        DawnBridge.init(application)
    }

    protected fun uniqueName(): String = ("task27-room-" + UUID.randomUUID() + ".db")
        .also { ownedNames.add(it) }

    protected fun executor(): ExecutorService = Executors.newSingleThreadExecutor().also {
        ownedExecutors.add(it)
    }

    protected fun <T> background(block: () -> T): T = runBlocking(Dispatchers.IO) { block() }

    protected fun seedVersionOne(name: String, id: Long = 7, title: String = "迁移前") {
        background {
            val legacy = Room.databaseBuilder(application, RoomLegacyDatabase::class.java, name).build()
            try {
                legacy.notes().insert(id, title)
                check(legacy.version() == 1)
            } finally {
                legacy.close()
            }
        }
    }

    /** 即使断言失败也关闭本组类型，随后回收自有执行器和唯一命名文件。 */
    @After
    fun releaseOwnedResources() {
        try {
            ownedTypes.forEach { DawnRoom.clear(it) }
        } finally {
            ownedExecutors.forEach {
                it.shutdown()
                if (!it.awaitTermination(5, TimeUnit.SECONDS)) {
                    it.shutdownNow()
                    check(it.awaitTermination(5, TimeUnit.SECONDS)) { "自有执行器未终止" }
                }
            }
            ownedNames.forEach { name ->
                check(name.startsWith("task27-room-"))
                application.deleteDatabase(name)
            }
        }
    }
}
