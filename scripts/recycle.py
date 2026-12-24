# @projectName DuskMVX.scripts
# @author Lzq
# @date Created by Lzq on 2026/12/24 11:20
# @version 2.11.0
# @description 将临时文件与目录送入系统回收站，避免脚本和构建任务永久删除
"""回收站清理助手：优先调用系统回收站，失败时保留原路径并抛出异常，不降级为永久删除。

Windows 统一用 IFileOperation 的 FOFX_RECYCLEONDELETE 强制送入系统回收站：回收不可用时操作失败，
不会像 SendToRecycleBin 那样在 SSH、服务等非交互会话里被静默降级为永久删除。
"""
import base64
from datetime import datetime
from pathlib import Path
import os
import shutil
import subprocess
import sys
import tempfile
import uuid
from urllib.parse import quote


WINDOWS_SHELLS = ('powershell', 'pwsh')
# 与 buildSrc 的 BuildRecycle 保持同一套接口定义与标志位；编译器为 Windows PowerShell 自带的 C# 5，不使用新语法。
# FOFX_ADDUNDORECORD | FOFX_RECYCLEONDELETE | FOFX_EARLYFAILURE | FOF_NOERRORUI | FOF_NOCONFIRMATION | FOF_SILENT
WINDOWS_RECYCLE_SOURCE = '''
using System;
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
'''


def _run_quiet(command):
    """执行回收入口并返回真实退出码；输出一律丢弃。"""
    result = subprocess.run(command, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, check=False)
    return result.returncode


def _trash_files():
    if _platform() == 'darwin':
        return Path.home() / '.Trash'
    xdg_data = os.environ.get('XDG_DATA_HOME')
    base = Path(xdg_data) if xdg_data else Path.home() / '.local/share'
    return base / 'Trash/files'


def _move_to_trash_directory(target, info_directory=None):
    """目录级回收：移动到回收站目录；内容保留，仅改变所在位置。"""
    destination = _trash_files() / (target.name + '-' + uuid.uuid4().hex[:8])
    destination.parent.mkdir(parents=True, exist_ok=True)
    if info_directory is not None:
        info_directory.mkdir(parents=True, exist_ok=True)
        info = info_directory / (destination.name + '.trashinfo')
        text = ('[Trash Info]\nPath=' + quote(str(target)) + '\nDeletionDate='
                + datetime.now().strftime('%Y-%m-%dT%H:%M:%S') + '\n')
        info.write_text(text, encoding='utf-8')
    shutil.move(str(target), str(destination))
    if target.exists() or target.is_symlink():
        raise OSError('回收未完成：' + str(target))
    return destination


def windows_recycle_command(shell, target):
    """生成强制送入系统回收站的 PowerShell 命令；脚本以 UTF-16LE Base64 传递，避免路径与引号被二次解释。"""
    literal = str(target).replace("'", "''")
    script = ("$ErrorActionPreference='Stop'; Add-Type -TypeDefinition @'\n" + WINDOWS_RECYCLE_SOURCE + "'@\n"
              "[DuskStrictRecycle]::Send('" + literal + "')\n"
              "if (Test-Path -LiteralPath '" + literal + "') { exit 4 }\n"
              "exit 0\n")
    encoded = base64.b64encode(script.encode('utf-16-le')).decode('ascii')
    return [shell, '-NoProfile', '-NonInteractive', '-EncodedCommand', encoded]


def _recycle_windows(target):
    shells = [shell for shell in WINDOWS_SHELLS if shutil.which(shell)]
    if not shells:
        raise OSError('当前系统缺少 PowerShell 回收入口：' + str(target))
    for shell in shells:
        code = _run_quiet(windows_recycle_command(shell, target))
        if code == 0 and not target.exists() and not target.is_symlink():
            return
    raise OSError('系统回收站不可用：' + str(target))


def _platform():
    """返回回收策略分组：darwin、windows 或 linux（含其他类 Unix）。"""
    if sys.platform == 'darwin':
        return 'darwin'
    return 'windows' if os.name == 'nt' else 'linux'


def recycle(path):
    """将文件或目录送入系统回收站；路径已不存在时直接返回，回收失败抛出 OSError。"""
    target = Path(path)
    if not target.exists() and not target.is_symlink():
        return
    absolute = target.absolute()
    platform = _platform()
    if platform == 'darwin':
        tool = shutil.which('trash')
        if tool and _run_quiet([tool, str(absolute)]) == 0 and not absolute.exists() and not absolute.is_symlink():
            return absolute
        return _move_to_trash_directory(absolute)
    if platform == 'windows':
        _recycle_windows(absolute)
        return absolute
    gio = shutil.which('gio')
    if gio and _run_quiet([gio, 'trash', '--', str(absolute)]) == 0 and not absolute.exists() and not absolute.is_symlink():
        return absolute
    trash_put = shutil.which('trash-put')
    if trash_put and _run_quiet([trash_put, str(absolute)]) == 0 and not absolute.exists() and not absolute.is_symlink():
        return absolute
    xdg_data = os.environ.get('XDG_DATA_HOME')
    info_directory = (Path(xdg_data) if xdg_data else Path.home() / '.local/share') / 'Trash/info'
    return _move_to_trash_directory(absolute, info_directory)


class RecycledTemporaryDirectory:
    """与 tempfile.TemporaryDirectory 接口一致，清理时送入回收站而非永久删除。"""

    def __init__(self, prefix=None, dir=None):
        self.name = tempfile.mkdtemp(prefix=prefix or 'duskmvx-', dir=dir)
        self._cleaned = False

    def cleanup(self):
        if not self._cleaned:
            self._cleaned = True
            recycle(self.name)

    def __enter__(self):
        return self.name

    def __exit__(self, *_):
        self.cleanup()
        return False
