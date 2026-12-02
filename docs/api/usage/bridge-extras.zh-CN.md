# DawnBridge 余量 API 中文用法

本文按用户用途整理 `DawnBridge` 的 83 个候选 ID（73 个函数与 10 个属性短标签）的用途、初始化依赖、完整调用、参数、预期与已知边界。内容仅迁移自既有贡献记录与真实测试源码，不表示这些条目已通过门禁或已发布；状态与覆盖结果以本地维护资料为准。

候选坐标为 `io.github.asasa868:Dusk:1.0.0`（未发布）；公开稳定版仍为 `com.github.asasa868:DuskMVX:0.0.32`，两者不可混用。示例均来自 `examples/gradual-integration` 的真实消费者测试。


## 页面与生命周期

### 1. addActivityLifecycleCallbacks

`com.lzq.dawn.DawnBridge#addActivityLifecycleCallbacks(Landroid/app/Activity;Lcom/lzq/dawn/util/components/acivity/ActivityLifecycleCallbacks;)V`

**用途**：验证局部暂停回调先于全局暂停回调，两个作用域都收到生命周期事件和暂停通知。

**初始化与依赖**：
- 安卓接口三十四沙箱与活动状态测试应用
- 活动状态夹具初始化门面并接管生命周期，关闭时恢复单例及活动注册

**完整调用**：
```kotlin
DawnBridge.addActivityLifecycleCallbacks(activity, local)
```

**参数**：
- activity: android.app.Activity?；用于查询、注册或移除的目标活动
- callbacks: com.lzq.dawn.util.components.acivity.ActivityLifecycleCallbacks?；按全局或指定活动管理的监听器

**预期**：局部暂停回调先于全局暂停回调，两个作用域都收到生命周期事件和暂停通知。

**断言原文**：
```kotlin
assertEquals(
            listOf("local:ON_PAUSE", "local:paused", "global:ON_PAUSE", "global:paused"),
            events
        )
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 主线程同步查询或触发生命周期；结束时关闭活动状态夹具并销毁自有活动。基础上下文反向定位活动的假设仍待原始运行结果。

**示例入口**：[globalAndActivityCallbacksRunInScopeThenLifecycleEventOrder](../../../examples/gradual-integration/app/src/testCandidate/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeActivityExtrasTest.kt)

### 2. addActivityLifecycleCallbacks

`com.lzq.dawn.DawnBridge#addActivityLifecycleCallbacks(Lcom/lzq/dawn/util/components/acivity/ActivityLifecycleCallbacks;)V`

**用途**：验证全局暂停回调在局部暂停回调之后发生。

**初始化与依赖**：
- 安卓接口三十四沙箱与活动状态测试应用
- 活动状态夹具初始化门面并接管生命周期，关闭时恢复单例及活动注册

**完整调用**：
```kotlin
DawnBridge.addActivityLifecycleCallbacks(global)
```

**参数**：
- callbacks: com.lzq.dawn.util.components.acivity.ActivityLifecycleCallbacks?；按全局或指定活动管理的监听器

**预期**：全局暂停回调在局部暂停回调之后发生。

**断言原文**：
```kotlin
assertEquals(
            listOf("local:ON_PAUSE", "local:paused", "global:ON_PAUSE", "global:paused"),
            events
        )
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 主线程同步查询或触发生命周期；结束时关闭活动状态夹具并销毁自有活动。基础上下文反向定位活动的假设仍待原始运行结果。

**示例入口**：[globalAndActivityCallbacksRunInScopeThenLifecycleEventOrder](../../../examples/gradual-integration/app/src/testCandidate/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeActivityExtrasTest.kt)

### 3. finishAllActivities

`com.lzq.dawn.DawnBridge#finishAllActivities()V`

**用途**：验证两个已注册存活活动均进入结束中状态。

**初始化与依赖**：
- 安卓接口三十四沙箱与活动状态测试应用
- 活动状态夹具初始化门面并接管生命周期，关闭时恢复单例及活动注册

**完整调用**：
```kotlin
DawnBridge.finishAllActivities()
```

**预期**：两个已注册存活活动均进入结束中状态。

**断言原文**：
```kotlin
assertTrue(first.isFinishing)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 主线程同步查询或触发生命周期；结束时关闭活动状态夹具并销毁自有活动。基础上下文反向定位活动的假设仍待原始运行结果。

**示例入口**：[finishAllActivitiesFinishesEveryLiveRegisteredActivity](../../../examples/gradual-integration/app/src/testCandidate/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeActivityExtrasTest.kt)

### 4. getActivityByContext

`com.lzq.dawn.DawnBridge#getActivityByContext(Landroid/content/Context;)Landroid/app/Activity;`

**用途**：验证可解析的正向活动包装链与无反向活动关联的普通基础上下文边界。

**初始化与依赖**：
- 安卓接口三十四沙箱与活动状态测试应用
- 活动状态夹具初始化门面并接管生命周期，关闭时恢复单例及活动注册

**完整调用**：
```kotlin
DawnBridge.getActivityByContext(activity)
```

**参数**：
- context: android.content.Context?；用于解析所属活动的上下文

**预期**：直接活动及正向包裹该活动的上下文均返回同一活动；普通基础上下文与应用上下文返回空值。

**断言原文**：
```kotlin
assertSame(activity, DawnBridge.getActivityByContext(activity))
```

**已知边界**：
- 已修正原基础上下文可以反向还原活动的非法夹具假设；原失败保留，当前源码未重跑。
- 同步查询；活动由既有夹具真实创建并在结束时关闭，新增正向包装不修改框架状态。

**示例入口**：[activityContextAndLivenessProxiesReturnActualActivityState](../../../examples/gradual-integration/app/src/testCandidate/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeActivityExtrasTest.kt)

### 5. getLauncherActivity

`com.lzq.dawn.DawnBridge#getLauncherActivity(Ljava/lang/String;)Ljava/lang/String;`

**用途**：验证入口查询结果等于夹具注册的完整活动类名。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 启动入口查询由本用例注册解析项；安装文件依赖合并的文件提供方配置
- 临时安装文件使用本组系统回收方法清理，要求宿主回收接口可用

**完整调用**：
```kotlin
DawnBridge.getLauncherActivity(targetPackage)
```

**参数**：
- pkg: kotlin.String?；查询启动入口的包名

**预期**：入口查询结果等于夹具注册的完整活动类名。

**断言原文**：
```kotlin
assertEquals(targetClass, DawnBridge.getLauncherActivity(targetPackage))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步构造并检查意图，不实际拨号、安装、卸载或发短信。重启仅触发沙箱启动记录；临时安装文件经所有权核对后移入系统回收站。

**示例入口**：[installedPackageLaunchUsesResolvedLauncherComponent](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeIntentExtrasTest.kt)

### 6. isActivityAlive

`com.lzq.dawn.DawnBridge#isActivityAlive(Landroid/app/Activity;)Z`

**用途**：验证存活活动为真，空活动及已结束活动为假。

**初始化与依赖**：
- 安卓接口三十四沙箱与活动状态测试应用
- 活动状态夹具初始化门面并接管生命周期，关闭时恢复单例及活动注册

**完整调用**：
```kotlin
DawnBridge.isActivityAlive(activity)
```

**参数**：
- activity: android.app.Activity?；用于查询、注册或移除的目标活动

**预期**：存活活动为真，空活动及已结束活动为假。

**断言原文**：
```kotlin
assertTrue(DawnBridge.isActivityAlive(activity))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 主线程同步查询或触发生命周期；结束时关闭活动状态夹具并销毁自有活动。基础上下文反向定位活动的假设仍待原始运行结果。

**示例入口**：[activityContextAndLivenessProxiesReturnActualActivityState](../../../examples/gradual-integration/app/src/testCandidate/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeActivityExtrasTest.kt)

### 7. relaunchApp

`com.lzq.dawn.DawnBridge#relaunchApp()V`

**用途**：验证重启记录使用注册的本应用入口并包含新任务、清除栈顶及清除任务标志。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 启动入口查询由本用例注册解析项；安装文件依赖合并的文件提供方配置
- 临时安装文件使用本组系统回收方法清理，要求宿主回收接口可用

**完整调用**：
```kotlin
DawnBridge.relaunchApp()
```

**预期**：重启记录使用注册的本应用入口并包含新任务、清除栈顶及清除任务标志。

**断言原文**：
```kotlin
assertEquals(ComponentName(app.packageName, targetClass), launched!!.component)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步构造并检查意图，不实际拨号、安装、卸载或发短信。重启仅触发沙箱启动记录；临时安装文件经所有权核对后移入系统回收站。

**示例入口**：[relaunchAppStartsResolvedApplicationWithClearTaskFlags](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeIntentExtrasTest.kt)

### 8. removeActivityLifecycleCallbacks

`com.lzq.dawn.DawnBridge#removeActivityLifecycleCallbacks(Landroid/app/Activity;)V`

**用途**：验证移除活动全部局部回调后只剩全局暂停事件。

**初始化与依赖**：
- 安卓接口三十四沙箱与活动状态测试应用
- 活动状态夹具初始化门面并接管生命周期，关闭时恢复单例及活动注册

**完整调用**：
```kotlin
DawnBridge.removeActivityLifecycleCallbacks(activity)
```

**参数**：
- activity: android.app.Activity?；用于查询、注册或移除的目标活动

**预期**：移除活动全部局部回调后只剩全局暂停事件。

**断言原文**：
```kotlin
assertEquals(listOf("global:ON_PAUSE", "global:paused"), events)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 主线程同步查询或触发生命周期；结束时关闭活动状态夹具并销毁自有活动。基础上下文反向定位活动的假设仍待原始运行结果。

**示例入口**：[removeActivityOverloadStopsLocalCallbacksWithoutRemovingGlobalCallbacks](../../../examples/gradual-integration/app/src/testCandidate/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeActivityExtrasTest.kt)

### 9. removeActivityLifecycleCallbacks

`com.lzq.dawn.DawnBridge#removeActivityLifecycleCallbacks(Landroid/app/Activity;Lcom/lzq/dawn/util/components/acivity/ActivityLifecycleCallbacks;)V`

**用途**：验证移除一个局部回调后保留兄弟局部回调及全局回调，次序固定。

**初始化与依赖**：
- 安卓接口三十四沙箱与活动状态测试应用
- 活动状态夹具初始化门面并接管生命周期，关闭时恢复单例及活动注册

**完整调用**：
```kotlin
DawnBridge.removeActivityLifecycleCallbacks(activity, removed)
```

**参数**：
- activity: android.app.Activity?；用于查询、注册或移除的目标活动
- callbacks: com.lzq.dawn.util.components.acivity.ActivityLifecycleCallbacks?；按全局或指定活动管理的监听器

**预期**：移除一个局部回调后保留兄弟局部回调及全局回调，次序固定。

**断言原文**：
```kotlin
assertEquals(listOf("sibling:ON_PAUSE", "sibling:paused", "global:ON_PAUSE", "global:paused"), events)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 主线程同步查询或触发生命周期；结束时关闭活动状态夹具并销毁自有活动。基础上下文反向定位活动的假设仍待原始运行结果。

**示例入口**：[removingOneActivityCallbackLeavesSiblingAndGlobalListenersActive](../../../examples/gradual-integration/app/src/testCandidate/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeActivityExtrasTest.kt)

### 10. removeActivityLifecycleCallbacks

`com.lzq.dawn.DawnBridge#removeActivityLifecycleCallbacks(Lcom/lzq/dawn/util/components/acivity/ActivityLifecycleCallbacks;)V`

**用途**：验证移除指定全局回调后仅剩另一个全局监听器的暂停事件。

**初始化与依赖**：
- 安卓接口三十四沙箱与活动状态测试应用
- 活动状态夹具初始化门面并接管生命周期，关闭时恢复单例及活动注册

