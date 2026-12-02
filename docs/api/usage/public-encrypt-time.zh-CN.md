# DuskMVX 0.0.32 公开加密与时间 API 用法指南

> 固定公开身份：`com.github.asasa868:DuskMVX:0.0.32`，AAR SHA-256 `8fda04b965ef46033f7803f112f7a6830fef3f6a74a56dcae271d12aca21affe`。本指南只描述公开 0.0.32 的调用方式、预期与已知边界；候选 1.0.0 只作差异背景，不用于覆盖公开版历史失败。

## 0. 范围与边界

本指南覆盖公开 0.0.32 中 `EncryptUtils`、`TimeUtils`、`TimeConstants` 与 `TimeUtils.TimeThreadLocal` 共 124 条 API 的用法。公开历史失败（渐进消费者 62 项、快启 RC4 与 UTF-8 输入流 2 项）保留为历史事实，不因本指南描述而被表述为已修复。RSA 在 SDK 28 以下走 BC provider、MD2/SHA-224 提供者缺失、Android Base64 运行期行为与 Locale 差异未在本轮单独验证；时间预期均写明时区。

## 1. 使用前准备

- `EncryptUtils` 与 `TimeUtils` 都是 Kotlin `object`，直接调用；除 `isUsingNetworkProvidedTime` 外都不需要 `DawnBridge.init`。
- 十六进制文本统一大写；十六进制解析遇空串得到空字节数组、遇奇数位左补 0、遇非法字符抛 `IllegalArgumentException`。
- Base64 使用 `android.util.Base64.NO_WRAP`，依赖 Android 运行时；纯 JVM 测试应只调用非 Base64 重载。
- 时间默认模式是 `yyyy-MM-dd HH:mm:ss`，每次经 `getSafeDateFormat` 新建 `SimpleDateFormat`；公开 0.0.32 的 ThreadLocal 缓存因复制未写回而不生效。需要跨时区固定结果时显式传 UTC formatter。
- 时间示例默认已导入 `java.text.SimpleDateFormat`、`java.util.Date`、`java.util.Locale`、`java.util.TimeZone`；文件摘要示例需 `java.nio.file.Files`。


## 2.1 摘要（MD2/MD5/SHA-1/SHA-2）

本章调用均使用 `import com.lzq.dawn.util.encrypt.EncryptUtils` 与 `import java.nio.charset.StandardCharsets`。摘要/HMAC 是纯 JVM 计算，不需要 `DawnBridge.init`；输入固定为 ASCII 字符串 `abc`。完整消费者见 `examples/quick-start/app/src/test/java/com/example/duskmvx/catalog/algorithm/CryptoAlgorithmApiTest.kt` 与 `examples/quick-start/app/src/test/java/com/example/duskmvx/catalog/algorithm/AlgorithmApiTest.kt`。

### EncryptUtils.encryptMD2(ByteArray?)

- 用途：计算 128 位 MD2 摘要，用于兼容只接受 MD2 的历史签名或校验字段；MD2 已不适合新协议。本重载返回原始摘要字节。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 输入准备：

```kotlin
val inputBytes = "abc".toByteArray(StandardCharsets.US_ASCII)
```

- 调用：`EncryptUtils.encryptMD2(inputBytes)`。
- 参数：data：待摘要字节数组；null 或空数组直接返回 null，不计算空输入摘要。
- 预期：输入 ASCII 字符串 abc 的字节时返回 16 字节，十六进制为 DA853B0D3F88D99B30283A69E6DED6BB；与 RFC 1319 固定向量逐字节相等。
- 边界：算法提供者缺失时捕获 NoSuchAlgorithmException 并打印栈后返回 null；每次调用新建 MessageDigest，无共享可变状态，可并发调用；不依赖 Android Context 或 DawnBridge.init。

### EncryptUtils.encryptMD2ToString(String?)

- 用途：计算 128 位 MD2 摘要，用于兼容只接受 MD2 的历史签名或校验字段；MD2 已不适合新协议。本重载把字符串按 UTF-8 编码后计算，并返回大写十六进制文本。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 调用：`EncryptUtils.encryptMD2ToString("abc")`。
- 参数：data：待摘要文本；String.toByteArray() 使用 UTF-8。null 或空串直接返回空字符串，不计算摘要。
- 预期：EncryptUtils.encryptMD2ToString("abc") 返回 DA853B0D3F88D99B30283A69E6DED6BB（32 位大写十六进制）。
- 边界：提供者缺失时捕获 NoSuchAlgorithmException 并打印栈，最终经 bytes2HexString(null) 返回空字符串；null/空串在进入摘要前返回空字符串；对象无共享状态，可并发；不依赖 Android Context。

### EncryptUtils.encryptMD2ToString(ByteArray?)

- 用途：计算 128 位 MD2 摘要，用于兼容只接受 MD2 的历史签名或校验字段；MD2 已不适合新协议。本重载把字节数组摘要转成大写十六进制文本，便于日志或协议字段比对。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 输入准备：

```kotlin
val inputBytes = "abc".toByteArray(StandardCharsets.US_ASCII)
```

- 调用：`EncryptUtils.encryptMD2ToString(inputBytes)`。
- 参数：data：待摘要字节数组；null/空数组经 bytes2HexString 转为空字符串。
- 预期：EncryptUtils.encryptMD2ToString("abc".toByteArray(StandardCharsets.US_ASCII)) 返回 DA853B0D3F88D99B30283A69E6DED6BB（32 位大写十六进制）。
- 边界：提供者缺失或输入为 null/空数组时返回空字符串；每次调用新建 MessageDigest，可并发；不依赖 Android Context。

### EncryptUtils.encryptMD5(ByteArray?)

- 用途：计算 128 位 MD5 摘要，用于缓存键、去重或历史协议的非对抗性完整性校验；不用于密码或签名。本重载返回原始摘要字节。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 输入准备：

```kotlin
val inputBytes = "abc".toByteArray(StandardCharsets.US_ASCII)
```

- 调用：`EncryptUtils.encryptMD5(inputBytes)`。
- 参数：data：待摘要字节数组；null 或空数组直接返回 null，不计算空输入摘要。
- 预期：输入 ASCII 字符串 abc 的字节时返回 16 字节，十六进制为 900150983CD24FB0D6963F7D28E17F72；与 RFC 1321 固定向量逐字节相等。
- 边界：算法提供者缺失时捕获 NoSuchAlgorithmException 并打印栈后返回 null；每次调用新建 MessageDigest，无共享可变状态，可并发调用；不依赖 Android Context 或 DawnBridge.init。

### EncryptUtils.encryptMD5ToString(String?)

- 用途：计算 128 位 MD5 摘要，用于缓存键、去重或历史协议的非对抗性完整性校验；不用于密码或签名。本重载把字符串按 UTF-8 编码后计算，并返回大写十六进制文本。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 调用：`EncryptUtils.encryptMD5ToString("abc")`。
- 参数：data：待摘要文本；String.toByteArray() 使用 UTF-8。null 或空串直接返回空字符串，不计算摘要。
- 预期：EncryptUtils.encryptMD5ToString("abc") 返回 900150983CD24FB0D6963F7D28E17F72（32 位大写十六进制）。
- 边界：提供者缺失时捕获 NoSuchAlgorithmException 并打印栈，最终经 bytes2HexString(null) 返回空字符串；null/空串在进入摘要前返回空字符串；对象无共享状态，可并发；不依赖 Android Context。

### EncryptUtils.encryptSHA1ToString(String?)

- 用途：计算 160 位 SHA-1 摘要，用于兼容旧接口的校验字段；SHA-1 已有碰撞攻击，不用于新签名。本重载把字符串按 UTF-8 编码后计算，并返回大写十六进制文本。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 调用：`EncryptUtils.encryptSHA1ToString("abc")`。
- 参数：data：待摘要文本；String.toByteArray() 使用 UTF-8。null 或空串直接返回空字符串，不计算摘要。
- 预期：EncryptUtils.encryptSHA1ToString("abc") 返回 A9993E364706816ABA3E25717850C26C9CD0D89D（40 位大写十六进制）。
- 边界：提供者缺失时捕获 NoSuchAlgorithmException 并打印栈，最终经 bytes2HexString(null) 返回空字符串；null/空串在进入摘要前返回空字符串；对象无共享状态，可并发；不依赖 Android Context。

### EncryptUtils.encryptSHA224(ByteArray?)

- 用途：计算 224 位 SHA-224 摘要，用于需要比 SHA-256 更短输出的 SHA-2 完整性校验。本重载返回原始摘要字节。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 输入准备：

```kotlin
val inputBytes = "abc".toByteArray(StandardCharsets.US_ASCII)
```

- 调用：`EncryptUtils.encryptSHA224(inputBytes)`。
- 参数：data：待摘要字节数组；null 或空数组直接返回 null，不计算空输入摘要。
- 预期：输入 ASCII 字符串 abc 的字节时返回 28 字节，十六进制为 23097D223405D8228642A477BDA255B32AADBCE4BDA0B3F7E36C9DA7；与 FIPS 180-4 固定向量逐字节相等。
- 边界：算法提供者缺失时捕获 NoSuchAlgorithmException 并打印栈后返回 null；每次调用新建 MessageDigest，无共享可变状态，可并发调用；不依赖 Android Context 或 DawnBridge.init。

### EncryptUtils.encryptSHA224ToString(String?)

- 用途：计算 224 位 SHA-224 摘要，用于需要比 SHA-256 更短输出的 SHA-2 完整性校验。本重载把字符串按 UTF-8 编码后计算，并返回大写十六进制文本。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 调用：`EncryptUtils.encryptSHA224ToString("abc")`。
- 参数：data：待摘要文本；String.toByteArray() 使用 UTF-8。null 或空串直接返回空字符串，不计算摘要。
- 预期：EncryptUtils.encryptSHA224ToString("abc") 返回 23097D223405D8228642A477BDA255B32AADBCE4BDA0B3F7E36C9DA7（56 位大写十六进制）。
- 边界：提供者缺失时捕获 NoSuchAlgorithmException 并打印栈，最终经 bytes2HexString(null) 返回空字符串；null/空串在进入摘要前返回空字符串；对象无共享状态，可并发；不依赖 Android Context。

### EncryptUtils.encryptSHA224ToString(ByteArray?)

- 用途：计算 224 位 SHA-224 摘要，用于需要比 SHA-256 更短输出的 SHA-2 完整性校验。本重载把字节数组摘要转成大写十六进制文本，便于日志或协议字段比对。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 输入准备：

```kotlin
val inputBytes = "abc".toByteArray(StandardCharsets.US_ASCII)
```

- 调用：`EncryptUtils.encryptSHA224ToString(inputBytes)`。
- 参数：data：待摘要字节数组；null/空数组经 bytes2HexString 转为空字符串。
- 预期：EncryptUtils.encryptSHA224ToString("abc".toByteArray(StandardCharsets.US_ASCII)) 返回 23097D223405D8228642A477BDA255B32AADBCE4BDA0B3F7E36C9DA7（56 位大写十六进制）。
- 边界：提供者缺失或输入为 null/空数组时返回空字符串；每次调用新建 MessageDigest，可并发；不依赖 Android Context。

### EncryptUtils.encryptSHA256(ByteArray?)

- 用途：计算 256 位 SHA-256 摘要，用于通用完整性校验、内容寻址或接口签名预处理。本重载返回原始摘要字节。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 输入准备：

```kotlin
val inputBytes = "abc".toByteArray(StandardCharsets.US_ASCII)
```

- 调用：`EncryptUtils.encryptSHA256(inputBytes)`。
- 参数：data：待摘要字节数组；null 或空数组直接返回 null，不计算空输入摘要。
- 预期：输入 ASCII 字符串 abc 的字节时返回 32 字节，十六进制为 BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD；与 FIPS 180-4 固定向量逐字节相等。
- 边界：算法提供者缺失时捕获 NoSuchAlgorithmException 并打印栈后返回 null；每次调用新建 MessageDigest，无共享可变状态，可并发调用；不依赖 Android Context 或 DawnBridge.init。

### EncryptUtils.encryptSHA256ToString(String?)

- 用途：计算 256 位 SHA-256 摘要，用于通用完整性校验、内容寻址或接口签名预处理。本重载把字符串按 UTF-8 编码后计算，并返回大写十六进制文本。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 调用：`EncryptUtils.encryptSHA256ToString("abc")`。
- 参数：data：待摘要文本；String.toByteArray() 使用 UTF-8。null 或空串直接返回空字符串，不计算摘要。
- 预期：EncryptUtils.encryptSHA256ToString("abc") 返回 BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD（64 位大写十六进制）。
- 边界：提供者缺失时捕获 NoSuchAlgorithmException 并打印栈，最终经 bytes2HexString(null) 返回空字符串；null/空串在进入摘要前返回空字符串；对象无共享状态，可并发；不依赖 Android Context。

### EncryptUtils.encryptSHA384(ByteArray?)

- 用途：计算 384 位 SHA-384 摘要，用于较高安全等级的 SHA-2 完整性校验，输出 48 字节。本重载返回原始摘要字节。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 输入准备：

```kotlin
val inputBytes = "abc".toByteArray(StandardCharsets.US_ASCII)
```

- 调用：`EncryptUtils.encryptSHA384(inputBytes)`。
- 参数：data：待摘要字节数组；null 或空数组直接返回 null，不计算空输入摘要。
- 预期：输入 ASCII 字符串 abc 的字节时返回 48 字节，十六进制为 CB00753F45A35E8BB5A03D699AC65007272C32AB0EDED1631A8B605A43FF5BED8086072BA1E7CC2358BAECA134C825A7；与 FIPS 180-4 固定向量逐字节相等。
- 边界：算法提供者缺失时捕获 NoSuchAlgorithmException 并打印栈后返回 null；每次调用新建 MessageDigest，无共享可变状态，可并发调用；不依赖 Android Context 或 DawnBridge.init。

### EncryptUtils.encryptSHA384ToString(String?)

- 用途：计算 384 位 SHA-384 摘要，用于较高安全等级的 SHA-2 完整性校验，输出 48 字节。本重载把字符串按 UTF-8 编码后计算，并返回大写十六进制文本。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 调用：`EncryptUtils.encryptSHA384ToString("abc")`。
- 参数：data：待摘要文本；String.toByteArray() 使用 UTF-8。null 或空串直接返回空字符串，不计算摘要。
- 预期：EncryptUtils.encryptSHA384ToString("abc") 返回 CB00753F45A35E8BB5A03D699AC65007272C32AB0EDED1631A8B605A43FF5BED8086072BA1E7CC2358BAECA134C825A7（96 位大写十六进制）。
- 边界：提供者缺失时捕获 NoSuchAlgorithmException 并打印栈，最终经 bytes2HexString(null) 返回空字符串；null/空串在进入摘要前返回空字符串；对象无共享状态，可并发；不依赖 Android Context。

### EncryptUtils.encryptSHA384ToString(ByteArray?)

- 用途：计算 384 位 SHA-384 摘要，用于较高安全等级的 SHA-2 完整性校验，输出 48 字节。本重载把字节数组摘要转成大写十六进制文本，便于日志或协议字段比对。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 输入准备：

```kotlin
val inputBytes = "abc".toByteArray(StandardCharsets.US_ASCII)
```

- 调用：`EncryptUtils.encryptSHA384ToString(inputBytes)`。
- 参数：data：待摘要字节数组；null/空数组经 bytes2HexString 转为空字符串。
- 预期：EncryptUtils.encryptSHA384ToString("abc".toByteArray(StandardCharsets.US_ASCII)) 返回 CB00753F45A35E8BB5A03D699AC65007272C32AB0EDED1631A8B605A43FF5BED8086072BA1E7CC2358BAECA134C825A7（96 位大写十六进制）。
- 边界：提供者缺失或输入为 null/空数组时返回空字符串；每次调用新建 MessageDigest，可并发；不依赖 Android Context。

### EncryptUtils.encryptSHA512(ByteArray?)

- 用途：计算 512 位 SHA-512 摘要，用于较高安全等级的 SHA-2 完整性校验与大输出场景。本重载返回原始摘要字节。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 输入准备：

```kotlin
val inputBytes = "abc".toByteArray(StandardCharsets.US_ASCII)
```

- 调用：`EncryptUtils.encryptSHA512(inputBytes)`。
- 参数：data：待摘要字节数组；null 或空数组直接返回 null，不计算空输入摘要。
- 预期：输入 ASCII 字符串 abc 的字节时返回 64 字节，十六进制为 DDAF35A193617ABACC417349AE20413112E6FA4E89A97EA20A9EEEE64B55D39A2192992A274FC1A836BA3C23A3FEEBBD454D4423643CE80E2A9AC94FA54CA49F；与 FIPS 180-4 固定向量逐字节相等。
- 边界：算法提供者缺失时捕获 NoSuchAlgorithmException 并打印栈后返回 null；每次调用新建 MessageDigest，无共享可变状态，可并发调用；不依赖 Android Context 或 DawnBridge.init。

### EncryptUtils.encryptSHA512ToString(String?)

- 用途：计算 512 位 SHA-512 摘要，用于较高安全等级的 SHA-2 完整性校验与大输出场景。本重载把字符串按 UTF-8 编码后计算，并返回大写十六进制文本。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 调用：`EncryptUtils.encryptSHA512ToString("abc")`。
- 参数：data：待摘要文本；String.toByteArray() 使用 UTF-8。null 或空串直接返回空字符串，不计算摘要。
- 预期：EncryptUtils.encryptSHA512ToString("abc") 返回 DDAF35A193617ABACC417349AE20413112E6FA4E89A97EA20A9EEEE64B55D39A2192992A274FC1A836BA3C23A3FEEBBD454D4423643CE80E2A9AC94FA54CA49F（128 位大写十六进制）。
- 边界：提供者缺失时捕获 NoSuchAlgorithmException 并打印栈，最终经 bytes2HexString(null) 返回空字符串；null/空串在进入摘要前返回空字符串；对象无共享状态，可并发；不依赖 Android Context。

### EncryptUtils.encryptSHA512ToString(ByteArray?)

