#!/usr/bin/env python3
"""DuskMVX 公开 API 分级与示例/文档覆盖率统计工具。"""

from __future__ import annotations

import argparse
from collections import defaultdict
from dataclasses import dataclass
import json
from pathlib import Path
import re
import sys
from typing import Any

# 从 dawn.api 中剔除的标准方法与合成成员名
EXCLUDED_STANDARD_MEMBERS = {
    "<init>",
    "equals",
    "hashCode",
    "toString",
    "copy",
    "values",
    "valueOf",
    "getEntries",
}

# 构建与维护目录过滤名单，避免把产物或维护文档计入示例覆盖
EXCLUDED_SCAN_DIRS = {
    ".git",
    ".gradle",
    ".idea",
    ".kotlin",
    ".claude",
    ".codegraph",
    ".wbuild",
    "build",
    "bin",
    "maven",
    "__pycache__",
}

# BCV 不会直接输出调用字节码签名的 Kotlin inline reified 公开入口（共 6 项）
INLINE_REIFIED_ENTRIES: list[dict[str, Any]] = [
    {
        "fqn": "com/lzq/dawn/room/DawnRoom",
        "top_type": "com/lzq/dawn/room/DawnRoom",
        "member": "register",
        "signature": "inline fun <reified T : RoomDatabase> register(builder: DawnRoomBuilder.() -> Unit)",
        "tier": "L1",
        "domain": "4. Room 持久化",
        "call_hints": [("DawnRoom", "register"), ("com.lzq.dawn.room", "register")],
    },
    {
        "fqn": "com/lzq/dawn/room/DawnRoom",
        "top_type": "com/lzq/dawn/room/DawnRoom",
        "member": "get(name)",
        "signature": "inline fun <reified T : RoomDatabase> get(name: String): T",
        "tier": "L1",
        "domain": "4. Room 持久化",
        "call_hints": [("DawnRoom", "get"), ("com.lzq.dawn.room", "get")],
        "require_arg": True,
    },
    {
        "fqn": "com/lzq/dawn/room/DawnRoom",
        "top_type": "com/lzq/dawn/room/DawnRoom",
        "member": "get()",
        "signature": "inline fun <reified T : RoomDatabase> get(): T",
        "tier": "L1",
        "domain": "4. Room 持久化",
        "call_hints": [("DawnRoom", "get"), ("com.lzq.dawn.room", "get")],
        "require_arg": False,
    },
    {
        "fqn": "com/lzq/dawn/room/DawnRoom",
        "top_type": "com/lzq/dawn/room/DawnRoom",
        "member": "prewarm",
        "signature": "inline fun <reified T : RoomDatabase> prewarm()",
        "tier": "L1",
        "domain": "4. Room 持久化",
        "call_hints": [("DawnRoom", "prewarm"), ("com.lzq.dawn.room", "prewarm")],
    },
    {
        "fqn": "com/lzq/dawn/room/DawnRoomDatabase",
        "top_type": "com/lzq/dawn/room/DawnRoomDatabase",
        "member": "inTransaction",
        "signature": "inline fun <reified T : DawnRoomDatabase> inTransaction(crossinline block: (T) -> Unit)",
        "tier": "L1",
        "domain": "4. Room 持久化",
        "call_hints": [("DawnRoomDatabase", "inTransaction"), ("com.lzq.dawn.room", "inTransaction")],
    },
    {
        "fqn": "com/lzq/dawn/tools/extensions/ActivityExtKt",
        "top_type": "com/lzq/dawn/tools/extensions/ActivityExtKt",
        "member": "viewModel",
        "signature": "inline fun <reified T : ViewModel> AppCompatActivity.viewModel(modelClass: Class<T>): T",
        "tier": "L1",
        "domain": "6. 页面基类与 MVVM/MVI",
        "call_hints": [("com.lzq.dawn.tools.extensions.viewModel", "viewModel"), ("ActivityExtKt", "viewModel")],
    },
]

