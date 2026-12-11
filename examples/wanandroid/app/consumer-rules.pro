# 摘要与路由使用 kotlinx.serialization 编译期序列化：保留序列化器查找所需的注解与伴生成员，
# 业务模型本身允许压缩与混淆，避免整包 keep 造成体积回退。
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*
-keepclassmembers class **$$serializer { *; }
-keepclasseswithmembers class * { kotlinx.serialization.KSerializer serializer(...); }

# WebView 桥接方法由系统按注解反射调用，必须保留方法名。
-keepclassmembers class * { @android.webkit.JavascriptInterface <methods>; }