- 用途：计算 512 位 SHA-512 摘要，用于较高安全等级的 SHA-2 完整性校验与大输出场景。本重载把字节数组摘要转成大写十六进制文本，便于日志或协议字段比对。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 输入准备：

```kotlin
val inputBytes = "abc".toByteArray(StandardCharsets.US_ASCII)
```

- 调用：`EncryptUtils.encryptSHA512ToString(inputBytes)`。
- 参数：data：待摘要字节数组；null/空数组经 bytes2HexString 转为空字符串。
- 预期：EncryptUtils.encryptSHA512ToString("abc".toByteArray(StandardCharsets.US_ASCII)) 返回 DDAF35A193617ABACC417349AE20413112E6FA4E89A97EA20A9EEEE64B55D39A2192992A274FC1A836BA3C23A3FEEBBD454D4423643CE80E2A9AC94FA54CA49F（128 位大写十六进制）。
- 边界：提供者缺失或输入为 null/空数组时返回空字符串；每次调用新建 MessageDigest，可并发；不依赖 Android Context。


## 2.2 文件 MD5

文件摘要只读调用方给出的文件；示例在应用私有临时目录写入 ASCII `abc` 后计算，并在 finally 清理。完整消费者见 `examples/quick-start/app/src/test/java/com/example/duskmvx/catalog/algorithm/CryptoAlgorithmApiTest.kt#md5FileOverloadsMatchTheFixedAbcVectorAndCleanTheirTemporaryFile`。

### EncryptUtils.encryptMD5File(File?)

- 用途：以 256 KiB 缓冲流式计算文件 MD5，返回 16 字节原始摘要，适合大文件完整性校验而不一次性读入内存。
- 依赖/初始化：依赖：java.io 文件流；无需 Android 初始化。
- 输入准备：

```kotlin
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files

val root = Files.createTempDirectory("DuskMVX-task27-digest-").toFile()
val input = File(root, "payload.bin").apply { writeBytes("abc".toByteArray(StandardCharsets.US_ASCII)) }
// 用完后在 finally 中 root.deleteRecursively()
```

- 调用：`EncryptUtils.encryptMD5File(input)`。
- 参数：file：待读取文件；null 时 raw helper 返回 null。
- 预期：内容为 ASCII abc 的文件返回 16 字节，十六进制为 900150983CD24FB0D6963F7D28E17F72。
- 边界：file 为 null（或路径空白）时直接返回 null；文件不存在、是目录或无读权限时 FileInputStream 抛 IOException，打印栈后返回 null；提供者缺失同样返回 null；输入流在 finally 关闭；对象无共享状态，可并发；不依赖 Android Context。

### EncryptUtils.encryptMD5File(String?)

- 用途：以 256 KiB 缓冲流式计算文件 MD5，返回 16 字节原始摘要，适合大文件完整性校验而不一次性读入内存。 路径重载只是把字符串转成 File 后复用 File 重载。
- 依赖/初始化：依赖：java.io 文件流；无需 Android 初始化。
- 输入准备：

```kotlin
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files

val root = Files.createTempDirectory("DuskMVX-task27-digest-").toFile()
val input = File(root, "payload.bin").apply { writeBytes("abc".toByteArray(StandardCharsets.US_ASCII)) }
// 用完后在 finally 中 root.deleteRecursively()
```

- 调用：`EncryptUtils.encryptMD5File(input.path)`。
- 参数：filePath：文件路径；null、空串或纯空白按 null 处理，不打开文件，raw helper 返回 null。
- 预期：内容为 ASCII abc 的文件返回 16 字节，十六进制为 900150983CD24FB0D6963F7D28E17F72。
- 边界：file 为 null（或路径空白）时直接返回 null；文件不存在、是目录或无读权限时 FileInputStream 抛 IOException，打印栈后返回 null；提供者缺失同样返回 null；输入流在 finally 关闭；对象无共享状态，可并发；不依赖 Android Context。

### EncryptUtils.encryptMD5File2String(File?)

- 用途：以 256 KiB 缓冲流式计算文件 MD5，并直接返回 32 位大写十六进制文本，适合与文件清单或接口字段比对。
- 依赖/初始化：依赖：java.io 文件流；无需 Android 初始化。
- 输入准备：

```kotlin
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files

val root = Files.createTempDirectory("DuskMVX-task27-digest-").toFile()
val input = File(root, "payload.bin").apply { writeBytes("abc".toByteArray(StandardCharsets.US_ASCII)) }
// 用完后在 finally 中 root.deleteRecursively()
```

- 调用：`EncryptUtils.encryptMD5File2String(input)`。
- 参数：file：待读取文件；null 时 raw helper 返回 null，包装再经 bytes2HexString 得到空字符串。
- 预期：内容为 ASCII abc 的文件返回 900150983CD24FB0D6963F7D28E17F72（32 位大写十六进制）。
- 边界：file 为 null（或路径空白）时 encryptMD5File 返回 null，encryptMD5File2String 再经 bytes2HexString(null) 得到空字符串（不是 null）；文件不存在、是目录或无读权限时 FileInputStream 抛 IOException，打印栈后 raw helper 返回 null，包装重载最终得到空字符串；提供者缺失同样如此；输入流在 finally 关闭；对象无共享状态，可并发；不依赖 Android Context。

### EncryptUtils.encryptMD5File2String(String?)

- 用途：以 256 KiB 缓冲流式计算文件 MD5，并直接返回 32 位大写十六进制文本，适合与文件清单或接口字段比对。 路径重载只是把字符串转成 File 后复用 File 重载。
- 依赖/初始化：依赖：java.io 文件流；无需 Android 初始化。
- 输入准备：

```kotlin
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files

val root = Files.createTempDirectory("DuskMVX-task27-digest-").toFile()
val input = File(root, "payload.bin").apply { writeBytes("abc".toByteArray(StandardCharsets.US_ASCII)) }
// 用完后在 finally 中 root.deleteRecursively()
```

- 调用：`EncryptUtils.encryptMD5File2String(input.path)`。
- 参数：filePath：文件路径；null、空串或纯空白按 null 处理，不打开文件，最终得到空字符串。
- 预期：内容为 ASCII abc 的文件返回 900150983CD24FB0D6963F7D28E17F72（32 位大写十六进制）。
- 边界：file 为 null（或路径空白）时 encryptMD5File 返回 null，encryptMD5File2String 再经 bytes2HexString(null) 得到空字符串（不是 null）；文件不存在、是目录或无读权限时 FileInputStream 抛 IOException，打印栈后 raw helper 返回 null，包装重载最终得到空字符串；提供者缺失同样如此；输入流在 finally 关闭；对象无共享状态，可并发；不依赖 Android Context。


## 2.3 HMAC

HMAC 需要调用方保管密钥；本章固定向量来自 RFC 2202/RFC 4231 用例 1：消息 `Hi There`，密钥为 0x0B 重复。String 重载按 UTF-8 编码，测试用 ISO-8859-1 把 0x0B 字节映射成单字节字符串，二者在 0x00–0x7F 范围内一致。完整消费者见 `examples/quick-start/app/src/test/java/com/example/duskmvx/catalog/algorithm/CryptoAlgorithmApiTest.kt`。

### EncryptUtils.encryptHmacMD5(ByteArray?, ByteArray?)

- 用途：用调用方密钥对消息计算 HMAC-MD5，输出 16 字节，用于消息认证或接口签名，不能替代加密。本重载返回原始 MAC 字节。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 输入准备：

```kotlin
val dataBytes = "Hi There".toByteArray(StandardCharsets.US_ASCII)
val keyBytes = ByteArray(16) { 0x0b.toByte() }
```

- 调用：`EncryptUtils.encryptHmacMD5(dataBytes, keyBytes)`。
- 参数：data：消息字节；key：密钥字节。任一为 null 或空数组都返回 null，不生成空密钥 MAC。
- 预期：消息为 ASCII Hi There、密钥为 16 个 0x0B 字节时返回 16 字节，十六进制为 9294727A3638BB1C13F48EF8158BFC9D（RFC 2202 用例 1）。
- 边界：data/key 任一 null 或空数组时返回 null；密钥格式非法抛 InvalidKeyException、算法缺失抛 NoSuchAlgorithmException，均在 hmacTemplate 内打印栈并返回 null；每次调用新建 Mac，可并发；不依赖 Android Context。

### EncryptUtils.encryptHmacMD5ToString(String?, String?)

- 用途：用调用方密钥对消息计算 HMAC-MD5，输出 16 字节，用于消息认证或接口签名，不能替代加密。本重载把消息与密钥按 UTF-8 编码后计算，并返回大写十六进制文本。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 输入准备：

```kotlin
val data = "Hi There"
val keyBytes = ByteArray(16) { 0x0b.toByte() }
val keyText = String(keyBytes, StandardCharsets.ISO_8859_1)
```

- 调用：`EncryptUtils.encryptHmacMD5ToString(data, keyText)`。
- 参数：data：消息文本；key：密钥文本。两者按 String.toByteArray()（UTF-8）编码；任一 null 或空串返回空字符串。含 0x80 以上原始字节的密钥不要经此重载传递，UTF-8 会改变字节序列。
- 预期：消息 Hi There、密钥文本由 16 个 0x0B 字节按 ISO-8859-1 构造时，返回 9294727A3638BB1C13F48EF8158BFC9D（32 位大写十六进制，RFC 2202 用例 1）。
- 边界：任一参数 null 或空串时提前返回空字符串；非法密钥或算法缺失时打印栈并经 bytes2HexString(null) 返回空字符串；对象无共享状态，可并发；不依赖 Android Context。

### EncryptUtils.encryptHmacMD5ToString(ByteArray?, ByteArray?)

- 用途：用调用方密钥对消息计算 HMAC-MD5，输出 16 字节，用于消息认证或接口签名，不能替代加密。本重载直接接收消息与密钥字节，并返回大写十六进制文本，适合二进制协议字段。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 输入准备：

```kotlin
val dataBytes = "Hi There".toByteArray(StandardCharsets.US_ASCII)
val keyBytes = ByteArray(16) { 0x0b.toByte() }
```

- 调用：`EncryptUtils.encryptHmacMD5ToString(dataBytes, keyBytes)`。
- 参数：data：消息字节；key：密钥字节。任一 null 或空数组返回空字符串。
- 预期：消息 ASCII Hi There、密钥 16 个 0x0B 字节时返回 9294727A3638BB1C13F48EF8158BFC9D（32 位大写十六进制）。
- 边界：任一参数 null 或空数组时返回空字符串；InvalidKeyException/NoSuchAlgorithmException 打印栈后返回空字符串；每次调用新建 Mac，可并发；不依赖 Android Context。

### EncryptUtils.encryptHmacSHA1(ByteArray?, ByteArray?)

- 用途：用调用方密钥对消息计算 HMAC-SHA1，输出 20 字节，用于消息认证或接口签名，不能替代加密。本重载返回原始 MAC 字节。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 输入准备：

```kotlin
val dataBytes = "Hi There".toByteArray(StandardCharsets.US_ASCII)
val keyBytes = ByteArray(20) { 0x0b.toByte() }
```

- 调用：`EncryptUtils.encryptHmacSHA1(dataBytes, keyBytes)`。
- 参数：data：消息字节；key：密钥字节。任一为 null 或空数组都返回 null，不生成空密钥 MAC。
- 预期：消息为 ASCII Hi There、密钥为 20 个 0x0B 字节时返回 20 字节，十六进制为 B617318655057264E28BC0B6FB378C8EF146BE00（RFC 2202 用例 1）。
- 边界：data/key 任一 null 或空数组时返回 null；密钥格式非法抛 InvalidKeyException、算法缺失抛 NoSuchAlgorithmException，均在 hmacTemplate 内打印栈并返回 null；每次调用新建 Mac，可并发；不依赖 Android Context。

### EncryptUtils.encryptHmacSHA1ToString(String?, String?)

- 用途：用调用方密钥对消息计算 HMAC-SHA1，输出 20 字节，用于消息认证或接口签名，不能替代加密。本重载把消息与密钥按 UTF-8 编码后计算，并返回大写十六进制文本。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 输入准备：

```kotlin
val data = "Hi There"
val keyBytes = ByteArray(20) { 0x0b.toByte() }
val keyText = String(keyBytes, StandardCharsets.ISO_8859_1)
```

- 调用：`EncryptUtils.encryptHmacSHA1ToString(data, keyText)`。
- 参数：data：消息文本；key：密钥文本。两者按 String.toByteArray()（UTF-8）编码；任一 null 或空串返回空字符串。含 0x80 以上原始字节的密钥不要经此重载传递，UTF-8 会改变字节序列。
- 预期：消息 Hi There、密钥文本由 20 个 0x0B 字节按 ISO-8859-1 构造时，返回 B617318655057264E28BC0B6FB378C8EF146BE00（40 位大写十六进制，RFC 2202 用例 1）。
- 边界：任一参数 null 或空串时提前返回空字符串；非法密钥或算法缺失时打印栈并经 bytes2HexString(null) 返回空字符串；对象无共享状态，可并发；不依赖 Android Context。

### EncryptUtils.encryptHmacSHA1ToString(ByteArray?, ByteArray?)

- 用途：用调用方密钥对消息计算 HMAC-SHA1，输出 20 字节，用于消息认证或接口签名，不能替代加密。本重载直接接收消息与密钥字节，并返回大写十六进制文本，适合二进制协议字段。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 输入准备：

```kotlin
val dataBytes = "Hi There".toByteArray(StandardCharsets.US_ASCII)
val keyBytes = ByteArray(20) { 0x0b.toByte() }
```

- 调用：`EncryptUtils.encryptHmacSHA1ToString(dataBytes, keyBytes)`。
- 参数：data：消息字节；key：密钥字节。任一 null 或空数组返回空字符串。
- 预期：消息 ASCII Hi There、密钥 20 个 0x0B 字节时返回 B617318655057264E28BC0B6FB378C8EF146BE00（40 位大写十六进制）。
- 边界：任一参数 null 或空数组时返回空字符串；InvalidKeyException/NoSuchAlgorithmException 打印栈后返回空字符串；每次调用新建 Mac，可并发；不依赖 Android Context。

### EncryptUtils.encryptHmacSHA224(ByteArray?, ByteArray?)

- 用途：用调用方密钥对消息计算 HMAC-SHA224，输出 28 字节，用于消息认证或接口签名，不能替代加密。本重载返回原始 MAC 字节。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 输入准备：

```kotlin
val dataBytes = "Hi There".toByteArray(StandardCharsets.US_ASCII)
val keyBytes = ByteArray(20) { 0x0b.toByte() }
```

- 调用：`EncryptUtils.encryptHmacSHA224(dataBytes, keyBytes)`。
- 参数：data：消息字节；key：密钥字节。任一为 null 或空数组都返回 null，不生成空密钥 MAC。
- 预期：消息为 ASCII Hi There、密钥为 20 个 0x0B 字节时返回 28 字节，十六进制为 896FB1128ABBDF196832107CD49DF33F47B4B1169912BA4F53684B22（RFC 4231 用例 1）。
- 边界：data/key 任一 null 或空数组时返回 null；密钥格式非法抛 InvalidKeyException、算法缺失抛 NoSuchAlgorithmException，均在 hmacTemplate 内打印栈并返回 null；每次调用新建 Mac，可并发；不依赖 Android Context。

### EncryptUtils.encryptHmacSHA224ToString(String?, String?)

- 用途：用调用方密钥对消息计算 HMAC-SHA224，输出 28 字节，用于消息认证或接口签名，不能替代加密。本重载把消息与密钥按 UTF-8 编码后计算，并返回大写十六进制文本。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 输入准备：

```kotlin
val data = "Hi There"
val keyBytes = ByteArray(20) { 0x0b.toByte() }
val keyText = String(keyBytes, StandardCharsets.ISO_8859_1)
```

- 调用：`EncryptUtils.encryptHmacSHA224ToString(data, keyText)`。
- 参数：data：消息文本；key：密钥文本。两者按 String.toByteArray()（UTF-8）编码；任一 null 或空串返回空字符串。含 0x80 以上原始字节的密钥不要经此重载传递，UTF-8 会改变字节序列。
- 预期：消息 Hi There、密钥文本由 20 个 0x0B 字节按 ISO-8859-1 构造时，返回 896FB1128ABBDF196832107CD49DF33F47B4B1169912BA4F53684B22（56 位大写十六进制，RFC 4231 用例 1）。
- 边界：任一参数 null 或空串时提前返回空字符串；非法密钥或算法缺失时打印栈并经 bytes2HexString(null) 返回空字符串；对象无共享状态，可并发；不依赖 Android Context。

### EncryptUtils.encryptHmacSHA224ToString(ByteArray?, ByteArray?)

- 用途：用调用方密钥对消息计算 HMAC-SHA224，输出 28 字节，用于消息认证或接口签名，不能替代加密。本重载直接接收消息与密钥字节，并返回大写十六进制文本，适合二进制协议字段。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 输入准备：

```kotlin
val dataBytes = "Hi There".toByteArray(StandardCharsets.US_ASCII)
val keyBytes = ByteArray(20) { 0x0b.toByte() }
```

- 调用：`EncryptUtils.encryptHmacSHA224ToString(dataBytes, keyBytes)`。
- 参数：data：消息字节；key：密钥字节。任一 null 或空数组返回空字符串。
- 预期：消息 ASCII Hi There、密钥 20 个 0x0B 字节时返回 896FB1128ABBDF196832107CD49DF33F47B4B1169912BA4F53684B22（56 位大写十六进制）。
- 边界：任一参数 null 或空数组时返回空字符串；InvalidKeyException/NoSuchAlgorithmException 打印栈后返回空字符串；每次调用新建 Mac，可并发；不依赖 Android Context。

### EncryptUtils.encryptHmacSHA256(ByteArray?, ByteArray?)

- 用途：用调用方密钥对消息计算 HMAC-SHA256，输出 32 字节，用于消息认证或接口签名，不能替代加密。本重载返回原始 MAC 字节。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 输入准备：

```kotlin
val dataBytes = "Hi There".toByteArray(StandardCharsets.US_ASCII)
val keyBytes = ByteArray(20) { 0x0b.toByte() }
```