# L1 常用级（宿主必用）整类归入清单
L1_FULL_TOP: set[str] = {
    "com/lzq/dawn/DuskMVX",
    "com/lzq/dawn/Core",
    "com/lzq/dawn/CoreConfiguration",
    "com/lzq/dawn/Logging",
    "com/lzq/dawn/LoggingConfiguration",
    "com/lzq/dawn/DawnConfiguration",
    "com/lzq/dawn/DawnInitializationResult",
    "com/lzq/dawn/DawnInitializationSnapshot",
    "com/lzq/dawn/DawnInitializationSource",
    "com/lzq/dawn/DawnPluginKey",
    "com/lzq/dawn/DawnProcessRole",
    "com/lzq/dawn/base/app/BaseApplication",
    "com/lzq/dawn/base/app/BaseApplicationLifecycle",
    "com/lzq/dawn/page/PageController",
    "com/lzq/dawn/page/PageStateSource",
    "com/lzq/dawn/page/PageEffectSource",
    "com/lzq/dawn/page/TaskPolicy",
    "com/lzq/dawn/page/TaskSnapshot",
    "com/lzq/dawn/page/StateReducer",
    "com/lzq/dawn/page/PageTask",
    "com/lzq/dawn/page/TaskFailure",
    "com/lzq/dawn/page/TaskContext",
    "com/lzq/dawn/page/TaskHandle",
    "com/lzq/dawn/page/PageListController",
    "com/lzq/dawn/page/PageListState",
    "com/lzq/dawn/page/PageLoadStatus",
    "com/lzq/dawn/page/PageResult",
    "com/lzq/dawn/page/PageLoader",
    "com/lzq/dawn/page/IndexedPageLoader",
    "com/lzq/dawn/page/RefreshPolicy",
    "com/lzq/dawn/network/DawnNetWork",
    "com/lzq/dawn/network/bean/DawnHttpResult",
    "com/lzq/dawn/network/core/IResponseCode",
    "com/lzq/dawn/network/core/IResponseEnvelopeParser",
    "com/lzq/dawn/network/core/DawnConverterFactory",
    "com/lzq/dawn/network/core/DawnCallAdapterFactory",
    "com/lzq/dawn/network/error/IErrorHandler",
    "com/lzq/dawn/network/error/DawnErrorHandler",
    "com/lzq/dawn/network/error/DawnException",
    "com/lzq/dawn/sseClient/SseClient",
    "com/lzq/dawn/sseClient/SseConfig",
    "com/lzq/dawn/sseClient/SseEvent",
    "com/lzq/dawn/sseClient/SseState",
    "com/lzq/dawn/sseClient/SseCallback",
    "com/lzq/dawn/webSocket/WebSocketClient",
    "com/lzq/dawn/webSocket/WebSocketConfig",
    "com/lzq/dawn/webSocket/WebSocketStrategy",
    "com/lzq/dawn/webSocket/DefaultWebSocketStrategy",
    "com/lzq/dawn/room/DawnRoom",
    "com/lzq/dawn/room/DawnRoomDatabase",
    "com/lzq/dawn/room/BaseDao",
    "com/lzq/dawn/base/RegisterEventBus",
    "com/lzq/dawn/base/state/BaseViewState",
    "com/lzq/dawn/base/state/BaseViewStateKt",
    "com/lzq/dawn/base/view/BaseRootActivity",
    "com/lzq/dawn/base/view/BaseRootFragment",
    "com/lzq/dawn/base/view/IBaseRootView",
    "com/lzq/dawn/mvvm/IViewModelResultCallBack",
    "com/lzq/dawn/mvvm/m/BaseMvvmRepository",
    "com/lzq/dawn/mvvm/v/BaseMvvmActivity",
    "com/lzq/dawn/mvvm/v/BaseMvvmFragment",
    "com/lzq/dawn/mvvm/vm/BaseMvvmViewModel",
    "com/lzq/dawn/mvi/view/i/BaseMviIntent",
    "com/lzq/dawn/mvi/view/m/BaseMviRepository",
    "com/lzq/dawn/mvi/view/v/BaseMviActivity",
    "com/lzq/dawn/mvi/view/v/BaseMviFragment",
    "com/lzq/dawn/mvi/view/v/BaseMviViewModel",
    "com/lzq/dawn/tools/EventBusUtils",
    "com/lzq/dawn/tools/extensions/ActivityExtKt",
    "com/lzq/dawn/tools/extensions/LifecycleStateCallBack",
    "com/lzq/dawn/util/toast/ToastUtils",
    "com/lzq/dawn/util/view/SystemBarInsets",
    "com/lzq/dawn/util/network/LocalNetworkPermission",
    "com/lzq/dawn/util/network/OnNetworkStatusChangedListener",
    "com/lzq/dawn/util/network/NetworkType",
    "com/lzq/dawn/util/throwable/ThrowableUtils",
    "com/lzq/dawn/util/gson/GsonUtils",
    "com/lzq/dawn/permission/PermissionRequester",
    "com/lzq/dawn/permission/PermissionRequesterKt",
    "com/lzq/dawn/permission/PermissionSettings",
    "com/lzq/dawn/permission/PermissionResult",
    "com/lzq/dawn/permission/PermissionLaunchStatus",
    "com/lzq/dawn/permission/PermissionRationaleCallback",
    "com/lzq/dawn/permission/PermissionRationaleRequest",
    "com/lzq/dawn/permission/PermissionResultCallback",
}

# 大型配置/工具类中的 L1 核心成员集合
L1_MEMBERS: dict[str, set[str]] = {
    "com/lzq/dawn/room/DawnRoomBuilder": {
        "setName",
        "getName",
        "setInMemory",
        "getInMemory",
        "migrations",
        "getMigrations",
        "setEnforceReleaseSafety",
        "getEnforceReleaseSafety",
        "setAllowMainThreadQueries",
        "setDestructiveMigration",
        "setJournalMode",
        "setCallback",
        "toConfig",
    },
    "com/lzq/dawn/room/DatabaseConfig": {
        "getName",
        "getInMemory",
        "getMigrations",
        "getEnforceReleaseSafety",
        "getAllowMainThreadQueries",
        "getDestructiveMigration",
        "getJournalMode",
    },
    "com/lzq/dawn/util/log/LogUtils": {
        "v",
        "d",
        "i",
        "w",
        "e",
        "a",
        "json",
        "xml",
        "file",
        "dTag",
        "iTag",
        "wTag",
        "eTag",
    },
    "com/lzq/dawn/util/log/LogUtils$Config": {
        "setLogSwitch",
        "setConsoleSwitch",
        "setGlobalTag",
        "setLog2FileSwitch",
        "setDir",
        "setFilePrefix",
        "isLogSwitch",
        "isLog2ConsoleSwitch",
        "isLog2FileSwitch",
    },
    "com/lzq/dawn/util/network/NetworkUtils": {
        "isConnected",
        "getNetworkType",
        "isWifiConnected",
        "isMobileData",
        "registerNetworkStatusChangedListener",
        "unregisterNetworkStatusChangedListener",
        "isRegisteredNetworkStatusChangedListener",
    },
    "com/lzq/dawn/util/file/FileIOUtils": {
        "writeFileFromString",
        "readFile2String",
        "writeFileFromBytesByStream",
        "readFile2BytesByStream",
        "writeFileFromIS",
        "readFile2List",
    },
    "com/lzq/dawn/util/file/FileUtils": {
        "createOrExistsFile",
        "createOrExistsDir",
        "isFileExists",
        "delete",
        "deleteAllInDir",
        "listFilesInDir",
        "getFileLength",
        "getSize",
        "rename",
        "move",
    },
    "com/lzq/dawn/util/file/PathUtils": {
        "getInternalAppFilesPath",
        "getInternalAppCachePath",
        "getInternalAppDbPath",
        "getExternalAppFilesPath",
        "getExternalAppCachePath",
    },
    "com/lzq/dawn/util/time/TimeUtils": {
        "getNowMills",
        "getNowString",
        "getNowDate",
        "millis2String",
        "string2Millis",
        "date2String",
        "string2Date",
        "isToday",
        "getFriendlyTimeSpanByNow",
    },
    "com/lzq/dawn/util/execution/thread/ThreadUtils": {
        "isMainThread",
        "runOnUiThread",
        "runOnUiThreadDelayed",
        "executeByIo",
        "executeByCpu",
        "cancel",
    },
    "com/lzq/dawn/util/components/acivity/ActivityUtils": {
        "isActivityAlive",
        "getActivityList",
        "getTopActivity",
        "finishActivity",
        "finishAllActivities",
        "startActivity",
    },
    "com/lzq/dawn/util/app/AppUtils": {
        "getAppPackageName",
        "getAppVersionName",
        "getAppVersionCode",
        "isAppDebug",
        "isAppForeground",
        "getAppName",
    },
    "com/lzq/dawn/util/app/AndroidVersion": {
        "isAndroid10",
        "isAndroid11",
        "isAndroid12",
        "isAndroid13",
        "isAndroid14",
    },
    "com/lzq/dawn/util/size/SizeUtils": {"dp2px", "px2dp", "sp2px", "px2sp"},
    "com/lzq/dawn/util/string/StringUtils": {
        "isEmpty",
        "isTrimEmpty",
        "isSpace",
        "null2Length0",
        "equalsIgnoreCase",
        "format",
    },
    "com/lzq/dawn/util/notification/NotificationUtils": {
        "notify",
        "cancel",
        "cancelAll",
        "areNotificationsEnabled",
    },
    "com/lzq/dawn/util/notification/ChannelConfig": {
        "DEFAULT_CHANNEL_CONFIG",
        "setName",
        "setDescription",
        "setImportance",
    },
    "com/lzq/dawn/view/ShapeLoadingDialog": {"show", "getBuilder"},
    "com/lzq/dawn/view/ShapeLoadingDialog$Builder": {
        "loadText",
        "cancelable",
        "canceledOnTouchOutside",
        "build",
        "setContentTxt",
    },
    "com/lzq/dawn/DawnBridge": {"init", "getApp", "isDebug"},
}