**完整调用**：
```kotlin
DawnBridge.removeActivityLifecycleCallbacks(removed)
```

**参数**：
- callbacks: com.lzq.dawn.util.components.acivity.ActivityLifecycleCallbacks?；按全局或指定活动管理的监听器

**预期**：移除指定全局回调后仅剩另一个全局监听器的暂停事件。

**断言原文**：
```kotlin
assertEquals(listOf("retained:ON_PAUSE", "retained:paused"), events)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 主线程同步查询或触发生命周期；结束时关闭活动状态夹具并销毁自有活动。基础上下文反向定位活动的假设仍待原始运行结果。

**示例入口**：[removedGlobalListenerStopsReceivingLaterLifecycleEvents](../../../examples/gradual-integration/app/src/testCandidate/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeActivityExtrasTest.kt)

### 11. startHomeActivity

`com.lzq.dawn.DawnBridge#startHomeActivity()V`

**用途**：验证桌面请求具有主入口动作、桌面分类及新任务标志。

**初始化与依赖**：
- 安卓接口三十四沙箱与活动状态测试应用
- 活动状态夹具初始化门面并接管生命周期，关闭时恢复单例及活动注册

**完整调用**：
```kotlin
DawnBridge.startHomeActivity()
```

**预期**：桌面请求具有主入口动作、桌面分类及新任务标志。

**断言原文**：
```kotlin
assertEquals(Intent.ACTION_MAIN, launched.action)
```

**已知边界**：
- 空活动栈且初始前台标志保持原前置；空栈场景需要运行时回退，不通过先创建或后台化活动规避。
- 主线程同步查询或触发生命周期；结束时关闭活动状态夹具并销毁自有活动。基础上下文反向定位活动的假设仍待原始运行结果。

**示例入口**：[startHomeActivityRequestsHomeActionWithNewTaskFlag](../../../examples/gradual-integration/app/src/testCandidate/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeActivityExtrasTest.kt)


## 图片转换

### 12. bitmap2Bytes

`com.lzq.dawn.DawnBridge#bitmap2Bytes(Landroid/graphics/Bitmap;)[B`

**用途**：验证默认无损编码解码为宽二高三，左上像素保持红色。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 显示换算使用中密度配置；格式化固定区域后在最终块恢复；图像最终回收位图

**完整调用**：
```kotlin
DawnBridge.bitmap2Bytes(source)
```

**参数**：
- bitmap: android.graphics.Bitmap?；待转换的输入位图

**预期**：默认无损编码解码为宽二高三，左上像素保持红色。

**断言原文**：
```kotlin
assertEquals(2, defaultDecoded.width)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步转换并与固定预期比较；图像最终回收源及解码位图，区域设置在最终块恢复。

**示例入口**：[bitmap2BytesOverloadsEncodeDefaultPngAndRequestedJpeg](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeImageExtrasTest.kt)

### 13. bitmap2Bytes

`com.lzq.dawn.DawnBridge#bitmap2Bytes(Landroid/graphics/Bitmap;Landroid/graphics/Bitmap$CompressFormat;I)[B`

**用途**：验证指定有损编码的结果非空且解码尺寸为宽二高三。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 显示换算使用中密度配置；格式化固定区域后在最终块恢复；图像最终回收位图

**完整调用**：
```kotlin
DawnBridge.bitmap2Bytes(source, CompressFormat.JPEG, 100)
```

**参数**：
- bitmap: android.graphics.Bitmap?；待转换的输入位图
- format: android.graphics.Bitmap.CompressFormat?；显式指定的图像输出编码格式
- quality: kotlin.Int；有损编码质量参数

**预期**：指定有损编码的结果非空且解码尺寸为宽二高三；目前没有编码格式及质量参数的独立断言。

**断言原文**：
```kotlin
assertEquals(2, jpegDecoded.width)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。目前没有编码格式及质量参数的独立断言。
- 同步转换并与固定预期比较；图像最终回收源及解码位图，区域设置在最终块恢复。

**示例入口**：[bitmap2BytesOverloadsEncodeDefaultPngAndRequestedJpeg](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeImageExtrasTest.kt)

### 14. bitmap2Drawable

`com.lzq.dawn.DawnBridge#bitmap2Drawable(Landroid/graphics/Bitmap;)Landroid/graphics/drawable/Drawable;`

**用途**：验证转换后位图仍为宽二高三且左上为红色。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 显示换算使用中密度配置；格式化固定区域后在最终块恢复；图像最终回收位图

**完整调用**：
```kotlin
DawnBridge.bitmap2Drawable(source)
```

**参数**：
- bitmap: android.graphics.Bitmap?；待转换的输入位图

**预期**：转换后位图仍为宽二高三且左上为红色。

**断言原文**：
```kotlin
assertEquals(Color.RED, decoded.getPixel(0, 0))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步转换并与固定预期比较；图像最终回收源及解码位图，区域设置在最终块恢复。

**示例入口**：[bitmap2DrawablePreservesSourceBitmapPixels](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeImageExtrasTest.kt)

### 15. bytes2Bitmap

`com.lzq.dawn.DawnBridge#bytes2Bitmap([B)Landroid/graphics/Bitmap;`

**用途**：验证解码结果为宽二高三且左上红色，空字节输入返回空值。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 显示换算使用中密度配置；格式化固定区域后在最终块恢复；图像最终回收位图

**完整调用**：
```kotlin
DawnBridge.bytes2Bitmap(bytes)
```

**参数**：
- bytes: kotlin.ByteArray?；待解码或还原的字节数组

**预期**：解码结果为宽二高三且左上红色，空字节输入返回空值。

**断言原文**：
```kotlin
assertEquals(Color.RED, decoded.getPixel(0, 0))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步转换并与固定预期比较；图像最终回收源及解码位图，区域设置在最终块恢复。

**示例入口**：[bytes2BitmapDecodesFixedPngAndReturnsNullForEmptyInput](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeImageExtrasTest.kt)

### 16. bytes2Drawable

`com.lzq.dawn.DawnBridge#bytes2Drawable([B)Landroid/graphics/drawable/Drawable;`

**用途**：验证可绘制对象还原为宽二高三且左上红色的位图。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 显示换算使用中密度配置；格式化固定区域后在最终块恢复；图像最终回收位图

**完整调用**：
```kotlin
DawnBridge.bytes2Drawable(bytes)
```

**参数**：
- bytes: kotlin.ByteArray?；待解码或还原的字节数组

**预期**：可绘制对象还原为宽二高三且左上红色的位图。

**断言原文**：
```kotlin
assertEquals(Color.RED, decoded.getPixel(0, 0))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步转换并与固定预期比较；图像最终回收源及解码位图，区域设置在最终块恢复。

**示例入口**：[bytes2DrawableDecodesDimensionsAndVisibleColor](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeImageExtrasTest.kt)

### 17. drawable2Bitmap

`com.lzq.dawn.DawnBridge#drawable2Bitmap(Landroid/graphics/drawable/Drawable;)Landroid/graphics/Bitmap;`

**用途**：验证无内在尺寸的纯色可绘制对象产生单像素品红色位图。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 显示换算使用中密度配置；格式化固定区域后在最终块恢复；图像最终回收位图

**完整调用**：
```kotlin
DawnBridge.drawable2Bitmap(drawable)
```

**参数**：
- drawable: android.graphics.drawable.Drawable?；待转换的可绘制对象

**预期**：无内在尺寸的纯色可绘制对象产生单像素品红色位图。

**断言原文**：
```kotlin
assertEquals(Color.MAGENTA, bitmap.getPixel(0, 0))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步转换并与固定预期比较；图像最终回收源及解码位图，区域设置在最终块恢复。

**示例入口**：[drawable2BitmapRendersColorDrawableIntoOnePixelBitmap](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeImageExtrasTest.kt)

### 18. drawable2Bytes

`com.lzq.dawn.DawnBridge#drawable2Bytes(Landroid/graphics/drawable/Drawable;)[B`

**用途**：验证默认无损编码保留宽二高三以及左上红色像素。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 显示换算使用中密度配置；格式化固定区域后在最终块恢复；图像最终回收位图

**完整调用**：
```kotlin
DawnBridge.drawable2Bytes(drawable)
```

**参数**：
- drawable: android.graphics.drawable.Drawable?；待转换的可绘制对象

**预期**：默认无损编码保留宽二高三以及左上红色像素。

**断言原文**：
```kotlin
assertEquals(Color.RED, defaultDecoded.getPixel(0, 0))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步转换并与固定预期比较；图像最终回收源及解码位图，区域设置在最终块恢复。

**示例入口**：[drawable2BytesOverloadsEncodeDefaultPngAndRequestedJpeg](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeImageExtrasTest.kt)

### 19. drawable2Bytes

`com.lzq.dawn.DawnBridge#drawable2Bytes(Landroid/graphics/drawable/Drawable;Landroid/graphics/Bitmap$CompressFormat;I)[B`

**用途**：验证指定有损编码的结果非空且解码尺寸为宽二高三。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 显示换算使用中密度配置；格式化固定区域后在最终块恢复；图像最终回收位图

**完整调用**：
```kotlin
DawnBridge.drawable2Bytes(drawable, CompressFormat.JPEG, 100)
```

**参数**：
- drawable: android.graphics.drawable.Drawable?；待转换的可绘制对象
- format: android.graphics.Bitmap.CompressFormat?；显式指定的图像输出编码格式
- quality: kotlin.Int；有损编码质量参数

**预期**：指定有损编码的结果非空且解码尺寸为宽二高三；目前没有编码格式及质量参数的独立断言。

**断言原文**：
```kotlin
assertEquals(2, jpegDecoded.width)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。目前没有编码格式及质量参数的独立断言。
- 同步转换并与固定预期比较；图像最终回收源及解码位图，区域设置在最终块恢复。

**示例入口**：[drawable2BytesOverloadsEncodeDefaultPngAndRequestedJpeg](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeImageExtrasTest.kt)


## 文件与流

### 20. bytes2Object

`com.lzq.dawn.DawnBridge#bytes2Object([B)Ljava/lang/Object;`

**用途**：验证固定可序列化字符串被还原，畸形字节返回空值。

**初始化与依赖**：
- 安卓接口二十八沙箱与文件输入输出基类初始化
- 文件路径仅位于应用缓存内本组唯一标识目录，清理由宿主系统回收站处理
- 回收环境依赖：视窗宿主使用系统脚本与系统回收接口，苹果宿主使用已安装回收命令，其余宿主使用桌面回收命令

**完整调用**：
```kotlin
DawnBridge.bytes2Object(bytes)
```

**参数**：
- bytes: kotlin.ByteArray?；待解码或还原的字节数组

**预期**：固定可序列化字符串被还原，畸形字节返回空值。

**断言原文**：
```kotlin
assertEquals(source, DawnBridge.bytes2Object(bytes))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步文件与流操作，流关闭由独立标志断言；清理前核对规范路径与所有权，系统回收进程最多等待二十秒，失败或超时保留失败，不退化成永久删除。被测删除接口只作用于自有夹具，本身不提供系统回收语义。

**示例入口**：[serializableConversionsRoundTripValueAndRejectMalformedBytes](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeFileExtrasTest.kt)

### 21. bytes2Parcelable

`com.lzq.dawn.DawnBridge#bytes2Parcelable([BLandroid/os/Parcelable$Creator;)Ljava/lang/Object;`

**用途**：验证还原矩形等于具有四条固定边界的预期矩形。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 显示换算使用中密度配置；格式化固定区域后在最终块恢复；图像最终回收位图

**完整调用**：
```kotlin
DawnBridge.bytes2Parcelable(bytes, Rect.CREATOR)
```

**参数**：
- bytes: kotlin.ByteArray?；待解码或还原的字节数组
- creator: android.os.Parcelable.Creator<T?>；用于从字节还原对象的公开构建器

