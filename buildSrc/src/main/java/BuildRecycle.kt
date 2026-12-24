import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.Base64
import java.util.UUID

/**
 * @projectName DuskMVX.buildSrc
 * @author Lzq
 * @date : Created by Lzq on 2026/12/24 12:30
 * @version 2.11.0
 * @description: 将构建产物目录送入系统回收站，替代永久删除
 *
 * 优先调用系统回收站入口；类 Unix 系统缺少回收工具时移入回收站目录；
 * 回收不可用时直接失败，不降级为永久删除。
 * Windows 统一用 IFileOperation 的 FOFX_RECYCLEONDELETE 强制送入系统回收站：SendToRecycleBin 会在
 * SSH、服务等非交互会话里被系统静默降级为永久删除，而这套标志在回收不可用时让操作失败。
 */
object BuildRecycle {
    private val windowsShells = listOf("powershell", "pwsh")

    // 与 scripts/recycle.py 的 WINDOWS_RECYCLE_SOURCE 保持同一套接口定义与标志位，两处须同步修改。
    // 编译器是 Windows PowerShell 自带的 C# 5，不使用新语法。
    // 标志位：FOFX_ADDUNDORECORD | FOFX_RECYCLEONDELETE | FOFX_EARLYFAILURE | FOF_NOERRORUI | FOF_NOCONFIRMATION | FOF_SILENT
    private val windowsRecycleSource = """using System;
using System.Runtime.InteropServices;
[ComImport, Guid("43826D1E-E718-42EE-BC55-A1E261C37BFE"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
internal interface IDuskShellItem {
 void BindToHandler(IntPtr context, ref Guid handler, ref Guid iid, out IntPtr result);
 void GetParent(out IDuskShellItem parent);
 void GetDisplayName(uint flags, out IntPtr name);
 void GetAttributes(uint mask, out uint attributes);
 void Compare(IDuskShellItem other, uint hint, out int order);
}
[ComImport, Guid("947AAB5F-0A5C-4C13-B4D6-4BF7836FC9F8"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
internal interface IDuskFileOperation {
 void Advise(IntPtr sink, out uint cookie);
 void Unadvise(uint cookie);
 void SetOperationFlags(uint flags);
 void SetProgressMessage([MarshalAs(UnmanagedType.LPWStr)] string message);
 void SetProgressDialog(IntPtr dialog);
 void SetProperties(IntPtr properties);
 void SetOwnerWindow(IntPtr window);
 void ApplyPropertiesToItem(IDuskShellItem item);
 void ApplyPropertiesToItems(IntPtr items);
 void RenameItem(IDuskShellItem item, [MarshalAs(UnmanagedType.LPWStr)] string name, IntPtr sink);
 void RenameItems(IntPtr items, [MarshalAs(UnmanagedType.LPWStr)] string name);
 void MoveItem(IDuskShellItem item, IDuskShellItem destination, [MarshalAs(UnmanagedType.LPWStr)] string name, IntPtr sink);
 void MoveItems(IntPtr items, IDuskShellItem destination);
 void CopyItem(IDuskShellItem item, IDuskShellItem destination, [MarshalAs(UnmanagedType.LPWStr)] string name, IntPtr sink);
 void CopyItems(IntPtr items, IDuskShellItem destination);
 void DeleteItem(IDuskShellItem item, IntPtr sink);
 void DeleteItems(IntPtr items);
 void NewItem(IDuskShellItem destination, uint attributes, [MarshalAs(UnmanagedType.LPWStr)] string name, [MarshalAs(UnmanagedType.LPWStr)] string template, IntPtr sink);
 void PerformOperations();
 void GetAnyOperationsAborted([MarshalAs(UnmanagedType.Bool)] out bool aborted);
}
public static class DuskStrictRecycle {
 [DllImport("shell32.dll", CharSet=CharSet.Unicode, PreserveSig=false)]
 private static extern void SHCreateItemFromParsingName([MarshalAs(UnmanagedType.LPWStr)] string path, IntPtr context, ref Guid iid, out IDuskShellItem item);
 public static void Send(string path) {
  IDuskFileOperation operation=null;
  IDuskShellItem item=null;
  try {
   operation=(IDuskFileOperation)Activator.CreateInstance(Type.GetTypeFromCLSID(new Guid("3AD05575-8857-4850-9277-11B85BDB8E09")));
   Guid iid=new Guid("43826D1E-E718-42EE-BC55-A1E261C37BFE");
   SHCreateItemFromParsingName(path,IntPtr.Zero,ref iid,out item);
   operation.SetOperationFlags(0x20000000u | 0x00080000u | 0x00100000u | 0x0400u | 0x0010u | 0x0004u);
   operation.DeleteItem(item,IntPtr.Zero);
   operation.PerformOperations();
   bool aborted;
   operation.GetAnyOperationsAborted(out aborted);
   if(aborted) throw new InvalidOperationException("aborted");
  } finally {
   if(item!=null) Marshal.ReleaseComObject(item);
   if(operation!=null) Marshal.ReleaseComObject(operation);
  }
 }
}
"""

