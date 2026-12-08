package com.example.duskmvx.wanandroid.usage

import android.app.Activity
import androidx.room.*
import com.lzq.dawn.room.DawnRoom
import com.lzq.dawn.room.DawnRoomDatabase
import com.lzq.dawn.tools.EventBusUtils
import com.lzq.dawn.view.ShapeLoadingDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.greenrobot.eventbus.Subscribe

/** 用法数据库只使用内存实例，不接触应用收藏数据。 */
@Entity data class UsageNote(@PrimaryKey val id: Int, val title: String)
@Dao interface UsageDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun save(note: UsageNote)
    @Query("SELECT * FROM UsageNote ORDER BY id") suspend fun all(): List<UsageNote>
}
@Database(entities = [UsageNote::class], version = 1, exportSchema = false)
abstract class UsageDatabase : DawnRoomDatabase() { abstract fun notes(): UsageDao }
suspend fun databaseDemo(): String = withContext(Dispatchers.IO) {
    DawnRoom.register<UsageDatabase> { name = "usage"; inMemory = true }
    try {
        val database = DawnRoom.get<UsageDatabase>("usage")
        database.notes().save(UsageNote(7, "内存演示"))
        "读回=" + database.notes().all().single().title + "，版本=" + database.version()
    } finally { DawnRoom.clear(UsageDatabase::class.java) }
}
class UsageEvent(val text: String)
class UsageReceiver {
    var text = ""
    @Subscribe fun receive(event: UsageEvent) { text = event.text }
}
fun eventDemo(): String {
    val receiver = UsageReceiver()
    EventBusUtils.register(receiver)
    return try { EventBusUtils.postEvent(UsageEvent("收到一次事件")); receiver.text.also { check(it.isNotBlank()) } }
    finally { EventBusUtils.unRegister(receiver) }
}
suspend fun loadingDemo(activity: Activity): String {
    val dialog = ShapeLoadingDialog.Builder(activity).loadText("演示加载").build()
    return try { dialog.show(); delay(500); "加载弹窗已显示并关闭" }
    finally { dialog.dismiss() }
}