**预期**：还原矩形等于具有四条固定边界的预期矩形。

**断言原文**：
```kotlin
assertEquals(expected, actual)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步转换并与固定预期比较；图像最终回收源及解码位图，区域设置在最终块恢复。

**示例入口**：[parcelableBridgeRoundTripsAndroidRect](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgePureExtrasTest.kt)

### 22. createFileByDeleteOldFile

`com.lzq.dawn.DawnBridge#createFileByDeleteOldFile(Ljava/io/File;)Z`

**用途**：验证重建既有自有文件后长度为零且调用返回成功。

**初始化与依赖**：
- 安卓接口二十八沙箱与文件输入输出基类初始化
- 文件路径仅位于应用缓存内本组唯一标识目录，清理由宿主系统回收站处理
- 回收环境依赖：视窗宿主使用系统脚本与系统回收接口，苹果宿主使用已安装回收命令，其余宿主使用桌面回收命令

**完整调用**：
```kotlin
DawnBridge.createFileByDeleteOldFile(nested)
```

**参数**：
- file: java.io.File?；仅属于本用例的文件对象

**预期**：重建既有自有文件后长度为零且调用返回成功。

**断言原文**：
```kotlin
assertEquals(0L, nested.length())
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步文件与流操作，流关闭由独立标志断言；清理前核对规范路径与所有权，系统回收进程最多等待二十秒，失败或超时保留失败，不退化成永久删除。被测删除接口只作用于自有夹具，本身不提供系统回收语义。

**示例入口**：[createDirectoryFileAndDeleteOldFileAffectOnlyOwnedPaths](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeFileExtrasTest.kt)

### 23. createOrExistsFile

`com.lzq.dawn.DawnBridge#createOrExistsFile(Ljava/io/File;)Z`

**用途**：验证创建的文件确实存在并为普通文件，重复创建仍成功。

**初始化与依赖**：
- 安卓接口二十八沙箱与文件输入输出基类初始化
- 文件路径仅位于应用缓存内本组唯一标识目录，清理由宿主系统回收站处理
- 回收环境依赖：视窗宿主使用系统脚本与系统回收接口，苹果宿主使用已安装回收命令，其余宿主使用桌面回收命令

**完整调用**：
```kotlin
DawnBridge.createOrExistsFile(nested)
```

**参数**：
- file: java.io.File?；仅属于本用例的文件对象

**预期**：创建的文件确实存在并为普通文件，重复创建仍成功。

**断言原文**：
```kotlin
assertTrue(nested.isFile)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步文件与流操作，流关闭由独立标志断言；清理前核对规范路径与所有权，系统回收进程最多等待二十秒，失败或超时保留失败，不退化成永久删除。被测删除接口只作用于自有夹具，本身不提供系统回收语义。

**示例入口**：[createDirectoryFileAndDeleteOldFileAffectOnlyOwnedPaths](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeFileExtrasTest.kt)

### 24. file2Uri

`com.lzq.dawn.DawnBridge#file2Uri(Ljava/io/File;)Landroid/net/Uri;`

**用途**：普通真实文件生成独立预期的完整正常内容地址，真实提供方可打开并读回固定字节；不存在文件返回空值。

**初始化与依赖**：
- 实际安装并运行消费者设备测试包，使用正常目标应用和正常合并的文件提供方
- 目标应用公开初始化门面，文件仅放在每个方法唯一拥有的缓存目录
- 不得增加授权名别名、路径策略注入、模拟文件或条件跳过

**完整调用**：
```kotlin
DawnBridge.file2Uri(target)
```

**参数**：
- file: java.io.File?；仅属于本用例的文件对象

**预期**：普通真实文件生成独立预期的完整正常内容地址，真实提供方可打开并读回固定字节；不存在文件返回空值。

**断言原文**：
```kotlin
assertEquals(expectedCacheUri(directory, target.name), uri)
```

**已知边界**：
- 设备待验证；安装授权名运行时缺陷与空栈回退仍是已知边界，尚无设备通过结果。
- 同步读写真实自有文件；提供方及内容解析器走实际安卓实现，读取流在使用后关闭。方法结束保留自有缓存证据并输出规范路径，由调用方在任务结束时卸载清理，不永久删除或执行宿主回收命令。

**示例入口**：[fileUriBridgeRoundTripsTheSameAppOwnedFile](../../../examples/gradual-integration/app/src/androidTest/java/com/example/duskmvx/catalog/bridgeextras/BridgeProviderDeviceTest.kt)

### 25. getFileByPath

`com.lzq.dawn.DawnBridge#getFileByPath(Ljava/lang/String;)Ljava/io/File;`

**用途**：验证非空路径还原为同一路径文件，纯空白路径返回空值。

**初始化与依赖**：
- 安卓接口二十八沙箱与文件输入输出基类初始化
- 文件路径仅位于应用缓存内本组唯一标识目录，清理由宿主系统回收站处理
- 回收环境依赖：视窗宿主使用系统脚本与系统回收接口，苹果宿主使用已安装回收命令，其余宿主使用桌面回收命令

**完整调用**：
```kotlin
DawnBridge.getFileByPath(target.absolutePath)
```

**参数**：
- filePath: kotlin.String?；自有文件的绝对路径

**预期**：非空路径还原为同一路径文件，纯空白路径返回空值。

**断言原文**：
```kotlin
assertEquals(target, DawnBridge.getFileByPath(target.absolutePath))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步文件与流操作，流关闭由独立标志断言；清理前核对规范路径与所有权，系统回收进程最多等待二十秒，失败或超时保留失败，不退化成永久删除。被测删除接口只作用于自有夹具，本身不提供系统回收语义。

**示例入口**：[filePathExistenceAndChannelReadWriteReturnExpectedBytes](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeFileExtrasTest.kt)

### 26. input2OutputStream

`com.lzq.dawn.DawnBridge#input2OutputStream(Ljava/io/InputStream;)Ljava/io/ByteArrayOutputStream;`

**用途**：验证输出流包含固定三字节载荷且输入流已关闭。

**初始化与依赖**：
- 安卓接口二十八沙箱与文件输入输出基类初始化
- 文件路径仅位于应用缓存内本组唯一标识目录，清理由宿主系统回收站处理
- 回收环境依赖：视窗宿主使用系统脚本与系统回收接口，苹果宿主使用已安装回收命令，其余宿主使用桌面回收命令

**完整调用**：
```kotlin
DawnBridge.input2OutputStream(outputInput)
```

**参数**：
- is: java.io.InputStream?；由方法消费并关闭的输入流

**预期**：输出流包含固定三字节载荷且输入流已关闭。

**断言原文**：
```kotlin
assertArrayEquals(byteArrayOf(4, 5, 6), output.toByteArray())
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步文件与流操作，流关闭由独立标志断言；清理前核对规范路径与所有权，系统回收进程最多等待二十秒，失败或超时保留失败，不退化成永久删除。被测删除接口只作用于自有夹具，本身不提供系统回收语义。

**示例入口**：[streamConversionsPreserveBytesLinesAndCloseInputs](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeFileExtrasTest.kt)

### 27. inputStream2Bytes

`com.lzq.dawn.DawnBridge#inputStream2Bytes(Ljava/io/InputStream;)[B`

**用途**：验证字节数组恰等于固定两行文本的字节且输入流已关闭，空输入返回空值。

**初始化与依赖**：
- 安卓接口二十八沙箱与文件输入输出基类初始化
- 文件路径仅位于应用缓存内本组唯一标识目录，清理由宿主系统回收站处理
- 回收环境依赖：视窗宿主使用系统脚本与系统回收接口，苹果宿主使用已安装回收命令，其余宿主使用桌面回收命令

**完整调用**：
```kotlin
DawnBridge.inputStream2Bytes(bytesInput)
```

**参数**：
- is: java.io.InputStream?；由方法消费并关闭的输入流

**预期**：字节数组恰等于固定两行文本的字节且输入流已关闭，空输入返回空值。

**断言原文**：
```kotlin
assertArrayEquals(payload, DawnBridge.inputStream2Bytes(bytesInput))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步文件与流操作，流关闭由独立标志断言；清理前核对规范路径与所有权，系统回收进程最多等待二十秒，失败或超时保留失败，不退化成永久删除。被测删除接口只作用于自有夹具，本身不提供系统回收语义。

**示例入口**：[streamConversionsPreserveBytesLinesAndCloseInputs](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeFileExtrasTest.kt)

### 28. inputStream2Lines

`com.lzq.dawn.DawnBridge#inputStream2Lines(Ljava/io/InputStream;Ljava/lang/String;)Ljava/util/List;`

**用途**：验证指定字符集下读取到两条固定文本行且输入流已关闭。

**初始化与依赖**：
- 安卓接口二十八沙箱与文件输入输出基类初始化
- 文件路径仅位于应用缓存内本组唯一标识目录，清理由宿主系统回收站处理
- 回收环境依赖：视窗宿主使用系统脚本与系统回收接口，苹果宿主使用已安装回收命令，其余宿主使用桌面回收命令

**完整调用**：
```kotlin
DawnBridge.inputStream2Lines(linesInput, "UTF-8")
```

**参数**：
- is: java.io.InputStream?；由方法消费并关闭的输入流
- charsetName: kotlin.String?；读取文本使用的字符集名称

**预期**：指定字符集下读取到两条固定文本行且输入流已关闭；独立失败用例还验证读取失败后关闭。

**断言原文**：
```kotlin
assertEquals(listOf("one", "two"), DawnBridge.inputStream2Lines(linesInput, "UTF-8"))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步文件与流操作，流关闭由独立标志断言；清理前核对规范路径与所有权，系统回收进程最多等待二十秒，失败或超时保留失败，不退化成永久删除。被测删除接口只作用于自有夹具，本身不提供系统回收语义。

**示例入口**：[streamConversionsPreserveBytesLinesAndCloseInputs](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeFileExtrasTest.kt)

### 29. isFileExists

`com.lzq.dawn.DawnBridge#isFileExists(Ljava/io/File;)Z`

**用途**：验证文件写入前不存在、写入后存在，另一个未创建文件不存在。

**初始化与依赖**：
- 安卓接口二十八沙箱与文件输入输出基类初始化
- 文件路径仅位于应用缓存内本组唯一标识目录，清理由宿主系统回收站处理
- 回收环境依赖：视窗宿主使用系统脚本与系统回收接口，苹果宿主使用已安装回收命令，其余宿主使用桌面回收命令

**完整调用**：
```kotlin
DawnBridge.isFileExists(target)
```

**参数**：
- file: java.io.File?；仅属于本用例的文件对象

**预期**：文件写入前不存在、写入后存在，另一个未创建文件不存在。

**断言原文**：
```kotlin
assertTrue(DawnBridge.isFileExists(target))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步文件与流操作，流关闭由独立标志断言；清理前核对规范路径与所有权，系统回收进程最多等待二十秒，失败或超时保留失败，不退化成永久删除。被测删除接口只作用于自有夹具，本身不提供系统回收语义。

**示例入口**：[filePathExistenceAndChannelReadWriteReturnExpectedBytes](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeFileExtrasTest.kt)

### 30. parcelable2Bytes

`com.lzq.dawn.DawnBridge#parcelable2Bytes(Landroid/os/Parcelable;)[B`

**用途**：验证矩形编码字节非空且还原结果等于具有四条固定边界的预期值。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 显示换算使用中密度配置；格式化固定区域后在最终块恢复；图像最终回收位图

**完整调用**：
```kotlin
DawnBridge.parcelable2Bytes(expected)
```

**参数**：
- parcelable: android.os.Parcelable?；待编码的安卓可序列化对象

**预期**：矩形编码字节非空且还原结果等于具有四条固定边界的预期值。

