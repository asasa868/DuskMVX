# 设计令牌与双格式导出

**2.11.0（开发中，未发布）**。Kotlin 结构模型是唯一手工维护来源；运行主题、组件、预览和导出共用解析链。入口分别位于 `com.lzq.dusk.ui.theme`、`com.lzq.dusk.ui.token`、`com.lzq.dusk.ui.theme.export`。运行策略见[主题](theme.md)，固定环境见[预览](preview.md)。

## 字段目录与单位

`DuskSkin(id: String, light: ColorScheme, dark: ColorScheme, tokens: DuskTokenSet = DuskTokenSet.Default)` 保存完整皮肤。`DuskTokenSet` 依次含 `shapes/spacing/density/typography/motion/glass` 六类不可变结构，各自默认 `Default`。`DuskSkins.Neutral` 与旧默认同源，`DuskSkins.brand(id, seed)` 复用种子生成器。旧常量仍表示默认值；组合内读取当前皮肤用 `duskThemeTokens()`。

### 颜色：48 角色

类型为 Compose `Color`，导出叶子为 `color`。下表取自 Neutral 两份 normal golden 的真实值；全部颜色先转 sRGB，再按实际 `Color.toArgb()` 量化成大写 `#RRGGBBAA`，不透明也保留 FF。它与 Kotlin `Color(0xAARRGGBB)` 输入顺序不同；alpha 依据运行颜色量化，不重算源码小数。

| 角色 | Neutral 亮色 | Neutral 暗色 |
| --- | --- | --- |
| `background` | `#F2F2F7FF` | `#000000FF` |
| `error` | `#D92D20FF` | `#FF7A70FF` |
| `errorContainer` | `#FFE1DEFF` | `#8E1B14FF` |
| `inverseOnSurface` | `#F2F2F7FF` | `#1C1C1EFF` |
| `inversePrimary` | `#86BFFFFF` | `#0B6FD2FF` |
| `inverseSurface` | `#2C2C2EFF` | `#F2F2F7FF` |
| `onBackground` | `#1C1C1EFF` | `#F2F2F7FF` |
| `onError` | `#FFFFFFFF` | `#5A1109FF` |
| `onErrorContainer` | `#520A04FF` | `#FFDAD6FF` |
| `onPrimary` | `#FFFFFFFF` | `#003258FF` |
| `onPrimaryContainer` | `#082D55FF` | `#DCEBFFFF` |
| `onPrimaryFixed` | `#082D55FF` | `#082D55FF` |
| `onPrimaryFixedVariant` | `#1D4E82FF` | `#1D4E82FF` |
| `onSecondary` | `#FFFFFFFF` | `#27313DFF` |
| `onSecondaryContainer` | `#20252CFF` | `#E8EBF0FF` |
| `onSecondaryFixed` | `#20252CFF` | `#20252CFF` |
| `onSecondaryFixedVariant` | `#404955FF` | `#404955FF` |
| `onSurface` | `#1C1C1EFF` | `#F2F2F7FF` |
| `onSurfaceVariant` | `#636366FF` | `#C7C7CCFF` |
| `onTertiary` | `#FFFFFFFF` | `#4E2413FF` |
| `onTertiaryContainer` | `#382014FF` | `#FFE6DBFF` |
| `onTertiaryFixed` | `#382014FF` | `#382014FF` |
| `onTertiaryFixedVariant` | `#643E2DFF` | `#643E2DFF` |
| `outline` | `#7C7C82FF` | `#8E8E93FF` |
| `outlineVariant` | `#D1D1D6FF` | `#48484AFF` |
| `primary` | `#0B6FD2FF` | `#7CC0FFFF` |
| `primaryContainer` | `#DCEBFFFF` | `#0B3E66FF` |
| `primaryFixed` | `#DCEBFFFF` | `#DCEBFFFF` |
| `primaryFixedDim` | `#9CCBFFFF` | `#9CCBFFFF` |
| `scrim` | `#000000FF` | `#000000FF` |
| `secondary` | `#5B6675FF` | `#BCC5D2FF` |
| `secondaryContainer` | `#E8EBF0FF` | `#37414DFF` |
| `secondaryFixed` | `#E8EBF0FF` | `#E8EBF0FF` |
| `secondaryFixedDim` | `#C4CCD8FF` | `#C4CCD8FF` |
| `surface` | `#FFFFFFFF` | `#1C1C1EFF` |
| `surfaceBright` | `#FFFFFFFF` | `#3A3A3CFF` |
| `surfaceContainer` | `#F2F2F7FF` | `#1C1C1EFF` |
| `surfaceContainerHigh` | `#E9E9EEFF` | `#2C2C2EFF` |
| `surfaceContainerHighest` | `#DEDEE3FF` | `#3A3A3CFF` |
| `surfaceContainerLow` | `#F8F8FAFF` | `#141416FF` |
| `surfaceContainerLowest` | `#FFFFFFFF` | `#0B0B0CFF` |
| `surfaceDim` | `#D8D8DDFF` | `#000000FF` |
| `surfaceTint` | `#0B6FD2FF` | `#7CC0FFFF` |
| `surfaceVariant` | `#E5E5EAFF` | `#3A3A3CFF` |
| `tertiary` | `#8A5A44FF` | `#F1B69AFF` |
| `tertiaryContainer` | `#FFE6DBFF` | `#653823FF` |
| `tertiaryFixed` | `#FFE6DBFF` | `#FFE6DBFF` |
| `tertiaryFixedDim` | `#EAB8A2FF` | `#EAB8A2FF` |

