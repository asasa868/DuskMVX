# 保留宿主插件的公开实现契约。
-keep,allowoptimization,allowobfuscation interface com.lzq.dusk.core.plugin.DuskPlugin
-keep,allowoptimization,allowobfuscation class * implements com.lzq.dusk.core.plugin.DuskPlugin { public <init>(...); }
# 序列化运行库自带必要规则，此处不保留全部业务模型。
