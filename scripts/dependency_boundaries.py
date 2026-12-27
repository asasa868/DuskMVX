# @projectName DuskMVX.scripts
# @author Lzq
# @date Created by Lzq on 2026/12/26 19:23
# @version 2.11.3
# @description 按源码集核对两库包依赖与存量反向引用
"""以声明包确定使用方，按实际文件和完整引用限定存量债务。"""
import re


# 允许的方向与实际存在的引用分开维护。主库根负责装配，组件库只消费主库基础能力。
ALLOWED = {
    "root": {"core", "network", "storage", "webview", "work", "navigation", "auth", "media",
             "camera", "telemetry", "push", "debug", "compose", "session"},
    "core": set(),
    "network": {"core"},
    "storage": {"core"},
    "compose": {"core"},
    "webview": {"core"},
    "auth": {"core"},
    "push": {"core"},
    "session": {"core", "storage"},
    "media": {"core", "network", "compose"},
    "camera": {"core", "compose"},
    "telemetry": {"core", "compose"},
    "work": {"core", "network"},
    "navigation": {"core", "compose", "network", "storage", "webview"},
    "debug": {"core", "compose", "network", "storage", "telemetry"},
    "testing": {"core", "navigation", "network", "storage", "webview"},
    "ui.root": {"core", "compose"},
    "ui.token": set(),
    "ui.theme": {"core", "compose", "ui.token"},
    "ui.icon": {"ui.token", "ui.theme"},
    "ui.component": {"core", "compose", "ui.icon", "ui.theme", "ui.token"},
    "ui.widget": {"ui.icon", "ui.theme", "ui.token", "ui.component"},
    "ui.form": {"ui.icon", "ui.theme", "ui.token", "ui.component"},
    "ui.page": {"core", "compose", "ui.component", "ui.form", "ui.widget", "ui.icon", "ui.theme", "ui.token"},
    "ui.preview": {"ui.component", "ui.page", "ui.form", "ui.widget", "ui.icon", "ui.theme", "ui.token"},
}

MAIN = "dusk/src/main/kotlin/com/lzq/dusk/"
DEBUG = "dusk/src/debug/kotlin/com/lzq/dusk/"
UI = "dusk-ui/src/main/kotlin/com/lzq/dusk/ui/"
# 各项仅容许原文件中一次现有引用。清偿后随对应工作包移除，不能扩大到同包或其他变体。
DEBT = {
    # 第五工作包由主库调试观测维护者拆分存储开关和遥测快照。
    DEBUG + "storage/plugin/RuntimeLocalData.kt": {"debug.plugin.DebugRuntime"},
    DEBUG + "telemetry/jank/DebugPerformance.kt": {
        "debug.observe.PerformanceAlertKind", "debug.observe.PerformanceAlertSnapshot",
        "debug.observe.PerformanceBucketSnapshot",
    },
    # 第六工作包由主题维护者下移对比度计算，验证局部主题覆盖后再移除兼容桥。
    UI + "token/DuskGlass.kt": {"ui.theme.duskContrast"},
    UI + "token/DuskTokenSet.kt": {"ui.theme.LocalDuskResolvedTheme", "ui.theme.LocalDuskThemeOptions"},
    # 第五工作包由主库装配维护者逐项复核根门面引用，导入本身不代表运行时调用。
    MAIN + "core/plugin/builtin/LoggingPlugin.kt": {"Dusk"},
    MAIN + "camera/DuskCamera.kt": {"Dusk"},
    MAIN + "camera/capture/CameraXDuskCameraEngine.kt": {"Dusk"},
    MAIN + "camera/plugin/DuskCameraRuntime.kt": {"DuskMVX"},
    MAIN + "compose/activity/DuskComposeActivity.kt": {"Dusk.container"},
    MAIN + "compose/overlay/DuskCrashRecoveryHost.kt": {"Dusk"},
    MAIN + "media/config/DuskMediaRuntime.kt": {"DuskMVX"},
    MAIN + "media/player/DuskPlayer.kt": {"Dusk"},
    MAIN + "work/runtime/DuskWorkRuntime.kt": {"DuskMVX"},
}