### 形状、间距与语义尺寸

以下字段类型均为非负有限 `Dp`，导出 `dimension.value` 包含 amount 和 unit=dp。形状只接受固定均匀圆角，不提供任意 Shape、百分比圆角或非均匀几何的推断转换。

| 类型 | 全部字段及默认值（dp） |
| --- | --- |
| `DuskShapeTokens` | `extraSmall=8`、`small=12`、`medium=20`、`large=24`、`extraLarge=32`（5） |
| `DuskSpacingTokens` | `none=0`、`xs=4`、`sm=8`、`md=12`、`lg=16`、`xl=24`、`xxl=32`、`xxxl=48`（8） |
| `DuskDensityTokens` | `compact=32`、`regular=40`、`touch=48`、`row=64`、`page=24`、`panel=20`（6） |

`shapes.material` 映射 Shapes。组件触控下限为 `max(48.dp, touch)`，视觉高度与触控面积分开。`density.page/panel` 是留白语义，不是屏幕 DPI 或缩放倍率。

### 排版：30 角色及继承来源

每个 `DuskTypographyTokens` 角色为 `DuskTextToken`。公开构造器依次为 `fontSize: TextUnit`、`lineHeight: TextUnit`、`fontWeight: Int = 400`、`letterSpacing: TextUnit = 0.sp`、`fontFamily: DuskFontToken = SystemDefault`。字号/行高必须非负有限 sp，字距必须有限 sp（允许负值），字重为 1–1000。`roles` 为不可修改全角色表，`material` 提供实际 Typography。

基础十五项及对应 Emphasized 十五项全部注册。下表为真实默认快照的具体设计值；每行 `sourceRole` 为同名角色，继承字段从锁定 Material3 1.5.0 的 `Typography()` 同名样式补齐，显式值来自 `DuskTypography.material`。运行时保留原始 TextStyle，不把设计补齐值反写覆盖继承态；无继承字段时不生成来源扩展。