# L3 边缘级（生成类、内部暴露类与低频/遗留工具）整类归入清单
L3_FULL_TOP: set[str] = {
    "com/lzq/dawn/MainKt",
    "com/lzq/dawn/DawnDsl",
    "com/lzq/dawn/databinding/DawnLayoutDialogBinding",
    "com/lzq/dawn/databinding/DawnLoadViewBinding",
    "com/lzq/dawn/util/init/DawnFileProvider",
    "com/lzq/dawn/util/log/TagHead",
    "com/lzq/dawn/util/log/LogClass",
    "com/lzq/dawn/util/log/LogFormatter",
    "com/lzq/dawn/view/LoadingView",
    "com/lzq/dawn/util/components/acivity/ActivityLifecycleImpl",
    "com/lzq/dawn/util/network/NetworkChangedReceiver",
    "com/lzq/dawn/util/network/WifiScanResults",
    "com/lzq/dawn/util/execution/thread/LinkedBlockingQueue4Util",
    "com/lzq/dawn/util/execution/thread/ThreadPoolExecutor4Util",
    "com/lzq/dawn/util/execution/thread/UtilsThreadFactory",
    "com/lzq/dawn/util/execution/thread/Task",
    "com/lzq/dawn/util/execution/thread/SimpleTask",
    "com/lzq/dawn/util/execution/shell/ShellUtils",
    "com/lzq/dawn/util/execution/shell/CommandResult",
    "com/lzq/dawn/util/reflect/ReflectUtils",
    "com/lzq/dawn/util/reflect/ReflectException",
    "com/lzq/dawn/util/device/PhoneUtils",
    "com/lzq/dawn/util/file/SDCardInfo",
    "com/lzq/dawn/util/file/OnProgressUpdateListener",
    "com/lzq/dawn/util/file/OnReplaceListener",
}

LEGACY_CANDIDATE_NOTE = "不推荐/仅内部或生成，已列入 2.0 清理候选池"

L3_CANDIDATE_TOP_NOTES: dict[str, str] = {
    "com/lzq/dawn/MainKt": LEGACY_CANDIDATE_NOTE,
    "com/lzq/dawn/DawnDsl": LEGACY_CANDIDATE_NOTE,
    "com/lzq/dawn/databinding/DawnLayoutDialogBinding": LEGACY_CANDIDATE_NOTE,
    "com/lzq/dawn/databinding/DawnLoadViewBinding": LEGACY_CANDIDATE_NOTE,
    "com/lzq/dawn/util/init/DawnFileProvider": LEGACY_CANDIDATE_NOTE,
    "com/lzq/dawn/util/log/TagHead": LEGACY_CANDIDATE_NOTE,
    "com/lzq/dawn/view/LoadingView": LEGACY_CANDIDATE_NOTE,
    "com/lzq/dawn/util/components/acivity/ActivityLifecycleImpl": LEGACY_CANDIDATE_NOTE,
    "com/lzq/dawn/util/network/NetworkChangedReceiver": LEGACY_CANDIDATE_NOTE,
    "com/lzq/dawn/util/network/WifiScanResults": LEGACY_CANDIDATE_NOTE,
    "com/lzq/dawn/util/execution/thread/LinkedBlockingQueue4Util": LEGACY_CANDIDATE_NOTE,
    "com/lzq/dawn/util/execution/thread/ThreadPoolExecutor4Util": LEGACY_CANDIDATE_NOTE,
    "com/lzq/dawn/util/execution/thread/UtilsThreadFactory": LEGACY_CANDIDATE_NOTE,
}

DOMAIN_ORDER = [
    "1. 初始化与多模块生命周期",
    "2. 网络与响应信封",
    "3. 流式网络（SSE/WebSocket）",
    "4. Room 持久化",
    "5. 页面状态与任务策略",
    "6. 页面基类与 MVVM/MVI",
    "7. 高频工具集",
]


