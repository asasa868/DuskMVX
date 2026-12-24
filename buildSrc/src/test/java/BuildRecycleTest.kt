import java.io.File
import java.nio.file.Files
import java.util.Base64
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * @projectName DuskMVX.buildSrc
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 12:35
 * @version 2.11.0
 * @description: 验证构建产物回收进入系统回收站而不是永久删除
 */
class BuildRecycleTest {
    @Test
    fun directoryWithContentIsRecycledAndMissingPathIsIgnored() {
        val directory = newDirectory()

        BuildRecycle.send(directory)

        assertTrue(!directory.exists())
        // 已不存在的路径再次回收是幂等的，不应抛出异常。
        BuildRecycle.send(directory)
    }

    @Test
    fun singleFileIsRecycled() {
        val file: File = Files.createTempFile("dusk-recycle-", ".tmp").toFile()
        file.writeText("candidate")
        assertTrue(file.exists())

        BuildRecycle.send(file)

        assertTrue(!file.exists())
    }

    @Test
    fun missingPathIsIgnoredWithoutCallingRecycleEntrance() {
        val missing = File(System.getProperty("java.io.tmpdir"), "dusk-recycle-missing-" + System.nanoTime())

        BuildRecycle.send(missing, platform = "windows") { throw AssertionError("路径不存在时不得调用回收入口") }

        assertTrue(!missing.exists())
    }

    @Test
    fun unavailableRecycleEntranceFailsWithoutDeleting() {
        // 回收入口是固定返回失败的桩；目标取系统临时目录本身，桩不会执行任何真实命令。
        val temporaryDirectory = File(System.getProperty("java.io.tmpdir"))

        val error = assertThrows(IllegalStateException::class.java) {
            BuildRecycle.send(temporaryDirectory, platform = "windows") { false }
        }

        assertTrue(error.message.orEmpty().contains("拒绝永久删除"))
        assertTrue(temporaryDirectory.isDirectory)
    }

    @Test
    fun windowsScriptRequiresRecycleBinInsteadOfSilentDelete() {
        // SendToRecycleBin 在 SSH 等非交互会话会被系统静默降级为永久删除，脚本必须走强制回收的文件操作。
        val directory = newDirectory()
        val commands = mutableListOf<List<String>>()
        val error = assertThrows(IllegalStateException::class.java) {
            // Windows PowerShell 入口失败后换 PowerShell 7 重试，后者报告成功。
            BuildRecycle.send(directory, platform = "windows") { command ->
                commands.add(command)
                command[0] == "pwsh"
            }
        }

        // 入口报告成功但目标仍在时不能当作已回收。
        assertTrue(error.message.orEmpty().contains("拒绝永久删除"))
        assertTrue(directory.resolve("nested/artifact.aar").isFile)
        assertTrue(commands.map { it[0] } == listOf("powershell", "pwsh"))
        val command = commands[0]
        assertTrue(command.subList(1, 4) == listOf("-NoProfile", "-NonInteractive", "-EncodedCommand"))
        val script = String(Base64.getDecoder().decode(command[4]), Charsets.UTF_16LE)
        assertTrue(
            "须声明 FOFX_RECYCLEONDELETE 与 FOFX_EARLYFAILURE",
            "SetOperationFlags(0x20000000u | 0x00080000u | 0x00100000u | 0x0400u | 0x0010u | 0x0004u)" in script,
        )
        assertTrue("operation.PerformOperations();" in script)
        assertTrue("[DuskStrictRecycle]::Send('" + directory.absolutePath.replace("'", "''") + "')" in script)
        for (forbidden in listOf("SendToRecycleBin", "Microsoft.VisualBasic", "Remove-Item", "DeleteDirectory", "out var")) {
            assertTrue("脚本不得包含 $forbidden", forbidden !in script)
        }
        BuildRecycle.send(directory)
    }

    private fun newDirectory(): File {
        val directory: File = Files.createTempDirectory("dusk-recycle-").toFile()
        directory.resolve("nested").mkdirs()
        directory.resolve("nested/artifact.aar").writeText("candidate")
        return directory
    }
}