**断言原文**：
```kotlin
assertEquals(expected, actual)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步转换并与固定预期比较；图像最终回收源及解码位图，区域设置在最终块恢复。

**示例入口**：[parcelableBridgeRoundTripsAndroidRect](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgePureExtrasTest.kt)

### 31. readFile2Bytes

`com.lzq.dawn.DawnBridge#readFile2Bytes(Ljava/io/File;)[B`

**用途**：验证文件读取结果等于固定的完整字节载荷。

**初始化与依赖**：
- 安卓接口二十八沙箱与文件输入输出基类初始化
- 文件路径仅位于应用缓存内本组唯一标识目录，清理由宿主系统回收站处理
- 回收环境依赖：视窗宿主使用系统脚本与系统回收接口，苹果宿主使用已安装回收命令，其余宿主使用桌面回收命令

**完整调用**：
```kotlin
DawnBridge.readFile2Bytes(target)
```

**参数**：
- file: java.io.File?；仅属于本用例的文件对象

**预期**：文件读取结果等于固定的完整字节载荷。

**断言原文**：
```kotlin
assertArrayEquals(payload, DawnBridge.readFile2Bytes(target))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步文件与流操作，流关闭由独立标志断言；清理前核对规范路径与所有权，系统回收进程最多等待二十秒，失败或超时保留失败，不退化成永久删除。被测删除接口只作用于自有夹具，本身不提供系统回收语义。

**示例入口**：[filePathExistenceAndChannelReadWriteReturnExpectedBytes](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeFileExtrasTest.kt)

### 32. runOnUiThread

`com.lzq.dawn.DawnBridge#runOnUiThread(Ljava/lang/Runnable;)V`

**用途**：验证主线程同步执行后列表立即恰含一个七。

**初始化与依赖**：
- 安卓接口二十八沙箱、暂停的主消息循环和文件输入输出基类初始化
- 命令用例要求宿主具有命令解释器；异步仅替换并关闭本用例的缓存池，之后恢复原入口

**完整调用**：
```kotlin
DawnBridge.runOnUiThread(Runnable { values += 7 })
```

**参数**：
- runnable: java.lang.Runnable；交由主线程执行的动作

**预期**：主线程同步执行后列表立即恰含一个七。

**断言原文**：
```kotlin
assertEquals(listOf(7), values)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 异步路径使用两秒截止时间、真实执行器和直接交付；成功、失败及运行中取消均观察终态交付完成，自有线程池结束后恢复原池引用。扫描文件保留为可回收报告证据。

**示例入口**：[runOnUiThreadExecutesImmediatelyOnThePausedMainLooper](../../../examples/gradual-integration/app/src/testCandidate/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeRuntimeExtrasTest.kt)

### 33. runOnUiThreadDelayed

`com.lzq.dawn.DawnBridge#runOnUiThreadDelayed(Ljava/lang/Runnable;J)V`

**用途**：验证请求延迟后列表为空，推进二十五毫秒后列表恰含一个七。

**初始化与依赖**：
- 安卓接口二十八沙箱、暂停的主消息循环和文件输入输出基类初始化
- 命令用例要求宿主具有命令解释器；异步仅替换并关闭本用例的缓存池，之后恢复原入口

**完整调用**：
```kotlin
DawnBridge.runOnUiThreadDelayed(Runnable { values += 7 }, 25L)
```

**参数**：
- runnable: java.lang.Runnable?；交由主线程执行的动作
- delayMillis: kotlin.Long；等待执行的毫秒数

**预期**：请求延迟后列表为空，推进二十五毫秒后列表恰含一个七。

**断言原文**：
```kotlin
assertEquals(listOf(7), values)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 异步路径使用两秒截止时间、真实执行器和直接交付；成功、失败及运行中取消均观察终态交付完成，自有线程池结束后恢复原池引用。扫描文件保留为可回收报告证据。

**示例入口**：[runOnUiThreadDelayedWaitsForTheRequestedMainLooperDelay](../../../examples/gradual-integration/app/src/testCandidate/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeRuntimeExtrasTest.kt)

### 34. serializable2Bytes

`com.lzq.dawn.DawnBridge#serializable2Bytes(Ljava/io/Serializable;)[B`

**用途**：验证固定可序列化字符串编码后能还原为相同字符串。

**初始化与依赖**：
- 安卓接口二十八沙箱与文件输入输出基类初始化
- 文件路径仅位于应用缓存内本组唯一标识目录，清理由宿主系统回收站处理
- 回收环境依赖：视窗宿主使用系统脚本与系统回收接口，苹果宿主使用已安装回收命令，其余宿主使用桌面回收命令

**完整调用**：
```kotlin
DawnBridge.serializable2Bytes(source)
```

**参数**：
- serializable: java.io.Serializable?；待编码的可序列化对象

**预期**：固定可序列化字符串编码后能还原为相同字符串。

**断言原文**：
```kotlin
assertEquals(source, DawnBridge.bytes2Object(bytes))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步文件与流操作，流关闭由独立标志断言；清理前核对规范路径与所有权，系统回收进程最多等待二十秒，失败或超时保留失败，不退化成永久删除。被测删除接口只作用于自有夹具，本身不提供系统回收语义。

**示例入口**：[serializableConversionsRoundTripValueAndRejectMalformedBytes](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeFileExtrasTest.kt)

### 35. uri2File

`com.lzq.dawn.DawnBridge#uri2File(Landroid/net/Uri;)Ljava/io/File;`

**用途**：真实内容地址还原到同一规范文件，文本和字节均与固定预期相同，读取流关闭；空地址返回空值。

**初始化与依赖**：
- 实际安装并运行消费者设备测试包，使用正常目标应用和正常合并的文件提供方
- 目标应用公开初始化门面，文件仅放在每个方法唯一拥有的缓存目录
- 不得增加授权名别名、路径策略注入、模拟文件或条件跳过

**完整调用**：
```kotlin
DawnBridge.uri2File(uri)
```

**参数**：
- uri: android.net.Uri?；待生成安装意图或还原文件的地址

**预期**：真实内容地址还原到同一规范文件，文本和字节均与固定预期相同，读取流关闭；空地址返回空值。

**断言原文**：
```kotlin
assertEquals(target.canonicalFile, restored.canonicalFile)
```

**已知边界**：
- 设备待验证；安装授权名运行时缺陷与空栈回退仍是已知边界，尚无设备通过结果。
- 同步读写真实自有文件；提供方及内容解析器走实际安卓实现，读取流在使用后关闭。方法结束保留自有缓存证据并输出规范路径，由调用方在任务结束时卸载清理，不永久删除或执行宿主回收命令。

**示例入口**：[fileUriBridgeRoundTripsTheSameAppOwnedFile](../../../examples/gradual-integration/app/src/androidTest/java/com/example/duskmvx/catalog/bridgeextras/BridgeProviderDeviceTest.kt)

### 36. writeFileFromBytes

`com.lzq.dawn.DawnBridge#writeFileFromBytes(Ljava/io/File;[B)Z`

**用途**：验证字节写入返回成功，读取结果恰等于固定载荷。

**初始化与依赖**：
- 安卓接口二十八沙箱与文件输入输出基类初始化
- 文件路径仅位于应用缓存内本组唯一标识目录，清理由宿主系统回收站处理
- 回收环境依赖：视窗宿主使用系统脚本与系统回收接口，苹果宿主使用已安装回收命令，其余宿主使用桌面回收命令

**完整调用**：
```kotlin
DawnBridge.writeFileFromBytes(target, payload)
```

**参数**：
- file: java.io.File?；仅属于本用例的文件对象
- bytes: kotlin.ByteArray?；待解码或还原的字节数组

**预期**：字节写入返回成功，读取结果恰等于固定载荷；目前写入结果通过另一代理读取，尚无标准文件读取交叉检查。

**断言原文**：
```kotlin
assertArrayEquals(payload, DawnBridge.readFile2Bytes(target))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。目前写入结果通过另一代理读取，尚无标准文件读取交叉检查。
- 同步文件与流操作，流关闭由独立标志断言；清理前核对规范路径与所有权，系统回收进程最多等待二十秒，失败或超时保留失败，不退化成永久删除。被测删除接口只作用于自有夹具，本身不提供系统回收语义。

**示例入口**：[filePathExistenceAndChannelReadWriteReturnExpectedBytes](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeFileExtrasTest.kt)

### 37. writeFileFromIS

`com.lzq.dawn.DawnBridge#writeFileFromIS(Ljava/lang/String;Ljava/io/InputStream;)Z`

**用途**：验证输入流写入成功后固定正文已落盘且输入流已关闭。

**初始化与依赖**：
- 安卓接口二十八沙箱与文件输入输出基类初始化
- 文件路径仅位于应用缓存内本组唯一标识目录，清理由宿主系统回收站处理
- 回收环境依赖：视窗宿主使用系统脚本与系统回收接口，苹果宿主使用已安装回收命令，其余宿主使用桌面回收命令

**完整调用**：
```kotlin
DawnBridge.writeFileFromIS(target.absolutePath, input)
```

**参数**：
- filePath: kotlin.String?；自有文件的绝对路径
- is: java.io.InputStream?；由方法消费并关闭的输入流

**预期**：输入流写入成功后固定正文已落盘且输入流已关闭。

**断言原文**：
```kotlin
assertEquals("gamma", target.readText())
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步文件与流操作，流关闭由独立标志断言；清理前核对规范路径与所有权，系统回收进程最多等待二十秒，失败或超时保留失败，不退化成永久删除。被测删除接口只作用于自有夹具，本身不提供系统回收语义。

**示例入口**：[stringAppendAndInputStreamWritesPersistExactTextAndCloseStream](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeFileExtrasTest.kt)

### 38. writeFileFromString

`com.lzq.dawn.DawnBridge#writeFileFromString(Ljava/lang/String;Ljava/lang/String;Z)Z`

**用途**：验证覆盖后追加的文件内容恰等于两个固定片段的顺序拼接。

**初始化与依赖**：
- 安卓接口二十八沙箱与文件输入输出基类初始化
- 文件路径仅位于应用缓存内本组唯一标识目录，清理由宿主系统回收站处理
- 回收环境依赖：视窗宿主使用系统脚本与系统回收接口，苹果宿主使用已安装回收命令，其余宿主使用桌面回收命令

**完整调用**：
```kotlin
DawnBridge.writeFileFromString(target.absolutePath, "+beta", true)
```

**参数**：
- filePath: kotlin.String?；自有文件的绝对路径
- content: kotlin.String?；待写入或发送的正文
- append: kotlin.Boolean；是否追加到原文件末尾

**预期**：覆盖后追加的文件内容恰等于两个固定片段的顺序拼接。

**断言原文**：
```kotlin
assertEquals("alpha+beta", target.readText())
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步文件与流操作，流关闭由独立标志断言；清理前核对规范路径与所有权，系统回收进程最多等待二十秒，失败或超时保留失败，不退化成永久删除。被测删除接口只作用于自有夹具，本身不提供系统回收语义。

**示例入口**：[stringAppendAndInputStreamWritesPersistExactTextAndCloseStream](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeFileExtrasTest.kt)


## 应用与系统意图

### 39. getCallIntent

`com.lzq.dawn.DawnBridge#getCallIntent(Ljava/lang/String;)Landroid/content/Intent;`

**用途**：验证通话动作、编码目的号码及新任务标志均符合固定输入。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 启动入口查询由本用例注册解析项；安装文件依赖合并的文件提供方配置
- 临时安装文件使用本组系统回收方法清理，要求宿主回收接口可用

**完整调用**：
```kotlin
DawnBridge.getCallIntent(number)
```

**参数**：
- phoneNumber: kotlin.String；应进行地址编码的目的电话号码

**预期**：通话动作、编码目的号码及新任务标志均符合固定输入。