- 调用：`EncryptUtils.encryptHmacSHA256(dataBytes, keyBytes)`。
- 参数：data：消息字节；key：密钥字节。任一为 null 或空数组都返回 null，不生成空密钥 MAC。
- 预期：消息为 ASCII Hi There、密钥为 20 个 0x0B 字节时返回 32 字节，十六进制为 B0344C61D8DB38535CA8AFCEAF0BF12B881DC200C9833DA726E9376C2E32CFF7（RFC 4231 用例 1）。
- 边界：data/key 任一 null 或空数组时返回 null；密钥格式非法抛 InvalidKeyException、算法缺失抛 NoSuchAlgorithmException，均在 hmacTemplate 内打印栈并返回 null；每次调用新建 Mac，可并发；不依赖 Android Context。

### EncryptUtils.encryptHmacSHA256ToString(String?, String?)

- 用途：用调用方密钥对消息计算 HMAC-SHA256，输出 32 字节，用于消息认证或接口签名，不能替代加密。本重载把消息与密钥按 UTF-8 编码后计算，并返回大写十六进制文本。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 输入准备：

```kotlin
val data = "Hi There"
val keyBytes = ByteArray(20) { 0x0b.toByte() }
val keyText = String(keyBytes, StandardCharsets.ISO_8859_1)
```

- 调用：`EncryptUtils.encryptHmacSHA256ToString(data, keyText)`。
- 参数：data：消息文本；key：密钥文本。两者按 String.toByteArray()（UTF-8）编码；任一 null 或空串返回空字符串。含 0x80 以上原始字节的密钥不要经此重载传递，UTF-8 会改变字节序列。
- 预期：消息 Hi There、密钥文本由 20 个 0x0B 字节按 ISO-8859-1 构造时，返回 B0344C61D8DB38535CA8AFCEAF0BF12B881DC200C9833DA726E9376C2E32CFF7（64 位大写十六进制，RFC 4231 用例 1）。
- 边界：任一参数 null 或空串时提前返回空字符串；非法密钥或算法缺失时打印栈并经 bytes2HexString(null) 返回空字符串；对象无共享状态，可并发；不依赖 Android Context。

### EncryptUtils.encryptHmacSHA256ToString(ByteArray?, ByteArray?)

- 用途：用调用方密钥对消息计算 HMAC-SHA256，输出 32 字节，用于消息认证或接口签名，不能替代加密。本重载直接接收消息与密钥字节，并返回大写十六进制文本，适合二进制协议字段。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 输入准备：

```kotlin
val dataBytes = "Hi There".toByteArray(StandardCharsets.US_ASCII)
val keyBytes = ByteArray(20) { 0x0b.toByte() }
```

- 调用：`EncryptUtils.encryptHmacSHA256ToString(dataBytes, keyBytes)`。
- 参数：data：消息字节；key：密钥字节。任一 null 或空数组返回空字符串。
- 预期：消息 ASCII Hi There、密钥 20 个 0x0B 字节时返回 B0344C61D8DB38535CA8AFCEAF0BF12B881DC200C9833DA726E9376C2E32CFF7（64 位大写十六进制）。
- 边界：任一参数 null 或空数组时返回空字符串；InvalidKeyException/NoSuchAlgorithmException 打印栈后返回空字符串；每次调用新建 Mac，可并发；不依赖 Android Context。

### EncryptUtils.encryptHmacSHA384(ByteArray?, ByteArray?)

- 用途：用调用方密钥对消息计算 HMAC-SHA384，输出 48 字节，用于消息认证或接口签名，不能替代加密。本重载返回原始 MAC 字节。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 输入准备：

```kotlin
val dataBytes = "Hi There".toByteArray(StandardCharsets.US_ASCII)
val keyBytes = ByteArray(20) { 0x0b.toByte() }
```

- 调用：`EncryptUtils.encryptHmacSHA384(dataBytes, keyBytes)`。
- 参数：data：消息字节；key：密钥字节。任一为 null 或空数组都返回 null，不生成空密钥 MAC。
- 预期：消息为 ASCII Hi There、密钥为 20 个 0x0B 字节时返回 48 字节，十六进制为 AFD03944D84895626B0825F4AB46907F15F9DADBE4101EC682AA034C7CEBC59CFAEA9EA9076EDE7F4AF152E8B2FA9CB6（RFC 4231 用例 1）。
- 边界：data/key 任一 null 或空数组时返回 null；密钥格式非法抛 InvalidKeyException、算法缺失抛 NoSuchAlgorithmException，均在 hmacTemplate 内打印栈并返回 null；每次调用新建 Mac，可并发；不依赖 Android Context。

### EncryptUtils.encryptHmacSHA384ToString(String?, String?)

- 用途：用调用方密钥对消息计算 HMAC-SHA384，输出 48 字节，用于消息认证或接口签名，不能替代加密。本重载把消息与密钥按 UTF-8 编码后计算，并返回大写十六进制文本。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 输入准备：

```kotlin
val data = "Hi There"
val keyBytes = ByteArray(20) { 0x0b.toByte() }
val keyText = String(keyBytes, StandardCharsets.ISO_8859_1)
```

- 调用：`EncryptUtils.encryptHmacSHA384ToString(data, keyText)`。
- 参数：data：消息文本；key：密钥文本。两者按 String.toByteArray()（UTF-8）编码；任一 null 或空串返回空字符串。含 0x80 以上原始字节的密钥不要经此重载传递，UTF-8 会改变字节序列。
- 预期：消息 Hi There、密钥文本由 20 个 0x0B 字节按 ISO-8859-1 构造时，返回 AFD03944D84895626B0825F4AB46907F15F9DADBE4101EC682AA034C7CEBC59CFAEA9EA9076EDE7F4AF152E8B2FA9CB6（96 位大写十六进制，RFC 4231 用例 1）。
- 边界：任一参数 null 或空串时提前返回空字符串；非法密钥或算法缺失时打印栈并经 bytes2HexString(null) 返回空字符串；对象无共享状态，可并发；不依赖 Android Context。

### EncryptUtils.encryptHmacSHA384ToString(ByteArray?, ByteArray?)

- 用途：用调用方密钥对消息计算 HMAC-SHA384，输出 48 字节，用于消息认证或接口签名，不能替代加密。本重载直接接收消息与密钥字节，并返回大写十六进制文本，适合二进制协议字段。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 输入准备：

```kotlin
val dataBytes = "Hi There".toByteArray(StandardCharsets.US_ASCII)
val keyBytes = ByteArray(20) { 0x0b.toByte() }
```

- 调用：`EncryptUtils.encryptHmacSHA384ToString(dataBytes, keyBytes)`。
- 参数：data：消息字节；key：密钥字节。任一 null 或空数组返回空字符串。
- 预期：消息 ASCII Hi There、密钥 20 个 0x0B 字节时返回 AFD03944D84895626B0825F4AB46907F15F9DADBE4101EC682AA034C7CEBC59CFAEA9EA9076EDE7F4AF152E8B2FA9CB6（96 位大写十六进制）。
- 边界：任一参数 null 或空数组时返回空字符串；InvalidKeyException/NoSuchAlgorithmException 打印栈后返回空字符串；每次调用新建 Mac，可并发；不依赖 Android Context。

### EncryptUtils.encryptHmacSHA512(ByteArray?, ByteArray?)

- 用途：用调用方密钥对消息计算 HMAC-SHA512，输出 64 字节，用于消息认证或接口签名，不能替代加密。本重载返回原始 MAC 字节。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 输入准备：

```kotlin
val dataBytes = "Hi There".toByteArray(StandardCharsets.US_ASCII)
val keyBytes = ByteArray(20) { 0x0b.toByte() }
```

- 调用：`EncryptUtils.encryptHmacSHA512(dataBytes, keyBytes)`。
- 参数：data：消息字节；key：密钥字节。任一为 null 或空数组都返回 null，不生成空密钥 MAC。
- 预期：消息为 ASCII Hi There、密钥为 20 个 0x0B 字节时返回 64 字节，十六进制为 87AA7CDEA5EF619D4FF0B4241A1D6CB02379F4E2CE4EC2787AD0B30545E17CDEDAA833B7D6B8A702038B274EAEA3F4E4BE9D914EEB61F1702E696C203A126854（RFC 4231 用例 1）。
- 边界：data/key 任一 null 或空数组时返回 null；密钥格式非法抛 InvalidKeyException、算法缺失抛 NoSuchAlgorithmException，均在 hmacTemplate 内打印栈并返回 null；每次调用新建 Mac，可并发；不依赖 Android Context。

### EncryptUtils.encryptHmacSHA512ToString(String?, String?)

- 用途：用调用方密钥对消息计算 HMAC-SHA512，输出 64 字节，用于消息认证或接口签名，不能替代加密。本重载把消息与密钥按 UTF-8 编码后计算，并返回大写十六进制文本。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 输入准备：

```kotlin
val data = "Hi There"
val keyBytes = ByteArray(20) { 0x0b.toByte() }
val keyText = String(keyBytes, StandardCharsets.ISO_8859_1)
```

- 调用：`EncryptUtils.encryptHmacSHA512ToString(data, keyText)`。
- 参数：data：消息文本；key：密钥文本。两者按 String.toByteArray()（UTF-8）编码；任一 null 或空串返回空字符串。含 0x80 以上原始字节的密钥不要经此重载传递，UTF-8 会改变字节序列。
- 预期：消息 Hi There、密钥文本由 20 个 0x0B 字节按 ISO-8859-1 构造时，返回 87AA7CDEA5EF619D4FF0B4241A1D6CB02379F4E2CE4EC2787AD0B30545E17CDEDAA833B7D6B8A702038B274EAEA3F4E4BE9D914EEB61F1702E696C203A126854（128 位大写十六进制，RFC 4231 用例 1）。
- 边界：任一参数 null 或空串时提前返回空字符串；非法密钥或算法缺失时打印栈并经 bytes2HexString(null) 返回空字符串；对象无共享状态，可并发；不依赖 Android Context。

### EncryptUtils.encryptHmacSHA512ToString(ByteArray?, ByteArray?)

- 用途：用调用方密钥对消息计算 HMAC-SHA512，输出 64 字节，用于消息认证或接口签名，不能替代加密。本重载直接接收消息与密钥字节，并返回大写十六进制文本，适合二进制协议字段。
- 依赖/初始化：依赖：纯 JVM MessageDigest/Mac；无需 Android 初始化。
- 输入准备：

```kotlin
val dataBytes = "Hi There".toByteArray(StandardCharsets.US_ASCII)
val keyBytes = ByteArray(20) { 0x0b.toByte() }
```

- 调用：`EncryptUtils.encryptHmacSHA512ToString(dataBytes, keyBytes)`。
- 参数：data：消息字节；key：密钥字节。任一 null 或空数组返回空字符串。
- 预期：消息 ASCII Hi There、密钥 20 个 0x0B 字节时返回 87AA7CDEA5EF619D4FF0B4241A1D6CB02379F4E2CE4EC2787AD0B30545E17CDEDAA833B7D6B8A702038B274EAEA3F4E4BE9D914EEB61F1702E696C203A126854（128 位大写十六进制）。
- 边界：任一参数 null 或空数组时返回空字符串；InvalidKeyException/NoSuchAlgorithmException 打印栈后返回空字符串；每次调用新建 Mac，可并发；不依赖 Android Context。


## 3. 对称加密（DES/3DES/AES）

本章使用固定明密文向量，密钥、IV 与 transformation 都显式给出；DES 密钥 8 字节，3DES 24 字节，AES 16 字节，IV 仅 CBC 需要。Base64 重载使用 `android.util.Base64.NO_WRAP`，因此测试类带 Robolectric；Hex 输出为大写。下文 `hexToBytes` 是测试类中的局部辅助函数：`private fun hexToBytes(hex: String): ByteArray = ByteArray(hex.length / 2) { index -> hex.substring(index * 2, index * 2 + 2).toInt(16).toByte() }`。完整消费者见 `examples/quick-start/app/src/test/java/com/example/duskmvx/catalog/algorithm/SymmetricAndRsaAlgorithmApiTest.kt`。该类中 DES/3DES/AES/RSA 共 24 条历史通过，RC4 固定向量测试是公开 0.0.32 的已知红，不在这 24 条之内。

### EncryptUtils.decrypt3DES(ByteArray?, ByteArray?, String?, ByteArray?)

- 用途：按与加密相同的 key/transformation/iv 解密 3DES 原始密文字节，返回原始明文。
- 依赖/初始化：依赖：JCE Cipher；无需 Android 初始化。
- 输入准备：

```kotlin
val key = hexToBytes("0123456789ABCDEF23456789ABCDEF01456789ABCDEF0123")
val ciphertext = hexToBytes("A826FD8CE53B855FCCE21C8112256FE668D5C05DD9B6B900")
val iv: ByteArray? = null
val transformation = "DESede/ECB/NoPadding"
```

- 调用：`EncryptUtils.decrypt3DES(ciphertext, key, transformation, iv)`。
- 参数：data：明文/密文字节；key：3DES 密钥 24 字节（SecretKeySpec(DESede)）；transformation：JCE 转换名，本示例为 DESede/ECB/NoPadding；iv：ECB 模式传 null；CBC 模式需 8 字节 IV，null 或空数组时 init 不携带 IV。
- 预期：密文 A826FD8CE53B855FCCE21C8112256FE668D5C05DD9B6B900、同一 key/transformation/iv 时返回 24 字节明文 54686520717566636B2062726F776E20666F78206A756D70。
- 边界：data 为 null/空数组或 key 为 null/空数组时 decrypt3DES 返回 null。transformation/key/iv 不合法时 symmetricTemplate 捕获 Throwable 并打印栈；每次调用新建 Cipher，无共享状态，可并发；Base64 重载依赖 android.util.Base64（Robolectric 或真机），纯字节重载只依赖 JCE。

### EncryptUtils.decryptAES(ByteArray?, ByteArray?, String?, ByteArray?)

- 用途：按与加密相同的 key/transformation/iv 解密 AES 原始密文字节，返回原始明文。
- 依赖/初始化：依赖：JCE Cipher；无需 Android 初始化。
- 输入准备：

```kotlin
val key = hexToBytes("2B7E151628AED2A6ABF7158809CF4F3C")
val ciphertext = hexToBytes("7649ABAC8119B246CEE98E9B12E9197D")
val iv = hexToBytes("000102030405060708090A0B0C0D0E0F")
val transformation = "AES/CBC/NoPadding"
```

- 调用：`EncryptUtils.decryptAES(ciphertext, key, transformation, iv)`。
- 参数：data：明文/密文字节；key：AES 密钥 16/24/32 字节（SecretKeySpec(AES)）；transformation：JCE 转换名，本示例为 AES/CBC/NoPadding；iv：CBC 模式需 16 字节 IV；ECB 模式传 null，null 或空数组时 init 不携带 IV。
- 预期：密文 7649ABAC8119B246CEE98E9B12E9197D、同一 key/transformation/iv 时返回 16 字节明文 6BC1BEE22E409F96E93D7E117393172A。
- 边界：data 为 null/空数组或 key 为 null/空数组时 decryptAES 返回 null。transformation/key/iv 不合法时 symmetricTemplate 捕获 Throwable 并打印栈；每次调用新建 Cipher，无共享状态，可并发；Base64 重载依赖 android.util.Base64（Robolectric 或真机），纯字节重载只依赖 JCE。

### EncryptUtils.decryptBase64AES(ByteArray?, ByteArray?, String?, ByteArray?)

- 用途：先按 Android Base64（NO_WRAP）解码输入，再用 AES 解密，返回原始明文；输入是 Base64 ASCII 字节而不是原始密文。
- 依赖/初始化：依赖：JCE Cipher + android.util.Base64；需 Robolectric 或真机。
- 输入准备：

```kotlin
val key = hexToBytes("2B7E151628AED2A6ABF7158809CF4F3C")
val base64Ciphertext = "dkmrrIEZskbO6Y6bEukZfQ==".toByteArray(StandardCharsets.US_ASCII)
val iv = hexToBytes("000102030405060708090A0B0C0D0E0F")
val transformation = "AES/CBC/NoPadding"
```

- 调用：`EncryptUtils.decryptBase64AES(base64Ciphertext, key, transformation, iv)`。
- 参数：data：Base64 文本的 ASCII 字节（先按 NO_WRAP 解码再解密）；key：AES 密钥 16/24/32 字节（SecretKeySpec(AES)）；transformation：JCE 转换名，本示例为 AES/CBC/NoPadding；iv：CBC 模式需 16 字节 IV；ECB 模式传 null，null 或空数组时 init 不携带 IV。 返回原始明文字节。
- 预期：输入 dkmrrIEZskbO6Y6bEukZfQ== 的 ASCII 字节、同一 key/transformation/iv 时返回 16 字节明文 6BC1BEE22E409F96E93D7E117393172A。
- 边界：data 为 null/空数组时 base64Decode 返回空 ByteArray，decryptAES 因空输入返回 null（不是空 ByteArray）；非法 Base64 由 android.util.Base64 抛 IllegalArgumentException（不在 symmetricTemplate 捕获内）；key 为空或解密失败返回 null。transformation/key/iv 不合法时 symmetricTemplate 捕获 Throwable 并打印栈；每次调用新建 Cipher，无共享状态，可并发；Base64 重载依赖 android.util.Base64（Robolectric 或真机），纯字节重载只依赖 JCE。

### EncryptUtils.decryptBase64DES(ByteArray?, ByteArray?, String?, ByteArray?)

- 用途：先按 Android Base64（NO_WRAP）解码输入，再用 DES 解密，返回原始明文；输入是 Base64 ASCII 字节而不是原始密文。
- 依赖/初始化：依赖：JCE Cipher + android.util.Base64；需 Robolectric 或真机。
- 输入准备：

```kotlin
val key = hexToBytes("133457799BBCDFF1")
val base64Ciphertext = "hegTVA8KtAU=".toByteArray(StandardCharsets.US_ASCII)
val iv: ByteArray? = null
val transformation = "DES/ECB/NoPadding"
```