def domain_of(top_type: str) -> str:
    """将顶层公开类型映射为 7 个功能域之一。"""
    if top_type.startswith("com/lzq/dawn/base/app") or top_type in {
        "com/lzq/dawn/DuskMVX",
        "com/lzq/dawn/Core",
        "com/lzq/dawn/CoreConfiguration",
        "com/lzq/dawn/Logging",
        "com/lzq/dawn/LoggingConfiguration",
        "com/lzq/dawn/DawnConfiguration",
        "com/lzq/dawn/DawnInitializationResult",
        "com/lzq/dawn/DawnInitializationSnapshot",
        "com/lzq/dawn/DawnInitializationSource",
        "com/lzq/dawn/DawnPluginKey",
        "com/lzq/dawn/DawnProcessRole",
        "com/lzq/dawn/DawnBridge",
        "com/lzq/dawn/DawnApplication",
        "com/lzq/dawn/DawnConstants",
        "com/lzq/dawn/DawnDsl",
        "com/lzq/dawn/MainKt",
    }:
        return "1. 初始化与多模块生命周期"
    if top_type.startswith("com/lzq/dawn/network"):
        return "2. 网络与响应信封"
    if top_type.startswith("com/lzq/dawn/sseClient") or top_type.startswith("com/lzq/dawn/webSocket"):
        return "3. 流式网络（SSE/WebSocket）"
    if top_type.startswith("com/lzq/dawn/room"):
        return "4. Room 持久化"
    if top_type.startswith("com/lzq/dawn/page"):
        return "5. 页面状态与任务策略"
    if (
        top_type.startswith("com/lzq/dawn/base/")
        or top_type.startswith("com/lzq/dawn/mvvm")
        or top_type.startswith("com/lzq/dawn/mvi")
        or top_type.startswith("com/lzq/dawn/tools/extensions")
        or top_type.startswith("com/lzq/dawn/databinding")
        or top_type.startswith("com/lzq/dawn/view/")
    ):
        return "6. 页面基类与 MVVM/MVI"
    return "7. 高频工具集"


def classify_member(fqn: str, top_type: str, member_name: str) -> tuple[str, str]:
    """判定公开成员的分级（L1/L2/L3）与备注说明。"""
    if top_type in L1_FULL_TOP:
        return "L1", ""
    if fqn in L1_MEMBERS and member_name in L1_MEMBERS[fqn]:
        return "L1", ""
    if top_type in L3_FULL_TOP:
        return "L3", L3_CANDIDATE_TOP_NOTES.get(top_type, "")

    if top_type == "com/lzq/dawn/DawnBridge":
        if fqn != "com/lzq/dawn/DawnBridge":
            if fqn.endswith(("$Consumer", "$Supplier", "$Func1", "$Task")):
                return "L2", ""
            return "L3", LEGACY_CANDIDATE_NOTE
        if member_name in {"runOnUiThread", "runOnUiThreadDelayed", "doAsync", "isAppDebug", "isAppForeground", "isMainProcess", "getTopActivity"}:
            return "L2", ""
        return "L3", "DawnBridge 余量转发成员"

    if top_type == "com/lzq/dawn/DawnConstants":
        if "MemoryConstants" in fqn:
            return "L2", ""
        if member_name.startswith("HTTP_"):
            return "L3", "标准 HTTP 状态码常量"
        return "L2", ""

    if fqn == "com/lzq/dawn/util/encrypt/EncryptUtils":
        if any(token in member_name for token in ("SHA256", "SHA512", "AES", "RSA")):
            return "L2", ""
        return "L3", LEGACY_CANDIDATE_NOTE

    if fqn == "com/lzq/dawn/util/app/AndroidVersion":
        if any(token in member_name for token in ("ANDROID_10", "ANDROID_11", "ANDROID_12", "ANDROID_13", "ANDROID_14")):
            return "L2", ""
        return "L3", LEGACY_CANDIDATE_NOTE

    if fqn == "com/lzq/dawn/util/file/PathUtils":
        if "ExternalApp" in member_name or "InternalApp" in member_name or "ExternalFirst" in member_name:
            return "L2", ""
        return "L3", ""

    if fqn == "com/lzq/dawn/util/log/LogUtils$Config":
        if member_name in {
            "setBorderSwitch",
            "setConsoleFilter",
            "setFileFilter",
            "setSaveDays",
            "setStackDeep",
            "setFileExtension",
            "getDir",
            "getGlobalTag",
            "getSaveDays",
        }:
            return "L2", ""
        return "L3", ""

    if fqn == "com/lzq/dawn/util/execution/thread/ThreadUtils":
        if any(member_name.startswith(prefix) for prefix in ("executeBySingle", "executeByFixed", "executeByCached", "getIoPool", "getCpuPool", "getSinglePool", "TYPE_")):
            return "L2", ""
        return "L3", ""

    if fqn == "com/lzq/dawn/util/time/TimeUtils":
        if any(token in member_name for token in ("Zodiac", "Week", "CalendarField", "isAm", "isPm", "isLeapYear", "UsingNetwork")):
            return "L3", ""
        return "L2", ""

    if fqn == "com/lzq/dawn/util/time/TimeUtils$TimeThreadLocal":
        return "L3", LEGACY_CANDIDATE_NOTE

    if fqn == "com/lzq/dawn/util/components/acivity/ActivityUtils":
        if member_name in {
            "finishOtherActivities",
            "finishAllActivitiesExceptNewest",
            "finishToActivity",
            "isActivityExistsInStack",
            "getActivityByContext",
            "addActivityLifecycleCallbacks",
            "removeActivityLifecycleCallbacks",
            "startHomeActivity",
        }:
            return "L2", ""
        return "L3", ""

    if fqn == "com/lzq/dawn/util/app/AppUtils":
        if member_name in {
            "isAppInstalled",
            "getAppInfo",
            "launchAppDetailsSettings",
            "launchApp",
            "relaunchApp",
            "getAppSignaturesSHA256",
            "isFirstTimeInstall",
        }:
            return "L2", ""
        return "L3", ""

    if fqn == "com/lzq/dawn/util/network/NetworkUtils":
        if member_name in {
            "isAvailable",
            "isAvailableAsync",
            "isWifiAvailable",
            "is4G",
            "is5G",
            "isUsingVPN",
            "isBehindProxy",
            "getIPAddress",
            "openWirelessSettings",
        }:
            return "L2", ""
        return "L3", ""

    if fqn == "com/lzq/dawn/util/image/ImageUtils":
        if member_name in {
            "toGray",
            "toRound",
            "toRoundCorner",
            "scale",
            "clip",
            "rotate",
            "compressByQuality",
            "compressBySampleSize",
            "bitmap2Bytes",
            "bytes2Bitmap",
            "drawable2Bitmap",
            "bitmap2Drawable",
            "save",
            "getBitmap",
            "getImageType",
            "isImage",
        }:
            return "L2", ""
        return "L3", ""

    if fqn == "com/lzq/dawn/util/file/FileUtils":
        if member_name in {
            "getFileByPath",
            "isDir",
            "isFile",
            "getFileName",
            "getFileNameNoExtension",
            "getFileExtension",
            "getDirName",
            "getFileMD5ToString",
            "getFsAvailableSize",
            "getFsTotalSize",
            "listFilesInDirWithFilter",
            "deleteFilesInDir",
            "createFileByDeleteOldFile",
            "getFileLastModified",
        }:
            return "L2", ""
        return "L3", ""

    if fqn == "com/lzq/dawn/util/convert/ConvertUtils":
        if member_name in {
            "bytes2HexString",
            "hexString2Bytes",
            "bytes2String",
            "string2Bytes",
            "byte2FitMemorySize",
            "memorySize2Byte",
            "millis2FitTimeSpan",
            "timeSpan2Millis",
            "dp2px",
            "px2dp",
            "sp2px",
            "px2sp",
            "inputStream2Bytes",
            "inputStream2String",
            "string2InputStream",
        }:
            return "L2", ""
        return "L3", ""

    if fqn == "com/lzq/dawn/util/regex/RegexConstants":
        return "L3", ""

    if fqn == "com/lzq/dawn/util/regex/RegexUtils":
        if member_name in {
            "isEmail",
            "isMobileExact",
            "isMobileSimple",
            "isURL",
            "isIP",
            "isIDCard18Exact",
            "isMatch",
            "getMatches",
            "getReplaceAll",
        }:
            return "L2", ""
        return "L3", ""

    if fqn == "com/lzq/dawn/util/device/RomUtils":
        if member_name in {"getRomInfo", "isHuawei", "isXiaomi", "isOppo", "isVivo", "isSamsung", "isGoogle"}:
            return "L2", ""
        return "L3", ""

    if fqn == "com/lzq/dawn/view/ShapeLoadingDialog$Builder":
        return "L3", ""

    if fqn in ("com/lzq/dawn/room/DawnRoomBuilder", "com/lzq/dawn/room/DatabaseConfig"):
        return "L2", ""

    return "L2", ""