| 角色 | 字号 / 行高（sp） | 字重 | 字距（sp） | 继承字段 |
| --- | --- | --- | --- | --- |
| `bodyLarge` | 16 / 26 | 400 | 0.5 | `fontFamily`、`fontWeight`、`letterSpacing` |
| `bodyLargeEmphasized` | 16 / 26 | 400 | 0.5 | `fontFamily`、`fontWeight`、`letterSpacing` |
| `bodyMedium` | 14 / 22 | 400 | 0.2 | `fontFamily`、`fontWeight`、`letterSpacing` |
| `bodyMediumEmphasized` | 14 / 22 | 400 | 0.2 | `fontFamily`、`fontWeight`、`letterSpacing` |
| `bodySmall` | 12 / 18 | 400 | 0.4 | `fontFamily`、`fontWeight`、`letterSpacing` |
| `bodySmallEmphasized` | 12 / 18 | 400 | 0.4 | `fontFamily`、`fontWeight`、`letterSpacing` |
| `displayLarge` | 57 / 64 | 400 | -0.2 | 无 |
| `displayLargeEmphasized` | 57 / 64 | 400 | -0.2 | 无 |
| `displayMedium` | 45 / 52 | 400 | 0 | 无 |
| `displayMediumEmphasized` | 45 / 52 | 400 | 0 | 无 |
| `displaySmall` | 36 / 44 | 600 | -0.6 | `fontFamily` |
| `displaySmallEmphasized` | 36 / 44 | 600 | -0.6 | `fontFamily` |
| `headlineLarge` | 32 / 40 | 600 | -0.4 | `fontFamily` |
| `headlineLargeEmphasized` | 32 / 40 | 600 | -0.4 | `fontFamily` |
| `headlineMedium` | 28 / 36 | 600 | 0 | `fontFamily`、`letterSpacing` |
| `headlineMediumEmphasized` | 28 / 36 | 600 | 0 | `fontFamily`、`letterSpacing` |
| `headlineSmall` | 24 / 32 | 600 | 0 | `fontFamily`、`letterSpacing` |
| `headlineSmallEmphasized` | 24 / 32 | 600 | 0 | `fontFamily`、`letterSpacing` |
| `labelLarge` | 14 / 20 | 600 | 0.1 | `fontFamily`、`letterSpacing` |
| `labelLargeEmphasized` | 14 / 20 | 600 | 0.1 | `fontFamily`、`letterSpacing` |
| `labelMedium` | 12 / 18 | 500 | 0.5 | `fontFamily`、`letterSpacing` |
| `labelMediumEmphasized` | 12 / 18 | 500 | 0.5 | `fontFamily`、`letterSpacing` |
| `labelSmall` | 11 / 16 | 500 | 0.5 | `fontFamily`、`letterSpacing` |
| `labelSmallEmphasized` | 11 / 16 | 500 | 0.5 | `fontFamily`、`letterSpacing` |
| `titleLarge` | 22 / 30 | 600 | 0 | `fontFamily`、`letterSpacing` |
| `titleLargeEmphasized` | 22 / 30 | 600 | 0 | `fontFamily`、`letterSpacing` |
| `titleMedium` | 17 / 26 | 600 | 0.2 | `fontFamily`、`letterSpacing` |
| `titleMediumEmphasized` | 17 / 26 | 600 | 0.2 | `fontFamily`、`letterSpacing` |
| `titleSmall` | 15 / 24 | 600 | 0.1 | `fontFamily`、`letterSpacing` |
| `titleSmallEmphasized` | 15 / 24 | 600 | 0.1 | `fontFamily`、`letterSpacing` |

全部默认角色引用 system-default。`sourceRole/inheritedFields` 是只读来源信息，不是额外可写样式字段；通用 JSON 的 `extensions.dusk.source` 固定包含 `kind="inherited"`、`role`、排序后的 `fields`。默认字距按锁定样式解析，不能把示意的 0sp 套到全部角色。

### 字体声明

`DuskFontToken.SystemDefault` 在运行侧跟随系统，设计侧声明 kind=system-default、id=system-default、designFamily=Roboto；Roboto 是设计代理，不等价于所有 Android/OEM/CJK 字体。`DuskFontToken.Named(id, designFamily, runtime: FontFamily)` 明确登记身份，只导出 kind/id/designFamily，不序列化 runtime 对象。相同 id 必须复用同一 Named 对象；空/非法 id、空族名、占用 system-default 或冲突登记均拒绝。实际字体安装和缺字需两侧另验。

### 动效

| 字段 | 类型 / 单位 | 默认值 |
| --- | --- | --- |
| `shortMillis/mediumMillis/longMillis` | 非负 Int，ms；ID 为 motion.short/medium/long | 150 / 250 / 400 |
| `press/travel/grow/settle` | `DuskSpringToken(dampingRatio: Float, stiffness: Float)`，正有限 | (0.68,650) / (0.82,450) / (0.85,380) / (1,700) |
| `standard/emphasized` | `DuskBezierToken(x1,y1,x2,y2)`，有限，x1/x2∈[0,1] | (0.4,0,0.2,1) / (0.2,0,0,1) |

弹簧 `spec(reduced)` 生成有限动画规格，减少动效时为 snap；Bezier 的 easing 由控制点构造。没有任意 Easing/lambda 的导出适配器。

### 玻璃与策略

`DuskGlassTokens` 四种材质均为 `DuskGlassMaterialTokens(base, lightAlpha, darkAlpha, elevation)`；base 类型 `DuskGlassBase`，仅 SURFACE/PRIMARY。alpha 是有限 Float 且∈[0,1]，高度为非负有限 dp。

