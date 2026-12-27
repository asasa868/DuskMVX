/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/12
 * @version 2.2.0
 * @description: 平台能力示例的设备用例
 *
 * 后端路由配置与三种页面指令由受控服务下发并在真机解析；认证、选图与逐应用语言都按
 * 模拟器真实能力断言优雅降级，选图只校验系统 intent，不点击系统选择器界面。
 */
package com.example.duskmvx.wanandroid

import android.Manifest
import android.app.Instrumentation.ActivityResult
import android.app.LocaleManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.isInternal
import androidx.test.platform.app.InstrumentationRegistry
import com.example.duskmvx.wanandroid.core.ui.WanTestTags
import com.lzq.dusk.Dusk
import com.lzq.dusk.auth.model.DuskCredentialKind
import com.lzq.dusk.auth.model.DuskSignInRequest
import com.lzq.dusk.navigation.DuskNavigation
import com.lzq.dusk.navigation.config.DuskRouteConfigOrigin
import com.lzq.dusk.navigation.payload.DuskRouteResolution
import com.lzq.dusk.navigation.route.DuskRoute
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.hamcrest.Matchers.not
import org.junit.*
import org.junit.Assert.*

/** 覆盖路由配置、页面指令、认证降级、选图与语言切换。 */
class PlatformIntegrationDeviceTest {
    @get:Rule(order = 0) val guard = DeviceGuardRule()
    @get:Rule(order = 1) val compose = createEmptyComposeRule()
    private lateinit var backend: MockWanServer
    private var config: RouteConfigServer? = null
    private var scenario: ActivityScenario<MainActivity>? = null
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app get() = instrumentation.targetContext.applicationContext as WanApplication
    private val prefs get() = app.getSharedPreferences(WanRouteConfigSource.PREFS, Context.MODE_PRIVATE)

    @Before fun setup() {
        backend = MockWanServer()
        Intents.init()
        // 只拦截发往系统组件的 intent；连应用自身的启动 intent 一起拦会让 ActivityScenario 永远等不到页面。
        intending(not(isInternal())).respondWith(ActivityResult(android.app.Activity.RESULT_CANCELED, null))
    }