    /** 路径不存在时视为已回收；回收不可用时抛出异常并保留原路径。 */
    fun send(path: File) {
        send(path, System.getProperty("os.name").lowercase())
    }

    /**
     * 将路径送入系统回收站。
     *
     * @param platform 运行平台名称，按 windows、mac、linux 分流
     * @param runTool 执行外部回收命令并返回命令是否成功
     * @throws IllegalStateException 回收不可用时抛出，原路径保留
     */
    internal fun send(path: File, platform: String, runTool: (List<String>) -> Boolean = ::runTool) {
        if (!path.exists()) {
            return
        }
        val target = path.absoluteFile
        val name = platform.lowercase()
        val recycled = when {
            name.contains("mac") || name.contains("darwin") ->
                runTool(listOf("trash", target.path)) ||
                    moveToTrash(target, File(System.getProperty("user.home"), ".Trash"))
            name.startsWith("windows") -> windowsShells.any { shell -> runTool(windowsRecycleCommand(shell, target)) }
            else ->
                runTool(listOf("gio", "trash", "--", target.path)) || runTool(listOf("trash-put", target.path)) ||
                    moveToTrash(target, xdgTrashDirectory())
        }
        check(recycled && !target.exists()) { "系统回收站不可用，拒绝永久删除：$target" }
    }

    /** 生成强制送入系统回收站的 PowerShell 命令；脚本以 UTF-16LE Base64 传递，避免路径与引号被二次解释。 */
    internal fun windowsRecycleCommand(shell: String, target: File): List<String> {
        val literal = target.absolutePath.replace("'", "''")
        val script = "\$ErrorActionPreference='Stop'; Add-Type -TypeDefinition @'\n" + windowsRecycleSource +
            "'@\n[DuskStrictRecycle]::Send('" + literal + "')\n" +
            "if (Test-Path -LiteralPath '" + literal + "') { exit 4 }\nexit 0\n"
        val encoded = Base64.getEncoder().encodeToString(script.toByteArray(Charsets.UTF_16LE))
        return listOf(shell, "-NoProfile", "-NonInteractive", "-EncodedCommand", encoded)
    }

    private fun runTool(command: List<String>): Boolean {
        return try {
            val process = ProcessBuilder(command)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
            process.waitFor() == 0
        } catch (error: IOException) {
            false
        }
    }

    private fun xdgTrashDirectory(): File {
        val base = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }
            ?.let { File(it) } ?: File(System.getProperty("user.home"), ".local/share")
        return File(base, "Trash/files")
    }

    private fun moveToTrash(source: File, trashDirectory: File): Boolean {
        return try {
            trashDirectory.mkdirs()
            val destination = File(trashDirectory, "${source.name}-${UUID.randomUUID().toString().take(8)}")
            Files.move(source.toPath(), destination.toPath())
            true
        } catch (error: IOException) {
            false
        }
    }
}