| 字段 | base | 亮 alpha / 暗 alpha | elevation（dp） |
| --- | --- | --- | --- |
| clear | SURFACE | 0.72 / 0.76 | 2 |
| frosted | SURFACE | 0.88 / 0.90 | 2 |
| tinted | PRIMARY | 0.94 / 0.94 | 2 |
| thick | SURFACE | 0.97 / 0.97 | 8 |

十项 config 为 `rimLightAlpha=0.66`、`rimDarkAlpha=0.22`、`rimHighContrastAlpha=0.5`、`shadeLightAlpha=0.08`、`shadeDarkAlpha=0.20`、`highlightWhiteAlpha=0.10`、`highlightBlackAlpha=0.025`（七个 Float alpha）、`blurRadius=16.dp`、`edgeWidth=1.dp`、`pressScale=1.035f`（有限且≥1）。renderer 与可读性生成器共用这些参数。

每材质 resolved 输出 `fill/content/rim/shade: Color`、`elevation: Dp`，由最终配色、模式、高对比及结构求得，不是另一份手写色板。普通玻璃检查黑/白背景与高光叠加后的 4.5:1，高对比强制不透明并检查 7:1；不能满足时失败。普通主题只调整六项内容色，不承诺全角色 7:1。

五个策略叶子为 `effectsEnabled/scrolling/highContrast/reducedMotion/glassEnabled: Boolean`。静态 snapshot 的前两项固定 false，其余来自显式输入。运行时 `DuskGlassPolicy(effectsEnabled=false, scrolling=false, highContrast=false)` 与独立 `DuskGlassTheme` opt-in 继续生效，皮肤不能绕过平台或严格策略。

## 快照与自有 schema v1

`DuskThemeExport.snapshot(skin, dark, highContrast=false, reducedMotion=false, glassEnabled=false, dynamicColor=false, dynamicColorScheme=null)` 无 Context、无容器、无 IO；`toJson(snapshot)` 与 `toTokensStudioJson(snapshot)` 返回文本。`DuskThemeSnapshot` 无公开构造器，公开只读 `schemaVersion/skinId/dark/highContrast/reducedMotion/glassEnabled/dynamicColorRequested/dynamicColorApplied`，内部节点深冻结。

请求动态色且方案非空才应用；true+null 回退皮肤、applied=false，false 忽略注入方案。先选动态/皮肤颜色，再普通主题高对比，最后求玻璃。快照不读 API 或系统动态色；生产主题在 API31+ 负责取得系统方案。比较预览时必须传相同输入，尤其预览默认 reducedMotion=true，snapshot 默认 false。

顶层固定 `schema="dusk.design-tokens"`、整数 `schemaVersion=1`、`skinId`、`mode="light"/"dark"`、`profile`、`tokens`。profile 固定 dynamicColorRequested/dynamicColorApplied/highContrast/reducedMotion/glassEnabled 五项。tokens 按稳定 ID 保存 type/value，仅有继承来源时增加 extensions.dusk.source。这是自有格式，不声称 DTCG，也没有运行时 JSON 导入 API。

| ID 组 | type 与 value 结构 | 默认叶子数 |
| --- | --- | ---: |
| dusk.color.&lt;role&gt; | color，RGBA 文本 | 48 |
| dusk.shape/spacing/density.&lt;field&gt; | dimension，amount/unit=dp | 5+8+6 |
| dusk.typography.&lt;role&gt; | typography，fontSize/lineHeight/letterSpacing 为 sp 维度，fontWeight 为整数，fontFamily 为字体 id | 30 |
| dusk.font.&lt;id&gt; | font，kind/id/designFamily | 1 |
| dusk.motion.* | duration: amount/unit=ms；spring: dampingRatio/stiffness；cubicBezier: x1/y1/x2/y2 | 3+4+2 |
| dusk.glass.material.&lt;clear/frosted/tinted/thick&gt;.* | base:string、lightAlpha/darkAlpha:number、elevation:dimension | 16 |
| dusk.glass.config.* | blurRadius/edgeWidth:dimension，其余 number | 10 |
| dusk.glass.resolved.&lt;material&gt;.* | 四个 color 和一个 dimension | 20 |
| dusk.policy.* | boolean | 5 |

