/**
 * @projectName com.example.duskmvx.wanandroid
 * @author Lzq
 * @date : Created by Lzq on 2026/12/14 21:53
 * @version 2.6.0
 * @description: 进阶组件画廊
 *
 * 用阅读计划串联品牌预览、分级选项、提醒时间、评分和本地图片接收端。
 */
package com.example.duskmvx.wanandroid

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.lzq.dusk.media.image.DuskImages
import coil3.compose.AsyncImage
import com.lzq.dusk.ui.component.action.*
import com.lzq.dusk.ui.component.button.DuskButton
import com.lzq.dusk.ui.component.feedback.*
import com.lzq.dusk.ui.component.media.*
import com.lzq.dusk.ui.component.picker.*
import com.lzq.dusk.ui.form.*
import com.lzq.dusk.ui.page.DuskFormPageScaffold
import com.lzq.dusk.ui.page.DuskDetailPageScaffold
import com.example.duskmvx.wanandroid.core.ui.WanTwilightBrandTheme
import java.time.LocalDate
import java.time.LocalTime
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun ReadingPlan(modifier: Modifier, close: () -> Unit) {
    var dark by rememberSaveable { mutableStateOf(false) }
    var green by rememberSaveable { mutableStateOf(true) }
    var expanded by rememberSaveable { mutableStateOf(true) }
    var day by rememberSaveable { mutableStateOf(LocalDate.now()) }
    var time by rememberSaveable { mutableStateOf(LocalTime.of(9, 30)) }
    var path by remember { mutableStateOf(emptyList<String>()) }
    var score by rememberSaveable { mutableIntStateOf(3) }
    var step by rememberSaveable { mutableIntStateOf(0) }
    var message by rememberSaveable { mutableStateOf("可切换品牌色与明暗模式") }
    val options = remember {
        listOf(
            DuskChoice("文学", "文学", listOf(DuskChoice("诗歌", "诗歌"), DuskChoice("小说", "小说"))),
            DuskChoice("科学", "科学", listOf(DuskChoice("地理", "地理"))),
        )
    }
    WanTwilightBrandTheme(if (green) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary, dark) {
        Surface {
            DuskDetailPageScaffold(
                title = "阅读计划", modifier = modifier, onBack = close, backContentDescription = "返回",
                bottomBar = {
                    DuskBottomActionBar(listOf(
                        DuskAction("上一步", step > 0) { step-- },
                        DuskAction(if (step < 2) "下一步" else "预览") {
                            if (step < 2) step++ else message = "$day $time · " + path.joinToString(" / ") + " · $score 星"
                        },
                    ))
                },
            ) {
                WanPageHeading("为下一次阅读留个位置", "选书、提醒与书摘，让计划自然延续。")
                DuskBanner(message)
                DuskDropdownMenu("主题选项", listOf(
                    DuskAction("切换品牌色") { green = !green },
                    DuskAction("切换明暗") { dark = !dark },
                ))
                DuskStepper(listOf("选书", "提醒", "评价"), step, { step = it })
                when (step) {
                    0 -> DuskCascadePicker(options, path, { path = it }, "选择分类")
                    1 -> {
                        DuskDatePicker(day, { day = it }, "日期", "确定", "取消")
                        DuskTimePicker(time, { time = it }, "时间", "确定", "取消")
                    }
                    else -> DuskRating(score, { score = it }, { "$it 星" })
                }
                DuskAccordion("读书图片", expanded, { expanded = it }) { GalleryImages() }
                DuskTooltip("上传说明", "图片压缩后仅保存到本机示例缓存。")
            }
        }
    }
}

@Composable
private fun GalleryImages() {
    val context = LocalContext.current.applicationContext
    var source by remember { mutableStateOf<Uri?>(null) }
    val images = remember { mutableStateListOf<Uri>() }
    var error by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { source = it }
    DuskButton("选择图片",{ picker.launch("image/*") }, enabled = images.size < 9)
    if (error) DuskBanner("图片处理失败，请重新选择")
    DuskUpload(source, "上传至本地示例", transfer = { original ->
        val uri = DuskImages.compress(context, original)
        val file = withContext(Dispatchers.IO) {
            val directory = File(context.cacheDir, "reading-plan").apply { mkdirs() }
            val target = File.createTempFile("note-", ".jpg", directory)
            checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                target.outputStream().use { input.copyTo(it) }
            }
            target
        }
        images.add(Uri.fromFile(file))
        source = null
        error = false
    }, onError = { error = true })
    DuskImageGrid(images.toList()) { uri ->
        AsyncImage(uri, "读书图片 " + (images.indexOf(uri) + 1), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
internal fun NoteForm(modifier: Modifier, close: () -> Unit) {
    // region snippet:gallery.noteForm
    val form = remember {
        DuskFormController().apply {
            register("title", "", DuskFormRule.required("请输入标题"), DuskFormRule.matches(Regex(".{2,40}"), "标题需要二至四十字"))
            register("body", "", DuskFormRule.required("请输入正文"))
        }
    }
    val title = remember { FocusRequester() }
    val body = remember { FocusRequester() }
    var saved by remember { mutableStateOf("") }
    DuskFormPageScaffold("表单页", "提交", onSubmit = {
        if (!form.submit { saved = it.getValue("title") }) {
            saved = ""
            if (form.firstInvalid == "title") title.requestFocus() else body.requestFocus()
        }
    }, modifier = modifier, onBack = close, backContentDescription = "返回") {
        Column(Modifier.semantics { isTraversalGroup = true }, verticalArrangement = Arrangement.spacedBy(20.dp)) {
            DuskFormField(form, "title", "标题", Modifier.fillMaxWidth().focusRequester(title))
            DuskFormField(form, "body", "正文", Modifier.fillMaxWidth().focusRequester(body), singleLine = false)
        }
        if (saved.isNotEmpty()) DuskBanner("已提交《$saved》")
    }
    // endregion
}