def parse_dawn_api(api_path: Path) -> tuple[list[dict[str, Any]], list[dict[str, str]]]:
    """解析 BCV .api 文件，返回去重后的有效成员列表与无成员顶层类型列表。"""
    lines = api_path.read_text(encoding="utf-8").splitlines()
    blocks: list[dict[str, Any]] = []
    current: dict[str, Any] | None = None

    for line_no, raw_line in enumerate(lines, start=1):
        stripped = raw_line.strip()
        if not stripped:
            continue
        if stripped.startswith("public ") and stripped.endswith("{"):
            match = re.search(r"\b(com/lzq/dawn(?:/[^\s]+)?)\b", stripped)
            if not match:
                continue
            current = {"fqn": match.group(1), "header": stripped, "line": line_no, "members": []}
            blocks.append(current)
        elif stripped == "}":
            current = None
        elif current is not None:
            current["members"].append((line_no, stripped))

    seen: set[tuple[str, str]] = set()
    effective_members: list[dict[str, Any]] = []
    top_types: set[str] = set()
    tops_with_members: set[str] = set()

    for block in blocks:
        fqn = block["fqn"]
        top_type = fqn.split("$")[0]
        if fqn.endswith("$DefaultImpls"):
            continue
        top_types.add(top_type)
        for _, member_line in block["members"]:
            if " synthetic " in member_line or "$default" in member_line or "DefaultConstructorMarker" in member_line:
                continue
            match = re.search(r"\b(fun|field)\s+([^\s(]+)", member_line)
            if not match:
                continue
            kind, name = match.group(1), match.group(2)
            # 过滤模块 internal 修饰的字节码名称（例如 init$dawn）
            if "$" in name:
                continue
            if kind == "field" and name in ("INSTANCE", "Companion"):
                continue
            if name in EXCLUDED_STANDARD_MEMBERS or re.match(r"component\d+$", name):
                continue
            key = (fqn, name)
            if key in seen:
                continue
            seen.add(key)
            tops_with_members.add(top_type)
            tier, note = classify_member(fqn, top_type, name)
            effective_members.append(
                {
                    "fqn": fqn,
                    "top_type": top_type,
                    "member": name,
                    "kind": kind,
                    "tier": tier,
                    "domain": domain_of(top_type),
                    "covered": False,
                    "matched_files": [],
                    "note": note,
                }
            )

    zero_member_types: list[dict[str, str]] = []
    for top_type in sorted(top_types - tops_with_members):
        if top_type in L1_FULL_TOP:
            tier = "L1"
            note = ""
        elif top_type in L3_FULL_TOP:
            tier = "L3"
            note = L3_CANDIDATE_TOP_NOTES.get(top_type, "")
        else:
            tier = "L2"
            note = ""
        zero_member_types.append(
            {
                "top_type": top_type,
                "tier": tier,
                "domain": domain_of(top_type),
                "note": note,
            }
        )

    return effective_members, zero_member_types


def normalize_member_names(member_name: str) -> set[str]:
    """生成成员匹配的候选名称集合（兼容 Kotlin 属性 getter/setter 与大写常量名）。"""
    candidates = {member_name}
    for prefix in ("get", "set"):
        if member_name.startswith(prefix) and len(member_name) > 3:
            suffix = member_name[3:]
            if suffix[0].isupper():
                candidates.add(suffix)
                candidates.add(suffix[0].lower() + suffix[1:])
    return candidates