默认总数 158，一般为 157 + 实际唯一字体声明数，不能假设所有自定义组合都恰好 158。

以下是 [Neutral light/normal 真产物](../../dusk-ui/src/test/resources/design-tokens/neutral/light/normal/dusk.tokens.json)子集，仅用于阅读格式，缺少完整 coverage，不能当完整输入通过检查：

```json
{
  "mode": "light",
  "profile": {
    "dynamicColorApplied": false,
    "dynamicColorRequested": false,
    "glassEnabled": false,
    "highContrast": false,
    "reducedMotion": false
  },
  "schema": "dusk.design-tokens",
  "schemaVersion": 1,
  "skinId": "neutral",
  "tokens": {
    "dusk.color.primary": {
      "type": "color",
      "value": "#0B6FD2FF"
    },
    "dusk.density.touch": {
      "type": "dimension",
      "value": {
        "amount": 48,
        "unit": "dp"
      }
    },
    "dusk.motion.press": {
      "type": "spring",
      "value": {
        "dampingRatio": 0.68,
        "stiffness": 650
      }
    },
    "dusk.spacing.md": {
      "type": "dimension",
      "value": {
        "amount": 12,
        "unit": "dp"
      }
    }
  }
}
```

## Tokens Studio 原生 legacy 投影

`toTokensStudioJson` 根对象只有单 set `dusk`，叶子为 type/value/description，不用 $type/$value，不含通用 envelope 或 $themes/$metadata。每个 mode/profile 单独一个文件。格式与语义投影已由本分支测试核验；**Tokens Studio 实际插件导入未验，插件版本未确认**，不声称一键恢复 workspace 或完整 Figma Variables。

| 语义 | 原生 type | 投影与损失 |
| --- | --- | --- |
| 颜色和 resolved 颜色 | color | 保留 sRGB RGBA |
| shape / spacing / density | borderRadius / spacing / sizing | 数值转 px 文本；page/panel 也按 density 组为 sizing |
| 排版 | typography | 复合 fontFamily/fontWeight/fontSize/lineHeight/letterSpacing，后四项为规范文本；fontFamily 使用 designFamily |
| 玻璃 elevation / blurRadius / edgeWidth | dimension | px 文本，高度不是完整 boxShadow |
| 动效、策略、字体声明、玻璃 base/alpha/pressScale | other | 移到 dusk.extension 下保留相对语义路径；value 为稳定文本，description 标明无运行行为或 Figma variable 映射 |

固定 designDensity=1、fontScale=1，1dp/1sp→1 设计 px，不读设备 DPI，不代表真机物理像素。SystemDefault→Roboto；Named→designFamily，runtime 不进入文件。排版继承以通用文件为准；复合排版、动效、平台密度含义、运行策略、实时玻璃都无法完整投影为 Figma Variables。禁止将有损设计文件当运行配置或唯一事实来源。

other 编码固定：duration=`150ms`；spring=`dampingRatio=0.68;stiffness=650`；Bezier=`x1=0.4;y1=0;x2=0.2;y2=1`；boolean=`true/false`；base=`surface/primary`；number 为规范数值文本。系统字体为 `kind=system-default;designFamily=Roboto`；Named 为 `id=<JSON字符串>;designFamily=<JSON字符串>`，分隔符/引号/反斜线/换行逐字段 JSON 编码，禁止任意对象 toString。

以下为 [Neutral 原生真产物](../../dusk-ui/src/test/resources/design-tokens/neutral/light/normal/dusk.tokens-studio.json)子集，description 保留产物原文：

```json
{
  "dusk": {
    "color": {
      "primary": {
        "description": "Dusk neutral light; sRGB RGBA",
        "type": "color",
        "value": "#0B6FD2FF"
      }
    },
    "extension": {
      "motion": {
        "press": {
          "description": "dusk-extension: spring; semanticId=dusk.motion.press; no runtime behavior or Figma variable mapping",
          "type": "other",
          "value": "dampingRatio=0.68;stiffness=650"
        }
      }
    }
  }
}
```

## 校验、确定性与防漂移

构造/快照拒绝非法 id、缺失或未指定颜色、NaN/Infinity、负尺寸、不合单位或未解析 Unspecified、越界字重、未登记/冲突字体、缺失/多余/重复 ID、错误类型/字段/字体引用、非法曲线和不能满足固定玻璃可读性的配置。内部节点及产物检查覆盖完整集合；这不代表公开提供任意 JSON 导入校验器。

