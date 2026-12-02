package com.example.duskmvx.catalog.io

import android.app.Application
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.file.FileUtils
import com.lzq.dawn.util.file.OnReplaceListener
import java.io.File
import java.io.FileFilter
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/**
 * @projectName DuskMVX
 * @author 事项二十七实施
 * @date 2026/11/30 06:17:02
 * @version 一点零点零候选验证草稿
 * @description 在独立消费者中验证十三个公开删除与移动签名，仅操作当前用例自有临时目录。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE, application = Application::class)
@LooperMode(LooperMode.Mode.PAUSED)
class FileUtilitiesNormalPathsTest {
    private lateinit var root: File
    private lateinit var tempParent: File
    private lateinit var ownerToken: String

    /** 创建独占目录并写入所有权凭据，避免并发用例共享或回收其他路径。 */
    @Before
    fun initializeOwnedFixture() {
        root = Files.createTempDirectory("duskmvx-fileio-normal13-").toFile().canonicalFile
        tempParent = root.parentFile.canonicalFile
        ownerToken = UUID.randomUUID().toString()
        File(root, ".fileio-normal13-owner").writeText(ownerToken, Charsets.UTF_8)
        DawnBridge.init(RuntimeEnvironment.getApplication())
    }

    /** 文件对象重载应真实删除文件和非空目录，且不影响同级保留文件。 */
    @Test
    fun deleteFileObjectRemovesOwnedFileAndDirectory() {
        val target = fixture("delete-file.txt", "待删除文件\n中文\n")
        val nested = fixture("delete-tree/level/payload.txt", "待删除子文件")
        val targetDir = owned("delete-tree")
        val empty = directory("delete-tree/empty")
        val sibling = fixture("untouched.txt", "保留文件")

        val fileDeleted = FileUtils.delete(target)
        val directoryDeleted = FileUtils.delete(targetDir)

        assertTrue(fileDeleted)
        assertTrue(directoryDeleted)
        assertFalse(target.exists())
        assertFalse(targetDir.exists())
        assertFalse(nested.exists())
        assertFalse(empty.exists())
        assertTrue(sibling.isFile)
        assertEquals("保留文件", sibling.readText(Charsets.UTF_8))
    }

    /** 字符串重载应真实删除文件和非空目录，且不影响同级保留文件。 */
    @Test
    fun deletePathsRemovesOwnedFileAndDirectory() {
        val target = fixture("delete-file.txt", "待删除文件\n中文\n")
        val nested = fixture("delete-tree/level/payload.txt", "待删除子文件")
        val targetDir = owned("delete-tree")
        val empty = directory("delete-tree/empty")
        val sibling = fixture("untouched.txt", "保留文件")

        val fileDeleted = FileUtils.delete(target.absolutePath)
        val directoryDeleted = FileUtils.delete(targetDir.absolutePath)

        assertTrue(fileDeleted)
        assertTrue(directoryDeleted)
        assertFalse(target.exists())
        assertFalse(targetDir.exists())
        assertFalse(nested.exists())
        assertFalse(empty.exists())
        assertTrue(sibling.isFile)
        assertEquals("保留文件", sibling.readText(Charsets.UTF_8))
    }

    /** 文件对象清空重载应删除所有后代，并保留待清空目录本身。 */
    @Test
    fun deleteAllFileObjectClearsChildrenButKeepsDirectory() {
        val direct = fixture("clear/direct.txt", "直接子文件")
        val nested = fixture("clear/nested/payload.txt", "嵌套子文件")
        val empty = directory("clear/empty")
        val target = owned("clear")
        val sibling = fixture("untouched.txt", "保留文件")

        val cleared = FileUtils.deleteAllInDir(target)

        assertTrue(cleared)
        assertTrue(target.isDirectory)
        assertFalse(direct.exists())
        assertFalse(nested.exists())
        assertFalse(empty.exists())
        assertFalse(owned("clear/nested").exists())
        assertEquals(emptySet<String>(), childNames(target))
        assertTrue(sibling.isFile)
        assertEquals("保留文件", sibling.readText(Charsets.UTF_8))
    }

    /** 字符串清空重载应删除所有后代，并保留待清空目录本身。 */
    @Test
    fun deleteAllPathsClearsChildrenButKeepsDirectory() {
        val direct = fixture("clear/direct.txt", "直接子文件")
        val nested = fixture("clear/nested/payload.txt", "嵌套子文件")
        val empty = directory("clear/empty")
        val target = owned("clear")
        val sibling = fixture("untouched.txt", "保留文件")

        val cleared = FileUtils.deleteAllInDir(target.absolutePath)

        assertTrue(cleared)
        assertTrue(target.isDirectory)
        assertFalse(direct.exists())
        assertFalse(nested.exists())
        assertFalse(empty.exists())
        assertFalse(owned("clear/nested").exists())
        assertEquals(emptySet<String>(), childNames(target))
        assertTrue(sibling.isFile)
        assertEquals("保留文件", sibling.readText(Charsets.UTF_8))
    }

    /** 文件对象删文件重载应删除直接子文件，且保留子目录及其中数据。 */
    @Test
    fun deleteFilesFileObjectKeepsNestedDirectoryAndContents() {
        val direct = fixture("files/direct.txt", "直接子文件")
        val zero = fixture("files/zero.bin", "")
        val nested = fixture("files/nested/keep.txt", "嵌套保留\n中文\n")
        val empty = directory("files/nested/empty")
        val target = owned("files")
        val sibling = fixture("untouched.txt", "保留文件")

        val deleted = FileUtils.deleteFilesInDir(target)

        assertTrue(deleted)
        assertTrue(target.isDirectory)
        assertFalse(direct.exists())
        assertFalse(zero.exists())
        assertTrue(owned("files/nested").isDirectory)
        assertTrue(empty.isDirectory)
        assertTrue(nested.isFile)
        assertEquals("嵌套保留\n中文\n", nested.readText(Charsets.UTF_8))
        assertEquals(setOf("nested"), childNames(target))
        assertTrue(sibling.isFile)
        assertEquals("保留文件", sibling.readText(Charsets.UTF_8))
    }

    /** 字符串删文件重载应删除直接子文件，且保留子目录及其中数据。 */
    @Test
    fun deleteFilesPathsKeepsNestedDirectoryAndContents() {
        val direct = fixture("files/direct.txt", "直接子文件")
        val zero = fixture("files/zero.bin", "")
        val nested = fixture("files/nested/keep.txt", "嵌套保留\n中文\n")
        val empty = directory("files/nested/empty")
        val target = owned("files")
        val sibling = fixture("untouched.txt", "保留文件")

        val deleted = FileUtils.deleteFilesInDir(target.absolutePath)

        assertTrue(deleted)
        assertTrue(target.isDirectory)
        assertFalse(direct.exists())
        assertFalse(zero.exists())
        assertTrue(owned("files/nested").isDirectory)
        assertTrue(empty.isDirectory)
        assertTrue(nested.isFile)
        assertEquals("嵌套保留\n中文\n", nested.readText(Charsets.UTF_8))
        assertEquals(setOf("nested"), childNames(target))
        assertTrue(sibling.isFile)
        assertEquals("保留文件", sibling.readText(Charsets.UTF_8))
    }

    /** 文件对象筛选重载应删除命中文件与目录，并保留未命中项的精确内容。 */
    @Test
    fun deleteFilteredFileObjectRemovesMatchesAndKeepsNonmatches() {
        val matched = fixture("filtered/remove.txt", "命中文件")
        val matchedChild = fixture("filtered/remove-dir/nested/child.bin", "命中目录内数据")
        val kept = fixture("filtered/keep.bin", "未命中文件")
        val keptChild = fixture("filtered/keep-dir/inside.txt", "未命中目录内数据")
        val target = owned("filtered")
        val seen = mutableListOf<String>()
        val filter = FileFilter { entry ->
            seen.add(entry.name)
            entry.extension == "txt" || entry.name == "remove-dir"
        }

        val deleted = FileUtils.deleteFilesInDirWithFilter(target, filter)

        assertTrue(deleted)
        assertTrue(target.isDirectory)
        assertFalse(matched.exists())
        assertFalse(owned("filtered/remove-dir").exists())
        assertFalse(matchedChild.exists())
        assertTrue(kept.isFile)
        assertEquals("未命中文件", kept.readText(Charsets.UTF_8))
        assertTrue(owned("filtered/keep-dir").isDirectory)
        assertTrue(keptChild.isFile)
        assertEquals("未命中目录内数据", keptChild.readText(Charsets.UTF_8))
        assertEquals(setOf("keep.bin", "keep-dir"), childNames(target))
        assertEquals(4, seen.size)
        assertEquals(setOf("remove.txt", "remove-dir", "keep.bin", "keep-dir"), seen.toSet())
    }

    /** 字符串筛选重载应删除命中文件与目录，并保留未命中项的精确内容。 */
    @Test
    fun deleteFilteredPathsRemovesMatchesAndKeepsNonmatches() {
        val matched = fixture("filtered/remove.txt", "命中文件")
        val matchedChild = fixture("filtered/remove-dir/nested/child.bin", "命中目录内数据")
        val kept = fixture("filtered/keep.bin", "未命中文件")
        val keptChild = fixture("filtered/keep-dir/inside.txt", "未命中目录内数据")
        val target = owned("filtered")
        val seen = mutableListOf<String>()
        val filter = FileFilter { entry ->
            seen.add(entry.name)
            entry.extension == "txt" || entry.name == "remove-dir"
        }

        val deleted = FileUtils.deleteFilesInDirWithFilter(target.absolutePath, filter)

        assertTrue(deleted)
        assertTrue(target.isDirectory)
        assertFalse(matched.exists())
        assertFalse(owned("filtered/remove-dir").exists())
        assertFalse(matchedChild.exists())
        assertTrue(kept.isFile)
        assertEquals("未命中文件", kept.readText(Charsets.UTF_8))
        assertTrue(owned("filtered/keep-dir").isDirectory)
        assertTrue(keptChild.isFile)
        assertEquals("未命中目录内数据", keptChild.readText(Charsets.UTF_8))
        assertEquals(setOf("keep.bin", "keep-dir"), childNames(target))
        assertEquals(4, seen.size)
        assertEquals(setOf("remove.txt", "remove-dir", "keep.bin", "keep-dir"), seen.toSet())
    }

    /** 文件对象移动重载应按明确许可替换目标，复制完整内容并移除源文件。 */
    @Test
    fun moveFileObjectReplacesDestinationAndRemovesSource() {
        val source = fixture("source.txt", "新内容\n中文\n")
        val destination = fixture("destination.txt", "旧内容")
        val sibling = fixture("untouched.txt", "保留文件")
        val seen = mutableListOf<Pair<File?, File?>>()
        val listener = replacementDecision(true, seen)

        val moved = FileUtils.move(source, destination, listener)

        assertTrue(moved)
        assertFalse(source.exists())
        assertTrue(destination.isFile)
        assertEquals("新内容\n中文\n", destination.readText(Charsets.UTF_8))
        assertEquals(listOf(source to destination), seen)
        assertTrue(sibling.isFile)
        assertEquals("保留文件", sibling.readText(Charsets.UTF_8))
    }

    /** 双字符串移动重载应创建缺失目标父目录，复制完整内容并移除源文件。 */
    @Test
    fun movePathsCreatesParentAndRemovesSource() {
        val source = fixture("source.txt", "路径移动\n中文\n")
        val destination = owned("new-parent/deeper/destination.txt")
        val sibling = fixture("untouched.txt", "保留文件")
        assertFalse(destination.parentFile.exists())

        val moved = FileUtils.move(source.absolutePath, destination.absolutePath)

        assertTrue(moved)
        assertFalse(source.exists())
        assertTrue(destination.parentFile.isDirectory)
        assertTrue(destination.isFile)
        assertEquals("路径移动\n中文\n", destination.readText(Charsets.UTF_8))
        assertTrue(sibling.isFile)
        assertEquals("保留文件", sibling.readText(Charsets.UTF_8))
    }

    /** 带监听器的字符串重载应移动非空目录、替换命中项并保留目标独有数据。 */
    @Test
    fun movePathsWithListenerMovesTreeAndKeepsDestinationOnlyFile() {
        val sourceChild = fixture("source/nested/payload.txt", "目录移动\n中文\n")
        val sourceEmpty = directory("source/empty")
        val source = owned("source")
        val destinationChild = fixture("destination/nested/payload.txt", "旧内容")
        val kept = fixture("destination/keep.bin", "目标独有数据")
        val destination = owned("destination")
        val seen = mutableListOf<Pair<File?, File?>>()
        val listener = replacementDecision(true, seen)

        val moved = FileUtils.move(source.absolutePath, destination.absolutePath, listener)

        assertTrue(moved)
        assertFalse(source.exists())
        assertFalse(sourceChild.exists())
        assertFalse(sourceEmpty.exists())
        assertTrue(destination.isDirectory)
        assertTrue(destinationChild.isFile)
        assertEquals("目录移动\n中文\n", destinationChild.readText(Charsets.UTF_8))
        assertTrue(owned("destination/empty").isDirectory)
        assertTrue(kept.isFile)
        assertEquals("目标独有数据", kept.readText(Charsets.UTF_8))
        assertEquals(listOf(sourceChild to destinationChild), seen)
        assertEquals(setOf("nested", "empty", "keep.bin"), childNames(destination))
    }

    /** 专用目录移动应迁移非空树和空目录，并保留目标独有数据。 */
    @Test
    fun moveDirectoryMovesTreeAndKeepsDestinationOnlyFile() {
        val sourceChild = fixture("source/nested/payload.txt", "目录专用移动\n中文\n")
        val sourceEmpty = directory("source/empty")
        val source = owned("source")
        val destinationChild = fixture("destination/nested/payload.txt", "旧内容")
        val kept = fixture("destination/keep.bin", "目标独有数据")
        val destination = owned("destination")

        val moved = FileUtils.moveDir(source, destination, null)

        assertTrue(moved)
        assertFalse(source.exists())
        assertFalse(sourceChild.exists())
        assertFalse(sourceEmpty.exists())
        assertTrue(destination.isDirectory)
        assertTrue(destinationChild.isFile)
        assertEquals("目录专用移动\n中文\n", destinationChild.readText(Charsets.UTF_8))
        assertTrue(owned("destination/empty").isDirectory)
        assertTrue(kept.isFile)
        assertEquals("目标独有数据", kept.readText(Charsets.UTF_8))
        assertEquals(setOf("nested", "empty", "keep.bin"), childNames(destination))
    }

    /** 专用文件移动应按明确许可替换目标，复制完整内容并移除源文件。 */
    @Test
    fun moveSingleFileReplacesDestinationAndRemovesSource() {
        val source = fixture("source.txt", "文件专用移动\n中文\n")
        val destination = fixture("destination.txt", "旧内容")
        val sibling = fixture("untouched.txt", "保留文件")
        val seen = mutableListOf<Pair<File?, File?>>()
        val listener = replacementDecision(true, seen)

        val moved = FileUtils.moveFile(source, destination, listener)

        assertTrue(moved)
        assertFalse(source.exists())
        assertTrue(destination.isFile)
        assertEquals("文件专用移动\n中文\n", destination.readText(Charsets.UTF_8))
        assertEquals(listOf(source to destination), seen)
        assertTrue(sibling.isFile)
        assertEquals("保留文件", sibling.readText(Charsets.UTF_8))
    }

    /** 清空目录的文件对象重载应拒绝普通文件，并保留原内容。 */
    @Test
    fun deleteAllFileObjectRejectsRegularFileWithoutDataLoss() {
        val target = fixture("ordinary.txt", "原始内容")

        val deleted = FileUtils.deleteAllInDir(target)

        assertFalse(deleted)
        assertTrue(target.isFile)
        assertEquals("原始内容", target.readText(Charsets.UTF_8))
    }

    /** 清空目录的字符串重载应拒绝普通文件，并保留原内容。 */
    @Test
    fun deleteAllPathsRejectsRegularFileWithoutDataLoss() {
        val target = fixture("ordinary.txt", "原始内容")

        val deleted = FileUtils.deleteAllInDir(target.absolutePath)

        assertFalse(deleted)
        assertTrue(target.isFile)
        assertEquals("原始内容", target.readText(Charsets.UTF_8))
    }

    /** 仅删文件的文件对象重载应拒绝普通文件作为目录参数。 */
    @Test
    fun deleteFilesFileObjectRejectsRegularFileWithoutDataLoss() {
        val target = fixture("ordinary.txt", "原始内容")

        val deleted = FileUtils.deleteFilesInDir(target)

        assertFalse(deleted)
        assertTrue(target.isFile)
        assertEquals("原始内容", target.readText(Charsets.UTF_8))
    }

    /** 仅删文件的字符串重载应拒绝普通文件作为目录参数。 */
    @Test
    fun deleteFilesPathsRejectsRegularFileWithoutDataLoss() {
        val target = fixture("ordinary.txt", "原始内容")

        val deleted = FileUtils.deleteFilesInDir(target.absolutePath)

        assertFalse(deleted)
        assertTrue(target.isFile)
        assertEquals("原始内容", target.readText(Charsets.UTF_8))
    }

    /** 筛选删除的文件对象重载应先拒绝普通文件，不回调过滤器且不丢数据。 */
    @Test
    fun deleteFilteredFileObjectRejectsRegularFileWithoutCallingFilter() {
        val target = fixture("ordinary.txt", "原始内容")
        var filterCalls = 0
        val filter = FileFilter { filterCalls += 1; true }

        val deleted = FileUtils.deleteFilesInDirWithFilter(target, filter)

        assertFalse(deleted)
        assertEquals(0, filterCalls)
        assertTrue(target.isFile)
        assertEquals("原始内容", target.readText(Charsets.UTF_8))
    }

    /** 筛选删除的字符串重载应先拒绝普通文件，不回调过滤器且不丢数据。 */
    @Test
    fun deleteFilteredPathsRejectsRegularFileWithoutCallingFilter() {
        val target = fixture("ordinary.txt", "原始内容")
        var filterCalls = 0
        val filter = FileFilter { filterCalls += 1; true }

        val deleted = FileUtils.deleteFilesInDirWithFilter(target.absolutePath, filter)

        assertFalse(deleted)
        assertEquals(0, filterCalls)
        assertTrue(target.isFile)
        assertEquals("原始内容", target.readText(Charsets.UTF_8))
    }

    /** 通用文件对象移动拒绝目录内替换后，源目录与目标目录数据均必须保留。 */
    @Test
    fun moveFileObjectRejectedTreeReplacementPreservesBothTrees() {
        val sourceChild = fixture("source/nested/payload.txt", "源目录原文")
        val destinationChild = fixture("destination/nested/payload.txt", "目标目录原文")
        val source = owned("source")
        val destination = owned("destination")
        val seen = mutableListOf<Pair<File?, File?>>()
        val listener = replacementDecision(false, seen)

        val handled = FileUtils.move(source, destination, listener)

        assertFalse(handled)
        assertTrue(source.isDirectory)
        assertTrue(sourceChild.isFile)
        assertEquals("源目录原文", sourceChild.readText(Charsets.UTF_8))
        assertTrue(destination.isDirectory)
        assertTrue(destinationChild.isFile)
        assertEquals("目标目录原文", destinationChild.readText(Charsets.UTF_8))
        assertEquals(listOf(sourceChild to destinationChild), seen)
    }

    /** 双字符串移动应拒绝源目标相同的路径，并保持文件完整。 */
    @Test
    fun movePathsRejectsSamePathWithoutDataLoss() {
        val target = fixture("same.txt", "不可改动\n中文\n")

        val moved = FileUtils.move(target.absolutePath, target.absolutePath)

        assertFalse(moved)
        assertTrue(target.isFile)
        assertEquals("不可改动\n中文\n", target.readText(Charsets.UTF_8))
    }

    /** 带监听器的字符串移动拒绝目录内替换后，两侧数据均必须保留。 */
    @Test
    fun movePathsWithListenerRejectedTreeReplacementPreservesBothTrees() {
        val sourceChild = fixture("source/nested/payload.txt", "源目录原文")
        val destinationChild = fixture("destination/nested/payload.txt", "目标目录原文")
        val source = owned("source")
        val destination = owned("destination")
        val seen = mutableListOf<Pair<File?, File?>>()
        val listener = replacementDecision(false, seen)

        val handled = FileUtils.move(source.absolutePath, destination.absolutePath, listener)

        assertFalse(handled)
        assertTrue(source.isDirectory)
        assertTrue(sourceChild.isFile)
        assertEquals("源目录原文", sourceChild.readText(Charsets.UTF_8))
        assertTrue(destination.isDirectory)
        assertTrue(destinationChild.isFile)
        assertEquals("目标目录原文", destinationChild.readText(Charsets.UTF_8))
        assertEquals(listOf(sourceChild to destinationChild), seen)
    }

    /** 专用目录移动拒绝目录内替换后，源目录与目标目录数据均必须保留。 */
    @Test
    fun moveDirectoryRejectedReplacementPreservesBothTrees() {
        val sourceChild = fixture("source/nested/payload.txt", "源目录原文")
        val destinationChild = fixture("destination/nested/payload.txt", "目标目录原文")
        val source = owned("source")
        val destination = owned("destination")
        val seen = mutableListOf<Pair<File?, File?>>()
        val listener = replacementDecision(false, seen)

        val handled = FileUtils.moveDir(source, destination, listener)

        assertFalse(handled)
        assertTrue(source.isDirectory)
        assertTrue(sourceChild.isFile)
        assertEquals("源目录原文", sourceChild.readText(Charsets.UTF_8))
        assertTrue(destination.isDirectory)
        assertTrue(destinationChild.isFile)
        assertEquals("目标目录原文", destinationChild.readText(Charsets.UTF_8))
        assertEquals(listOf(sourceChild to destinationChild), seen)
    }

    /** 文件目标已是目录时，应在询问可替换文件之前拒绝整棵移动。 */
    @Test
    fun moveDirectoryRejectsFileToDirectoryConflictBeforeMovingSiblings() {
        val sourceSibling = fixture("source/a-movable.txt", "待移动源内容")
        val sourceConflict = fixture("source/z-conflict", "源冲突文件")
        val sourceReplacement = fixture("source/replacement.txt", "源替换文件")
        val destinationReplacement = fixture("destination/replacement.txt", "目标替换文件")
        val destinationConflictChild = fixture("destination/z-conflict/kept.txt", "目录中保留内容")
        val source = owned("source")
        val destination = owned("destination")
        val seen = mutableListOf<Pair<File?, File?>>()
        val listener = replacementDecision(true, seen)

        val moved = FileUtils.moveDir(source, destination, listener)

        assertFalse(moved)
        assertTrue(sourceSibling.isFile)
        assertEquals("待移动源内容", sourceSibling.readText(Charsets.UTF_8))
        assertTrue(sourceConflict.isFile)
        assertEquals("源冲突文件", sourceConflict.readText(Charsets.UTF_8))
        assertTrue(sourceReplacement.isFile)
        assertEquals("源替换文件", sourceReplacement.readText(Charsets.UTF_8))
        assertTrue(destinationReplacement.isFile)
        assertEquals("目标替换文件", destinationReplacement.readText(Charsets.UTF_8))
        assertTrue(destinationConflictChild.isFile)
        assertEquals("目录中保留内容", destinationConflictChild.readText(Charsets.UTF_8))
        assertTrue(File(destination, "z-conflict").isDirectory)
        assertTrue(seen.isEmpty())
    }

    /** 源目录映射到目标普通文件时，应先拒绝且不回调其他文件替换。 */
    @Test
    fun moveDirectoryRejectsDirectoryToFileConflictBeforeMovingSiblings() {
        val sourceSibling = fixture("source/a-movable.txt", "待移动源内容")
        val sourceConflict = fixture("source/z-conflict/payload.txt", "源子目录内容")
        val sourceReplacement = fixture("source/replacement.txt", "源替换文件")
        val destinationReplacement = fixture("destination/replacement.txt", "目标替换文件")
        val destinationConflict = fixture("destination/z-conflict", "目标普通文件")
        val source = owned("source")
        val destination = owned("destination")
        val seen = mutableListOf<Pair<File?, File?>>()
        val listener = replacementDecision(true, seen)

        val moved = FileUtils.moveDir(source, destination, listener)

        assertFalse(moved)
        assertTrue(sourceSibling.isFile)
        assertEquals("待移动源内容", sourceSibling.readText(Charsets.UTF_8))
        assertTrue(sourceConflict.isFile)
        assertEquals("源子目录内容", sourceConflict.readText(Charsets.UTF_8))
        assertTrue(sourceReplacement.isFile)
        assertEquals("源替换文件", sourceReplacement.readText(Charsets.UTF_8))
        assertTrue(destinationReplacement.isFile)
        assertEquals("目标替换文件", destinationReplacement.readText(Charsets.UTF_8))
        assertTrue(destinationConflict.isFile)
        assertEquals("目标普通文件", destinationConflict.readText(Charsets.UTF_8))
        assertTrue(seen.isEmpty())
    }

    /** 目标根路径的父链被普通文件阻断时，不得移动任何源子项。 */
    @Test
    fun moveDirectoryRejectsRegularFileInNestedDestinationParentChain() {
        val sourceSibling = fixture("source/a-movable.txt", "待移动源内容")
        val sourceNested = fixture("source/nested/deeper/payload.txt", "嵌套源内容")
        val blockedParent = fixture("blocked-parent", "父路径阻断内容")
        val source = owned("source")
        val destination = owned("blocked-parent/branch/destination")
        val seen = mutableListOf<Pair<File?, File?>>()
        val listener = replacementDecision(true, seen)

        val moved = FileUtils.moveDir(source, destination, listener)

        assertFalse(moved)
        assertTrue(sourceSibling.isFile)
        assertEquals("待移动源内容", sourceSibling.readText(Charsets.UTF_8))
        assertTrue(sourceNested.isFile)
        assertEquals("嵌套源内容", sourceNested.readText(Charsets.UTF_8))
        assertTrue(blockedParent.isFile)
        assertEquals("父路径阻断内容", blockedParent.readText(Charsets.UTF_8))
        assertFalse(destination.exists())
        assertFalse(File(blockedParent, "branch").exists())
        assertTrue(seen.isEmpty())
    }

    /** 专用文件移动拒绝替换后，源文件与目标文件的原文均必须保留。 */
    @Test
    fun moveSingleFileRejectedReplacementPreservesBothFiles() {
        val source = fixture("source.txt", "源文件原文")
        val destination = fixture("destination.txt", "目标文件原文")
        val seen = mutableListOf<Pair<File?, File?>>()
        val listener = replacementDecision(false, seen)

        val handled = FileUtils.moveFile(source, destination, listener)

        assertTrue(handled)
        assertTrue(source.isFile)
        assertEquals("源文件原文", source.readText(Charsets.UTF_8))
        assertTrue(destination.isFile)
        assertEquals("目标文件原文", destination.readText(Charsets.UTF_8))
        assertEquals(listOf(source to destination), seen)
    }

    /** 专用目录移动应拒绝目标位于源目录内部的路径，并完整保留源树。 */
    @Test
    fun moveDirectoryRejectsDescendantDestinationWithoutDataLoss() {
        val sourceChild = fixture("source/nested/payload.txt", "源目录原文")
        val source = owned("source")
        val destination = owned("source/new-destination")

        val moved = FileUtils.moveDir(source, destination, null)

        assertFalse(moved)
        assertTrue(source.isDirectory)
        assertTrue(sourceChild.isFile)
        assertEquals("源目录原文", sourceChild.readText(Charsets.UTF_8))
        assertFalse(destination.exists())
        assertEquals(setOf("nested"), childNames(source))
    }

    /** 文件移动无法创建父目录时应返回失败，且不得删除或改写两侧已有文件。 */
    @Test
    fun moveSingleFileRejectsFileAsParentWithoutDataLoss() {
        val source = fixture("source.txt", "源文件原文")
        val blocker = fixture("blocked-parent", "父路径原文")
        val destination = owned("blocked-parent/destination.txt")

        val moved = FileUtils.moveFile(source, destination, null)

        assertFalse(moved)
        assertTrue(source.isFile)
        assertEquals("源文件原文", source.readText(Charsets.UTF_8))
        assertTrue(blocker.isFile)
        assertEquals("父路径原文", blocker.readText(Charsets.UTF_8))
        assertFalse(destination.exists())
    }

    /** 仅回收仍通过所有权校验的自有根目录；不使用永久删除作为清理降级。 */
    @After
    fun recycleOwnedFixture() {
        if (!::root.isInitialized || !root.exists()) return
        check(::ownerToken.isInitialized && ::tempParent.isInitialized) { "所有权状态不完整，拒绝回收" }
        check(root == root.canonicalFile && !Files.isSymbolicLink(root.toPath())) { "根目录已漂移，拒绝回收" }
        check(root.parentFile.canonicalFile == tempParent) { "临时父目录已变化，拒绝回收" }
        check(root.name.startsWith("duskmvx-fileio-normal13-")) { "临时根名称不符，拒绝回收" }
        val marker = File(root, ".fileio-normal13-owner")
        check(marker.isFile && marker.readText(Charsets.UTF_8) == ownerToken) { "所有权凭据不符，拒绝回收" }
        val os = System.getProperty("os.name").orEmpty()
        val command = when {
            os.startsWith("Windows", ignoreCase = true) -> listOf(
                "powershell.exe", "-NoProfile", "-NonInteractive", "-Command",
                "\$ErrorActionPreference = 'Stop'; Add-Type -AssemblyName Microsoft.VisualBasic; " +
                    "[Microsoft.VisualBasic.FileIO.FileSystem]::DeleteDirectory(" +
                    "\$env:DUSK_FILEIO_NORMAL13_OWNED_ROOT, " +
                    "[Microsoft.VisualBasic.FileIO.UIOption]::OnlyErrorDialogs, " +
                    "[Microsoft.VisualBasic.FileIO.RecycleOption]::SendToRecycleBin, " +
                    "[Microsoft.VisualBasic.FileIO.UICancelOption]::ThrowException)",
            )
            os.startsWith("Mac", ignoreCase = true) -> {
                val executable = listOf("/opt/homebrew/bin/trash", "/usr/local/bin/trash")
                    .firstOrNull { File(it).canExecute() }
                    ?: error("找不到系统回收工具，保留自有目录：${root.absolutePath}")
                listOf(executable, root.absolutePath)
            }
            else -> error("当前系统未配置回收工具，保留自有目录：${root.absolutePath}")
        }
        println("回收当前用例自有目录：${root.absolutePath}")
        val builder = ProcessBuilder(command).redirectErrorStream(true)
        builder.environment()["DUSK_FILEIO_NORMAL13_OWNED_ROOT"] = root.absolutePath
        val process = builder.start()
        try {
            process.outputStream.close()
            check(process.waitFor(30, TimeUnit.SECONDS)) { "回收工具超时，自有目录可能仍在：${root.absolutePath}" }
            val output = process.inputStream.bufferedReader().use { it.readText() }
            check(process.exitValue() == 0) { "回收失败，自有目录可能仍在：${root.absolutePath}；$output" }
            check(!root.exists()) { "回收工具完成后自有根目录仍存在：${root.absolutePath}" }
        } finally {
            if (process.isAlive) {
                process.destroyForcibly()
                check(process.waitFor(5, TimeUnit.SECONDS)) { "回收工具未能终止" }
            }
            process.inputStream.close()
            process.errorStream.close()
        }
    }

    /** 拒绝绝对路径、越界路径与所有权凭据，确保被测调用只能取得自有子路径。 */
    private fun owned(relative: String): File {
        require(relative.isNotBlank() && !File(relative).isAbsolute) { "只能使用非空相对子路径" }
        val candidate = File(root, relative).canonicalFile
        require(candidate != root && candidate.toPath().startsWith(root.toPath())) { "路径超出当前用例所有权" }
        require(candidate != File(root, ".fileio-normal13-owner")) { "不能操作所有权凭据" }
        return candidate
    }

    /** 写入固定编码与固定内容，不从被测结果反推期望。 */
    private fun fixture(relative: String, content: String): File = owned(relative).apply {
        check(!exists()) { "夹具路径重复" }
        val parent = parentFile
        check(parent.isDirectory || parent.mkdirs()) { "创建夹具父目录失败" }
        writeText(content, Charsets.UTF_8)
        check(isFile) { "创建夹具文件失败" }
    }

    /** 创建独立目录，允许空目录作为目录移动与删除的真实输入。 */
    private fun directory(relative: String): File = owned(relative).apply {
        check(!exists() && mkdirs()) { "创建夹具目录失败" }
    }

    /** 只读取直接子项名称；读取失败不能伪装成空目录。 */
    private fun childNames(directory: File): Set<String> =
        checkNotNull(directory.list()) { "读取目录子项失败" }.toSet()

    /** 记录真实源目标参数，再返回当前用例给定的替换决策。 */
    private fun replacementDecision(
        allow: Boolean,
        seen: MutableList<Pair<File?, File?>>,
    ): OnReplaceListener = object : OnReplaceListener {
        override fun onReplace(srcFile: File?, destFile: File?): Boolean {
            seen.add(srcFile to destFile)
            return allow
        }
    }
}
