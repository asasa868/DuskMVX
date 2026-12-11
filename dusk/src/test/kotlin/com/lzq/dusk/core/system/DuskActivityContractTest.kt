/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2026/12/11 00:55
 * @version 2.0.0
 * @description: 强类型跨 Activity 契约测试
 *
 * 覆盖入参与回传结果的序列化编解码、取消分支以及 Unit 无参无回传的便捷用法。
 */
package com.lzq.dusk.core.system

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.lzq.dusk.core.system.DuskActivityContract
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DuskActivityContractTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun inputAndOutputRoundTripThroughIntent() {
        val contract = DuskActivityContract<ArticleArgs, ArticleResult>(
            Activity::class.java,
            ArticleArgs.serializer(),
            ArticleResult.serializer(),
        )

        val intent = contract.createIntent(context, ArticleArgs(id = 42, url = "https://example.com/a"))

        assertEquals(Activity::class.java.name, intent.component?.className)
        assertEquals(ArticleArgs(42, "https://example.com/a"), contract.parseInput(intent))

        val resultIntent = contract.createResultIntent(ArticleResult(collected = true))
        assertEquals(ArticleResult(true), contract.parseResult(Activity.RESULT_OK, resultIntent))
        assertNull(contract.parseResult(Activity.RESULT_CANCELED, resultIntent))
    }

    @Test
    fun unitContractNeedsNoSerializers() {
        val contract = DuskActivityContract<Unit, Unit>(Activity::class.java, null, null)

        val intent = contract.createIntent(context, Unit)
        assertNull(intent.extras)
        assertEquals(Unit, contract.parseInput(intent))
        assertEquals(Unit, contract.parseResult(Activity.RESULT_OK, contract.createResultIntent(Unit)))
        // Unit 类型的表达式会被 Kotlin 编译器统一折叠为 Unit.INSTANCE，
        // 因此取消分支的可区分性由带回传类型的契约负责验证。
        assertNull(DuskActivityContract<Unit, ArticleResult>(Activity::class.java).parseResult(Activity.RESULT_CANCELED, null))
    }

    @Test
    fun malformedPayloadYieldsNullInsteadOfCrash() {
        val contract = DuskActivityContract<ArticleArgs, ArticleResult>(
            Activity::class.java,
            ArticleArgs.serializer(),
            ArticleResult.serializer(),
        )
        val broken = Intent().putExtra("com.lzq.dusk.extra.contract.input", "{不是合法 JSON")

        assertNull(contract.parseInput(broken))
    }

    @Test
    fun missingSerializerRejectsNonUnitInput() {
        val contract = DuskActivityContract<ArticleArgs, Unit>(Activity::class.java)

        val error = runCatching { contract.createIntent(context, ArticleArgs(1, "u")) }.exceptionOrNull()

        assertEquals(IllegalArgumentException::class.java, error?.javaClass)
    }

    /** 页面入参。 */
    @Serializable
    data class ArticleArgs(val id: Int, val url: String)

    /** 页面回传结果。 */
    @Serializable
    data class ArticleResult(val collected: Boolean)
}
