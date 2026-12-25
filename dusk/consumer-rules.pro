# 保留宿主插件的公开实现契约。
-keep,allowoptimization,allowobfuscation interface com.lzq.dusk.core.plugin.DuskPlugin
-keep,allowoptimization,allowobfuscation class * implements com.lzq.dusk.core.plugin.DuskPlugin { public <init>(...); }
# 序列化运行库自带必要规则，此处不保留全部业务模型。

# WorkManager 通过反射按类名实例化 Worker，混淆或裁剪会导致进程重建后任务无法恢复。
-keep,allowoptimization class com.lzq.dusk.work.download.DuskDownloadWorker { <init>(android.content.Context, androidx.work.WorkerParameters); }
-keep,allowoptimization class com.lzq.dusk.work.operation.DuskOperationWorker { <init>(android.content.Context, androidx.work.WorkerParameters); }

# 强类型服务需要完整泛型和语言元数据，才能区分空值与非空值。
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations
-keep class kotlin.Metadata { *; }
-keep,allowoptimization,allowobfuscation interface com.lzq.dusk.network.http.DuskHttpResult
