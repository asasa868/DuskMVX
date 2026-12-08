-keepattributes Signature,InnerClasses,EnclosingMethod
-keep class com.example.duskmvx.wanandroid.core.** { *; }
-keep class com.example.duskmvx.wanandroid.usage.UsageLifecycle { public <init>(); }
-keep class com.lzq.dawn.base.app.BaseApplicationLifecycle { *; }
# 路由值使用 Gson 序列化，发布压缩后仍需保留字段身份。
-keep class com.example.duskmvx.wanandroid.FeedDestination { *; }
-keep class com.example.duskmvx.wanandroid.ReaderDestination { *; }