- 调用：`EncryptUtils.decryptBase64DES(base64Ciphertext, key, transformation, iv)`。
- 参数：data：Base64 文本的 ASCII 字节（先按 NO_WRAP 解码再解密）；key：DES 密钥 8 字节（DESKeySpec 生成 SecretKey）；transformation：JCE 转换名，本示例为 DES/ECB/NoPadding；iv：ECB 模式传 null；CBC 模式需 8 字节 IV，null 或空数组时 init 不携带 IV。 返回原始明文字节。
- 预期：输入 hegTVA8KtAU= 的 ASCII 字节、同一 key/transformation/iv 时返回 8 字节明文 0123456789ABCDEF。
- 边界：data 为 null/空数组时 base64Decode 返回空 ByteArray，decryptDES 因空输入返回 null（不是空 ByteArray）；非法 Base64 由 android.util.Base64 抛 IllegalArgumentException（不在 symmetricTemplate 捕获内）；key 为空或解密失败返回 null。transformation/key/iv 不合法时 symmetricTemplate 捕获 Throwable 并打印栈；每次调用新建 Cipher，无共享状态，可并发；Base64 重载依赖 android.util.Base64（Robolectric 或真机），纯字节重载只依赖 JCE。

### EncryptUtils.decryptBase64_3DES(ByteArray?, ByteArray?, String?, ByteArray?)

- 用途：先按 Android Base64（NO_WRAP）解码输入，再用 3DES 解密，返回原始明文；输入是 Base64 ASCII 字节而不是原始密文。
- 依赖/初始化：依赖：JCE Cipher + android.util.Base64；需 Robolectric 或真机。
- 输入准备：

```kotlin
val key = hexToBytes("0123456789ABCDEF23456789ABCDEF01456789ABCDEF0123")
val base64Ciphertext = "qCb9jOU7hV/M4hyBEiVv5mjVwF3ZtrkA".toByteArray(StandardCharsets.US_ASCII)
val iv: ByteArray? = null
val transformation = "DESede/ECB/NoPadding"
```

- 调用：`EncryptUtils.decryptBase64_3DES(base64Ciphertext, key, transformation, iv)`。
- 参数：data：Base64 文本的 ASCII 字节（先按 NO_WRAP 解码再解密）；key：3DES 密钥 24 字节（SecretKeySpec(DESede)）；transformation：JCE 转换名，本示例为 DESede/ECB/NoPadding；iv：ECB 模式传 null；CBC 模式需 8 字节 IV，null 或空数组时 init 不携带 IV。 返回原始明文字节。
- 预期：输入 qCb9jOU7hV/M4hyBEiVv5mjVwF3ZtrkA 的 ASCII 字节、同一 key/transformation/iv 时返回 24 字节明文 54686520717566636B2062726F776E20666F78206A756D70。
- 边界：data 为 null/空数组时 base64Decode 返回空 ByteArray，decrypt3DES 因空输入返回 null（不是空 ByteArray）；非法 Base64 由 android.util.Base64 抛 IllegalArgumentException（不在 symmetricTemplate 捕获内）；key 为空或解密失败返回 null。transformation/key/iv 不合法时 symmetricTemplate 捕获 Throwable 并打印栈；每次调用新建 Cipher，无共享状态，可并发；Base64 重载依赖 android.util.Base64（Robolectric 或真机），纯字节重载只依赖 JCE。

### EncryptUtils.decryptDES(ByteArray?, ByteArray?, String?, ByteArray?)

- 用途：按与加密相同的 key/transformation/iv 解密 DES 原始密文字节，返回原始明文。
- 依赖/初始化：依赖：JCE Cipher；无需 Android 初始化。
- 输入准备：

```kotlin
val key = hexToBytes("133457799BBCDFF1")
val ciphertext = hexToBytes("85E813540F0AB405")
val iv: ByteArray? = null
val transformation = "DES/ECB/NoPadding"
```

- 调用：`EncryptUtils.decryptDES(ciphertext, key, transformation, iv)`。
- 参数：data：明文/密文字节；key：DES 密钥 8 字节（DESKeySpec 生成 SecretKey）；transformation：JCE 转换名，本示例为 DES/ECB/NoPadding；iv：ECB 模式传 null；CBC 模式需 8 字节 IV，null 或空数组时 init 不携带 IV。
- 预期：密文 85E813540F0AB405、同一 key/transformation/iv 时返回 8 字节明文 0123456789ABCDEF。
- 边界：data 为 null/空数组或 key 为 null/空数组时 decryptDES 返回 null。transformation/key/iv 不合法时 symmetricTemplate 捕获 Throwable 并打印栈；每次调用新建 Cipher，无共享状态，可并发；Base64 重载依赖 android.util.Base64（Robolectric 或真机），纯字节重载只依赖 JCE。

### EncryptUtils.decryptHexString3DES(String?, ByteArray?, String?, ByteArray?)

- 用途：先把十六进制文本转成字节，再用 3DES 解密，返回原始明文；适合从日志或配置读取密文。
- 依赖/初始化：依赖：JCE Cipher；无需 Android 初始化。
- 输入准备：

```kotlin
val key = hexToBytes("0123456789ABCDEF23456789ABCDEF01456789ABCDEF0123")
val iv: ByteArray? = null
val transformation = "DESede/ECB/NoPadding"
```

- 调用：`EncryptUtils.decryptHexString3DES("A826FD8CE53B855FCCE21C8112256FE668D5C05DD9B6B900", key, transformation, iv)`。
- 参数：data：十六进制文本（先转字节再解密）；key：3DES 密钥 24 字节（SecretKeySpec(DESede)）；transformation：JCE 转换名，本示例为 DESede/ECB/NoPadding；iv：ECB 模式传 null；CBC 模式需 8 字节 IV，null 或空数组时 init 不携带 IV。 返回原始明文字节。
- 预期：输入 A826FD8CE53B855FCCE21C8112256FE668D5C05DD9B6B900、同一 key/transformation/iv 时返回 24 字节明文 54686520717566636B2062726F776E20666F78206A756D70。
- 边界：data 为 null 时 DawnBridge.hexString2Bytes 的非空断言抛 NPE；空串/纯空白得到空字节数组，decrypt3DES 返回 null；非法十六进制字符抛 IllegalArgumentException；奇数位左补 0；key 为空或解密失败返回 null（不是空字符串）。transformation/key/iv 不合法时 symmetricTemplate 捕获 Throwable 并打印栈；每次调用新建 Cipher，无共享状态，可并发；Base64 重载依赖 android.util.Base64（Robolectric 或真机），纯字节重载只依赖 JCE。

### EncryptUtils.decryptHexStringAES(String?, ByteArray?, String?, ByteArray?)

- 用途：先把十六进制文本转成字节，再用 AES 解密，返回原始明文；适合从日志或配置读取密文。
- 依赖/初始化：依赖：JCE Cipher；无需 Android 初始化。
- 输入准备：

```kotlin
val key = hexToBytes("2B7E151628AED2A6ABF7158809CF4F3C")
val iv = hexToBytes("000102030405060708090A0B0C0D0E0F")
val transformation = "AES/CBC/NoPadding"
```

- 调用：`EncryptUtils.decryptHexStringAES("7649ABAC8119B246CEE98E9B12E9197D", key, transformation, iv)`。
- 参数：data：十六进制文本（先转字节再解密）；key：AES 密钥 16/24/32 字节（SecretKeySpec(AES)）；transformation：JCE 转换名，本示例为 AES/CBC/NoPadding；iv：CBC 模式需 16 字节 IV；ECB 模式传 null，null 或空数组时 init 不携带 IV。 返回原始明文字节。
- 预期：输入 7649ABAC8119B246CEE98E9B12E9197D、同一 key/transformation/iv 时返回 16 字节明文 6BC1BEE22E409F96E93D7E117393172A。
- 边界：data 为 null 时 DawnBridge.hexString2Bytes 的非空断言抛 NPE；空串/纯空白得到空字节数组，decryptAES 返回 null；非法十六进制字符抛 IllegalArgumentException；奇数位左补 0；key 为空或解密失败返回 null（不是空字符串）。transformation/key/iv 不合法时 symmetricTemplate 捕获 Throwable 并打印栈；每次调用新建 Cipher，无共享状态，可并发；Base64 重载依赖 android.util.Base64（Robolectric 或真机），纯字节重载只依赖 JCE。

### EncryptUtils.decryptHexStringDES(String?, ByteArray?, String?, ByteArray?)

- 用途：先把十六进制文本转成字节，再用 DES 解密，返回原始明文；适合从日志或配置读取密文。
- 依赖/初始化：依赖：JCE Cipher；无需 Android 初始化。
- 输入准备：

```kotlin
val key = hexToBytes("133457799BBCDFF1")
val iv: ByteArray? = null
val transformation = "DES/ECB/NoPadding"
```

- 调用：`EncryptUtils.decryptHexStringDES("85E813540F0AB405", key, transformation, iv)`。
- 参数：data：十六进制文本（先转字节再解密）；key：DES 密钥 8 字节（DESKeySpec 生成 SecretKey）；transformation：JCE 转换名，本示例为 DES/ECB/NoPadding；iv：ECB 模式传 null；CBC 模式需 8 字节 IV，null 或空数组时 init 不携带 IV。 返回原始明文字节。
- 预期：输入 85E813540F0AB405、同一 key/transformation/iv 时返回 8 字节明文 0123456789ABCDEF。
- 边界：data 为 null 时 DawnBridge.hexString2Bytes 的非空断言抛 NPE；空串/纯空白得到空字节数组，decryptDES 返回 null；非法十六进制字符抛 IllegalArgumentException；奇数位左补 0；key 为空或解密失败返回 null（不是空字符串）。transformation/key/iv 不合法时 symmetricTemplate 捕获 Throwable 并打印栈；每次调用新建 Cipher，无共享状态，可并发；Base64 重载依赖 android.util.Base64（Robolectric 或真机），纯字节重载只依赖 JCE。

### EncryptUtils.encrypt3DES(ByteArray?, ByteArray?, String?, ByteArray?)

- 用途：按调用方给出的 transformation 计算 3DES 密文原始字节；本示例使用 DESede/ECB/NoPadding，IV 为 null，对应NIST DESede ECB 示例。
- 依赖/初始化：依赖：JCE Cipher；无需 Android 初始化。
- 输入准备：

```kotlin
val key = hexToBytes("0123456789ABCDEF23456789ABCDEF01456789ABCDEF0123")
val plaintext = hexToBytes("54686520717566636B2062726F776E20666F78206A756D70")
val iv: ByteArray? = null
val transformation = "DESede/ECB/NoPadding"
```

- 调用：`EncryptUtils.encrypt3DES(plaintext, key, transformation, iv)`。
- 参数：data：明文/密文字节；key：3DES 密钥 24 字节（SecretKeySpec(DESede)）；transformation：JCE 转换名，本示例为 DESede/ECB/NoPadding；iv：ECB 模式传 null；CBC 模式需 8 字节 IV，null 或空数组时 init 不携带 IV。
- 预期：明文 54686520717566636B2062726F776E20666F78206A756D70、密钥 0123456789ABCDEF23456789ABCDEF01456789ABCDEF0123、transformation DESede/ECB/NoPadding、iv null 时返回 24 字节密文 A826FD8CE53B855FCCE21C8112256FE668D5C05DD9B6B900。
- 边界：data 为 null/空数组或 key 为 null/空数组时 encrypt3DES 返回 null。transformation/key/iv 不合法时 symmetricTemplate 捕获 Throwable 并打印栈；每次调用新建 Cipher，无共享状态，可并发；Base64 重载依赖 android.util.Base64（Robolectric 或真机），纯字节重载只依赖 JCE。

### EncryptUtils.encrypt3DES2Base64(ByteArray?, ByteArray?, String?, ByteArray?)

- 用途：计算 3DES 密文后做 Android Base64（NO_WRAP）编码，返回 ASCII 字节，便于放入 JSON、表单或文本协议。
- 依赖/初始化：依赖：JCE Cipher + android.util.Base64；需 Robolectric 或真机。
- 输入准备：

```kotlin
val key = hexToBytes("0123456789ABCDEF23456789ABCDEF01456789ABCDEF0123")
val plaintext = hexToBytes("54686520717566636B2062726F776E20666F78206A756D70")
val iv: ByteArray? = null
val transformation = "DESede/ECB/NoPadding"
```

- 调用：`EncryptUtils.encrypt3DES2Base64(plaintext, key, transformation, iv)`。
- 参数：data：明文原始字节；key：3DES 密钥 24 字节（SecretKeySpec(DESede)）；transformation：JCE 转换名，本示例为 DESede/ECB/NoPadding；iv：ECB 模式传 null；CBC 模式需 8 字节 IV，null 或空数组时 init 不携带 IV。 返回 Base64 文本的 ASCII 字节，不是原始密文。
- 预期：同一向量（明文 54686520717566636B2062726F776E20666F78206A756D70、密钥 0123456789ABCDEF23456789ABCDEF01456789ABCDEF0123、DESede/ECB/NoPadding、iv null）返回 ASCII 字节 qCb9jOU7hV/M4hyBEiVv5mjVwF3ZtrkA，即密文 A826FD8CE53B855FCCE21C8112256FE668D5C05DD9B6B900 的 Base64。
- 边界：data 或 key 为 null/空数组时 encrypt3DES 返回 null，base64Encode(null) 返回空 ByteArray（不是 null）。transformation/key/iv 不合法时 symmetricTemplate 捕获 Throwable 并打印栈；每次调用新建 Cipher，无共享状态，可并发；Base64 重载依赖 android.util.Base64（Robolectric 或真机），纯字节重载只依赖 JCE。

### EncryptUtils.encrypt3DES2HexString(ByteArray?, ByteArray?, String?, ByteArray?)

- 用途：计算 3DES 密文后转大写十六进制文本，适合日志、配置或协议字段比对。
- 依赖/初始化：依赖：JCE Cipher；无需 Android 初始化。
- 输入准备：

```kotlin
val key = hexToBytes("0123456789ABCDEF23456789ABCDEF01456789ABCDEF0123")
val plaintext = hexToBytes("54686520717566636B2062726F776E20666F78206A756D70")
val iv: ByteArray? = null
val transformation = "DESede/ECB/NoPadding"
```

- 调用：`EncryptUtils.encrypt3DES2HexString(plaintext, key, transformation, iv)`。
- 参数：data：明文原始字节；key：3DES 密钥 24 字节（SecretKeySpec(DESede)）；transformation：JCE 转换名，本示例为 DESede/ECB/NoPadding；iv：ECB 模式传 null；CBC 模式需 8 字节 IV，null 或空数组时 init 不携带 IV。 返回大写十六进制文本。
- 预期：同一向量返回 A826FD8CE53B855FCCE21C8112256FE668D5C05DD9B6B900（大写，48 位十六进制）。
- 边界：data 或 key 为 null/空数组时 encrypt3DE 返回 null，bytes2HexString(null) 返回空字符串（不是 null）。transformation/key/iv 不合法时 symmetricTemplate 捕获 Throwable 并打印栈；每次调用新建 Cipher，无共享状态，可并发；Base64 重载依赖 android.util.Base64（Robolectric 或真机），纯字节重载只依赖 JCE。

### EncryptUtils.encryptAES(ByteArray?, ByteArray?, String?, ByteArray?)

- 用途：按调用方给出的 transformation 计算 AES 密文原始字节；本示例使用 AES/CBC/NoPadding，IV 为 000102030405060708090A0B0C0D0E0F，对应NIST AES-CBC 固定向量。
- 依赖/初始化：依赖：JCE Cipher；无需 Android 初始化。
- 输入准备：

```kotlin
val key = hexToBytes("2B7E151628AED2A6ABF7158809CF4F3C")
val plaintext = hexToBytes("6BC1BEE22E409F96E93D7E117393172A")
val iv = hexToBytes("000102030405060708090A0B0C0D0E0F")
val transformation = "AES/CBC/NoPadding"
```

- 调用：`EncryptUtils.encryptAES(plaintext, key, transformation, iv)`。
- 参数：data：明文/密文字节；key：AES 密钥 16/24/32 字节（SecretKeySpec(AES)）；transformation：JCE 转换名，本示例为 AES/CBC/NoPadding；iv：CBC 模式需 16 字节 IV；ECB 模式传 null，null 或空数组时 init 不携带 IV。
- 预期：明文 6BC1BEE22E409F96E93D7E117393172A、密钥 2B7E151628AED2A6ABF7158809CF4F3C、transformation AES/CBC/NoPadding、iv 000102030405060708090A0B0C0D0E0F 时返回 16 字节密文 7649ABAC8119B246CEE98E9B12E9197D。
- 边界：data 为 null/空数组或 key 为 null/空数组时 encryptAES 返回 null。transformation/key/iv 不合法时 symmetricTemplate 捕获 Throwable 并打印栈；每次调用新建 Cipher，无共享状态，可并发；Base64 重载依赖 android.util.Base64（Robolectric 或真机），纯字节重载只依赖 JCE。

### EncryptUtils.encryptAES2Base64(ByteArray?, ByteArray?, String?, ByteArray?)

- 用途：计算 AES 密文后做 Android Base64（NO_WRAP）编码，返回 ASCII 字节，便于放入 JSON、表单或文本协议。
- 依赖/初始化：依赖：JCE Cipher + android.util.Base64；需 Robolectric 或真机。
- 输入准备：

```kotlin
val key = hexToBytes("2B7E151628AED2A6ABF7158809CF4F3C")
val plaintext = hexToBytes("6BC1BEE22E409F96E93D7E117393172A")
val iv = hexToBytes("000102030405060708090A0B0C0D0E0F")
val transformation = "AES/CBC/NoPadding"
```