def strip_comments_and_strings(source: str) -> str:
    """剥离 Kotlin/Java 源码中的注释与字符串字面量，保留字符串模板 ${...} 内部真实代码。"""
    out: list[str] = []
    n = len(source)
    i = 0
    state = "CODE"
    # 记录处于普通字符串模板表达式内的花括号栈
    template_brace_stack: list[int] = []

    while i < n:
        ch = source[i]
        nxt = source[i + 1] if i + 1 < n else ""

        if state == "CODE":
            if ch == "/" and nxt == "/":
                state = "LINE_COMMENT"
                out.append("  ")
                i += 2
                continue
            if ch == "/" and nxt == "*":
                state = "BLOCK_COMMENT"
                out.append("  ")
                i += 2
                continue
            if source.startswith('"""', i):
                state = "RAW_STRING"
                out.append(" ")
                i += 3
                continue
            if ch == '"':
                state = "STRING"
                out.append(" ")
                i += 1
                continue
            if ch == "'":
                state = "CHAR"
                out.append(" ")
                i += 1
                continue
            if ch == "{":
                if template_brace_stack:
                    template_brace_stack[-1] += 1
                out.append(ch)
                i += 1
                continue
            if ch == "}" and template_brace_stack:
                if template_brace_stack[-1] == 0:
                    template_brace_stack.pop()
                    state = "STRING"
                    out.append(" ")
                    i += 1
                    continue
                template_brace_stack[-1] -= 1
                out.append(ch)
                i += 1
                continue
            out.append(ch)
            i += 1
        elif state == "LINE_COMMENT":
            if ch == "\n":
                state = "CODE"
                out.append("\n")
            else:
                out.append(" ")
            i += 1
        elif state == "BLOCK_COMMENT":
            if ch == "*" and nxt == "/":
                state = "CODE"
                out.append("  ")
                i += 2
            else:
                out.append("\n" if ch == "\n" else " ")
                i += 1
        elif state == "CHAR":
            if ch == "\\":
                out.append("  ")
                i += 2
                continue
            if ch == "'" or ch == "\n":
                state = "CODE"
                out.append("\n" if ch == "\n" else " ")
            else:
                out.append(" ")
            i += 1
        elif state == "STRING":
            if ch == "\\":
                out.append("  ")
                i += 2
                continue
            if ch == "$" and nxt == "{":
                template_brace_stack.append(0)
                state = "CODE"
                out.append(" ")
                i += 2
                continue
            if ch == '"':
                state = "CODE"
            out.append("\n" if ch == "\n" else " ")
            i += 1
        elif state == "RAW_STRING":
            if source.startswith('"""', i):
                state = "CODE"
                out.append(" ")
                i += 3
                continue
            if ch == "$" and nxt == "{":
                # 多行字符串内的模板保留表达式片段，出括号时切回 CODE 即可（常见为纯代码扫描）
                out.append(" ")
                i += 2
                continue
            out.append("\n" if ch == "\n" else " ")
            i += 1

    return "".join(out)


IDENT_RE = re.compile(r"\b[A-Za-z_][A-Za-z0-9_]*\b")


@dataclass
class ScannedFile:
    """单个源码文件的词法预处理快照。"""

    rel_path: str
    is_test: bool
    stripped_code: str
    tokens: set[str]
    imports: list[str]


def scan_source_files(root: Path, examples_dir: Path) -> list[ScannedFile]:
    """扫描示例目录下全部 .kt 与 .java 文件并去噪分词。"""
    scanned: list[ScannedFile] = []
    if not examples_dir.exists():
        return scanned

    for path in sorted(examples_dir.rglob("*")):
        if not path.is_file() or path.suffix not in (".kt", ".java"):
            continue
        rel = path.relative_to(root).as_posix() if path.is_relative_to(root) else path.as_posix()
        parts = set(path.relative_to(examples_dir).parts)
        if parts & EXCLUDED_SCAN_DIRS:
            continue
        raw = path.read_text(encoding="utf-8", errors="ignore")
        stripped = strip_comments_and_strings(raw)
        imports = re.findall(r"^\s*import\s+([^\s;]+)", stripped, flags=re.MULTILINE)
        tokens = set(IDENT_RE.findall(stripped))
        is_test = ("/src/test/" in rel) or ("/src/androidTest/" in rel)
        scanned.append(
            ScannedFile(
                rel_path=rel,
                is_test=is_test,
                stripped_code=stripped,
                tokens=tokens,
                imports=imports,
            )
        )
    return scanned


def scan_doc_files(root: Path, docs_dir: Path) -> list[ScannedFile]:
    """扫描 README 与 docs 下 Markdown 文档做辅助对照统计。"""
    scanned: list[ScannedFile] = []
    candidates: list[Path] = []
    readme = root / "README.md"
    if readme.is_file():
        candidates.append(readme)
    if docs_dir.exists():
        candidates.extend(sorted(docs_dir.rglob("*.md")))
    for path in candidates:
        rel = path.relative_to(root).as_posix() if path.is_relative_to(root) else path.as_posix()
        text = path.read_text(encoding="utf-8", errors="ignore")
        tokens = set(IDENT_RE.findall(text))
        imports = re.findall(r"^\s*import\s+([^\s;]+)", text, flags=re.MULTILINE)
        scanned.append(
            ScannedFile(
                rel_path=rel,
                is_test=False,
                stripped_code=text,
                tokens=tokens,
                imports=imports,
            )
        )
    return scanned


def file_matches_type(sf: ScannedFile, fqn: str) -> bool:
    """判断文件代码区是否引用了目标公开类型或其所属文件门面。"""
    top = fqn.split("$")[0]
    top_simple = top.split("/")[-1]
    sub_simple = fqn.split("$")[-1] if "$" in fqn else top_simple
    pkg_dot = ".".join(top.split("/")[:-1])

    if top_simple in sf.tokens or sub_simple in sf.tokens:
        return True
    # Kotlin *Kt 文件门面与扩展函数通过包 import 引入调用，不一定写出 *Kt 类名
    if top_simple.endswith("Kt"):
        return any(imp == pkg_dot + ".*" or imp.startswith(pkg_dot + ".") for imp in sf.imports)
    return False


def match_member_in_files(entry: dict[str, Any], files: list[ScannedFile]) -> list[str]:
    """统计公开成员在源码文件列表中的真实共现命中文路径。"""
    fqn = entry["fqn"]
    member = entry["member"]
    candidates = normalize_member_names(member)
    matched: list[str] = []
    for sf in files:
        if file_matches_type(sf, fqn) and (candidates & sf.tokens):
            matched.append(sf.rel_path)
    return matched