**断言原文**：
```kotlin
assertEquals(Intent.ACTION_CALL, call.action)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步构造并检查意图，不实际拨号、安装、卸载或发短信。重启仅触发沙箱启动记录；临时安装文件经所有权核对后移入系统回收站。

**示例入口**：[callAndDialIntentsEncodeNumberAndUseTheirDistinctActions](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeIntentExtrasTest.kt)

### 40. getDialIntent

`com.lzq.dawn.DawnBridge#getDialIntent(Ljava/lang/String;)Landroid/content/Intent;`

**用途**：验证拨号动作、编码目的号码及新任务标志均符合固定输入。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 启动入口查询由本用例注册解析项；安装文件依赖合并的文件提供方配置
- 临时安装文件使用本组系统回收方法清理，要求宿主回收接口可用

**完整调用**：
```kotlin
DawnBridge.getDialIntent(number)
```

**参数**：
- phoneNumber: kotlin.String；应进行地址编码的目的电话号码

**预期**：拨号动作、编码目的号码及新任务标志均符合固定输入。

**断言原文**：
```kotlin
assertEquals(Intent.ACTION_DIAL, dial.action)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步构造并检查意图，不实际拨号、安装、卸载或发短信。重启仅触发沙箱启动记录；临时安装文件经所有权核对后移入系统回收站。

**示例入口**：[callAndDialIntentsEncodeNumberAndUseTheirDistinctActions](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeIntentExtrasTest.kt)

### 41. getInstallAppIntent

`com.lzq.dawn.DawnBridge#getInstallAppIntent(Landroid/net/Uri;)Landroid/content/Intent;`

**用途**：验证给定内容地址、安装包类型、只读授权及新任务标志均保持。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 启动入口查询由本用例注册解析项；安装文件依赖合并的文件提供方配置
- 临时安装文件使用本组系统回收方法清理，要求宿主回收接口可用

**完整调用**：
```kotlin
DawnBridge.getInstallAppIntent(supplied)
```

**参数**：
- uri: android.net.Uri?；待生成安装意图或还原文件的地址

**预期**：给定内容地址、安装包类型、只读授权及新任务标志均保持。

**断言原文**：
```kotlin
assertEquals(Intent.ACTION_VIEW, actual.action)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步构造并检查意图，不实际拨号、安装、卸载或发短信。重启仅触发沙箱启动记录；临时安装文件经所有权核对后移入系统回收站。

**示例入口**：[installIntentUriOverloadUsesArchiveMimeTypeAndReadGrant](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeIntentExtrasTest.kt)

### 42. getInstallAppIntent

`com.lzq.dawn.DawnBridge#getInstallAppIntent(Ljava/io/File;)Landroid/content/Intent;`

**用途**：安装文件意图具有查看动作、正常提供方完整地址、安装包类型及读取授权与新任务标志，地址能实际读回固定安装包字节。

**初始化与依赖**：
- 实际安装并运行消费者设备测试包，使用正常目标应用和正常合并的文件提供方
- 目标应用公开初始化门面，文件仅放在每个方法唯一拥有的缓存目录
- 不得增加授权名别名、路径策略注入、模拟文件或条件跳过

**完整调用**：
```kotlin
DawnBridge.getInstallAppIntent(archive)
```

**参数**：
- file: java.io.File?；仅属于本用例的文件对象

**预期**：安装文件意图具有查看动作、正常提供方完整地址、安装包类型及读取授权与新任务标志，地址能实际读回固定安装包字节。

**断言原文**：
```kotlin
assertEquals(expectedCacheUri(directory, archive.name), actual.data)
```

**已知边界**：
- 设备待验证；安装授权名运行时缺陷与空栈回退仍是已知边界，尚无设备通过结果。
- 同步读写真实自有文件；提供方及内容解析器走实际安卓实现，读取流在使用后关闭。方法结束保留自有缓存证据并输出规范路径，由调用方在任务结束时卸载清理，不永久删除或执行宿主回收命令。

**示例入口**：[installIntentFileOverloadConvertsOwnedArchiveThroughProvider](../../../examples/gradual-integration/app/src/androidTest/java/com/example/duskmvx/catalog/bridgeextras/BridgeProviderDeviceTest.kt)

### 43. getLaunchAppDetailsSettingsIntent

`com.lzq.dawn.DawnBridge#getLaunchAppDetailsSettingsIntent(Ljava/lang/String;Z)Landroid/content/Intent;`

**用途**：验证详情设置意图保持包名，布尔参数分别控制无新任务及新任务标志。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 启动入口查询由本用例注册解析项；安装文件依赖合并的文件提供方配置
- 临时安装文件使用本组系统回收方法清理，要求宿主回收接口可用

**完整调用**：
```kotlin
DawnBridge.getLaunchAppDetailsSettingsIntent(app.packageName, false)
```

**参数**：
- pkgName: kotlin.String；查询或构造意图的目标包名
- isNewTask: kotlin.Boolean；是否添加新任务标志

**预期**：详情设置意图保持包名，布尔参数分别控制无新任务及新任务标志。

**断言原文**：
```kotlin
assertEquals("android.settings.APPLICATION_DETAILS_SETTINGS", withoutNewTask.action)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步构造并检查意图，不实际拨号、安装、卸载或发短信。重启仅触发沙箱启动记录；临时安装文件经所有权核对后移入系统回收站。

**示例入口**：[detailsSettingsIntentPreservesPackageAndNewTaskChoice](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeIntentExtrasTest.kt)

### 44. getLaunchAppIntent

`com.lzq.dawn.DawnBridge#getLaunchAppIntent(Ljava/lang/String;)Landroid/content/Intent;`

**用途**：验证注册入口产生主入口动作、启动器分类、固定组件及新任务标志，未知包返回空值。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 启动入口查询由本用例注册解析项；安装文件依赖合并的文件提供方配置
- 临时安装文件使用本组系统回收方法清理，要求宿主回收接口可用

**完整调用**：
```kotlin
DawnBridge.getLaunchAppIntent(targetPackage)
```

**参数**：
- pkgName: kotlin.String?；查询或构造意图的目标包名

**预期**：注册入口产生主入口动作、启动器分类、固定组件及新任务标志，未知包返回空值。

**断言原文**：
```kotlin
assertEquals(Intent.ACTION_MAIN, actual.action)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步构造并检查意图，不实际拨号、安装、卸载或发短信。重启仅触发沙箱启动记录；临时安装文件经所有权核对后移入系统回收站。

**示例入口**：[installedPackageLaunchUsesResolvedLauncherComponent](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeIntentExtrasTest.kt)

### 45. getSendSmsIntent

`com.lzq.dawn.DawnBridge#getSendSmsIntent(Ljava/lang/String;Ljava/lang/String;)Landroid/content/Intent;`

**用途**：验证短信意图保持编码号码、固定正文及发送动作和新任务标志。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 启动入口查询由本用例注册解析项；安装文件依赖合并的文件提供方配置
- 临时安装文件使用本组系统回收方法清理，要求宿主回收接口可用

**完整调用**：
```kotlin
DawnBridge.getSendSmsIntent("+15550102000", "Bridge message")
```

**参数**：
- phoneNumber: kotlin.String；应进行地址编码的目的电话号码
- content: kotlin.String?；待写入或发送的正文

**预期**：短信意图保持编码号码、固定正文及发送动作和新任务标志。

**断言原文**：
```kotlin
assertEquals(Intent.ACTION_SENDTO, actual.action)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步构造并检查意图，不实际拨号、安装、卸载或发短信。重启仅触发沙箱启动记录；临时安装文件经所有权核对后移入系统回收站。

**示例入口**：[smsIntentPreservesBodyAndEncodedDestination](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeIntentExtrasTest.kt)

### 46. getUninstallAppIntent

`com.lzq.dawn.DawnBridge#getUninstallAppIntent(Ljava/lang/String;)Landroid/content/Intent;`

**用途**：验证卸载意图具有删除动作、固定包名地址及新任务标志。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 启动入口查询由本用例注册解析项；安装文件依赖合并的文件提供方配置
- 临时安装文件使用本组系统回收方法清理，要求宿主回收接口可用

**完整调用**：
```kotlin
DawnBridge.getUninstallAppIntent("com.example.bridge.target")
```

**参数**：
- pkgName: kotlin.String；查询或构造意图的目标包名

**预期**：卸载意图具有删除动作、固定包名地址及新任务标志。

**断言原文**：
```kotlin
assertEquals(Intent.ACTION_DELETE, actual.action)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步构造并检查意图，不实际拨号、安装、卸载或发短信。重启仅触发沙箱启动记录；临时安装文件经所有权核对后移入系统回收站。

**示例入口**：[uninstallIntentTargetsRequestedPackage](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeIntentExtrasTest.kt)

### 47. isAppInstalled

`com.lzq.dawn.DawnBridge#isAppInstalled(Ljava/lang/String;)Z`

**用途**：验证当前应用安装为真，缺失包及空包名为假。

**初始化与依赖**：
- 安卓接口二十八沙箱、暂停的主消息循环和文件输入输出基类初始化
- 命令用例要求宿主具有命令解释器；异步仅替换并关闭本用例的缓存池，之后恢复原入口

**完整调用**：
```kotlin
DawnBridge.isAppInstalled(app.packageName)
```

**参数**：
- pkgName: kotlin.String?；查询或构造意图的目标包名

**预期**：当前应用安装为真，缺失包及空包名为假。

**断言原文**：
```kotlin
assertTrue(DawnBridge.isAppInstalled(app.packageName))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 异步路径使用两秒截止时间、真实执行器和直接交付；成功、失败及运行中取消均观察终态交付完成，自有线程池结束后恢复原池引用。扫描文件保留为可回收报告证据。

**示例入口**：[packageDebugAndInstallationPropertiesFollowApplicationManagerState](../../../examples/gradual-integration/app/src/testCandidate/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeRuntimeExtrasTest.kt)

### 48. isIntentAvailable

`com.lzq.dawn.DawnBridge#isIntentAvailable(Landroid/content/Intent;)Z`

**用途**：验证注册解析项后意图可用，未注册动作不可用。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 启动入口查询由本用例注册解析项；安装文件依赖合并的文件提供方配置
- 临时安装文件使用本组系统回收方法清理，要求宿主回收接口可用

**完整调用**：
```kotlin
DawnBridge.isIntentAvailable(supplied)
```

**参数**：
- intent: android.content.Intent?；待查询可用性的意图

**预期**：注册解析项后意图可用，未注册动作不可用。

**断言原文**：
```kotlin
assertTrue(DawnBridge.isIntentAvailable(supplied))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步构造并检查意图，不实际拨号、安装、卸载或发短信。重启仅触发沙箱启动记录；临时安装文件经所有权核对后移入系统回收站。

**示例入口**：[intentAvailabilityReflectsRegisteredResolver](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeIntentExtrasTest.kt)

### 49. notifySystemToScan

`com.lzq.dawn.DawnBridge#notifySystemToScan(Ljava/io/File;)V`

**用途**：验证扫描记录包含自有既有文件且固定内容保持。

**初始化与依赖**：
- 安卓接口二十八沙箱、暂停的主消息循环和文件输入输出基类初始化
- 命令用例要求宿主具有命令解释器；异步仅替换并关闭本用例的缓存池，之后恢复原入口

**完整调用**：
```kotlin
DawnBridge.notifySystemToScan(target)
```

**参数**：
- file: java.io.File?；仅属于本用例的文件对象

**预期**：扫描记录包含自有既有文件且固定内容保持；尚未断言没有额外扫描记录。