- 调用：`EncryptUtils.encryptAES2Base64(plaintext, key, transformation, iv)`。
- 参数：data：明文原始字节；key：AES 密钥 16/24/32 字节（SecretKeySpec(AES)）；transformation：JCE 转换名，本示例为 AES/CBC/NoPadding；iv：CBC 模式需 16 字节 IV；ECB 模式传 null，null 或空数组时 init 不携带 IV。 返回 Base64 文本的 ASCII 字节，不是原始密文。
- 预期：同一向量（明文 6BC1BEE22E409F96E93D7E117393172A、密钥 2B7E151628AED2A6ABF7158809CF4F3C、AES/CBC/NoPadding、iv 000102030405060708090A0B0C0D0E0F）返回 ASCII 字节 dkmrrIEZskbO6Y6bEukZfQ==，即密文 7649ABAC8119B246CEE98E9B12E9197D 的 Base64。
- 边界：data 或 key 为 null/空数组时 encryptAES 返回 null，base64Encode(null) 返回空 ByteArray（不是 null）。transformation/key/iv 不合法时 symmetricTemplate 捕获 Throwable 并打印栈；每次调用新建 Cipher，无共享状态，可并发；Base64 重载依赖 android.util.Base64（Robolectric 或真机），纯字节重载只依赖 JCE。

### EncryptUtils.encryptAES2HexString(ByteArray?, ByteArray?, String?, ByteArray?)

- 用途：计算 AES 密文后转大写十六进制文本，适合日志、配置或协议字段比对。
- 依赖/初始化：依赖：JCE Cipher；无需 Android 初始化。
- 输入准备：

```kotlin
val key = hexToBytes("2B7E151628AED2A6ABF7158809CF4F3C")
val plaintext = hexToBytes("6BC1BEE22E409F96E93D7E117393172A")
val iv = hexToBytes("000102030405060708090A0B0C0D0E0F")
val transformation = "AES/CBC/NoPadding"
```

- 调用：`EncryptUtils.encryptAES2HexString(plaintext, key, transformation, iv)`。
- 参数：data：明文原始字节；key：AES 密钥 16/24/32 字节（SecretKeySpec(AES)）；transformation：JCE 转换名，本示例为 AES/CBC/NoPadding；iv：CBC 模式需 16 字节 IV；ECB 模式传 null，null 或空数组时 init 不携带 IV。 返回大写十六进制文本。
- 预期：同一向量返回 7649ABAC8119B246CEE98E9B12E9197D（大写，32 位十六进制）。
- 边界：data 或 key 为 null/空数组时 encryptAE 返回 null，bytes2HexString(null) 返回空字符串（不是 null）。transformation/key/iv 不合法时 symmetricTemplate 捕获 Throwable 并打印栈；每次调用新建 Cipher，无共享状态，可并发；Base64 重载依赖 android.util.Base64（Robolectric 或真机），纯字节重载只依赖 JCE。

### EncryptUtils.encryptDES(ByteArray?, ByteArray?, String?, ByteArray?)

- 用途：按调用方给出的 transformation 计算 DES 密文原始字节；本示例使用 DES/ECB/NoPadding，IV 为 null，对应经典 DES ECB 固定向量。
- 依赖/初始化：依赖：JCE Cipher；无需 Android 初始化。
- 输入准备：

```kotlin
val key = hexToBytes("133457799BBCDFF1")
val plaintext = hexToBytes("0123456789ABCDEF")
val iv: ByteArray? = null
val transformation = "DES/ECB/NoPadding"
```

- 调用：`EncryptUtils.encryptDES(plaintext, key, transformation, iv)`。
- 参数：data：明文/密文字节；key：DES 密钥 8 字节（DESKeySpec 生成 SecretKey）；transformation：JCE 转换名，本示例为 DES/ECB/NoPadding；iv：ECB 模式传 null；CBC 模式需 8 字节 IV，null 或空数组时 init 不携带 IV。
- 预期：明文 0123456789ABCDEF、密钥 133457799BBCDFF1、transformation DES/ECB/NoPadding、iv null 时返回 8 字节密文 85E813540F0AB405。
- 边界：data 为 null/空数组或 key 为 null/空数组时 encryptDES 返回 null。transformation/key/iv 不合法时 symmetricTemplate 捕获 Throwable 并打印栈；每次调用新建 Cipher，无共享状态，可并发；Base64 重载依赖 android.util.Base64（Robolectric 或真机），纯字节重载只依赖 JCE。 公开实现只做 DESKeySpec(key) 与 SecretKeyFactory.getInstance("DES").generateSecret(desKey)，没有显式弱密钥检测；不同 JCE 提供者是否拒绝弱密钥未在本轮验证，调用方不应依赖自动拒绝。

### EncryptUtils.encryptDES2Base64(ByteArray?, ByteArray?, String?, ByteArray?)

- 用途：计算 DES 密文后做 Android Base64（NO_WRAP）编码，返回 ASCII 字节，便于放入 JSON、表单或文本协议。
- 依赖/初始化：依赖：JCE Cipher + android.util.Base64；需 Robolectric 或真机。
- 输入准备：

```kotlin
val key = hexToBytes("133457799BBCDFF1")
val plaintext = hexToBytes("0123456789ABCDEF")
val iv: ByteArray? = null
val transformation = "DES/ECB/NoPadding"
```

- 调用：`EncryptUtils.encryptDES2Base64(plaintext, key, transformation, iv)`。
- 参数：data：明文原始字节；key：DES 密钥 8 字节（DESKeySpec 生成 SecretKey）；transformation：JCE 转换名，本示例为 DES/ECB/NoPadding；iv：ECB 模式传 null；CBC 模式需 8 字节 IV，null 或空数组时 init 不携带 IV。 返回 Base64 文本的 ASCII 字节，不是原始密文。
- 预期：同一向量（明文 0123456789ABCDEF、密钥 133457799BBCDFF1、DES/ECB/NoPadding、iv null）返回 ASCII 字节 hegTVA8KtAU=，即密文 85E813540F0AB405 的 Base64。
- 边界：data 或 key 为 null/空数组时 encryptDES 返回 null，base64Encode(null) 返回空 ByteArray（不是 null）。transformation/key/iv 不合法时 symmetricTemplate 捕获 Throwable 并打印栈；每次调用新建 Cipher，无共享状态，可并发；Base64 重载依赖 android.util.Base64（Robolectric 或真机），纯字节重载只依赖 JCE。

### EncryptUtils.encryptDES2HexString(ByteArray?, ByteArray?, String?, ByteArray?)

- 用途：计算 DES 密文后转大写十六进制文本，适合日志、配置或协议字段比对。
- 依赖/初始化：依赖：JCE Cipher；无需 Android 初始化。
- 输入准备：

```kotlin
val key = hexToBytes("133457799BBCDFF1")
val plaintext = hexToBytes("0123456789ABCDEF")
val iv: ByteArray? = null
val transformation = "DES/ECB/NoPadding"
```

- 调用：`EncryptUtils.encryptDES2HexString(plaintext, key, transformation, iv)`。
- 参数：data：明文原始字节；key：DES 密钥 8 字节（DESKeySpec 生成 SecretKey）；transformation：JCE 转换名，本示例为 DES/ECB/NoPadding；iv：ECB 模式传 null；CBC 模式需 8 字节 IV，null 或空数组时 init 不携带 IV。 返回大写十六进制文本。
- 预期：同一向量返回 85E813540F0AB405（大写，16 位十六进制）。
- 边界：data 或 key 为 null/空数组时 encryptDE 返回 null，bytes2HexString(null) 返回空字符串（不是 null）。transformation/key/iv 不合法时 symmetricTemplate 捕获 Throwable 并打印栈；每次调用新建 Cipher，无共享状态，可并发；Base64 重载依赖 android.util.Base64（Robolectric 或真机），纯字节重载只依赖 JCE。


## 4. RSA

RSA 使用调用方生成的 X.509 公钥 / PKCS#8 私钥；PKCS#1 填充带随机数，密文与 Base64/Hex 文本都不是固定值，独立预期是与 JCE 交叉解密后还原同一明文。测试固定 SDK 28、1024 位密钥与 `RSA/ECB/PKCS1Padding`。示例代码需 `import java.security.KeyPairGenerator`、`import java.nio.charset.StandardCharsets`。完整消费者见 `examples/quick-start/app/src/test/java/com/example/duskmvx/catalog/algorithm/SymmetricAndRsaAlgorithmApiTest.kt#rsaPublicApiRoundTripsThroughRawHexAndBase64Forms`。

### EncryptUtils.decryptBase64RSA(ByteArray?, ByteArray?, Int, String)

- 用途：先按 Android Base64（NO_WRAP）解码输入，再用 PKCS#8 私钥按 keySize/8 分块解密，返回原始明文。
- 依赖/初始化：依赖：JCE Cipher/KeyFactory；SDK 28 以下走 BC provider（本轮未验证）。
- 输入准备：

```kotlin
import java.security.KeyPairGenerator
import java.nio.charset.StandardCharsets

val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(1024) }.generateKeyPair()
val publicKey = keyPair.public.encoded
val privateKey = keyPair.private.encoded
val transformation = "RSA/ECB/PKCS1Padding"
val plaintext = "DuskMVX RSA example".toByteArray(StandardCharsets.UTF_8)
val base64Ciphertext = EncryptUtils.encryptRSA2Base64(plaintext, publicKey, 1024, transformation)
```

- 调用：`EncryptUtils.decryptBase64RSA(base64Ciphertext, privateKey, 1024, transformation)`。
- 参数：data：Base64 文本的 ASCII 字节（先解码再解密）；privateKey：PKCS#8 编码私钥；keySize：密钥位数（1024、2048 等）；公开实现加密和解密都用 maxLen=keySize/8 分块，加密且 transformation 以小写 pkcs1padding 结尾时 maxLen 再减 11；transformation：JCE 转换名，本示例为 RSA/ECB/PKCS1Padding。
- 预期：输入 encryptRSA2Base64 的结果或 JCE 生成的 Base64 密文时，返回 UTF-8 明文 DuskMVX RSA example。以上为单块 1024 位场景（历史测试已展示）；多块分块为公开源码静态支持，本轮未执行。
- 边界：raw helper 对 data 为空或 key 为 null/空数组返回 null，各包装重载的最终可观察值见下方补充；密钥编码、transformation 或填充不合法时 rsaTemplate 捕获 Exception 并打印栈后返回 null；SDK 28 以下使用 BC provider，本指南的测试固定在 SDK 28，未验证低版本分支；公开源码对加密和解密都按 maxLen 分块循环：maxLen=keySize/8，加密且 transformation 以小写 pkcs1padding 结尾时再减 11，解密 maxLen 保持 keySize/8，因此静态上可处理按整块拼接的多块密文（每块 keySize/8 字节，最后可有余块）。历史测试只覆盖单块 1024 位密文，本轮未执行多块场景；不能把静态分块支持写成已运行验证，也不能说本 API 不能解密多块。keySize 必须与实际密钥一致；每次调用新建 Cipher，可并发；不依赖 DawnBridge.init。 data 为 null/空数组时 base64Decode 返回空 ByteArray，decryptRSA 因空输入返回 null（不是空 ByteArray）；非法 Base64 抛 IllegalArgumentException（不在 rsaTemplate 捕获内）。

### EncryptUtils.decryptHexStringRSA(String?, ByteArray?, Int, String)

- 用途：先把十六进制文本转成字节，再用 PKCS#8 私钥按 keySize/8 分块解密，返回原始明文。
- 依赖/初始化：依赖：JCE Cipher/KeyFactory；SDK 28 以下走 BC provider（本轮未验证）。
- 输入准备：

```kotlin
import java.security.KeyPairGenerator
import java.nio.charset.StandardCharsets

val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(1024) }.generateKeyPair()
val publicKey = keyPair.public.encoded
val privateKey = keyPair.private.encoded
val transformation = "RSA/ECB/PKCS1Padding"
val plaintext = "DuskMVX RSA example".toByteArray(StandardCharsets.UTF_8)
val hexCiphertext = EncryptUtils.encryptRSA2HexString(plaintext, publicKey, 1024, transformation)
```

- 调用：`EncryptUtils.decryptHexStringRSA(hexCiphertext, privateKey, 1024, transformation)`。
- 参数：data：十六进制文本（先转字节再解密）；privateKey：PKCS#8 编码私钥；keySize：密钥位数（1024、2048 等）；公开实现加密和解密都用 maxLen=keySize/8 分块，加密且 transformation 以小写 pkcs1padding 结尾时 maxLen 再减 11；transformation：JCE 转换名，本示例为 RSA/ECB/PKCS1Padding。
- 预期：输入 encryptRSA2HexString 的结果或 JCE 密文的十六进制文本时，返回 UTF-8 明文 DuskMVX RSA example。以上为单块 1024 位场景（历史测试已展示）；多块分块为公开源码静态支持，本轮未执行。
- 边界：raw helper 对 data 为空或 key 为 null/空数组返回 null，各包装重载的最终可观察值见下方补充；密钥编码、transformation 或填充不合法时 rsaTemplate 捕获 Exception 并打印栈后返回 null；SDK 28 以下使用 BC provider，本指南的测试固定在 SDK 28，未验证低版本分支；公开源码对加密和解密都按 maxLen 分块循环：maxLen=keySize/8，加密且 transformation 以小写 pkcs1padding 结尾时再减 11，解密 maxLen 保持 keySize/8，因此静态上可处理按整块拼接的多块密文（每块 keySize/8 字节，最后可有余块）。历史测试只覆盖单块 1024 位密文，本轮未执行多块场景；不能把静态分块支持写成已运行验证，也不能说本 API 不能解密多块。keySize 必须与实际密钥一致；每次调用新建 Cipher，可并发；不依赖 DawnBridge.init。 data 为 null 时 DawnBridge.hexString2Bytes 的非空断言抛 NPE；空串/纯空白得到空字节数组，decryptRSA 返回 null；非法十六进制字符抛 IllegalArgumentException；奇数位左补 0。

### EncryptUtils.decryptRSA(ByteArray?, ByteArray?, Int, String)

- 用途：用 PKCS#8 编码私钥按 keySize/8 分块解密 RSA 密文，返回原始明文字节；对端可用任意标准 JCE 实现生成密文。
- 依赖/初始化：依赖：JCE Cipher/KeyFactory；SDK 28 以下走 BC provider（本轮未验证）。
- 输入准备：

```kotlin
import java.security.KeyPairGenerator
import java.nio.charset.StandardCharsets

val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(1024) }.generateKeyPair()
val publicKey = keyPair.public.encoded
val privateKey = keyPair.private.encoded
val transformation = "RSA/ECB/PKCS1Padding"
val plaintext = "DuskMVX RSA example".toByteArray(StandardCharsets.UTF_8)
val ciphertext = EncryptUtils.encryptRSA(plaintext, publicKey, 1024, transformation)!!
```

- 调用：`EncryptUtils.decryptRSA(ciphertext, privateKey, 1024, transformation)`。
- 参数：data：密文字节；privateKey：PKCS#8 编码私钥；keySize：密钥位数（1024、2048 等）；公开实现加密和解密都用 maxLen=keySize/8 分块，加密且 transformation 以小写 pkcs1padding 结尾时 maxLen 再减 11；transformation：JCE 转换名，本示例为 RSA/ECB/PKCS1Padding。
- 预期：对 encryptRSA 的 128 字节密文或 JCE 直接生成的 PKCS#1 密文，返回 UTF-8 明文字节 DuskMVX RSA example。以上为单块 1024 位场景（历史测试已展示）；多块分块为公开源码静态支持，本轮未执行。
- 边界：raw helper 对 data 为空或 key 为 null/空数组返回 null，各包装重载的最终可观察值见下方补充；密钥编码、transformation 或填充不合法时 rsaTemplate 捕获 Exception 并打印栈后返回 null；SDK 28 以下使用 BC provider，本指南的测试固定在 SDK 28，未验证低版本分支；公开源码对加密和解密都按 maxLen 分块循环：maxLen=keySize/8，加密且 transformation 以小写 pkcs1padding 结尾时再减 11，解密 maxLen 保持 keySize/8，因此静态上可处理按整块拼接的多块密文（每块 keySize/8 字节，最后可有余块）。历史测试只覆盖单块 1024 位密文，本轮未执行多块场景；不能把静态分块支持写成已运行验证，也不能说本 API 不能解密多块。keySize 必须与实际密钥一致；每次调用新建 Cipher，可并发；不依赖 DawnBridge.init。

### EncryptUtils.encryptRSA(ByteArray?, ByteArray?, Int, String)

- 用途：用 X.509 编码公钥按 transformation 分段加密数据，返回拼接后的原始密文字节，适合与 JCE 对端互通。
- 依赖/初始化：依赖：JCE Cipher/KeyFactory；SDK 28 以下走 BC provider（本轮未验证）。
- 输入准备：

```kotlin
import java.security.KeyPairGenerator
import java.nio.charset.StandardCharsets

val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(1024) }.generateKeyPair()
val publicKey = keyPair.public.encoded
val privateKey = keyPair.private.encoded
val transformation = "RSA/ECB/PKCS1Padding"
val plaintext = "DuskMVX RSA example".toByteArray(StandardCharsets.UTF_8)
```

- 调用：`EncryptUtils.encryptRSA(plaintext, publicKey, 1024, transformation)`。
- 参数：data：明文原始字节；publicKey：X.509 编码公钥；keySize：密钥位数（1024、2048 等）；公开实现加密和解密都用 maxLen=keySize/8 分块，加密且 transformation 以小写 pkcs1padding 结尾时 maxLen 再减 11；transformation：JCE 转换名，本示例为 RSA/ECB/PKCS1Padding。
- 预期：1024 位临时密钥对、RSA/ECB/PKCS1Padding、明文 UTF-8 DuskMVX RSA example 时返回非 null 的 128 字节密文；用对应私钥经 decryptRSA 或 JCE 解密均还原同一明文。PKCS#1 填充随机，密文本身不固定。以上为单块 1024 位场景（历史测试已展示）；多块分块为公开源码静态支持，本轮未执行。
- 边界：raw helper 对 data 为空或 key 为 null/空数组返回 null，各包装重载的最终可观察值见下方补充；密钥编码、transformation 或填充不合法时 rsaTemplate 捕获 Exception 并打印栈后返回 null；SDK 28 以下使用 BC provider，本指南的测试固定在 SDK 28，未验证低版本分支；公开源码对加密和解密都按 maxLen 分块循环：maxLen=keySize/8，加密且 transformation 以小写 pkcs1padding 结尾时再减 11，解密 maxLen 保持 keySize/8，因此静态上可处理按整块拼接的多块密文（每块 keySize/8 字节，最后可有余块）。历史测试只覆盖单块 1024 位密文，本轮未执行多块场景；不能把静态分块支持写成已运行验证，也不能说本 API 不能解密多块。keySize 必须与实际密钥一致；每次调用新建 Cipher，可并发；不依赖 DawnBridge.init。