def match_inline_in_files(entry: dict[str, Any], files: list[ScannedFile]) -> list[str]:
    """统计 6 项 Kotlin inline reified 公开入口的真实调用命中。"""
    fqn = entry["fqn"]
    member = entry["member"]
    matched: list[str] = []

    for sf in files:
        code = sf.stripped_code
        if fqn == "com/lzq/dawn/room/DawnRoom":
            if member == "register" and re.search(r"\bDawnRoom\s*\.\s*register\b", code):
                matched.append(sf.rel_path)
            elif member == "get(name)" and re.search(r"\bDawnRoom\s*\.\s*get\s*(?:<[^>]+>)?\s*\([^)]+\)", code):
                matched.append(sf.rel_path)
            elif member == "get()" and re.search(r"\bDawnRoom\s*\.\s*get\s*(?:<[^>]+>)?\s*\(\s*\)", code):
                matched.append(sf.rel_path)
            elif member == "prewarm" and re.search(r"\bDawnRoom\s*\.\s*prewarm\b", code):
                matched.append(sf.rel_path)
        elif fqn == "com/lzq/dawn/room/DawnRoomDatabase" and member == "inTransaction":
            if "inTransaction" in sf.tokens and (
                "DawnRoomDatabase" in sf.tokens or any("com.lzq.dawn.room" in imp for imp in sf.imports)
            ):
                matched.append(sf.rel_path)
        elif fqn == "com/lzq/dawn/tools/extensions/ActivityExtKt" and member == "viewModel":
            if re.search(r"\bviewModel\s*(?:<[^>]+>)?\s*\(", code) and any(
                "com.lzq.dawn.tools.extensions" in imp for imp in sf.imports
            ):
                matched.append(sf.rel_path)
    return matched


def build_tiers_payload(api_path: Path, baseline_commit: str = "e88595b") -> dict[str, Any]:
    """构建符合 D1 结构的分级清单 JSON 负载。"""
    members, zero_member_types = parse_dawn_api(api_path)
    inline_items = [dict(item, covered=False, matched_files=[]) for item in INLINE_REIFIED_ENTRIES]
    return {
        "schema_version": 1,
        "internal_only": True,
        "delivery_policy": "内部维护文件，不随仓库或产物交付",
        "baseline_commit": baseline_commit,
        "api_file": api_path.as_posix(),
        "total_effective_members": len(members),
        "inline_reified_count": len(inline_items),
        "members": members,
        "inline_reified": inline_items,
        "zero_member_types": zero_member_types,
    }


def evaluate_coverage(
    payload: dict[str, Any],
    example_files: list[ScannedFile],
    doc_files: list[ScannedFile],
) -> dict[str, Any]:
    """计算各级、各域以及 inline reified 的覆盖率详细统计。"""
    members = payload["members"]
    inline_items = payload.get("inline_reified", [])

    tier_stats = {
        tier: {"total": 0, "example_hit": 0, "main_hit": 0, "doc_hit": 0, "union_hit": 0}
        for tier in ("L1", "L2", "L3")
    }
    domain_stats = {
        dom: {"total": 0, "example_hit": 0, "l1_total": 0, "l1_hit": 0}
        for dom in DOMAIN_ORDER
    }
    main_files = [sf for sf in example_files if not sf.is_test]
    uncovered_by_tier: dict[str, list[str]] = defaultdict(list)

    for item in members:
        tier = item["tier"]
        dom = item["domain"]
        if dom not in domain_stats:
            domain_stats[dom] = {"total": 0, "example_hit": 0, "l1_total": 0, "l1_hit": 0}

        ex_hits = match_member_in_files(item, example_files)
        main_hits = [p for p in ex_hits if p in {mf.rel_path for mf in main_files}]
        doc_hits = match_member_in_files(item, doc_files)

        item["covered"] = bool(ex_hits)
        item["matched_files"] = ex_hits

        tier_stats[tier]["total"] += 1
        domain_stats[dom]["total"] += 1
        if tier == "L1":
            domain_stats[dom]["l1_total"] += 1

        if ex_hits:
            tier_stats[tier]["example_hit"] += 1
            domain_stats[dom]["example_hit"] += 1
            if tier == "L1":
                domain_stats[dom]["l1_hit"] += 1
        else:
            uncovered_by_tier[tier].append(f"{item['fqn']}#{item['member']} [{dom}]")

        if main_hits:
            tier_stats[tier]["main_hit"] += 1
        if doc_hits:
            tier_stats[tier]["doc_hit"] += 1
        if ex_hits or doc_hits:
            tier_stats[tier]["union_hit"] += 1

    inline_hit = 0
    for item in inline_items:
        hits = match_inline_in_files(item, example_files)
        item["covered"] = bool(hits)
        item["matched_files"] = hits
        if hits:
            inline_hit += 1
        else:
            uncovered_by_tier["L1_inline"].append(f"{item['fqn']}#{item['member']}")

    total = len(members)
    ex_total = sum(v["example_hit"] for v in tier_stats.values())
    main_total = sum(v["main_hit"] for v in tier_stats.values())
    doc_total = sum(v["doc_hit"] for v in tier_stats.values())
    union_total = sum(v["union_hit"] for v in tier_stats.values())

    l1_total = tier_stats["L1"]["total"]
    l1_rate = (tier_stats["L1"]["example_hit"] / l1_total) if l1_total else 1.0
    total_rate = (ex_total / total) if total else 0.0
    inline_total = len(inline_items)
    inline_rate = (inline_hit / inline_total) if inline_total else 1.0

    return {
        "total_members": total,
        "example_hit": ex_total,
        "example_rate": total_rate,
        "main_hit": main_total,
        "main_rate": (main_total / total) if total else 0.0,
        "doc_hit": doc_total,
        "doc_rate": (doc_total / total) if total else 0.0,
        "union_hit": union_total,
        "union_rate": (union_total / total) if total else 0.0,
        "l1_rate": l1_rate,
        "inline_total": inline_total,
        "inline_hit": inline_hit,
        "inline_rate": inline_rate,
        "tiers": tier_stats,
        "domains": domain_stats,
        "uncovered": dict(uncovered_by_tier),
    }


