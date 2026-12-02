# Dusk 随 AAR 交付给使用方的 consumer rules。
# 这里只放库运行时真正需要的保留规则，不携带 app 级优化参数。

# 模块 Application 通过 ServiceLoader 按 META-INF/services 中的类名加载，
# 实现类被混淆或裁掉会导致模块初始化静默失效。
-keep class * implements com.lzq.dawn.base.app.BaseApplicationLifecycle { <init>(); }

# @RegisterEventBus 由运行时反射读取，保留注解本身和宿主页面类。
-keepattributes *Annotation*
-keepattributes Signature
-keep @com.lzq.dawn.base.RegisterEventBus class *

# EventBus 订阅方法由运行时反射调用。
-keepclassmembers class * {
    @org.greenrobot.eventbus.Subscribe <methods>;
}

# 网络层公开数据模型由 Gson 反射读写字段。
-keep class com.lzq.dawn.network.bean.** { *; }