### EncryptUtils.encryptRSA2Base64(ByteArray?, ByteArray?, Int, String)

- 用途：RSA 加密后做 Android Base64（NO_WRAP）编码，返回 ASCII 字节，便于放入 JSON 或表单字段。
- 依赖/初始化：依赖：JCE Cipher/KeyFactory；SDK 28 以下走 BC provider（本轮未验证）。
- 输入准备：

```kotlin
import java.security.KeyPairGenerator
import java.nio.charset.StandardCharsets

val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(1024) }.generateKeyPair()
val publicKey = keyPair.public.encoded
val privateKey = keyPair.private.encoded
val transformation = "RSA/ECB/PKCS1Padding"
val plaintext = "DuskMVX RSA example".toByteArray(StandardCharsets.UTF_8)
```

- 调用：`EncryptUtils.encryptRSA2Base64(plaintext, publicKey, 1024, transformation)`。
- 参数：data：明文原始字节；publicKey：X.509 编码公钥；keySize：密钥位数（1024、2048 等）；公开实现加密和解密都用 maxLen=keySize/8 分块，加密且 transformation 以小写 pkcs1padding 结尾时 maxLen 再减 11；transformation：JCE 转换名，本示例为 RSA/ECB/PKCS1Padding。 返回 Base64 文本的 ASCII 字节。
- 预期：同一 1024 位密钥对与明文下返回非空 Base64 字节；Base64 解码后用 JCE 私钥解密还原 UTF-8 明文 DuskMVX RSA example。填充随机，Base64 文本不固定。以上为单块 1024 位场景（历史测试已展示）；多块分块为公开源码静态支持，本轮未执行。
- 边界：raw helper 对 data 为空或 key 为 null/空数组返回 null，各包装重载的最终可观察值见下方补充；密钥编码、transformation 或填充不合法时 rsaTemplate 捕获 Exception 并打印栈后返回 null；SDK 28 以下使用 BC provider，本指南的测试固定在 SDK 28，未验证低版本分支；公开源码对加密和解密都按 maxLen 分块循环：maxLen=keySize/8，加密且 transformation 以小写 pkcs1padding 结尾时再减 11，解密 maxLen 保持 keySize/8，因此静态上可处理按整块拼接的多块密文（每块 keySize/8 字节，最后可有余块）。历史测试只覆盖单块 1024 位密文，本轮未执行多块场景；不能把静态分块支持写成已运行验证，也不能说本 API 不能解密多块。keySize 必须与实际密钥一致；每次调用新建 Cipher，可并发；不依赖 DawnBridge.init。 data/key 为空时 encryptRSA 返回 null，base64Encode(null) 返回空 ByteArray（不是 null）。

### EncryptUtils.encryptRSA2HexString(ByteArray?, ByteArray?, Int, String)

- 用途：RSA 加密后转大写十六进制文本，适合日志或协议字段传输。
- 依赖/初始化：依赖：JCE Cipher/KeyFactory；SDK 28 以下走 BC provider（本轮未验证）。
- 输入准备：

```kotlin
import java.security.KeyPairGenerator
import java.nio.charset.StandardCharsets

val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(1024) }.generateKeyPair()
val publicKey = keyPair.public.encoded
val privateKey = keyPair.private.encoded
val transformation = "RSA/ECB/PKCS1Padding"
val plaintext = "DuskMVX RSA example".toByteArray(StandardCharsets.UTF_8)
```

- 调用：`EncryptUtils.encryptRSA2HexString(plaintext, publicKey, 1024, transformation)`。
- 参数：data：明文原始字节；publicKey：X.509 编码公钥；keySize：密钥位数（1024、2048 等）；公开实现加密和解密都用 maxLen=keySize/8 分块，加密且 transformation 以小写 pkcs1padding 结尾时 maxLen 再减 11；transformation：JCE 转换名，本示例为 RSA/ECB/PKCS1Padding。 返回大写十六进制文本。
- 预期：同一 1024 位密钥对与明文下返回非空十六进制文本；按十六进制解码后用 JCE 私钥解密还原 DuskMVX RSA example。填充随机，文本不固定。以上为单块 1024 位场景（历史测试已展示）；多块分块为公开源码静态支持，本轮未执行。
- 边界：raw helper 对 data 为空或 key 为 null/空数组返回 null，各包装重载的最终可观察值见下方补充；密钥编码、transformation 或填充不合法时 rsaTemplate 捕获 Exception 并打印栈后返回 null；SDK 28 以下使用 BC provider，本指南的测试固定在 SDK 28，未验证低版本分支；公开源码对加密和解密都按 maxLen 分块循环：maxLen=keySize/8，加密且 transformation 以小写 pkcs1padding 结尾时再减 11，解密 maxLen 保持 keySize/8，因此静态上可处理按整块拼接的多块密文（每块 keySize/8 字节，最后可有余块）。历史测试只覆盖单块 1024 位密文，本轮未执行多块场景；不能把静态分块支持写成已运行验证，也不能说本 API 不能解密多块。keySize 必须与实际密钥一致；每次调用新建 Cipher，可并发；不依赖 DawnBridge.init。 data/key 为空时 encryptRSA 返回 null，bytes2HexString(null) 返回空字符串（不是 null）。


## 5. TimeConstants 常量

TimeConstants 只有 5 个 `const val Int` 与一个 SOURCE 保留的 `@Unit` IntDef；单位均为毫秒。完整消费者见 `examples/quick-start/app/src/test/java/com/example/duskmvx/catalog/algorithm/AlgorithmConstantsApiTest.kt#timeConstantsExpressEachUnitInMilliseconds`。

### TimeConstants.DAY

- 用途：天单位常量，值为 86400000；用于按固定 24 小时换算天偏移。
- 依赖/初始化：依赖：无；const val 编译期内联。
- 调用：`TimeConstants.DAY`。
- 参数：参数：无；const val Int，编译期内联到调用方。
- 预期：读取 TimeConstants.DAY 得到 86400000（Int）；该常量是毫秒时长，与时区无关。
- 边界：const 编译期内联，运行期没有 getter 副作用；@TimeConstants.Unit 是 SOURCE 保留的 IntDef，仅编译期提示，运行期不校验；无初始化、线程或生命周期约束。

### TimeConstants.HOUR

- 用途：小时单位常量，值为 3600000；用于把小时偏移换算成毫秒。
- 依赖/初始化：依赖：无；const val 编译期内联。
- 调用：`TimeConstants.HOUR`。
- 参数：参数：无；const val Int，编译期内联到调用方。
- 预期：读取 TimeConstants.HOUR 得到 3600000（Int）；该常量是毫秒时长，与时区无关。
- 边界：const 编译期内联，运行期没有 getter 副作用；@TimeConstants.Unit 是 SOURCE 保留的 IntDef，仅编译期提示，运行期不校验；无初始化、线程或生命周期约束。

### TimeConstants.MIN

- 用途：分钟单位常量，值为 60000；用于把分钟偏移换算成毫秒。
- 依赖/初始化：依赖：无；const val 编译期内联。
- 调用：`TimeConstants.MIN`。
- 参数：参数：无；const val Int，编译期内联到调用方。
- 预期：读取 TimeConstants.MIN 得到 60000（Int）；该常量是毫秒时长，与时区无关。
- 边界：const 编译期内联，运行期没有 getter 副作用；@TimeConstants.Unit 是 SOURCE 保留的 IntDef，仅编译期提示，运行期不校验；无初始化、线程或生命周期约束。

### TimeConstants.MSEC

- 用途：毫秒单位常量，值为 1；作为 TimeUtils 各 unit 参数的最小基准单位。
- 依赖/初始化：依赖：无；const val 编译期内联。
- 调用：`TimeConstants.MSEC`。
- 参数：参数：无；const val Int，编译期内联到调用方。
- 预期：读取 TimeConstants.MSEC 得到 1（Int）；该常量是毫秒时长，与时区无关。
- 边界：const 编译期内联，运行期没有 getter 副作用；@TimeConstants.Unit 是 SOURCE 保留的 IntDef，仅编译期提示，运行期不校验；无初始化、线程或生命周期约束。

### TimeConstants.SEC

- 用途：秒单位常量，值为 1000；作为 TimeUtils 各 unit 参数时表示 1 秒等于 1000 毫秒。
- 依赖/初始化：依赖：无；const val 编译期内联。
- 调用：`TimeConstants.SEC`。
- 参数：参数：无；const val Int，编译期内联到调用方。
- 预期：读取 TimeConstants.SEC 得到 1000（Int）；该常量是毫秒时长，与时区无关。
- 边界：const 编译期内联，运行期没有 getter 副作用；@TimeConstants.Unit 是 SOURCE 保留的 IntDef，仅编译期提示，运行期不校验；无初始化、线程或生命周期约束。


## 6. TimeUtils 格式化与解析

本章的默认模式是 `yyyy-MM-dd HH:mm:ss`，每次通过 `getSafeDateFormat` 新建 `SimpleDateFormat`；公开 0.0.32 把 ThreadLocal 中的 Map 用 `toMutableMap()` 复制后写入副本、未写回，因此缓存不生效。`getSafeDateFormat` 返回的实例可被修改，但修改只影响该实例，不会改变后续调用新建的默认 formatter。`string2Millis` 解析失败返回 -1、null 返回 0；`string2Date` 失败返回 null。跨时区固定断言一律显式使用 UTC formatter。完整消费者见 `examples/quick-start/app/src/test/java/com/example/duskmvx/catalog/algorithm/AlgorithmApiTest.kt`、`examples/quick-start/app/src/test/java/com/example/duskmvx/catalog/algorithm/TimeThrowableAlgorithmApiTest.kt`、`examples/quick-start/app/src/test/java/com/example/duskmvx/catalog/algorithm/TimeZipAlgorithmApiTest.kt`。

### TimeUtils.date2String(Date?, String)

- 用途：按 pattern 创建 SimpleDateFormat 并把 Date 格式化为文本；date 为 null 时改用当前时刻。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import com.lzq.dawn.util.time.TimeUtils
import java.util.Date
```

- 调用：`TimeUtils.date2String(Date(0), "yyyy-MM-dd")`。
- 参数：date：待格式化日期，null 表示 now；pattern：SimpleDateFormat 模式（如 yyyy-MM-dd），不能为 null。
- 预期：date2String(Date(0), "yyyy-MM-dd") 在默认时区 UTC+8（构建机）或 UTC 下返回 1970-01-01；默认时区为 UTC-5 时返回 1969-12-31。跨时区固定断言前显式创建并设置 UTC formatter，或先 TimeZone.setDefault(UTC)。
- 边界：date=null 时格式化为 new Date()，不是空字符串；pattern 非法抛 IllegalArgumentException；公开 0.0.32 每次按 pattern 新建 formatter，修改返回实例的 timeZone/lenient 只影响该实例，不会污染后续调用；不同线程隔离。

### TimeUtils.date2String(Date?, DateFormat)

- 用途：用调用方提供的 DateFormat 格式化 Date；时区、Locale 与 lenient 完全由该 formatter 决定。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

val utc = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("UTC")
}
```

- 调用：`TimeUtils.date2String(Date(0), utc)`。
- 参数：date：待格式化日期，null 表示 now；format：调用方 formatter，不能为 null，且不要跨线程共享。
- 预期：UTC formatter（yyyy-MM-dd HH:mm:ss、Locale.US）格式化 Date(0) 返回 1970-01-01 00:00:00；date=null 返回当前时刻文本，无法给出固定值。
- 边界：format 为 null（Java 侧可传）抛 NPE；date=null 用当前时间；DateFormat 非线程安全，并发调用由调用方负责；无缓存副作用。

### TimeUtils.getSafeDateFormat(String)

- 用途：按 pattern 创建 SimpleDateFormat 并返回；公开 0.0.32 的 ThreadLocal 缓存实际不生效，每次调用都是新实例。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import com.lzq.dawn.util.time.TimeUtils
import java.util.Date
import java.util.TimeZone
```

- 调用：

```kotlin
val format = TimeUtils.getSafeDateFormat("yyyy-MM-dd HH:mm:ss")
format.timeZone = TimeZone.getTimeZone("UTC")
format.format(Date(0))
```

- 参数：pattern：日期模式字符串；null 抛 NPE，非法模式抛 IllegalArgumentException。
- 预期：同线程连续两次 getSafeDateFormat("yyyy-MM-dd HH:mm:ss") 返回不同实例；把第一次实例 timeZone 设为 UTC 后，该实例 format(Date(0)) 返回 1970-01-01 00:00:00、parse 同一文本返回 Date(0)；第二次调用仍使用 JVM 默认时区。
- 边界：返回实例可变，修改 timeZone/lenient 只影响该实例；由于公开 0.0.32 把 ThreadLocal 中的 Map 用 toMutableMap() 复制后写入副本、未写回，后续同 pattern 调用不会复用该实例，也不会继承修改；不同线程各自新建；pattern 非法抛 IllegalArgumentException；null 抛 NPE；无 DawnBridge 依赖。

### TimeUtils.millis2String(Long, String)

- 用途：按 pattern 创建 SimpleDateFormat 并格式化毫秒时间戳；millis 可为负，表示 1970 年前。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 调用：`TimeUtils.millis2String(0L, "yyyy-MM-dd")`。
- 参数：millis：Unix 毫秒；pattern：SimpleDateFormat 模式，不能为 null。
- 预期：millis2String(0L, "yyyy-MM-dd") 在默认时区 UTC+8/UTC 下返回 1970-01-01；默认时区 UTC-5 下返回 1969-12-31。
- 边界：公开 0.0.32 每次按 pattern 新建 formatter，修改返回实例的 timeZone/lenient 只影响该实例，不会影响后续调用；不同线程隔离；pattern 非法抛 IllegalArgumentException；无 DawnBridge 依赖。

### TimeUtils.millis2String(Long, DateFormat)

- 用途：用调用方提供的 DateFormat 格式化毫秒时间戳；输出时区完全由 formatter 决定。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

val utc = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("UTC")
}
```

- 调用：`TimeUtils.millis2String(0L, utc)`。
- 参数：millis：Unix 毫秒；format：调用方 formatter，不能为 null，且不要跨线程共享。
- 预期：UTC formatter（yyyy-MM-dd HH:mm:ss）格式化 0L 返回 1970-01-01 00:00:00。
- 边界：format 为 null 抛 NPE；DateFormat 非线程安全；formatter 的 lenient 不影响格式化输出；无缓存副作用。

### TimeUtils.string2Date(String?, DateFormat)

- 用途：用给定 DateFormat 把文本解析为 Date；解析失败返回 null。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

val utc = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("UTC")
}
```

- 调用：`TimeUtils.string2Date("1970-01-01 00:00:00", utc)`。
- 参数：time：待解析文本，null 会按空字符串解析并失败；format：调用方 formatter。
- 预期：UTC formatter 解析 1970-01-01 00:00:00 返回 Date(0)；解析 bad-date 返回 null。
- 边界：ParseException 打印栈后返回 null；null 走同一异常分支；lenient 解析会归一化越界日期；返回新 Date，不共享内部状态。

### TimeUtils.string2Millis(String?, DateFormat)

- 用途：用给定 DateFormat 把文本解析为毫秒；失败返回 -1，便于与合法的 0 毫秒区分。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

val utc = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("UTC")
}
```

- 调用：`TimeUtils.string2Millis("1970-01-01 00:00:00", utc)`。
- 参数：time：待解析文本，null 返回 0；format：调用方 formatter，其 timeZone 必须与文本一致。
- 预期：UTC formatter 解析 1970-01-01 00:00:00 返回 0；解析 bad-date 返回 -1。
- 边界：ParseException 打印栈并返回 -1；null 直接返回 0（不打印）；DateFormat 默认 lenient=true，2023-02-29 这类越界日期会被滚动而不是报错；formatter 非线程安全。


## 7. TimeUtils 时间差与可读跨度

时间差按 unit 做整数除法，向零截断；`@TimeConstants.Unit` 只在编译期提示，运行期传 0 会除零。`getFitTimeSpan`/`millis2FitTimeSpan` 只输出非零单位，precision 决定最多输出几级；零值输出 `0+对应单位`，负值加 `-` 前缀。完整消费者见 `examples/quick-start/app/src/test/java/com/example/duskmvx/catalog/algorithm/AlgorithmApiTest.kt#timeUtilityOverloadsBindStringDateAndMillisecondInputsConsistently` 与 `examples/quick-start/app/src/test/java/com/example/duskmvx/catalog/algorithm/TimeZipAlgorithmApiTest.kt`。

### TimeUtils.getFitTimeSpan(String?, String?, Int)

- 用途：按默认模式解析两个文本，把差值格式化为最多 precision 级中文可读跨度，只输出非零单位。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 调用：`TimeUtils.getFitTimeSpan("1970-01-01 01:01:01", "1970-01-01 00:00:00", 3)`。
- 参数：time1/time2：默认模式文本；precision：0 返回 null，1 只到天，2 到小时，3 到分钟，4 到秒，>=5 到毫秒。
- 预期：默认时区 UTC、time1=1970-01-01 01:01:01、time2=1970-01-01 00:00:00、precision=3 返回 1小时1分钟。
- 边界：零差值返回 0+第 precision 级单位（如 0分钟）；负数加 - 前缀；precision<=0 返回 null，>5 截为 5；解析失败 -1 会污染结果。

### TimeUtils.getFitTimeSpan(String?, String?, DateFormat, Int)

- 用途：用显式 formatter 解析两个文本并输出中文可读跨度，时区由 formatter 决定。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