**断言原文**：
```kotlin
assertTrue(ShadowMediaScannerConnection.getSavedPaths().contains(target.absolutePath))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。尚未断言没有额外扫描记录。
- 异步路径使用两秒截止时间、真实执行器和直接交付；成功、失败及运行中取消均观察终态交付完成，自有线程池结束后恢复原池引用。扫描文件保留为可回收报告证据。

**示例入口**：[notifySystemToScanRecordsOnlyTheOwnedExistingFile](../../../examples/gradual-integration/app/src/testCandidate/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeRuntimeExtrasTest.kt)

### 50. appScreenWidth

`com.lzq.dawn.DawnBridge#property:appScreenWidth():kotlin.Int`

**用途**：验证屏幕宽度等于当前中密度显示指标的宽度。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 显示换算使用中密度配置；格式化固定区域后在最终块恢复；图像最终回收位图

**完整调用**：
```kotlin
DawnBridge.appScreenWidth
```

**预期**：屏幕宽度等于当前中密度显示指标的宽度。

**断言原文**：
```kotlin
assertEquals(app.resources.displayMetrics.widthPixels, DawnBridge.appScreenWidth)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步转换并与固定预期比较；图像最终回收源及解码位图，区域设置在最终块恢复。

**示例入口**：[appScreenWidthMatchesMdpiWindowMetrics](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgePureExtrasTest.kt)

### 51. applicationByReflect

`com.lzq.dawn.DawnBridge#property:applicationByReflect():android.app.Application?`

**用途**：验证反射获得的应用与受控应用是同一对象。

**初始化与依赖**：
- 安卓接口二十八沙箱、暂停的主消息循环和文件输入输出基类初始化
- 命令用例要求宿主具有命令解释器；异步仅替换并关闭本用例的缓存池，之后恢复原入口

**完整调用**：
```kotlin
DawnBridge.applicationByReflect
```

**预期**：反射获得的应用与受控应用是同一对象。

**断言原文**：
```kotlin
assertSame(app, DawnBridge.applicationByReflect)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 异步路径使用两秒截止时间、真实执行器和直接交付；成功、失败及运行中取消均观察终态交付完成，自有线程池结束后恢复原池引用。扫描文件保留为可回收报告证据。

**示例入口**：[applicationByReflectReturnsTheInitializedConsumerApplication](../../../examples/gradual-integration/app/src/testCandidate/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeRuntimeExtrasTest.kt)

### 52. isAppDebug

`com.lzq.dawn.DawnBridge#property:isAppDebug():kotlin.Boolean`

**用途**：验证调试属性等于从应用信息独立读取的调试标志位。

**初始化与依赖**：
- 安卓接口二十八沙箱、暂停的主消息循环和文件输入输出基类初始化
- 命令用例要求宿主具有命令解释器；异步仅替换并关闭本用例的缓存池，之后恢复原入口

**完整调用**：
```kotlin
DawnBridge.isAppDebug
```

**预期**：调试属性等于从应用信息独立读取的调试标志位。

**断言原文**：
```kotlin
assertEquals(expectedDebug, DawnBridge.isAppDebug)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 异步路径使用两秒截止时间、真实执行器和直接交付；成功、失败及运行中取消均观察终态交付完成，自有线程池结束后恢复原池引用。扫描文件保留为可回收报告证据。

**示例入口**：[packageDebugAndInstallationPropertiesFollowApplicationManagerState](../../../examples/gradual-integration/app/src/testCandidate/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeRuntimeExtrasTest.kt)


## 序列化

### 53. fromJson

`com.lzq.dawn.DawnBridge#fromJson(Ljava/lang/String;Ljava/lang/reflect/Type;)Ljava/lang/Object;`

**用途**：验证参数化列表的三项整数分别为三、八、十三。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 显示换算使用中密度配置；格式化固定区域后在最终块恢复；图像最终回收位图

**完整调用**：
```kotlin
DawnBridge.fromJson("[3,8,13]", type)
```

**参数**：
- json: kotlin.String?；待解析的固定文本
- type: java.lang.reflect.Type?；用于保留泛型信息的目标类型

**预期**：参数化列表的三项整数分别为三、八、十三。

**断言原文**：
```kotlin
assertEquals(listOf(3, 8, 13), result)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步转换并与固定预期比较；图像最终回收源及解码位图，区域设置在最终块恢复。

**示例入口**：[fromJsonReadsParameterizedList](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgePureExtrasTest.kt)

### 54. toJson

`com.lzq.dawn.DawnBridge#toJson(Ljava/lang/Object;)Ljava/lang/String;`

**用途**：验证紧凑序列化文本的键顺序及两项固定值均符合预期。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 显示换算使用中密度配置；格式化固定区域后在最终块恢复；图像最终回收位图

**完整调用**：
```kotlin
DawnBridge.toJson(value)
```

**参数**：
- object: kotlin.Any?；需要序列化为文本的输入值

**预期**：紧凑序列化文本的键顺序及两项固定值均符合预期。

**断言原文**：
```kotlin
assertEquals("""{"name":"Dawn","count":83}""", DawnBridge.toJson(value))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步转换并与固定预期比较；图像最终回收源及解码位图，区域设置在最终块恢复。

**示例入口**：[toJsonPreservesInsertionOrderAndValues](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgePureExtrasTest.kt)


## 字符串与格式化

### 55. equals

`com.lzq.dawn.DawnBridge#equals(Ljava/lang/CharSequence;Ljava/lang/CharSequence;)Z`

**用途**：验证内容相同的字符序列比较为真，大小写不同为假，两个空值相等。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 显示换算使用中密度配置；格式化固定区域后在最终块恢复；图像最终回收位图

**完整调用**：
```kotlin
DawnBridge.equals("Dawn", StringBuilder("Dawn"))
```

**参数**：
- s1: kotlin.CharSequence?；第一个待按内容比较的字符序列
- s2: kotlin.CharSequence?；第二个待按内容比较的字符序列

**预期**：内容相同的字符序列比较为真，大小写不同为假，两个空值相等。

**断言原文**：
```kotlin
assertTrue(DawnBridge.equals("Dawn", StringBuilder("Dawn")))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步转换并与固定预期比较；图像最终回收源及解码位图，区域设置在最终块恢复。

**示例入口**：[equalsComparesCharSequenceContents](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgePureExtrasTest.kt)

### 56. format

`com.lzq.dawn.DawnBridge#format(Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/String;`

**用途**：验证整数占位符替换为固定数值并产生预期文本。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 显示换算使用中密度配置；格式化固定区域后在最终块恢复；图像最终回收位图

**完整调用**：
```kotlin
DawnBridge.format("Dusk %d", 83)
```

**参数**：
- str: kotlin.String?；带占位符的待格式化文本
- args: kotlin.Array<out kotlin.Any?>；依次代入格式占位符的值

**预期**：整数占位符替换为固定数值并产生预期文本。

**断言原文**：
```kotlin
assertEquals("Dusk 83", DawnBridge.format("Dusk %d", 83))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步转换并与固定预期比较；图像最终回收源及解码位图，区域设置在最终块恢复。

**示例入口**：[formatSubstitutesFixedArguments](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgePureExtrasTest.kt)

### 57. getClassName

`com.lzq.dawn.DawnBridge#getClassName(Ljava/lang/String;)Ljava/lang/Class;`

**用途**：验证基本类型别名解析为整数原始类型，已知类名解析为字符串类，空名称返回空值。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 显示换算使用中密度配置；格式化固定区域后在最终块恢复；图像最终回收位图

**完整调用**：
```kotlin
DawnBridge.getClassName("int")
```

**参数**：
- paramType: kotlin.String?；基本类型别名或完整类名

**预期**：基本类型别名解析为整数原始类型，已知类名解析为字符串类，空名称返回空值。

**断言原文**：
```kotlin
assertSame(Int::class.javaPrimitiveType, DawnBridge.getClassName("int"))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步转换并与固定预期比较；图像最终回收源及解码位图，区域设置在最终块恢复。

**示例入口**：[getClassNameMapsPrimitiveAndLoadsKnownJvmType](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgePureExtrasTest.kt)

### 58. getString

`com.lzq.dawn.DawnBridge#getString(I)Ljava/lang/String;`

**用途**：验证无格式参数重载返回应用资源中相同的系统确定按钮文本。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 启动入口查询由本用例注册解析项；安装文件依赖合并的文件提供方配置
- 临时安装文件使用本组系统回收方法清理，要求宿主回收接口可用

**完整调用**：
```kotlin
DawnBridge.getString(android.R.string.ok)
```

**参数**：
- id: kotlin.Int；应用或系统的字符串资源编号

**预期**：无格式参数重载返回应用资源中相同的系统确定按钮文本。

**断言原文**：
```kotlin
assertEquals(expected, DawnBridge.getString(android.R.string.ok))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步构造并检查意图，不实际拨号、安装、卸载或发短信。重启仅触发沙箱启动记录；临时安装文件经所有权核对后移入系统回收站。

**示例入口**：[bothStringResourceOverloadsReadApplicationResources](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeIntentExtrasTest.kt)

### 59. getString

`com.lzq.dawn.DawnBridge#getString(I[Ljava/lang/Object;)Ljava/lang/String;`

**用途**：验证带参数重载返回系统确定按钮文本。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 启动入口查询由本用例注册解析项；安装文件依赖合并的文件提供方配置
- 临时安装文件使用本组系统回收方法清理，要求宿主回收接口可用

**完整调用**：
```kotlin
DawnBridge.getString(android.R.string.ok, "unused extra")
```

**参数**：
- id: kotlin.Int；应用或系统的字符串资源编号
- formatArgs: kotlin.Array<out kotlin.Any?>；按顺序代入资源占位符的值

**预期**：带参数重载返回系统确定按钮文本；资源不含占位符，尚未证明参数替换语义。

**断言原文**：
```kotlin
assertEquals(expected, DawnBridge.getString(android.R.string.ok, "unused extra"))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。资源不含占位符，尚未证明参数替换语义。
- 同步构造并检查意图，不实际拨号、安装、卸载或发短信。重启仅触发沙箱启动记录；临时安装文件经所有权核对后移入系统回收站。

**示例入口**：[bothStringResourceOverloadsReadApplicationResources](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeIntentExtrasTest.kt)

### 60. hashTemplate

`com.lzq.dawn.DawnBridge#hashTemplate([BLjava/lang/String;)[B`

**用途**：验证固定载荷的散列字节等于标准实现，未知算法返回空值。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 显示换算使用中密度配置；格式化固定区域后在最终块恢复；图像最终回收位图

**完整调用**：
```kotlin
DawnBridge.hashTemplate(payload, "SHA-256")
```

**参数**：
- data: kotlin.ByteArray?；待计算摘要或写入的固定字节载荷
- algorithm: kotlin.String?；消息摘要算法名称

**预期**：固定载荷的散列字节等于标准实现，未知算法返回空值。

**断言原文**：
```kotlin
assertArrayEquals(expected, DawnBridge.hashTemplate(payload, "SHA-256"))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步转换并与固定预期比较；图像最终回收源及解码位图，区域设置在最终块恢复。

**示例入口**：[hashTemplateMatchesPlatformSha256](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgePureExtrasTest.kt)

### 61. isSpace

`com.lzq.dawn.DawnBridge#isSpace(Ljava/lang/String;)Z`

**用途**：验证空值及纯空白为真，非空白文本为假。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 显示换算使用中密度配置；格式化固定区域后在最终块恢复；图像最终回收位图

**完整调用**：
```kotlin
DawnBridge.isSpace("   ")
```

**参数**：
- s: kotlin.String?；待判断空白的文本

**预期**：空值及纯空白为真，非空白文本为假。

**断言原文**：
```kotlin
assertTrue(DawnBridge.isSpace("   "))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步转换并与固定预期比较；图像最终回收源及解码位图，区域设置在最终块恢复。

**示例入口**：[isSpaceRecognizesNullAndWhitespace](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgePureExtrasTest.kt)


## 屏幕密度

### 62. dp2px

`com.lzq.dawn.DawnBridge#dp2px(F)I`