def format_report(summary: dict[str, Any], show_uncovered: bool = False) -> str:
    """格式化终端可读的覆盖率汇总与分域表。"""
    lines: list[str] = []
    tot = summary["total_members"]
    ex_h = summary["example_hit"]
    mn_h = summary["main_hit"]
    dc_h = summary["doc_hit"]
    un_h = summary["union_hit"]

    lines.append("=== DuskMVX 公开 API 示例/文档覆盖率报告 ===")
    lines.append(f"有效公开成员分母：{tot}（另单列 Kotlin inline reified：{summary['inline_hit']}/{summary['inline_total']}）")
    lines.append(
        f"可执行示例总覆盖（main+test+androidTest）：{ex_h}/{tot} ({summary['example_rate']*100:.2f}%)"
    )
    lines.append(f"仅主源码覆盖（src/main）：{mn_h}/{tot} ({summary['main_rate']*100:.2f}%)")
    lines.append(f"文档覆盖（README+docs）：{dc_h}/{tot} ({summary['doc_rate']*100:.2f}%)")
    lines.append(f"示例∪文档并集覆盖：{un_h}/{tot} ({summary['union_rate']*100:.2f}%)")
    lines.append("")
    lines.append("按分级统计：")
    for tier in ("L1", "L2", "L3"):
        d = summary["tiers"][tier]
        t = d["total"]
        rate = (d["example_hit"] / t * 100) if t else 0.0
        urate = (d["union_hit"] / t * 100) if t else 0.0
        lines.append(
            f"  {tier}: 示例={d['example_hit']:3d}/{t:3d} ({rate:6.2f}%)  "
            f"主源码={d['main_hit']:3d}  文档={d['doc_hit']:3d}  并集={d['union_hit']:3d} ({urate:6.2f}%)"
        )

    lines.append("")
    lines.append("按 7 大功能域统计：")
    for dom, d in summary["domains"].items():
        t = d["total"]
        rate = (d["example_hit"] / t * 100) if t else 0.0
        l1_t = d["l1_total"]
        l1_rate = (d["l1_hit"] / l1_t * 100) if l1_t else 100.0
        lines.append(
            f"  {dom:26s} 总={d['example_hit']:3d}/{t:3d} ({rate:6.2f}%)  "
            f"L1={d['l1_hit']:3d}/{l1_t:3d} ({l1_rate:6.2f}%)"
        )

    if show_uncovered:
        lines.append("")
        lines.append("未覆盖清单：")
        for key in ("L1", "L1_inline", "L2", "L3"):
            items = summary["uncovered"].get(key, [])
            lines.append(f"  [{key}] 未覆盖 {len(items)} 项:")
            for item in items:
                lines.append(f"    - {item}")

    return "\n".join(lines)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="DuskMVX 公开 API 分级生成与覆盖率统计")
    parser.add_argument("--root", type=Path, default=Path(__file__).resolve().parents[1], help="仓库根目录")
    parser.add_argument("--api", type=Path, default=None, help="dawn.api 路径（默认 <root>/dawn/api/dawn.api）")
    parser.add_argument("--tiers", type=Path, default=None, help="外部传入分级清单 JSON 路径")
    parser.add_argument("--examples-dir", type=Path, default=None, help="扫描示例根目录（默认 <root>/examples）")
    parser.add_argument("--docs-dir", type=Path, default=None, help="扫描文档目录（默认 <root>/docs）")
    parser.add_argument("--generate-tiers", type=Path, default=None, help="生成分级清单 JSON 到指定路径")
    parser.add_argument("--update-tiers", action="store_true", help="将最新覆盖结果写回 --tiers 文件")
    parser.add_argument("--min-l1", type=float, default=None, help="L1 最低覆盖率阈值（0.0~1.0）")
    parser.add_argument("--min-total", type=float, default=None, help="总示例覆盖率最低阈值（0.0~1.0）")
    parser.add_argument("--show-uncovered", action="store_true", help="输出未覆盖成员清单")
    parser.add_argument("--json-out", type=Path, default=None, help="输出结构化统计结果到 JSON 文件")

    args = parser.parse_args(argv)
    root = args.root.resolve()
    api_path = (args.api or (root / "dawn/api/dawn.api")).resolve()
    examples_dir = (args.examples_dir or (root / "examples")).resolve()
    docs_dir = (args.docs_dir or (root / "docs")).resolve()

    if args.generate_tiers is not None:
        payload = build_tiers_payload(api_path)
    elif args.tiers is not None:
        tiers_path = args.tiers if args.tiers.is_absolute() else (root / args.tiers)
        payload = json.loads(tiers_path.read_text(encoding="utf-8"))
    else:
        payload = build_tiers_payload(api_path)

    example_files = scan_source_files(root, examples_dir)
    doc_files = scan_doc_files(root, docs_dir)
    summary = evaluate_coverage(payload, example_files, doc_files)

    if args.generate_tiers is not None:
        out_path = args.generate_tiers if args.generate_tiers.is_absolute() else (root / args.generate_tiers)
        out_path.parent.mkdir(parents=True, exist_ok=True)
        out_path.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    elif args.update_tiers and args.tiers is not None:
        tiers_path = args.tiers if args.tiers.is_absolute() else (root / args.tiers)
        tiers_path.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    if args.json_out is not None:
        json_out = args.json_out if args.json_out.is_absolute() else (root / args.json_out)
        json_out.parent.mkdir(parents=True, exist_ok=True)
        json_out.write_text(json.dumps(summary, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    print(format_report(summary, show_uncovered=args.show_uncovered))

    exit_code = 0
    if args.min_l1 is not None and summary["l1_rate"] + 1e-9 < args.min_l1:
        print(
            f"门禁失败：L1 示例覆盖率 {summary['l1_rate']*100:.2f}% 低于要求 {args.min_l1*100:.2f}%",
            file=sys.stderr,
        )
        exit_code = 1
    if args.min_total is not None and summary["example_rate"] + 1e-9 < args.min_total:
        print(
            f"门禁失败：总示例覆盖率 {summary['example_rate']*100:.2f}% 低于要求 {args.min_total*100:.2f}%",
            file=sys.stderr,
        )
        exit_code = 1
    return exit_code


if __name__ == "__main__":
    sys.exit(main())