val utc = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("UTC")
}
```

- 调用：`TimeUtils.getFitTimeSpan("1970-01-01 01:01:01", "1970-01-01 00:00:00", utc, 3)`。
- 参数：time1/time2：文本；format：调用方 formatter；precision：输出级数。
- 预期：UTC formatter、time1=1970-01-01 01:01:01、time2=1970-01-01 00:00:00、precision=3 返回 1小时1分钟。
- 边界：解析失败 -1 污染；format null 抛 NPE；precision<=0 返回 null；>5 截为 5；只输出非零单位。

### TimeUtils.getFitTimeSpan(Date, Date, Int)

- 用途：直接对两个 Date 的毫秒差输出最多 precision 级中文跨度。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import java.util.Date
```

- 调用：`TimeUtils.getFitTimeSpan(Date(3_661_000L), Date(0L), 3)`。
- 参数：date1/date2：非空 Date；precision：输出级数。
- 预期：getFitTimeSpan(Date(3_661_000L), Date(0L), 3) 返回 1小时1分钟。纯时长，与时区无关。
- 边界：precision<=0 返回 null；>5 截为 5；零差值返回 0+对应单位；负差值加 - 前缀。

### TimeUtils.getTimeSpan(Long, Long, Int)

- 用途：计算两个毫秒时间戳之差，并按 unit 做整数除法（向零截断）。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import com.lzq.dawn.util.time.TimeConstants
import com.lzq.dawn.util.time.TimeUtils
```

- 调用：`TimeUtils.getTimeSpan(3_661_000L, 0L, TimeConstants.SEC)`。
- 参数：millis1/millis2：Unix 毫秒；unit：TimeConstants.MSEC/SEC/MIN/HOUR/DAY。
- 预期：getTimeSpan(3_661_000L, 0L, 1_000) 返回 3_661；getTimeSpan(0L, 1_000L, 1_000) 返回 -1；1_500/1_000 返回 1。纯毫秒差，与时区无关。
- 边界：unit=0 抛 ArithmeticException；负数向零截断；timeSpan 差值可能 Long 溢出；@IntDef 仅编译期提示。

### TimeUtils.getTimeSpan(String?, String?, Int)

- 用途：按默认模式 yyyy-MM-dd HH:mm:ss 与默认时区解析两个文本，返回 time1-time2 的 unit 数。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 调用：`TimeUtils.getTimeSpan("1970-01-01 01:01:01", "1970-01-01 00:00:00", TimeConstants.SEC)`。
- 参数：time1/time2：默认模式文本；unit：时间单位常量。
- 预期：默认时区 UTC、time1=1970-01-01 01:01:01、time2=1970-01-01 00:00:00 时，unit=SEC 返回 3_661，unit=MSEC 返回 3_661_000。
- 边界：解析失败时 string2Millis 返回 -1，差值会被污染；null 解析为 0；unit=0 抛 ArithmeticException；默认 formatter 每次新建但受 JVM 默认时区影响。

### TimeUtils.getTimeSpan(String?, String?, DateFormat, Int)

- 用途：用显式 formatter 解析两个文本并求差，时区由 formatter 决定，避免默认时区漂移。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

val utc = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("UTC")
}
```

- 调用：`TimeUtils.getTimeSpan("1970-01-01 01:01:01", "1970-01-01 00:00:00", utc, TimeConstants.SEC)`。
- 参数：time1/time2：文本；format：调用方 formatter；unit：时间单位常量。
- 预期：UTC formatter、time1=1970-01-01 01:01:01、time2=1970-01-01 00:00:00 时，unit=SEC 返回 3_661。
- 边界：解析失败 -1 污染差值；format 为 null 抛 NPE；formatter 非线程安全；unit=0 抛 ArithmeticException。

### TimeUtils.getTimeSpan(Date, Date, Int)

- 用途：直接计算两个 Date 的毫秒差并按 unit 截断取整。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import java.util.Date
```

- 调用：`TimeUtils.getTimeSpan(Date(3_661_000L), Date(0L), TimeConstants.SEC)`。
- 参数：date1/date2：非空 Date；unit：时间单位常量。
- 预期：getTimeSpan(Date(3_661_000L), Date(0L), TimeConstants.SEC) 返回 3_661。纯毫秒差，与时区无关。
- 边界：Date 参数为非空 Kotlin 类型；unit=0 抛 ArithmeticException；负差值向零截断。

### TimeUtils.millis2FitTimeSpan(Long, Int)

- 用途：把毫秒差直接格式化为最多 5 级的中文可读跨度，只输出非零单位。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 调用：`TimeUtils.millis2FitTimeSpan(3_661_000L, 3)`。
- 参数：milli：毫秒差，可为负；precisionInt：0 返回 null，1 只到天，2 到小时，3 到分钟，4 到秒，>=5 到毫秒。
- 预期：millis2FitTimeSpan(3_661_000L, 3) 返回 1小时1分钟；millis2FitTimeSpan(0L, 3) 返回 0分钟；millis2FitTimeSpan(-1_000L, 4) 返回 -1秒；millis2FitTimeSpan(1_000L, 0) 返回 null。纯时长，与时区无关。
- 边界：precision<=0 返回 null，>5 截为 5；零值返回 0+第 precision 级单位；负值加 - 前缀后取绝对值；Long.MIN_VALUE 取负仍为负，输出可能异常；纯计算，无初始化。


## 8. TimeUtils 偏移计算

偏移计算全部是 `基准 + timeSpan * unit`，不做时区换算；溢出为 Long 回绕。完整消费者见 `examples/quick-start/app/src/test/java/com/example/duskmvx/catalog/algorithm/AlgorithmApiTest.kt#timeUtilityOverloadsBindStringDateAndMillisecondInputsConsistently`。

### TimeUtils.getDate(Long, Long, Int)

- 用途：基准毫秒加 timeSpan*unit 后转成 Date。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 调用：`TimeUtils.getDate(0L, 3_661L, TimeConstants.SEC)`。
- 参数：millis：基准毫秒；timeSpan：偏移量；unit：时间单位常量。
- 预期：getDate(0L, 3_661L, TimeConstants.SEC) 返回 Date(3_661_000)；getDate(0L, 1L, TimeConstants.SEC) 返回 Date(1_000)。结果是 Unix 毫秒对应的 Date，与时区无关。
- 边界：timeSpan*unit 可能 Long 溢出；unit=0 返回 Date(millis)；无时区参与。

### TimeUtils.getDate(String?, Long, Int)

- 用途：按默认模式与默认时区解析文本，加偏移后返回 Date。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 调用：`TimeUtils.getDate("1970-01-01 00:00:00", 1L, TimeConstants.SEC)`。
- 参数：time：默认模式文本；timeSpan：偏移量；unit：时间单位常量。
- 预期：默认时区 UTC、输入 1970-01-01 00:00:00、偏移 1 SEC 返回 Date(1_000)。
- 边界：null 解析为 0；解析失败 -1 污染；默认 formatter 每次新建但受 JVM 默认时区影响；溢出。

### TimeUtils.getDate(String?, DateFormat, Long, Int)

- 用途：用显式 formatter 解析文本，加偏移后返回 Date。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

val utc = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("UTC")
}
```

- 调用：`TimeUtils.getDate("1970-01-01 00:00:00", utc, 3_661L, TimeConstants.SEC)`。
- 参数：time：文本；format：调用方 formatter；timeSpan：偏移量；unit：时间单位常量。
- 预期：UTC formatter、输入 1970-01-01 00:00:00、偏移 3_661 SEC 返回 Date(3_661_000)。
- 边界：解析失败 -1 污染；format null 抛 NPE；formatter 非线程安全；溢出。

### TimeUtils.getDate(Date, Long, Int)

- 用途：以 Date 为基准加偏移，返回新的 Date。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import java.util.Date
```

- 调用：`TimeUtils.getDate(Date(0L), 1L, TimeConstants.SEC)`。
- 参数：date：非空 Date；timeSpan：偏移量；unit：时间单位常量。
- 预期：getDate(Date(0L), 1L, TimeConstants.SEC) 返回 Date(1_000)。结果是 Unix 毫秒对应的 Date，与时区无关。
- 边界：Date 非空；溢出；unit=0 返回相同毫秒的新 Date。

### TimeUtils.getMillis(Long, Long, Int)

- 用途：基准毫秒加 timeSpan*unit，返回新的毫秒时间戳。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 调用：`TimeUtils.getMillis(0L, 60L, TimeConstants.SEC)`。
- 参数：millis：基准毫秒；timeSpan：偏移量；unit：时间单位常量。
- 预期：getMillis(0L, 60L, TimeConstants.SEC) 返回 60_000。结果是纯毫秒加法，与时区无关。
- 边界：timeSpan*unit 可能 Long 溢出；unit=0 时偏移为 0；@IntDef 仅编译期提示。

### TimeUtils.getMillis(String?, Long, Int)

- 用途：按默认模式与默认时区解析文本，再加 timeSpan*unit 得到毫秒。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 调用：`TimeUtils.getMillis("1970-01-01 00:00:00", 1L, TimeConstants.SEC)`。
- 参数：time：默认模式文本；timeSpan：偏移量；unit：时间单位常量。
- 预期：默认时区 UTC、输入 1970-01-01 00:00:00、偏移 1 SEC 返回 1_000。
- 边界：null 解析为 0；解析失败返回 -1，结果会比基准少 1 毫秒；默认 formatter 每次新建但受 JVM 默认时区影响；溢出。

### TimeUtils.getMillis(String?, DateFormat, Long, Int)

- 用途：用显式 formatter 解析文本后加偏移，时区由 formatter 决定。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

val utc = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("UTC")
}
```

- 调用：`TimeUtils.getMillis("1970-01-01 00:00:00", utc, 3_661L, TimeConstants.SEC)`。
- 参数：time：文本；format：调用方 formatter；timeSpan：偏移量；unit：时间单位常量。
- 预期：UTC formatter、输入 1970-01-01 00:00:00、偏移 3_661 SEC 返回 3_661_000。
- 边界：解析失败 -1 污染；format null 抛 NPE；formatter 非线程安全；溢出。

### TimeUtils.getMillis(Date, Long, Int)

- 用途：以 Date 的毫秒值为基准加 timeSpan*unit。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import java.util.Date
```

- 调用：`TimeUtils.getMillis(Date(0L), 1L, TimeConstants.SEC)`。
- 参数：date：非空 Date；timeSpan：偏移量；unit：时间单位常量。
- 预期：getMillis(Date(0L), 1L, TimeConstants.SEC) 返回 1_000。结果是纯毫秒加法，与时区无关。
- 边界：Date 非空；溢出；unit=0 返回原毫秒。

### TimeUtils.getMillisByNow(Long, Int)

- 用途：以当前毫秒为基准加 timeSpan*unit，得到相对现在的时间戳。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 调用：`TimeUtils.getMillisByNow(125L, TimeConstants.MSEC)`。
- 参数：timeSpan：偏移量；unit：时间单位常量。
- 预期：getMillisByNow(125L, TimeConstants.MSEC) 的返回值落在 [调用前+125, 调用后+125]；getMillisByNow(1L, TimeConstants.SEC) 落在 [调用前+1000, 调用后+1000]（历史测试断言）。结果是与时区无关的 Unix 毫秒。
- 边界：受系统时钟调整影响，不是单调时钟；timeSpan*unit 可能溢出；unit=0 返回当前毫秒。

### TimeUtils.getString(Long, DateFormat, Long, Int)

- 用途：毫秒加 timeSpan*unit 后按给定 formatter 格式化。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

val utc = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("UTC")
}
```

- 调用：`TimeUtils.getString(0L, utc, 1L, TimeConstants.SEC)`。
- 参数：millis：基准毫秒；format：调用方 formatter；timeSpan：偏移量；unit：时间单位常量。
- 预期：getString(0L, utc, 1L, TimeConstants.SEC) 返回 1970-01-01 00:00:01。
- 边界：format null 抛 NPE；溢出；formatter 非线程安全。

### TimeUtils.getString(String?, Long, Int)

- 用途：按默认模式解析文本、加偏移后，再按默认模式输出。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 调用：`TimeUtils.getString("1970-01-01 00:00:00", 1L, TimeConstants.SEC)`。
- 参数：time：默认模式文本；timeSpan：偏移量；unit：时间单位常量。
- 预期：默认时区 UTC、输入 1970-01-01 00:00:00、偏移 1 SEC 返回 1970-01-01 00:00:01。
- 边界：解析失败 -1 污染；null 解析为 0；默认 formatter 每次新建但受 JVM 默认时区影响；溢出。

### TimeUtils.getString(String?, DateFormat, Long, Int)

- 用途：用显式 formatter 解析文本、加偏移后，再用同一 formatter 输出。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

val utc = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("UTC")
}
```

- 调用：`TimeUtils.getString("1970-01-01 00:00:00", utc, 3_661L, TimeConstants.SEC)`。
- 参数：time：文本；format：调用方 formatter；timeSpan：偏移量；unit：时间单位常量。
- 预期：UTC formatter、输入 1970-01-01 00:00:00、偏移 3_661 SEC 返回 1970-01-01 01:01:01。
- 边界：解析失败 -1 污染；format null 抛 NPE；formatter 非线程安全；溢出。

### TimeUtils.getString(Date, DateFormat, Long, Int)

- 用途：以 Date 为基准加偏移，再用给定 formatter 输出。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.Date

val utc = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("UTC")
}
```

- 调用：`TimeUtils.getString(Date(0L), utc, 3_661L, TimeConstants.SEC)`。
- 参数：date：非空 Date；format：调用方 formatter；timeSpan：偏移量；unit：时间单位常量。
- 预期：UTC formatter、Date(0)、偏移 3_661 SEC 返回 1970-01-01 01:01:01。
- 边界：Date 非空；format null 抛 NPE；溢出；formatter 非线程安全。


## 9. TimeUtils 当前时间与网络时间

`nowMills`/`nowDate` 读取系统时钟；`isUsingNetworkProvidedTime` 依赖 Android `Settings.Global.AUTO_TIME`，必须先 `DawnBridge.init(Application)`。完整消费者见 `examples/quick-start/app/src/test/java/com/example/duskmvx/catalog/algorithm/AlgorithmApiTest.kt` 与 `examples/quick-start/app/src/test/java/com/example/duskmvx/catalog/algorithm/TimeZipAlgorithmApiTest.kt#networkTimePropertyTracksGlobalSettingAndRestoresItsPreviousValue`。

### TimeUtils.isUsingNetworkProvidedTime

- 用途：读取 Settings.Global.AUTO_TIME，判断设备是否启用网络提供时间；用于时间校验或防篡改场景。
- 依赖/初始化：依赖：DawnBridge.init(Application) + Android Settings.Global；需 Robolectric 或真机。
- 输入准备：

```kotlin
import com.lzq.dawn.DawnBridge
import com.lzq.dawn.util.time.TimeUtils
```

- 调用：

```kotlin
DawnBridge.init(applicationContext)
val usingNetworkTime = TimeUtils.isUsingNetworkProvidedTime
```

- 参数：参数：无；只读 property。
- 预期：AUTO_TIME=0 时返回 false，AUTO_TIME=1 时返回 true（历史测试在 Robolectric 中修改并恢复该设置）。
- 边界：必须先用 DawnBridge.init(Application) 初始化，否则 DawnBridge.app 的 mApp!! 抛 NPE；读取需要 Android ContentResolver（Robolectric 或真机）；返回即时快照，不是时间同步 API；未捕获 Settings 读取异常。

### TimeUtils.nowDate

- 用途：返回当前时刻的 Date 对象。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import com.lzq.dawn.util.time.TimeUtils
```

- 调用：

```kotlin
val before = System.currentTimeMillis()
val nowDate = TimeUtils.nowDate
val after = System.currentTimeMillis()
assertTrue(nowDate.time in before..after)
```

- 参数：参数：无；只读 property。
- 预期：TimeUtils.nowDate.time 落在读取前后 System.currentTimeMillis() 之间。Date 表示绝对时刻，与时区无关。
- 边界：受系统时钟调整影响；每次访问创建新 Date；无初始化；线程安全。

### TimeUtils.nowMills

- 用途：返回当前时间的 Unix 毫秒，等价于 System.currentTimeMillis()。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import com.lzq.dawn.util.time.TimeUtils
```

- 调用：

```kotlin
val before = System.currentTimeMillis()
val now = TimeUtils.nowMills
val after = System.currentTimeMillis()
assertTrue(now in before..after)
```

- 参数：参数：无；只读 property。
- 预期：两次读取之间满足 nowMills 在 [读取前System.currentTimeMillis(), 读取后System.currentTimeMillis()]。Unix 毫秒是绝对时刻，与时区无关。
- 边界：受系统时钟/NTP/用户改时影响，不是单调时钟；无初始化；线程安全。


## 10. TimeUtils 今天/闰年/星期/日历/生肖/星座

本章的 `Date`/文本重载在解析失败或传 null 时会回退到当前时间或空字符串，而不是抛异常；默认时区参与年份、日期和星期归属。特别注意：`String + DateFormat` 重载的解析层由传入 formatter 决定，但后续 `Calendar.getInstance()` 提取年份/月日/字段仍用 JVM 默认时区；固定预期必须同时限定默认时区，临时改 `TimeZone.setDefault` 要在 finally 恢复原值。完整消费者见 `examples/quick-start/app/src/test/java/com/example/duskmvx/catalog/algorithm/AlgorithmApiTest.kt`、`examples/quick-start/app/src/test/java/com/example/duskmvx/catalog/algorithm/TimeThrowableAlgorithmApiTest.kt`、`examples/quick-start/app/src/test/java/com/example/duskmvx/catalog/algorithm/TimeZipAlgorithmApiTest.kt`。

### TimeUtils.getChineseWeek(String?)

- 用途：按默认模式与默认时区解析文本，再用 Locale.CHINA 的 E 模式返回中文短星期。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 调用：`TimeUtils.getChineseWeek("2000-02-29 12:34:56")`。
- 参数：time：yyyy-MM-dd HH:mm:ss 文本。
- 预期：默认时区 UTC+8、输入 2000-02-29 12:34:56 返回 周二（历史测试精确断言）；1970-01-01 12:00 UTC 在 UTC+8 下历史测试只断言包含“四”。
- 边界：解析失败或 null → null Date → 返回空字符串；星期文案依赖 Locale/ICU 提供者，跨端固定文案应自行映射；默认时区影响日期归属。