**用途**：验证中密度下十二逻辑像素转换为十二物理像素。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 显示换算使用中密度配置；格式化固定区域后在最终块恢复；图像最终回收位图

**完整调用**：
```kotlin
DawnBridge.dp2px(12f)
```

**参数**：
- dpValue: kotlin.Float；逻辑像素输入值

**预期**：中密度下十二逻辑像素转换为十二物理像素。

**断言原文**：
```kotlin
assertEquals(12, DawnBridge.dp2px(12f))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步转换并与固定预期比较；图像最终回收源及解码位图，区域设置在最终块恢复。

**示例入口**：[dp2pxUsesMdpiMetrics](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgePureExtrasTest.kt)

### 63. millis2FitTimeSpan

`com.lzq.dawn.DawnBridge#millis2FitTimeSpan(JI)Ljava/lang/String;`

**用途**：验证固定毫秒数按五级精度输出完整时间文本，零精度返回空值。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 显示换算使用中密度配置；格式化固定区域后在最终块恢复；图像最终回收位图

**完整调用**：
```kotlin
DawnBridge.millis2FitTimeSpan(90_061_001L, 5)
```

**参数**：
- millis: kotlin.Long；需要分解的总毫秒数
- precision: kotlin.Int；保留的最大时间单位个数

**预期**：固定毫秒数按五级精度输出完整时间文本，零精度返回空值。

**断言原文**：
```kotlin
assertEquals("1天1小时1分钟1秒1毫秒", DawnBridge.millis2FitTimeSpan(90_061_001L, 5))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步转换并与固定预期比较；图像最终回收源及解码位图，区域设置在最终块恢复。

**示例入口**：[millis2FitTimeSpanFormatsAllUnitsAtRequestedPrecision](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgePureExtrasTest.kt)

### 64. foregroundProcessName

`com.lzq.dawn.DawnBridge#property:foregroundProcessName():kotlin.String?`

**用途**：验证前台进程名等于受控前台进程的包名。

**初始化与依赖**：
- 安卓接口二十八沙箱、暂停的主消息循环和文件输入输出基类初始化
- 命令用例要求宿主具有命令解释器；异步仅替换并关闭本用例的缓存池，之后恢复原入口

**完整调用**：
```kotlin
DawnBridge.foregroundProcessName
```

**预期**：前台进程名等于受控前台进程的包名。

**断言原文**：
```kotlin
assertEquals(app.packageName, DawnBridge.foregroundProcessName)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 异步路径使用两秒截止时间、真实执行器和直接交付；成功、失败及运行中取消均观察终态交付完成，自有线程池结束后恢复原池引用。扫描文件保留为可回收报告证据。

**示例入口**：[processPropertiesFollowTheControlledForegroundProcess](../../../examples/gradual-integration/app/src/testCandidate/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeRuntimeExtrasTest.kt)

### 65. px2dp

`com.lzq.dawn.DawnBridge#px2dp(F)I`

**用途**：验证中密度下十二物理像素转换为十二逻辑像素。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 显示换算使用中密度配置；格式化固定区域后在最终块恢复；图像最终回收位图

**完整调用**：
```kotlin
DawnBridge.px2dp(12f)
```

**参数**：
- pxValue: kotlin.Float；物理像素输入值

**预期**：中密度下十二物理像素转换为十二逻辑像素。

**断言原文**：
```kotlin
assertEquals(12, DawnBridge.px2dp(12f))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步转换并与固定预期比较；图像最终回收源及解码位图，区域设置在最终块恢复。

**示例入口**：[px2dpUsesMdpiMetrics](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgePureExtrasTest.kt)

### 66. px2sp

`com.lzq.dawn.DawnBridge#px2sp(F)I`

**用途**：验证中密度及默认字体缩放下十二物理像素转换为十二字体逻辑像素。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 显示换算使用中密度配置；格式化固定区域后在最终块恢复；图像最终回收位图

**完整调用**：
```kotlin
DawnBridge.px2sp(12f)
```

**参数**：
- pxValue: kotlin.Float；物理像素输入值

**预期**：中密度及默认字体缩放下十二物理像素转换为十二字体逻辑像素。

**断言原文**：
```kotlin
assertEquals(12, DawnBridge.px2sp(12f))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步转换并与固定预期比较；图像最终回收源及解码位图，区域设置在最终块恢复。

**示例入口**：[px2spUsesMdpiMetrics](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgePureExtrasTest.kt)

### 67. sp2px

`com.lzq.dawn.DawnBridge#sp2px(F)I`

**用途**：验证中密度及默认字体缩放下十二字体逻辑像素转换为十二物理像素。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 显示换算使用中密度配置；格式化固定区域后在最终块恢复；图像最终回收位图

**完整调用**：
```kotlin
DawnBridge.sp2px(12f)
```

**参数**：
- spValue: kotlin.Float；字体逻辑像素输入值

**预期**：中密度及默认字体缩放下十二字体逻辑像素转换为十二物理像素。

**断言原文**：
```kotlin
assertEquals(12, DawnBridge.sp2px(12f))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步转换并与固定预期比较；图像最终回收源及解码位图，区域设置在最终块恢复。

**示例入口**：[sp2pxUsesMdpiMetrics](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgePureExtrasTest.kt)


## 进程、通知与执行

### 68. doAsync

`com.lzq.dawn.DawnBridge#doAsync(Lcom/lzq/dawn/DawnBridge$Task;)Lcom/lzq/dawn/DawnBridge$Task;`

**用途**：验证原任务被返回，限时内仅交付一次四十二并完成清理。

**初始化与依赖**：
- 安卓接口二十八沙箱、暂停的主消息循环和文件输入输出基类初始化
- 命令用例要求宿主具有命令解释器；异步仅替换并关闭本用例的缓存池，之后恢复原入口

**完整调用**：
```kotlin
DawnBridge.doAsync(task)
```

**参数**：
- task: com.lzq.dawn.DawnBridge.Task<T>；提交给缓存执行器的任务对象

**预期**：原任务被返回，限时内仅交付一次四十二并完成清理；另有真实失败和运行中取消用例，全部使用自有池并恢复原池入口。

**断言原文**：
```kotlin
assertEquals(42, result.get())
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 异步路径使用两秒截止时间、真实执行器和直接交付；成功、失败及运行中取消均观察终态交付完成，自有线程池结束后恢复原池引用。扫描文件保留为可回收报告证据。

**示例入口**：[doAsyncReturnsSameTaskAndDeliversOneSuccessfulResult](../../../examples/gradual-integration/app/src/testCandidate/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeRuntimeExtrasTest.kt)

### 69. getNotification

`com.lzq.dawn.DawnBridge#getNotification(Lcom/lzq/dawn/util/notification/ChannelConfig;Lcom/lzq/dawn/DawnBridge$Consumer;)Landroid/app/Notification;`

**用途**：验证指定自有通知通道被创建，通知使用同一通道且标题和正文由消费者回调写入。

**初始化与依赖**：
- 安卓接口三十三沙箱与服务通知测试应用
- 服务通知夹具提供受控服务列表和自有通知通道，结束时关闭并还原

**完整调用**：
```kotlin
DawnBridge.getNotification(config, consumer)
```

**参数**：
- channelConfig: com.lzq.dawn.util.notification.ChannelConfig?；通知通道标识、名称和重要性配置
- consumer: com.lzq.dawn.DawnBridge.Consumer<androidx.core.app.NotificationCompat.Builder?>?；负责设置通知内容的消费者回调

**预期**：指定自有通知通道被创建，通知使用同一通道且标题和正文由消费者回调写入。

**断言原文**：
```kotlin
assertEquals(title, notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步读取服务或构建通知，消费者在构建过程中写入内容；最终块关闭夹具。不实际发布通知。

**示例入口**：[getNotificationCreatesTheOwnedChannelAndAppliesConsumerContent](../../../examples/gradual-integration/app/src/testCandidate/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeRuntimeExtrasTest.kt)

### 70. isServiceRunning

`com.lzq.dawn.DawnBridge#isServiceRunning(Ljava/lang/String;)Z`

**用途**：验证运行服务列表有目标时为真，缺失目标或清空列表后为假。

**初始化与依赖**：
- 安卓接口三十三沙箱与服务通知测试应用
- 服务通知夹具提供受控服务列表和自有通知通道，结束时关闭并还原

**完整调用**：
```kotlin
DawnBridge.isServiceRunning(target.name)
```

**参数**：
- className: kotlin.String?；查询运行服务的完整类名

**预期**：运行服务列表有目标时为真，缺失目标或清空列表后为假。

**断言原文**：
```kotlin
assertTrue(DawnBridge.isServiceRunning(target.name))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步读取服务或构建通知，消费者在构建过程中写入内容；最终块关闭夹具。不实际发布通知。

**示例入口**：[isServiceRunningReadsTheControlledRunningServiceList](../../../examples/gradual-integration/app/src/testCandidate/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeRuntimeExtrasTest.kt)

### 71. currentProcessName

`com.lzq.dawn.DawnBridge#property:currentProcessName():kotlin.String`

**用途**：验证当前进程名等于受控应用包名。

**初始化与依赖**：
- 安卓接口二十八沙箱、暂停的主消息循环和文件输入输出基类初始化
- 命令用例要求宿主具有命令解释器；异步仅替换并关闭本用例的缓存池，之后恢复原入口

**完整调用**：
```kotlin
DawnBridge.currentProcessName
```

**预期**：当前进程名等于受控应用包名。

**断言原文**：
```kotlin
assertEquals(app.packageName, DawnBridge.currentProcessName)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 异步路径使用两秒截止时间、真实执行器和直接交付；成功、失败及运行中取消均观察终态交付完成，自有线程池结束后恢复原池引用。扫描文件保留为可回收报告证据。

**示例入口**：[processPropertiesFollowTheControlledForegroundProcess](../../../examples/gradual-integration/app/src/testCandidate/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeRuntimeExtrasTest.kt)

### 72. isMainProcess

`com.lzq.dawn.DawnBridge#property:isMainProcess():kotlin.Boolean`

**用途**：验证受控当前进程属于应用包时主进程属性为真。

**初始化与依赖**：
- 安卓接口二十八沙箱、暂停的主消息循环和文件输入输出基类初始化
- 命令用例要求宿主具有命令解释器；异步仅替换并关闭本用例的缓存池，之后恢复原入口

**完整调用**：
```kotlin
DawnBridge.isMainProcess
```

**预期**：受控当前进程属于应用包时主进程属性为真。

**断言原文**：
```kotlin
assertTrue(DawnBridge.isMainProcess)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 异步路径使用两秒截止时间、真实执行器和直接交付；成功、失败及运行中取消均观察终态交付完成，自有线程池结束后恢复原池引用。扫描文件保留为可回收报告证据。

**示例入口**：[processPropertiesFollowTheControlledForegroundProcess](../../../examples/gradual-integration/app/src/testCandidate/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeRuntimeExtrasTest.kt)


## 属性与运行环境

### 73. gson4LogUtils

`com.lzq.dawn.DawnBridge#property:gson4LogUtils():com.google.gson.Gson?`

**用途**：验证日志序列化器输出带缩进的固定文本并保留空值字段。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 显示换算使用中密度配置；格式化固定区域后在最终块恢复；图像最终回收位图

**完整调用**：
```kotlin
DawnBridge.gson4LogUtils
```

**预期**：日志序列化器输出带缩进的固定文本并保留空值字段。

**断言原文**：
```kotlin
assertEquals(
            """{
  "name": "Dawn",
  "optional": null
}""",
            gson!!.toJson(value)
        )
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步转换并与固定预期比较；图像最终回收源及解码位图，区域设置在最终块恢复。

**示例入口**：[gson4LogUtilsFormatsAndSerializesNullFields](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgePureExtrasTest.kt)

### 74. isDebug

`com.lzq.dawn.DawnBridge#property:isDebug():kotlin.Boolean`