    /** 只有界面用例才建页；页面指令解析不依赖前台页面。 */
    private fun launchApp() {
        scenario = ActivityScenario.launch(
            Intent(app, MainActivity::class.java)
                .putExtra("wan_base_url", backend.base)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        compose.awaitHomeArticle(20000) { backend.paths.any { it.startsWith("/article/list/") } }
        // 首页头图区增高后首篇可能尚未组合，先滚入视口再确认文章节点。
        compose.onNodeWithTag(WanTestTags.LIST).performScrollToNode(hasTestTag(WanTestTags.ARTICLE + 1))
        compose.onNodeWithTag(WanTestTags.ARTICLE + 1).assertExists()
    }

    @After fun cleanup() {
        closeScenario(compose, scenario)
        scenario = null
        val _ = runCatching { Dusk.setAppLocales(emptyList()) }
        prefs.edit().remove(WanRouteConfigSource.KEY_ROUTE_CONFIG_URL).commit()
        listOf("search", "free", "about").forEach { val _ = runCatching { DuskNavigation.registry().unregister(it) } }
        config?.close()
        config = null
        backend.close()
        val _ = runCatching { Intents.release() }
    }

    @Test fun backendConfigGatesPagesAndResolvesPayloads() {
        // 先注册配置里的页面：只有注册成功过，后面的拒绝才能归因到配置门控而不是未知页面。
        DuskNavigation.registry().register("search") { SearchRoute() }
        DuskNavigation.registry().register("free") { AboutRoute }
        DuskNavigation.registry().register("about") { AboutRoute }

        val server = RouteConfigServer().also { config = it }
        prefs.edit().putString(WanRouteConfigSource.KEY_ROUTE_CONFIG_URL, server.url).commit()
        DuskNavigation.refreshRouteConfig()
        runBlocking {
            withTimeout(15_000) {
                DuskNavigation.routeConfigState().first { it.origin == DuskRouteConfigOrigin.REMOTE }
            }
        }

        // 有参、无参与未配置页面各一条，均走同一解析入口。
        assertEquals(ArticleRoute(123), resolved("""{"page":"article","params":{"id":"123"}}"""))
        assertEquals(SettingsRoute, resolved("""{"page":"settings"}"""))
        assertEquals(AboutRoute, resolved("""{"page":"free"}"""))
        // 未注册且无规则的页面走宿主兜底路由。
        assertEquals(MainRoute, resolved("""{"page":"nobody"}"""))
        // 配置关闭的页面与最低版本不满足的页面都视同未知页面，再由宿主兜底。
        assertEquals(MainRoute, resolved("""{"page":"search"}"""))
        assertEquals(MainRoute, resolved("""{"page":"about"}"""))
        // 下发的深链规则与本地规则汇入同一入口。
        assertEquals(ArticleRoute(9), DuskNavigation.parseDeepLink(Uri.parse("dusk://cfg/9")))
    }

    @Test fun authSignInDegradesWithoutCrash() {
        launchApp()
        openSettings()
        scrollTo("auth-signin")
        compose.onNodeWithTag("auth-signin").performClick()
        // 凭据提供方短暂接管前台时，设置页会退出语义树。仅在本次等待内重试这一种缺失。
        compose.waitUntilEvidence(20_000, "等待认证返回设置页并显示结果") {
            try {
                val result = textOf("auth-result")
                result.isNotBlank() && result != "未开始"
            } catch (error: IllegalStateException) {
                if (!error.message.orEmpty().startsWith("No compose hierarchies found")) throw error
                false
            }
        }
        val label = textOf("auth-result")
        val graceful = label == "无可用凭据" || label == "系统不支持或无凭据提供方" || label == "已取消" ||
            label.startsWith("已取得凭据：") || label.startsWith("失败：")
        assertTrue("认证结果不在优雅降级集合内：$label", graceful)
        val biometric = textOf("biometric-state")
        assertTrue("生物识别状态为空", biometric.startsWith("生物识别：") && biometric.length > "生物识别：".length)
    }

    @Test fun photoPickerUsesSystemIntentWithoutStoragePermissions() {
        launchApp()
        val permissions = app.packageManager
            .getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty().toSet()
        listOf(
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
            "android.permission.READ_MEDIA_IMAGES",
            "android.permission.READ_MEDIA_VIDEO",
            "android.permission.READ_MEDIA_VISUAL_USER_SELECTED",
        ).forEach { assertFalse("选图不得声明存储权限：$it", it in permissions) }

        openSettings()
        scrollTo("pick-single")
        val beforeSingle = Intents.getIntents().size
        compose.onNodeWithTag("pick-single").performClick()
        compose.waitUntilEvidence(20_000) { pickerIntents(Intents.getIntents().drop(beforeSingle)).isNotEmpty() }
        val single = pickerIntents(Intents.getIntents().drop(beforeSingle)).last()
        assertFalse("单张选择不应声明多选", single.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false))

        scrollTo("pick-multi")
        val beforeMulti = Intents.getIntents().size
        compose.onNodeWithTag("pick-multi").performClick()
        compose.waitUntilEvidence(20_000) { pickerIntents(Intents.getIntents().drop(beforeMulti)).isNotEmpty() }
        val multi = pickerIntents(Intents.getIntents().drop(beforeMulti)).last()
        val multiSupported = multi.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false) ||
            multi.getIntExtra(PICK_IMAGES_MAX, 0) > 1
        assertTrue("多张选择必须带多选能力：${multi.action}", multiSupported)
    }

    @Test fun localeSwitchUpdatesTextAndSurvivesRecreate() {
        launchApp()
        openSettings()
        scrollTo("locale-zh")
        compose.onNodeWithTag("locale-zh").performClick()
        compose.waitUntilEvidence(15_000) { Dusk.appLocales.value == listOf("zh-CN") }
        // 语言切换在部分版本会重建页面；回到设置页后再让示例文案进入组合。
        reopenSettingsIfNeeded()
        scrollTo("locale-sample")
        compose.waitUntilEvidence(15_000) { textOf("locale-sample") == "语言已应用：中文" }

        compose.onNodeWithTag("locale-en").performClick()
        compose.waitUntilEvidence(15_000) { Dusk.appLocales.value == listOf("en") }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val manager = app.getSystemService(LocaleManager::class.java)
            assertTrue("LocaleManager 未持久化逐应用语言", manager.applicationLocales.toLanguageTags().contains("en"))
        }
        // API 33+ 写入 LocaleManager 会重建页面，回到首页后重新进设置再断言文案。
        reopenSettingsIfNeeded()
        scrollTo("locale-sample")
        compose.waitUntilEvidence(20_000) { textOf("locale-sample") == "Language applied: English" }

        scenario!!.recreate()
        reopenSettingsIfNeeded()
        scrollTo("locale-sample")
        compose.waitUntilEvidence(20_000) { textOf("locale-sample") == "Language applied: English" }
        assertEquals(listOf("en"), Dusk.appLocales.value)
    }

    @Test fun arabicLocaleSwitchesComposeLayoutToRtl() {
        launchApp()
        // 平台级 RTL（系统弹窗、非 Compose 组件）依赖清单声明；库清单不声明，示例必须自己开。
        assertEquals(
            "示例清单必须声明 supportsRtl",
            ApplicationInfo.FLAG_SUPPORTS_RTL,
            app.applicationInfo.flags and ApplicationInfo.FLAG_SUPPORTS_RTL,
        )
        openSettings()
        scrollTo("locale-zh")
        val zhBefore = compose.onNodeWithTag("locale-zh").fetchSemanticsNode().boundsInRoot
        val enBefore = compose.onNodeWithTag("locale-en").fetchSemanticsNode().boundsInRoot
        assertTrue("初始必须按 LTR 排列", zhBefore.left < enBefore.left)

        compose.onNodeWithTag("locale-ar").performClick()
        compose.waitUntilEvidence(15_000) { Dusk.appLocales.value == listOf("ar") }
        // API 33+ 写入 LocaleManager 会重建页面；API 26 只切进程语言，设置页保留。
        reopenSettingsIfNeeded()
        scrollTo("locale-ar")
        // Compose 布局方向由 DuskAppTheme 下发：RTL 下首个按钮排到最右，与 LTR 的位置关系相反。
        compose.waitUntilEvidence(15_000) {
            val zh = compose.onAllNodesWithTag("locale-zh").fetchSemanticsNodes()
            val en = compose.onAllNodesWithTag("locale-en").fetchSemanticsNodes()
            zh.size == 1 && en.size == 1 && zh[0].boundsInRoot.left > en[0].boundsInRoot.left
        }
        assertEquals(listOf("ar"), Dusk.appLocales.value)
        assertEquals("ar", textOf("locale-state"))
        assertTrue(
            "切换阿拉伯语后设置页仍应正常渲染",
            compose.onAllNodesWithTag("settings-list").fetchSemanticsNodes().isNotEmpty(),
        )
    }

    private fun resolved(raw: String): DuskRoute =
        (DuskNavigation.resolve(raw) as DuskRouteResolution.Resolved).route

    private fun pickerIntents(intents: List<Intent>): List<Intent> = intents.filter { it.action in PICKER_ACTIONS }

    private fun textOf(tag: String): String = compose.onAllNodesWithTag(tag).fetchSemanticsNodes()
        .joinToString("") { node -> node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }.orEmpty() }

    private fun openSettings() {
        compose.waitUntilEvidence(20000) { compose.onAllNodesWithTag(WanTestTags.NAV + 4).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag(WanTestTags.NAV + 4).performClick()
        compose.waitUntilEvidence(10000) { compose.onAllNodesWithTag("profile-list").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("profile-list").performScrollToNode(hasTestTag(WanTestTags.MENU + "settings"))
        compose.waitUntilEvidence(10000) { compose.onAllNodesWithTag(WanTestTags.MENU + "settings").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag(WanTestTags.MENU + "settings").performClick()
        compose.waitUntilEvidence(15000) { compose.onAllNodesWithTag("settings-list").fetchSemanticsNodes().isNotEmpty() }
    }

    /** 语言切换可能触发页面重建；已在设置页时直接返回，否则重新进入。 */
    private fun reopenSettingsIfNeeded() {
        compose.waitForIdle()
        if (compose.onAllNodesWithTag("settings-list").fetchSemanticsNodes().isNotEmpty()) return
        openSettings()
    }

    /** LazyColumn 只组合可见项，必须先滚动到目标再查询节点。 */
    private fun scrollTo(tag: String) {
        compose.onNodeWithTag("settings-list").performScrollToNode(hasTestTag(tag))
        compose.waitForIdle()
    }

    private companion object {
        /** ActivityResultContracts 的相册选择可能落到三种系统 intent。 */
        val PICKER_ACTIONS = setOf(
            "android.provider.action.PICK_IMAGES",
            "androidx.activity.result.contract.action.PICK_IMAGES",
            Intent.ACTION_OPEN_DOCUMENT,
            Intent.ACTION_GET_CONTENT,
        )
        const val PICK_IMAGES_MAX = "android.provider.extra.PICK_IMAGES_MAX"
    }
}