### TimeUtils.getChineseZodiac(Int)

- 用途：按年份整数取十二生肖，映射为 CHINESE_ZODIAC[year % 12]。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 调用：`TimeUtils.getChineseZodiac(2028)`。
- 参数：year：公历年，如 2028；不校验范围。
- 预期：2028 返回 猴（2028%12=0）；2000 返回 龙（2000%12=8）；2024 返回 龙。
- 边界：负数年份取模为负，会抛 ArrayIndexOutOfBoundsException；无初始化/线程状态。

### TimeUtils.getChineseZodiac(Long)

- 用途：按毫秒时间戳在默认时区取年份，再映射十二生肖。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 调用：`TimeUtils.getChineseZodiac(1_830_340_800_000L)`。
- 参数：millis：Unix 毫秒，可为负。
- 预期：getChineseZodiac(1_830_340_800_000L)（2028-01-01 12:00 UTC）在默认时区 UTC+8 或 UTC 下返回 猴。
- 边界：年份归属由默认时区决定；极端负毫秒按 Calendar 年份映射；无初始化。

### TimeUtils.getChineseZodiac(String?)

- 用途：按默认模式与默认时区解析文本，取年份后映射十二生肖。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 调用：`TimeUtils.getChineseZodiac("2000-02-29 12:34:56")`。
- 参数：time：yyyy-MM-dd HH:mm:ss 文本。
- 预期：默认时区 UTC+8/UTC、输入 2000-02-29 12:34:56 返回 龙。
- 边界：解析失败或 null → string2Date null → 使用当前年份，不抛异常；默认时区影响年份归属。

### TimeUtils.getChineseZodiac(String?, DateFormat)

- 用途：用显式 formatter 解析文本，再在默认时区提取年份并映射十二生肖；解析层由 formatter 决定，提取层由默认时区决定。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

val yearFormat = SimpleDateFormat("yyyy", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
val utc = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
```

- 调用：

```kotlin
TimeUtils.getChineseZodiac("2028", yearFormat)
TimeUtils.getChineseZodiac("2000-02-29 12:34:56", utc)
```

- 参数：time：文本；format：调用方 formatter。
- 预期：解析层由传入 formatter 决定：UTC year formatter 把 2028 解析为 2028-01-01T00:00Z；随后 getChineseZodiac(Date) 用 Calendar.getInstance() 的默认时区取年份。默认时区 UTC+8 或 UTC 时该瞬间仍在 2028 年，返回 猴；默认时区 UTC-12 时同一瞬间是 2027-12-31，返回 羊（2027%12=11）。改用 yyyy-MM-dd HH:mm:ss 的 UTC formatter 解析 2000-02-29 12:34:56 后，在 UTC+8/UTC/UTC-12 都落在 2000 年，返回 龙。示例若临时改 TimeZone.setDefault，必须在 finally 恢复原值。
- 边界：解析失败 → null Date → 当前年份；format null 抛 NPE；formatter 非线程安全。

### TimeUtils.getChineseZodiac(Date?)

- 用途：按 Date 在默认时区取年份并映射十二生肖；null 表示当前时间。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import java.util.Date
```

- 调用：`TimeUtils.getChineseZodiac(Date(1_830_340_800_000L))`。
- 参数：date：日期，null 表示 now。
- 预期：getChineseZodiac(Date(1_830_340_800_000L)) 在默认时区 UTC+8/UTC 下返回 猴；Date(951_827_696_000L)（2000-02-29 12:34:56 UTC）返回 龙。
- 边界：null 使用当前年份；默认时区影响跨年边界；无初始化。

### TimeUtils.getUSWeek(String?)

- 用途：按默认模式与默认时区解析文本，再用 Locale.US 的 EEEE 返回英文星期全称。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 调用：`TimeUtils.getUSWeek("2000-02-29 12:34:56")`。
- 参数：time：yyyy-MM-dd HH:mm:ss 文本。
- 预期：默认时区 UTC+8/UTC、输入 2000-02-29 12:34:56 返回 Tuesday；1970-01-01 12:00 UTC 在 UTC+8 下返回 Thursday。
- 边界：解析失败或 null → 空字符串；默认时区参与日期归属（UTC+14 会把 1970-01-01 12:00 UTC 推到周五）；Locale.US 文案由 JDK/ICU 提供。

### TimeUtils.getUSWeek(String?, DateFormat)

- 用途：用显式 formatter 解析文本，再用 Locale.US 的 EEEE 返回英文星期全称。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

val utc = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("UTC")
}
```

- 调用：`TimeUtils.getUSWeek("2000-02-29 12:34:56", utc)`。
- 参数：time：文本；format：调用方 formatter。
- 预期：UTC formatter、输入 2000-02-29 12:34:56 返回 Tuesday。
- 边界：解析失败 → null Date → 空字符串；format null 抛 NPE；formatter 非线程安全。

### TimeUtils.getUSWeek(Date?)

- 用途：用 Locale.US 的 EEEE 格式化 Date；null 返回空字符串。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import java.util.Date
```

- 调用：`TimeUtils.getUSWeek(Date(43_200_000L))`。
- 参数：date：日期，null 返回空字符串。
- 预期：Date(43_200_000L)（1970-01-01 12:00 UTC）在默认时区 UTC+8 或 UTC 下返回 Thursday。
- 边界：null → 空字符串；星期归属由默认时区决定；Locale.US 文案由 JDK/ICU 提供。

### TimeUtils.getValueByCalendarField(Int)

- 用途：读取当前时刻在默认时区 Calendar 中的字段值。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import com.lzq.dawn.util.time.TimeUtils
import java.util.Calendar
```

- 调用：`TimeUtils.getValueByCalendarField(Calendar.YEAR)`。
- 参数：field：Calendar 字段常量，如 YEAR、MONTH（0 基）、DAY_OF_MONTH、DAY_OF_WEEK（周日=1）。
- 预期：getValueByCalendarField(Calendar.YEAR) 等于调用前后 Calendar.getInstance()（默认时区）的 YEAR；跨年瞬间需重试。
- 边界：非法字段抛 ArrayIndexOutOfBoundsException；使用默认时区与默认 Locale；无初始化/线程状态。

### TimeUtils.getValueByCalendarField(Long, Int)

- 用途：把毫秒时间戳放入默认时区的 Calendar，读取指定字段。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import java.util.Calendar
```

- 调用：`TimeUtils.getValueByCalendarField(0L, Calendar.YEAR)`。
- 参数：millis：Unix 毫秒；field：Calendar 字段常量。
- 预期：getValueByCalendarField(0L, Calendar.YEAR) 在默认时区 UTC+8 或 UTC 下返回 1970；默认时区 UTC-12 下返回 1969。
- 边界：字段非法抛 ArrayIndexOutOfBoundsException；年份/日期归属由默认时区决定；无初始化。

### TimeUtils.getValueByCalendarField(String?, DateFormat, Int)

- 用途：用显式 formatter 解析文本，再用默认时区的 Calendar 读取字段；解析层由 formatter 决定，字段提取层由默认时区决定。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.Calendar

val utc = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("UTC")
}
```

- 调用：`TimeUtils.getValueByCalendarField("1970-01-01 00:00:00", utc, Calendar.YEAR)`。
- 参数：time：文本；format：调用方 formatter；field：Calendar 字段常量。
- 预期：解析层由 UTC formatter 决定：输入 1970-01-01 00:00:00 解析为毫秒 0；字段提取层用 Calendar.getInstance() 的默认时区。默认时区 UTC+8 或 UTC 时 YEAR=1970；默认时区 UTC-12 时同一瞬间是 1969-12-31，YEAR=1969。示例若临时改 TimeZone.setDefault，必须在 finally 恢复原值。
- 边界：解析失败 → string2Date 返回 null → 回退到当前时间，不报错；format null 抛 NPE；字段非法抛 ArrayIndexOutOfBoundsException。

### TimeUtils.getValueByCalendarField(Date?, Int)

- 用途：读取 Date 在默认时区 Calendar 中的字段值；null 表示当前时间。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import java.util.Calendar
import java.util.Date
```

- 调用：`TimeUtils.getValueByCalendarField(Date(0L), Calendar.YEAR)`。
- 参数：date：日期，null 表示 now；field：Calendar 字段常量。
- 预期：getValueByCalendarField(Date(0L), Calendar.YEAR) 在默认时区 UTC+8/UTC 下返回 1970；null 时返回当前年份。
- 边界：null 回退到当前时刻；字段非法抛 ArrayIndexOutOfBoundsException；默认时区影响跨年边界。

### TimeUtils.getZodiac(Int, Int)

- 用途：按公历月和日返回中文星座名；阈值表为 ZODIAC_FLAGS。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 调用：`TimeUtils.getZodiac(1, 20)`。
- 参数：month：1..12；day：1..31；方法不校验非法日期。
- 预期：getZodiac(1, 20) 返回 水瓶座；getZodiac(2, 18) 返回 水瓶座；getZodiac(2, 19) 返回 双鱼座；getZodiac(12, 22) 返回 摩羯座。
- 边界：month 为 0 或 13 抛 ArrayIndexOutOfBoundsException；day 超出当月范围不会校验，只按阈值比较；无初始化/线程状态。

### TimeUtils.getZodiac(Long)

- 用途：按毫秒时间戳在默认时区取月/日，再返回中文星座名。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 调用：`TimeUtils.getZodiac(1_705_752_000_000L)`。
- 参数：millis：Unix 毫秒。
- 预期：getZodiac(1_705_752_000_000L)（2024-01-20 12:00 UTC）在默认时区 UTC+8 或 UTC 下返回 水瓶座。
- 边界：月/日归属由默认时区决定；极值毫秒按 Calendar 处理；无初始化。

### TimeUtils.getZodiac(String?)

- 用途：按默认模式与默认时区解析文本，取月/日后返回中文星座名。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 调用：`TimeUtils.getZodiac("2000-02-29 12:34:56")`。
- 参数：time：yyyy-MM-dd HH:mm:ss 文本。
- 预期：默认时区 UTC、输入 2000-02-29 12:34:56 返回 双鱼座。
- 边界：解析失败或 null → null Date → 使用当前日期，不抛异常；默认时区影响日期归属。

### TimeUtils.getZodiac(String?, DateFormat)

- 用途：用显式 formatter 解析文本，再在默认时区提取月/日返回中文星座名；解析层由 formatter 决定，月/日提取层由默认时区决定。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

val utc = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("UTC")
}
```

- 调用：`TimeUtils.getZodiac("2024-01-20 00:00:00", utc)`。
- 参数：time：文本；format：调用方 formatter。
- 预期：解析层由 UTC formatter 决定：2024-01-20 00:00:00 解析为 2024-01-20T00:00Z；月/日提取层用 Calendar.getInstance() 的默认时区。默认时区 UTC+8 或 UTC 时是 1 月 20 日，返回 水瓶座；默认时区 UTC-12 时同一瞬间是 1 月 19 日，返回 摩羯座。输入 2000-02-29 12:34:56 在 UTC+8/UTC/UTC-12 下均落在 2 月 29 日或 3 月 1 日，均返回 双鱼座。示例若临时改 TimeZone.setDefault，必须在 finally 恢复原值。
- 边界：解析失败 → null Date → 当前日期；format null 抛 NPE；formatter 非线程安全。

### TimeUtils.getZodiac(Date?)

- 用途：按 Date 在默认时区的月/日返回中文星座名；null 表示当前日期。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import java.util.Date
```

- 调用：`TimeUtils.getZodiac(Date(1_705_752_000_000L))`。
- 参数：date：日期，null 表示 now。
- 预期：getZodiac(Date(1_705_752_000_000L)) 在默认时区 UTC+8/UTC 下返回 水瓶座；Date(951_827_696_000L) 返回 双鱼座。
- 边界：null 使用当前日期；默认时区影响日期归属；无初始化。

### TimeUtils.isLeapYear(Int)

- 用途：按公历规则判断年份是否为闰年：能被 4 整除且不能被 100 整除，或能被 400 整除。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 调用：`TimeUtils.isLeapYear(2000)`。
- 参数：year：公历年，如 2000、1900。
- 预期：2000 返回 true；1900 返回 false；2024 返回 true；2023 返回 false。
- 边界：纯算术，无时区/初始化/线程约束；负数年份按同一公式计算。

### TimeUtils.isLeapYear(String?)

- 用途：按默认模式与默认时区解析文本，取年份后判断闰年。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 调用：`TimeUtils.isLeapYear("2000-02-29 12:34:56")`。
- 参数：time：yyyy-MM-dd HH:mm:ss 文本。
- 预期：默认时区 UTC、输入 2000-02-29 12:34:56 返回 true；输入 1900-03-01 00:00:00 返回 false。
- 边界：解析失败或 null 时 string2Date 返回 null，isLeapYear(null) 回退到当前年份，不会抛异常；默认时区影响跨年边界。

### TimeUtils.isLeapYear(String?, DateFormat)

- 用途：用显式 formatter 解析文本，再在默认时区提取年份判断闰年；解析层由 formatter 决定，提取层由默认时区决定。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

val yearFormat = SimpleDateFormat("yyyy", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
```

- 调用：`TimeUtils.isLeapYear("2000", yearFormat)`。
- 参数：time：文本；format：调用方 formatter。
- 预期：解析层由 UTC year formatter 决定：2000 解析为 2000-01-01T00:00Z；年份提取层用 Calendar.getInstance() 的默认时区。默认时区 UTC+8 或 UTC 时 YEAR=2000，返回 true；默认时区 UTC-12 时同一瞬间是 1999-12-31，返回 false。示例若临时改 TimeZone.setDefault，必须在 finally 恢复原值。
- 边界：解析失败 → null Date → 当前年份；format null 抛 NPE；formatter 非线程安全。

### TimeUtils.isLeapYear(Date?)

- 用途：按 Date 在默认时区对应的年份判断闰年；null 表示当前时间。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import java.util.Date
```

- 调用：`TimeUtils.isLeapYear(Date(946_684_800_000L))`。
- 参数：date：日期，null 表示 now。
- 预期：Date(946_684_800_000L)（2000-01-01 00:00 UTC）在默认时区 UTC+8 或 UTC 下返回 true；默认时区 UTC-5 下落到 1999 年，返回 false。
- 边界：null 使用当前年份；年份归属由默认时区决定；无初始化。

### TimeUtils.isToday(String?, DateFormat)

- 用途：判断文本时刻是否落在默认时区的今天区间 [今天00:00, 明天00:00)。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import com.lzq.dawn.util.time.TimeUtils

val utc = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("UTC")
}
```

- 调用：`TimeUtils.isToday(TimeUtils.date2String(TimeUtils.nowDate, utc), utc)`。
- 参数：time：文本；format：调用方 formatter。
- 预期：用 UTC formatter 格式化 TimeUtils.nowDate 后回传，返回 true；Date(0) 对应 1970-01-01，返回 false。
- 边界：解析失败 -1 或 null→0 均返回 false；窗口按默认时区且固定 DAY=86_400_000，DST 的 23/25 小时日边界会偏一小时；format null 抛 NPE。

### TimeUtils.isToday(Date)

- 用途：判断 Date 是否落在默认时区的今天区间。
- 依赖/初始化：依赖：java.text/java.util；无需 DawnBridge.init。
- 输入准备：

```kotlin
import com.lzq.dawn.util.time.TimeUtils
import java.util.Date
```

- 调用：`TimeUtils.isToday(TimeUtils.nowDate)`。
- 参数：date：非空 Date。
- 预期：TimeUtils.isToday(TimeUtils.nowDate) 返回 true；TimeUtils.isToday(Date(0L)) 返回 false。
- 边界：窗口按默认时区与固定 86_400_000 毫秒计算，DST 日边界可能偏差一小时；Date 非空。


## 11. TimeUtils.TimeThreadLocal

`TimeThreadLocal` 是 `TimeUtils` 内公开的可实例化嵌套类，与内部私有缓存不是同一实例；`get()` 的初始值是空可变 Map。完整消费者见 `examples/quick-start/app/src/test/java/com/example/duskmvx/catalog/algorithm/TimeZipAlgorithmApiTest.kt#safeDateFormatAndThreadLocalExposeExpectedFormattingBehavior`。

### TimeUtils.TimeThreadLocal()

- 用途：可实例化的 ThreadLocal<Map<String, SimpleDateFormat>>；initialValue 返回空的可变 Map，供调用方自行缓存 formatter。
- 依赖/初始化：依赖：java.lang.ThreadLocal；无需 Android 初始化。
- 输入准备：

```kotlin
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import com.lzq.dawn.util.time.TimeUtils

val utc = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
    timeZone = TimeZone.getTimeZone("UTC")
}
```

- 调用：

```kotlin
val threadLocal = TimeUtils.TimeThreadLocal()
assertTrue(threadLocal.get().isEmpty())
val formats = mapOf("utc" to utc)
threadLocal.set(formats)
assertEquals(formats, threadLocal.get())
threadLocal.remove()
```

- 参数：参数：无；构造后当前线程的 get() 返回空可变 Map。
- 预期：new TimeUtils.TimeThreadLocal().get() 返回空 Map；set(formats) 后 get() 返回同一 Map；remove() 后再次 get() 返回新的空 Map（历史测试断言）。formatter 的时区由调用方设置，历史测试为 UTC。
- 边界：每线程独立；remove 后由 initialValue 重建；与 TimeUtils 内部私有的 SDF_THREAD_LOCAL 不是同一实例；TimeUtils 的 getSafeDateFormat 虽使用同一实现，但复制后未写回，内部缓存不生效，本类自身的 set/get/remove 行为不受影响；不托管 formatter 生命周期，调用方负责清理；无 DawnBridge 依赖。

## 12. 未验证范围

- 未在本轮执行项目构建、测试或真机验证；本文不声称运行通过。
- 未对公开 AAR 字节做二次核对，行为依据为公开源码与既有历史证据。
- 公开已知红保留：渐进消费者 62 项、快启 RC4 固定向量不匹配、UTF-8 两行输入 NPE；这些失败不因候选或本指南描述而消失。