# 两库构建脚本只检查导入，这里按相同包前缀补查全限定使用。
GLOBAL = (
    "androidx.appcompat", "androidx.fragment", "com.google.gson", "io.reactivex", "org.greenrobot.eventbus",
    "com.lzq.dawn", "com.google.auto.service", "org.junit", "junit", "kotlinx.coroutines.test", "org.robolectric",
    "okhttp3.mockwebserver", "mockwebserver3", "androidx.compose.ui.test", "androidx.test", "com.example.duskmvx",
)
UI_LIBRARIES = ("androidx.media3", "androidx.camera", "androidx.compose.material.icons", "com.google.android.material",
                "firebase", "jpush", "umeng", "sensorsdata", "bugly", "mmkv", "coil", "glide")
DATABASE = ("androidx.room", "androidx.datastore")
CLIENT = ("okhttp3", "retrofit2")
BROWSER = ("android.webkit", "androidx.webkit", "androidx.browser")
RESTRICTED = {
    "core": CLIENT + DATABASE + ("androidx.compose", "androidx.work", "android.webkit", "androidx.webkit"),
    "network": DATABASE + BROWSER + ("androidx.compose",),
    "storage": CLIENT + BROWSER + ("androidx.compose",),
    "compose": CLIENT + DATABASE + BROWSER,
    "webview": CLIENT + DATABASE,
    "navigation": CLIENT + DATABASE + ("androidx.work", "androidx.webkit", "androidx.browser"),
    "auth": CLIENT + DATABASE,
    "work": DATABASE + BROWSER + ("androidx.compose", "retrofit2"),
    "media": DATABASE + BROWSER + ("retrofit2", "androidx.work"),
    "camera": CLIENT + DATABASE + BROWSER + ("androidx.work", "androidx.media3"),
    "session": DATABASE + BROWSER + ("retrofit2", "androidx.compose", "androidx.work"),
    "telemetry": CLIENT + DATABASE + ("androidx.work", "androidx.webkit", "androidx.browser"),
    "push": CLIENT + DATABASE + BROWSER + ("androidx.compose", "androidx.work"),
    "debug": DATABASE + ("retrofit2", "androidx.work", "androidx.webkit", "androidx.browser"),
}

PREFIX = "com.lzq.dusk."
NAME = r"[A-Za-z_]\w*(?:\s*\.\s*(?:[A-Za-z_]\w*|\*))+"
PACKAGE = re.compile(r"\bpackage\s+(" + NAME + ")")
REFERENCE = re.compile(r"(?<![\w.])" + NAME)


def layer(symbol):
    """从主库包前缀之后的名称提取层级，区分根门面和能力子包。"""
    ui = symbol == "ui" or symbol.startswith("ui.")
    name = (symbol[3:] if ui else symbol).partition(".")[0]
    return ("ui." if ui else "") + (name if name[:1].islower() else "root")


def violations(relative, code):
    """在已屏蔽注释与字面量的代码中统一核对导入、别名、通配和全限定引用。"""
    code = re.sub(r"`(\w+)`", r"\1", code)
    package = PACKAGE.search(code)
    declared = re.sub(r"\s+", "", package[1]) if package else ""
    is_ui = relative.startswith("dusk-ui/")
    source = layer(declared[len(PREFIX):]) if declared.startswith(PREFIX) else "root"
    if is_ui != source.startswith("ui."):
        yield f"{relative} 声明包与制品不符 {declared}"
    forbidden = GLOBAL + (UI_LIBRARIES if is_ui else RESTRICTED.get(source, ()))
    remaining = set(DEBT.get(relative, ()))
    for match in REFERENCE.finditer(code):
        if package and match.start() == package.start(1):
            continue
        name = re.sub(r"\s+", "", match[0])
        if name.startswith(PREFIX):
            symbol = name[len(PREFIX):]
            target = layer(symbol)
            # 本制品的资源编号由构建生成，不是根门面依赖。
            resources = "ui.R" if is_ui else "R"
            if symbol == resources or symbol.startswith(resources + "."):
                continue
            if target == source or target in ALLOWED.get(source, ()):
                continue
            if symbol in remaining and relative.split("/com/lzq/dusk/")[-1].split("/")[0] == source.split(".")[0]:
                remaining.remove(symbol)
                continue
        else:
            target = next((p for p in forbidden if name == p or name.startswith(p + ".")), None)
            if not target:
                continue
        line = code.count("\n", 0, match.start()) + 1
        yield f"{relative}:{line} {source} → {target} 禁止新增引用 {name}"