文本规范为 UTF-8 无 BOM、LF、2 空格、对象键稳定排序、末尾单 LF；数值最多六位小数，HALF_UP，去尾零，负零归零，拒绝非有限值。不含时间、绝对路径、构建机或随机标识。原始计算约束不能靠量化掩盖，读回误差另有测试。

`exportDesignTokens` 调用已编译的 DuskThemeExport，不用正则解析源码；`checkDesignTokens` 独立只读检查文件集合、规范字节、schema/coverage、运行重建与 golden，缺产物失败。模块 `check` 先生成再检查；独立检查不依赖生成、不修复损坏文件；普通 export/check 不覆写 src golden，本版没有自动更新任务。

在仓库根经 Windows 转发，每会话设置唯一 WBUILD_OWNER 并保持一致（下例标识需按会话替换）：

```bash
export WBUILD_OWNER=dusk-211-doc-example-20261223
export WBUILD_LOG="$HOME/.wbuild/session.log"
bash gradlew :dusk-ui:exportDesignTokens :dusk-ui:checkDesignTokens --no-daemon --stacktrace
```

Neutral 四 profile 为 light/dark × normal/high-contrast，固定 dynamicColor=false、scheme=null、reducedMotion=false、glassEnabled=false，四玻璃输出仍存在。产物位于 `dusk-ui/build/outputs/design-tokens/<skin>/<mode>/<profile>/dusk.tokens.json` 和 `dusk.tokens-studio.json`；根 manifest.json 记录八文件、输入及 158 叶子。golden 在 [dusk-ui/src/test/resources/design-tokens/](../../dusk-ui/src/test/resources/design-tokens/)，报告在模块 `build/reports/design-tokens/{export,check}.txt`。

同源码/依赖/工具链两次独立导出，不执行 clean，比较九文件逐字节一致；失败先保留证据，核对 Kotlin 模型与意图，候选经人工审阅后显式替换 golden，再重验。转发后读 `build/wbuild/<snapshot>/dusk-ui/build/...`，不要误用本地旧 outputs。不新增含 token 名的 -P/-D 参数，不放宽凭据过滤；任务名 Tokens 不受属性名检查影响。

## 自定义皮肤的独立基线

[consumer-ui-studio](../../scripts/fixtures/consumer-ui-studio/) 用 StudioSkinFixture.Compact/Spacious 验证两皮肤两模式，替换全部类别；独立预期为 [skin-generic.json](../../scripts/fixtures/consumer-ui-studio/src/test/resources/skin-generic.json) 与 [skin-tokens-studio.json](../../scripts/fixtures/consumer-ui-studio/src/test/resources/skin-tokens-studio.json)，不是 exporter 反生成。持久输出为 Compact/light，各 158 叶子；测试覆盖不限于持久输出。以下为该通用独立基线子集：

```json
{
  "mode": "light",
  "profile": {
    "dynamicColorApplied": false,
    "dynamicColorRequested": false,
    "glassEnabled": false,
    "highContrast": false,
    "reducedMotion": false
  },
  "schema": "dusk.design-tokens",
  "schemaVersion": 1,
  "skinId": "studio-compact",
  "tokens": {
    "dusk.color.primary": {
      "type": "color",
      "value": "#5836A8FF"
    },
    "dusk.font.studio-sans": {
      "type": "font",
      "value": {
        "designFamily": "Roboto",
        "id": "studio-sans",
        "kind": "named"
      }
    },
    "dusk.spacing.md": {
      "type": "dimension",
      "value": {
        "amount": 10,
        "unit": "dp"
      }
    }
  }
}
```

完整 Kotlin 定义与 imports 见 [StudioSkinFixture.kt](../../scripts/fixtures/consumer-ui-studio/src/main/kotlin/io/github/asasa868/duskmvx/fixture/uistudio/StudioSkinFixture.kt)，导出调用见 [UiStudioTokenExportTest.kt](../../scripts/fixtures/consumer-ui-studio/src/test/kotlin/io/github/asasa868/duskmvx/fixture/uistudio/UiStudioTokenExportTest.kt)。同输入比较规则见[预览](preview.md)，证据与未验项见[操作手册](../dusk-2.11-operations.zh-CN.md)。