**用途**：验证显式使用非调试标志初始化后公开属性为假。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 显示换算使用中密度配置；格式化固定区域后在最终块恢复；图像最终回收位图

**完整调用**：
```kotlin
DawnBridge.isDebug
```

**预期**：显式使用非调试标志初始化后公开属性为假。

**断言原文**：
```kotlin
assertFalse(DawnBridge.isDebug)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步转换并与固定预期比较；图像最终回收源及解码位图，区域设置在最终块恢复。

**示例入口**：[isDebugReflectsExplicitInitializationFlag](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgePureExtrasTest.kt)

### 75. isGrantedDrawOverlays

`com.lzq.dawn.DawnBridge#property:isGrantedDrawOverlays():kotlin.Boolean`

**用途**：验证悬浮窗属性等于平台设置接口结果。

**初始化与依赖**：
- 安卓接口二十八沙箱、暂停的主消息循环和文件输入输出基类初始化
- 命令用例要求宿主具有命令解释器；异步仅替换并关闭本用例的缓存池，之后恢复原入口

**完整调用**：
```kotlin
DawnBridge.isGrantedDrawOverlays
```

**预期**：悬浮窗属性等于平台设置接口结果；未显式切换授权状态。

**断言原文**：
```kotlin
assertEquals(Settings.canDrawOverlays(app), DawnBridge.isGrantedDrawOverlays)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。未显式切换授权状态。
- 异步路径使用两秒截止时间、真实执行器和直接交付；成功、失败及运行中取消均观察终态交付完成，自有线程池结束后恢复原池引用。扫描文件保留为可回收报告证据。

**示例入口**：[drawOverlayPropertyMatchesThePlatformSettingsGrant](../../../examples/gradual-integration/app/src/testCandidate/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeRuntimeExtrasTest.kt)

### 76. isSDCardEnableByEnvironment

`com.lzq.dawn.DawnBridge#property:isSDCardEnableByEnvironment():kotlin.Boolean`

**用途**：验证未挂载为假、挂载为真，最后恢复挂载状态。

**初始化与依赖**：
- 安卓接口二十八沙箱、暂停的主消息循环和文件输入输出基类初始化
- 命令用例要求宿主具有命令解释器；异步仅替换并关闭本用例的缓存池，之后恢复原入口

**完整调用**：
```kotlin
DawnBridge.isSDCardEnableByEnvironment
```

**预期**：未挂载为假、挂载为真，最后恢复挂载状态。

**断言原文**：
```kotlin
assertFalse(DawnBridge.isSDCardEnableByEnvironment)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 异步路径使用两秒截止时间、真实执行器和直接交付；成功、失败及运行中取消均观察终态交付完成，自有线程池结束后恢复原池引用。扫描文件保留为可回收报告证据。

**示例入口**：[sdCardPropertyTracksMountedAndUnmountedEnvironmentStates](../../../examples/gradual-integration/app/src/testCandidate/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeRuntimeExtrasTest.kt)


## 其他

### 77. byte2FitMemorySize

`com.lzq.dawn.DawnBridge#byte2FitMemorySize(J)Ljava/lang/String;`

**用途**：验证一千零二十四字节输出三位小数的二进制单位文本，零字节输出零值文本。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 显示换算使用中密度配置；格式化固定区域后在最终块恢复；图像最终回收位图

**完整调用**：
```kotlin
DawnBridge.byte2FitMemorySize(1024L)
```

**参数**：
- byteSize: kotlin.Long；以字节为单位的大小

**预期**：一千零二十四字节输出三位小数的二进制单位文本，零字节输出零值文本。

**断言原文**：
```kotlin
assertEquals("1.000KB", DawnBridge.byte2FitMemorySize(1024L))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步转换并与固定预期比较；图像最终回收源及解码位图，区域设置在最终块恢复。

**示例入口**：[byte2FitMemorySizeUsesBinaryUnitBoundary](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgePureExtrasTest.kt)

### 78. createOrExistsDir

`com.lzq.dawn.DawnBridge#createOrExistsDir(Ljava/io/File;)Z`

**用途**：验证创建的父目录确实存在并为目录。

**初始化与依赖**：
- 安卓接口二十八沙箱与文件输入输出基类初始化
- 文件路径仅位于应用缓存内本组唯一标识目录，清理由宿主系统回收站处理
- 回收环境依赖：视窗宿主使用系统脚本与系统回收接口，苹果宿主使用已安装回收命令，其余宿主使用桌面回收命令

**完整调用**：
```kotlin
DawnBridge.createOrExistsDir(nested.parentFile)
```

**参数**：
- file: java.io.File?；仅属于本用例的文件对象

**预期**：创建的父目录确实存在并为目录。

**断言原文**：
```kotlin
assertTrue(nested.parentFile!!.isDirectory)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步文件与流操作，流关闭由独立标志断言；清理前核对规范路径与所有权，系统回收进程最多等待二十秒，失败或超时保留失败，不退化成永久删除。被测删除接口只作用于自有夹具，本身不提供系统回收语义。

**示例入口**：[createDirectoryFileAndDeleteOldFileAffectOnlyOwnedPaths](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeFileExtrasTest.kt)

### 79. deleteAllInDir

`com.lzq.dawn.DawnBridge#deleteAllInDir(Ljava/io/File;)Z`

**用途**：验证清空后保留根目录且子项数量为零。

**初始化与依赖**：
- 安卓接口二十八沙箱与文件输入输出基类初始化
- 文件路径仅位于应用缓存内本组唯一标识目录，清理由宿主系统回收站处理
- 回收环境依赖：视窗宿主使用系统脚本与系统回收接口，苹果宿主使用已安装回收命令，其余宿主使用桌面回收命令

**完整调用**：
```kotlin
DawnBridge.deleteAllInDir(directory)
```

**参数**：
- dir: java.io.File?；仅属于本用例的目录

**预期**：清空后保留根目录且子项数量为零。

**断言原文**：
```kotlin
assertEquals(0, directory.listFiles()!!.size)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步文件与流操作，流关闭由独立标志断言；清理前核对规范路径与所有权，系统回收进程最多等待二十秒，失败或超时保留失败，不退化成永久删除。被测删除接口只作用于自有夹具，本身不提供系统回收语义。

**示例入口**：[deleteAllInDirRemovesNestedOwnedFilesButKeepsRootDirectory](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeFileExtrasTest.kt)

### 80. execCmd

`com.lzq.dawn.DawnBridge#execCmd(Ljava/lang/String;Z)Lcom/lzq/dawn/util/execution/shell/CommandResult;`

**用途**：验证固定无特权命令退出码为零且成功输出含固定文本。

**初始化与依赖**：
- 安卓接口二十八沙箱、暂停的主消息循环和文件输入输出基类初始化
- 命令用例要求宿主具有命令解释器；异步仅替换并关闭本用例的缓存池，之后恢复原入口

**完整调用**：
```kotlin
DawnBridge.execCmd("printf bridge_ok", false)
```

**参数**：
- command: kotlin.String；交给宿主解释器执行的固定命令
- isRooted: kotlin.Boolean；是否请求特权执行

**预期**：固定无特权命令退出码为零且成功输出含固定文本。

**断言原文**：
```kotlin
assertEquals(0, result.result)
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 异步路径使用两秒截止时间、真实执行器和直接交付；成功、失败及运行中取消均观察终态交付完成，自有线程池结束后恢复原池引用。扫描文件保留为可回收报告证据。

**示例入口**：[execCmdReturnsSuccessCodeAndCapturedOutputForFixedCommand](../../../examples/gradual-integration/app/src/testCandidate/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeRuntimeExtrasTest.kt)

### 81. getFsAvailableSize

`com.lzq.dawn.DawnBridge#getFsAvailableSize(Ljava/lang/String;)J`

**用途**：验证可用空间为正且不超过总空间，空路径返回零。

**初始化与依赖**：
- 安卓接口二十八沙箱与文件输入输出基类初始化
- 文件路径仅位于应用缓存内本组唯一标识目录，清理由宿主系统回收站处理
- 回收环境依赖：视窗宿主使用系统脚本与系统回收接口，苹果宿主使用已安装回收命令，其余宿主使用桌面回收命令

**完整调用**：
```kotlin
DawnBridge.getFsAvailableSize(directory.absolutePath)
```

**参数**：
- path: kotlin.String?；查询容量的自有路径

**预期**：通过公开容量影子登记自有唯一路径后，总量为一千六百七十七万七千二百一十六字节，可用量为四百一十九万四千三百零四字节；空路径仍为零，原正值和大小关系断言全部保留。

**断言原文**：
```kotlin
assertEquals(4_194_304L, available)
```

**已知边界**：
- 默认容量为零，固定容量夹具覆盖该边界；本页不声称已重跑。
- 只登记本用例唯一目录的容量，最终块注销该目录；不重置其他路径，不把影子默认零容量当成框架返回值缺陷。

**示例入口**：[filesystemSizesArePositiveAndAvailableSpaceDoesNotExceedTotal](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeFileExtrasTest.kt)

### 82. getFsTotalSize

`com.lzq.dawn.DawnBridge#getFsTotalSize(Ljava/lang/String;)J`

**用途**：验证总空间为正且不小于可用空间，空路径返回零。

**初始化与依赖**：
- 安卓接口二十八沙箱与文件输入输出基类初始化
- 文件路径仅位于应用缓存内本组唯一标识目录，清理由宿主系统回收站处理
- 回收环境依赖：视窗宿主使用系统脚本与系统回收接口，苹果宿主使用已安装回收命令，其余宿主使用桌面回收命令

**完整调用**：
```kotlin
DawnBridge.getFsTotalSize(directory.absolutePath)
```

**参数**：
- path: kotlin.String?；查询容量的自有路径

**预期**：通过公开容量影子登记自有唯一路径后，总量为一千六百七十七万七千二百一十六字节，可用量为四百一十九万四千三百零四字节；空路径仍为零，原正值和大小关系断言全部保留。

**断言原文**：
```kotlin
assertEquals(16_777_216L, total)
```

**已知边界**：
- 默认容量为零，固定容量夹具覆盖该边界；本页不声称已重跑。
- 只登记本用例唯一目录的容量，最终块注销该目录；不重置其他路径，不把影子默认零容量当成框架返回值缺陷。

**示例入口**：[filesystemSizesArePositiveAndAvailableSpaceDoesNotExceedTotal](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgeFileExtrasTest.kt)

### 83. getFullStackTrace

`com.lzq.dawn.DawnBridge#getFullStackTrace(Ljava/lang/Throwable;)Ljava/lang/String;`

**用途**：验证堆栈以固定异常类型和中文消息开头。

**初始化与依赖**：
- 安卓接口二十八沙箱与普通应用，显式初始化门面
- 显示换算使用中密度配置；格式化固定区域后在最终块恢复；图像最终回收位图

**完整调用**：
```kotlin
DawnBridge.getFullStackTrace(IllegalArgumentException("固定输入错误"))
```

**参数**：
- throwable: kotlin.Throwable?；需要保留类型及消息的异常

**预期**：堆栈以固定异常类型和中文消息开头。

**断言原文**：
```kotlin
assertTrue(result.startsWith("java.lang.IllegalArgumentException: 固定输入错误"))
```

**已知边界**：
- 本页只描述公开用法与已知边界；候选验证状态以本地覆盖记录为准，示例存在不等于验证通过。
- 同步转换并与固定预期比较；图像最终回收源及解码位图，区域设置在最终块恢复。

**示例入口**：[getFullStackTraceRetainsExceptionMessage](../../../examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/bridgeextras/DawnBridgePureExtrasTest.kt)
