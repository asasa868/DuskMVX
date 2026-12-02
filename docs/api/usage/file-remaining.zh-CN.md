# 文件工具余量中文用法（候选 1.0.0）

本文只补充 `com.lzq.dawn.util.file` 下 25 个文档缺口 ID 的中文用法，内容取自当前工作树源码与仓库内真实消费者测试。本文不修改测试、不改变覆盖或晋升状态，也不把候选说成已公开发版。

候选坐标为 `io.github.asasa868:Dusk:1.0.0`（未发布）；公开稳定版 `com.github.asasa868:DuskMVX:0.0.32` 的历史结果分列。本指南只描述调用方式、预期与边界，候选验证状态以本地覆盖记录为准。

## 初始化与共同边界

- **初始化**：应用启动时调用一次 `DawnBridge.init(application)`。多数文件 API 只做 `File`/`StatFs` 操作，不读取 `DawnBridge.app`；`SDCardInfo.toString()` 与 `SDCardUtils.sDCardInfo` 会读取 `DawnBridge.app`（`DawnBridge.app` 是 `mApp!!`），未初始化时分别抛空指针。`DawnBridge.init` 第一次调用保存 `Application` 并调用 `ActivityLifecycleImpl.init` 后返回（`DawnBridge.kt:84-93`）。
- **线程**：本组 API 全部是同步阻塞 I/O 或同步系统查询，没有内部执行器，进度回调也在调用线程触发；应在后台线程调用，不要放在页面主线程。
- **异常**：`FileIOUtils` 只捕获 `IOException` 并打印栈，随后返回 `null` 或 `false`；`SecurityException`、`IllegalArgumentException`、`UnsupportedCharsetException` 等非受检异常不捕获。`FileUtils.copy/move` 的文件复制只捕获 `FileNotFoundException`。
- **字符集**：`readFile2String(File)` 的默认分支按 UTF-8 解码（候选字节码为 `String(bytes, Charsets.UTF_8)`，Kotlin 标准库的 `String(bytes)` 本身固定 UTF-8），不依赖 JVM 默认字符集；`readFile2List` 的 `InputStreamReader` 与 `writeFileFromString` 的 `FileWriter` 才使用 JVM 默认字符集。需要确定编码时用字节重载或带 `charsetName` 的重载。
- **缓冲区**：`FileIOUtils` 的默认缓冲区为 524288 字节（`FileIOUtils.kt:33`），读写实际使用全局 `sBufferSize`，可由 `setBufferSize` 改值；本组测试不修改该值。
- **权限与范围**：测试全部在应用私有目录或测试自有临时目录，不申请共享存储权限。外部存储路径有值不等于拥有读写权限，也不等于卷处于可写状态。

## FileIOUtils 读取

### FileIOUtils.readFile2BytesByStream(File)

- **用途**：把整个文件按原始字节读入内存，不做字符解码。
- **调用与参数**：`FileIOUtils.readFile2BytesByStream(file: File?)`。JVM 重载为 `(File)[B`，`listener` 固定为 `null`；带进度监听的是另一个重载。
- **固定预期**：文件内容 `alpha\nbeta\ngamma\n`（UTF-8 字节）读出后逐字节等于原字节；文件不存在时返回 `null`。
- **边界**：`file == null`、路径不存在、路径是目录（`FileInputStream` 抛 `FileNotFoundException`）都返回 `null`；`IOException` 返回 `null` 并打印栈；流在 `finally` 关闭。进度重载用 `is.available()` 作总量，普通文件之外不保证准确，总量为 0 时回调值可能出现非有限数。
- **测试与证据**：`JavaFileExtrasCatalogTest#fileIoJavaOverloadsReadAndWriteOwnedFiles`（`examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/javaextras/JavaFileExtrasCatalogTest.java:61`）断言 `assertArrayEquals("alpha\nbeta\ngamma\n".getBytes(UTF_8), FileIOUtils.INSTANCE.readFile2BytesByStream(source))`；同方法 `:67` 断言 `assertNull(FileIOUtils.INSTANCE.readFile2BytesByStream(new File(root, "missing.bin")))`。夹具为同类 `:52` 的 `DawnBridge.init` 与 `:197` 的 `newRoot()`、`:205` 的 `write()`。

### FileIOUtils.readFile2List(File)

- **用途**：按行读取整个文件，返回不含行终止符的行列表。
- **调用与参数**：`FileIOUtils.readFile2List(file: File?)`。对应 `@JvmOverloads` 的 `(file, st = 0, end = Int.MAX_VALUE, charsetName = null)`（`FileIOUtils.kt:609`），因此本重载从第 1 行读到文件尾，字符集用 JVM 默认值。
- **固定预期**：内容 `alpha\nbeta\ngamma\n` 读出 `["alpha", "beta", "gamma"]`；行号从 1 开始，末行换行不会产生额外空行。
- **边界**：`file == null`、不存在、不是普通文件或 `IOException` 返回 `null`；`st > end` 返回 `null`；`charsetName` 为 `null`/空白时用平台默认字符集，非空时用 `InputStreamReader` 指定字符集。当前重载不触发 `st > end` 分支。
- **测试与证据**：`JavaFileExtrasCatalogTest#fileIoJavaOverloadsReadAndWriteOwnedFiles`（`:62`）断言 `assertEquals(Arrays.asList("alpha", "beta", "gamma"), FileIOUtils.INSTANCE.readFile2List(source))`。公开 0.0.32 的同族正常文件尾读取曾抛空指针（`docs/api/audits/task27-historical-failures/TEST-com.example.duskmvx.catalog.io.FileIoCatalogTest.xml` 的 `readFile2ListOverload25/26/27`）；当前源码已在 `cb5b8bd` 改为 `reader.readLine() ?: break`，候选归档 `FileIoCatalogTest` 41/41 通过。历史红与候选归档分列，不互相替代。

### FileIOUtils.readFile2List(File, int)

- **用途**：从指定起始行读到文件尾。
- **调用与参数**：`FileIOUtils.readFile2List(file: File?, st: Int)`。JVM 重载 `(File;I)Ljava/util/List;` 由 `@JvmOverloads` 生成，`st` 是起始行号，`end` 取 `Int.MAX_VALUE`，字符集默认。
- **固定预期**：`readFile2List(source, 2)` 对 `alpha\nbeta\ngamma\n` 返回 `["beta", "gamma"]`。
- **边界**：起始行按 1 计数且包含；`st <= 0` 也包含第 1 行；`st` 超过总行数返回空列表；文件缺失或读失败返回 `null`。
- **测试与证据**：`JavaFileExtrasCatalogTest#fileIoJavaOverloadsReadAndWriteOwnedFiles`（`:63`）断言 `assertEquals(Arrays.asList("beta", "gamma"), FileIOUtils.INSTANCE.readFile2List(source, 2))`。`FileIoCatalogTest` 的 `readFile2ListOverload28/29/30` 覆盖路径重载的相同区间语义，但不是本条 JVM 重载。

### FileIOUtils.readFile2List(File, int, int)

- **用途**：读取闭区间 `[st, end]` 内的行。
- **调用与参数**：`FileIOUtils.readFile2List(file: File?, st: Int, end: Int)`。JVM 重载 `(File;II)Ljava/util/List;`，`st`/`end` 都是 1 基行号且两端包含，字符集默认。
- **固定预期**：`readFile2List(source, 2, 2)` 返回 `["beta"]`；`readFile2List(source, 4, 2)` 因 `st > end` 返回 `null`。
- **边界**：`end` 大于文件总行数时读到文件尾即停止；`st < 1` 从第 1 行开始；文件缺失或读失败返回 `null`；只捕获 `IOException`。
- **测试与证据**：`JavaFileExtrasCatalogTest#fileIoJavaOverloadsReadAndWriteOwnedFiles`（`:64`）断言 `assertEquals(Collections.singletonList("beta"), FileIOUtils.INSTANCE.readFile2List(source, 2, 2))`；`:65` 断言 `assertNull(FileIOUtils.INSTANCE.readFile2List(source, 4, 2))`。这是本组中唯一直接断言区间非法返回 `null` 的用例。

### FileIOUtils.readFile2String(File)

- **用途**：把整个文件默认按 UTF-8 解码成一个字符串。
- **调用与参数**：`FileIOUtils.readFile2String(file: File?)`。JVM 重载 `(File;)Ljava/lang/String;`，`charsetName` 默认为 `null`；源码 `FileIOUtils.kt:683` 还有 `(File, charsetName)` 重载，路径重载也各有对应版本，显式字符集并非只在路径重载可用。
- **固定预期**：UTF-8 内容 `alpha\nbeta\ngamma\n` 读出同值字符串；文件不存在时返回 `null`。
- **边界**：`charsetName` 为 `null` 或空白时，候选 AAR `FileIOUtils.class`（SHA-256 `abfe5bbe351876468aa990619a7084fdcd015abbe1c567b3dcb7e92acbdf3af7`）反汇编显示走 `new String(bytes, Charsets.UTF_8)`，默认固定 UTF-8，不依赖 JVM 默认字符集；显式分支用 `Charset.forName(charsetName)`，非法名称抛 `UnsupportedCharsetException`/`IllegalCharsetNameException`，不会被代码中的 `UnsupportedEncodingException` 捕获。测试未传字符集，固定预期成立是因为默认 UTF-8，不是 JDK 默认。
- **测试与证据**：`JavaFileExtrasCatalogTest#fileIoJavaOverloadsReadAndWriteOwnedFiles`（`:66`）断言 `assertEquals("alpha\nbeta\ngamma\n", FileIOUtils.INSTANCE.readFile2String(source))`。缺失文件返回 `null` 是源码分支，同方法只对 `readFile2BytesByStream` 的缺失路径做了断言。

## FileIOUtils 写入

### FileIOUtils.writeFileFromBytesByStream(File, byte[])

- **用途**：把字节数组按流写入文件，可新建或覆盖。
- **调用与参数**：`FileIOUtils.writeFileFromBytesByStream(file: File?, bytes: ByteArray?)`。JVM 重载 `(File;[B)Z`，`append = false`、`listener = null`；`bytes` 为 `null` 时直接返回 `false`。
- **固定预期**：向新文件写入 `[65, 66]` 返回 `true`，随后独立读文件得到同样的两个字节；`bytes == null` 返回 `false`。
- **边界**：`append = false` 会截断已有内容；文件不存在时创建文件并补齐父目录；目标是目录或创建失败返回 `false`；`IOException` 返回 `false`；写入成功后不读回校验。追加是 `(File, byte[], boolean)` 重载的语义，本重载不涉及。
- **测试与证据**：`JavaFileExtrasCatalogTest#fileIoJavaOverloadsReadAndWriteOwnedFiles`（`:70`）断言 `assertTrue(FileIOUtils.INSTANCE.writeFileFromBytesByStream(bytes, new byte[] {65, 66}))`；`:71` 用 `Files.readAllBytes` 独立断言内容；`:74` 断言 `assertFalse(FileIOUtils.INSTANCE.writeFileFromBytesByStream(new File(root, "null-bytes.bin"), null))`。追加断言在 `:72-73`，属于另一个重载。

### FileIOUtils.writeFileFromIS(File, InputStream)

- **用途**：把输入流的剩余字节写入文件，默认覆盖。
- **调用与参数**：`FileIOUtils.writeFileFromIS(file: File?, is: InputStream?)`。JVM 重载 `(File;Ljava/io/InputStream;)Z`，`append = false`、`listener = null`。
- **固定预期**：成功路径写入 `[68, 69]` 返回 `true`，文件内容为这两个字节；测试用可记录关闭状态的流断言 `closed == true`，该断言只证明进入复制后的成功路径关闭了流。
- **边界**：`is == null` 或 `createOrExistsFile` 失败时在 `try/finally` 之前直接返回 `false`（`FileIOUtils.kt:244-246`），此时不关闭传入流；只有进入复制 `try` 后才在 `finally` 尝试关闭输入流，关闭异常仅打印，不改变返回值。`append = false` 截断旧内容；调用方不应在返回后复用流；只捕获 `IOException`；进度重载用 `available()` 估算总量。
- **测试与证据**：`JavaFileExtrasCatalogTest#fileIoJavaOverloadsReadAndWriteOwnedFiles`（`:78`）断言 `assertTrue(FileIOUtils.INSTANCE.writeFileFromIS(stream, overwrite))`；`:79` 断言 `assertTrue(overwrite.closed)`；`:80` 用 `Files.readAllBytes` 断言 `[68, 69]`。夹具 `ClosingInputStream` 在 `:241-253`。

### FileIOUtils.writeFileFromIS(File, InputStream, boolean)

- **用途**：同上的追加/覆盖可控版本。
- **调用与参数**：`FileIOUtils.writeFileFromIS(file: File?, is: InputStream?, append: Boolean)`。JVM 重载 `(File;Ljava/io/InputStream;Z)Z`；`append = true` 保留原内容并从末尾写入，`false` 截断。
- **固定预期**：成功路径中，已有 `[68, 69]` 的文件追加 `[70]` 后返回 `true`，内容为 `[68, 69, 70]`，输入流被关闭。
- **边界**：追加不插入分隔符；`is == null` 或 `createOrExistsFile` 失败在 `try/finally` 之前直接返回 `false`，此时不关闭传入流；进入复制后才在 `finally` 尝试关闭输入流，关闭异常只打印；捕获 `IOException` 后返回 `false`，可能已写入部分内容（非事务）。
- **测试与证据**：`JavaFileExtrasCatalogTest#fileIoJavaOverloadsReadAndWriteOwnedFiles`（`:82`）断言 `assertTrue(FileIOUtils.INSTANCE.writeFileFromIS(stream, append, true))`；`:83` 断言 `append.closed`；`:84` 断言 `[68, 69, 70]`。

### FileIOUtils.writeFileFromString(File, String)

- **用途**：把字符串写入文本文件，默认覆盖。
- **调用与参数**：`FileIOUtils.writeFileFromString(file: File?, content: String?)`。JVM 重载 `(File;Ljava/lang/String;)Z`，`append = false`；没有字符集参数，内部 `FileWriter(file, append)` 使用 JVM 默认字符集。
- **固定预期**：写入 `"catalog text"` 返回 `true`；测试用 `Charset.defaultCharset()` 独立读回并断言内容相同。不追加换行。
- **边界**：`file == null` 或 `content == null` 返回 `false`；文件创建失败返回 `false`；`append = false` 截断；`IOException` 返回 `false`；需要固定编码时改用 `writeFileFromBytesByStream` 写显式字节。
- **测试与证据**：`JavaFileExtrasCatalogTest#fileIoJavaOverloadsReadAndWriteOwnedFiles`（`:87`）断言 `assertTrue(FileIOUtils.INSTANCE.writeFileFromString(text, "catalog text"))`；`:88` 用 `new String(Files.readAllBytes(text.toPath()), Charset.defaultCharset())` 断言 `"catalog text"`。

## FileUtils 复制、移动与目录枚举

### FileUtils.copy(File, File)

- **用途**：复制文件或目录，保留源。
- **调用与参数**：`FileUtils.copy(src: File?, dest: File?)`。JVM 重载 `(File;File;)Z`，`listener = null`；目标存在时自动删除再复制。
- **固定预期**：把内容为 `A` 的 `alpha.txt` 复制到 `copy.txt` 返回 `true`；`copy.txt` 内容为 `A`；源 `alpha` 仍是文件。
- **边界**：`src == null` 返回 `false`；源不存在或不是文件/目录返回 `false`；目标在源目录内部时目录复制返回 `false`；目标是目录（对文件复制）时删除失败返回 `false`；只捕获 `FileNotFoundException`。同路径判断用 `File.equals`（路径字符串相等），不同写法指向同一文件不在保护范围。
- **测试与证据**：`JavaFileExtrasCatalogTest#fileUtilsJavaOverloadsCopyFilterListAndMoveInsideOwnedRoot`（`:112`）断言 `assertTrue(FileUtils.INSTANCE.copy(alpha, copy))`；`:113` 断言内容 `A`；`:114` 断言 `assertTrue(alpha.isFile())`；`:115` 断言 `assertFalse(FileUtils.INSTANCE.copy(null, new File(root, "null-copy.txt")))`。带监听器的替换拒绝是另一个重载：源码对被拒绝的文件返回 `true` 但不复制，本重载不涉及。

### FileUtils.move(File, File)

- **用途**：移动文件或目录，成功后删除源。
- **调用与参数**：`FileUtils.move(src: File?, dest: File?)`。JVM 重载 `(File;File;)Z`，`listener = null`；目标是文件时自动替换，目标是目录时做目标树预检。
- **固定预期**：把内容为 `A` 的 `alpha.txt` 移到 `moved.txt` 返回 `true`；`alpha.exists()` 为 `false`；`moved.txt` 内容为 `A`。
- **边界**：`src == null` 返回 `false`；移动实现是“复制后删源”，不是原子改名；删源失败时返回 `false` 但目标可能已写入；目录移动在预检阶段拒绝类型冲突/普通文件父路径，预检通过后逐项移动，运行期 I/O 失败仍可能留下部分结果；同路径字符串由 `File.equals` 拒绝，别名路径不在保护范围。
- **测试与证据**：`JavaFileExtrasCatalogTest#fileUtilsJavaOverloadsCopyFilterListAndMoveInsideOwnedRoot`（`:118`）断言 `assertTrue(FileUtils.INSTANCE.move(alpha, moved))`；`:119` 断言 `assertFalse(alpha.exists())`；`:120` 断言内容 `A`；`:121` 断言 `assertFalse(FileUtils.INSTANCE.move(null, new File(root, "null-move.txt")))`。补充中文正常例：`FileUtilitiesNormalPathsTest#moveFileObjectReplacesDestinationAndRemovesSource`（`:251`）同时断言返回值、源不存在、目标内容与监听器调用；拒绝替换的保留行为见同类 `:441`、`:497`、`:603`。

### FileUtils.listFilesInDir(File, boolean)

- **用途**：列出目录下的直接子项或递归列出全部后代。
- **调用与参数**：`FileUtils.listFilesInDir(dir: File?, isRecursive: Boolean)`。JVM 重载 `(File;Z)Ljava/util/List;`，`comparator = null`；`isRecursive = true` 时包含子目录自身及其后代。
- **固定预期**：目录含 `alpha.txt`、`beta.bin`、`nested/child.txt` 时，递归返回四项 `alpha.txt`、`beta.bin`、`child.txt`、`nested`。
- **边界**：`dir == null`、不是目录或 `listFiles()` 失败返回空列表，不返回 `null`；顺序取平台 `File.listFiles()` 顺序，本 API 不排序；测试用 `fileNames()` 排序后再断言，不能据此声称 API 有稳定顺序；符号链接环没有防护。
- **测试与证据**：`JavaFileExtrasCatalogTest#fileUtilsJavaOverloadsCopyFilterListAndMoveInsideOwnedRoot`（`:101-102`）断言 `assertEquals(Arrays.asList("alpha.txt", "beta.bin", "child.txt", "nested"), fileNames(FileUtils.INSTANCE.listFilesInDir(root, true)))`；`fileNames()` 在 `:211-218` 排序。非递归调用在 `:100`，属于另一个重载。

### FileUtils.listFilesInDirWithFilter(File, FileFilter)

- **用途**：只返回目录中满足过滤器的直接子项。
- **调用与参数**：`FileUtils.listFilesInDirWithFilter(dir: File?, filter: FileFilter)`。JVM 重载 `(File;Ljava/io/FileFilter;)Ljava/util/List;`，`isRecursive = false`、`comparator = null`；过滤器同时作用于文件和目录。
- **固定预期**：过滤器 `name.endsWith(".txt")` 对含 `alpha.txt`、`beta.bin`、`nested/child.txt` 的根目录返回 `["alpha.txt"]`，不进入 `nested`。
- **边界**：`dir` 无效返回空列表；`filter` 为 Kotlin 非空参数，Java 传 `null` 会在入口抛空指针；过滤器异常原样传播；顺序不排序。
- **测试与证据**：`JavaFileExtrasCatalogTest#fileUtilsJavaOverloadsCopyFilterListAndMoveInsideOwnedRoot`（`:105-106`）断言 `assertEquals(Collections.singletonList("alpha.txt"), fileNames(FileUtils.INSTANCE.listFilesInDirWithFilter(root, (FileFilter) file -> file.getName().endsWith(".txt"))))`。

### FileUtils.listFilesInDirWithFilter(File, FileFilter, boolean)

- **用途**：带递归开关的过滤枚举。
- **调用与参数**：`FileUtils.listFilesInDirWithFilter(dir: File?, filter: FileFilter, isRecursive: Boolean)`。JVM 重载 `(File;Ljava/io/FileFilter;Z)Ljava/util/List;`，`comparator = null`。
- **固定预期**：同一目录、同一 `.txt` 过滤器、`isRecursive = true` 返回 `["alpha.txt", "child.txt"]`。
- **边界**：递归会进入未命中过滤器的目录（`nested` 本身不匹配但仍被下钻）；目录命中过滤器时也会进入结果；`dir` 无效返回空列表；顺序不排序。
- **测试与证据**：`JavaFileExtrasCatalogTest#fileUtilsJavaOverloadsCopyFilterListAndMoveInsideOwnedRoot`（`:107-109`）断言 `assertEquals(Arrays.asList("alpha.txt", "child.txt"), fileNames(FileUtils.INSTANCE.listFilesInDirWithFilter(root, (FileFilter) file -> file.getName().endsWith(".txt"), true)))`。

## SDCardInfo

### SDCardInfo 类型

- **用途**：描述一个存储卷的路径、状态、是否可移除，并在构造时快照总容量与可用容量，供 `SDCardUtils.sDCardInfo` 返回。
- **调用与参数**：Kotlin 声明为 `class SDCardInfo internal constructor(path: String, state: String, isRemovable: Boolean)`；`path`、`state` 是 `@JvmField var`，`isRemovable` 私有；`totalSize`、`availableSize` 私有。Kotlin 侧 `internal` 只允许同模块调用，但 JVM 构造器保持 public，Java 消费者可直接 `new SDCardInfo(...)`，候选 ABI 也登记为 `SDCardInfo#<init>(Ljava/lang/String;Ljava/lang/String;Z)V`。
- **固定预期**：用真实目录路径、`"mounted"`、`true` 构造后，`info.path` 等于传入路径，`info.state` 为 `"mounted"`，`toString()` 包含 `isRemovable = true`。
- **边界**：构造时用 `getFsTotalSize`/`getFsAvailableSize` 取容量：`path` 为空字符串时两函数直接返回 `0`，不进入 `StatFs`；非空但不可用路径才可能抛 `IllegalArgumentException`（源码分支，未测试）。`path`/`state` 可变，构造后修改路径不会重算容量快照；`toString()` 依赖 `DawnBridge.app`，未初始化会空指针。
- **测试与证据**：`JavaFileExtrasCatalogTest#sdCardInfoJavaVisibleConstructorPreservesPathAndState`（`:130-134`）构造并断言 `path`、`state`、`toString().contains("isRemovable = true")`；夹具 `newRoot()` 与 `mounted.mkdirs()` 在 `:126-128`。

### SDCardInfo 构造器

- **用途**：创建上述值对象，并在构造时记录容量快照。
- **调用与参数**：`SDCardInfo(path: String, state: String, isRemovable: Boolean)`；三个参数分别是卷路径、卷状态字符串、是否可移除。`path` 为空字符串时容量快照直接为 `0`；Java 可见，Kotlin 跨模块不可见。
- **固定预期**：传入 `mounted.getAbsolutePath()`、`"mounted"`、`true` 后，`path` 与 `state` 原样保留；`toString()` 含 `isRemovable = true`。
- **边界**：`path` 为空字符串时 `getFsTotalSize`/`getFsAvailableSize` 先判空返回 `0`（`FileUtils.kt:1498/1515`），不进入 `StatFs`，容量快照为 `0`；非空但不可访问路径才可能抛非受检异常。`state` 原样保存不做归一化；构造器不校验路径存在性；`isRemovable` 只通过 `toString()` 观察。
- **测试与证据**：同 `JavaFileExtrasCatalogTest#sdCardInfoJavaVisibleConstructorPreservesPathAndState`（`:130`）；该测试在 Robolectric 下用应用私有临时目录，不代表真实卷。

### SDCardInfo.toString()

- **用途**：输出便于日志阅读的卷描述，包含路径、状态、可移除标记和格式化后的容量。
- **调用与参数**：`info.toString()`，无参数；容量由 `Formatter.formatFileSize(DawnBridge.app, ...)` 格式化。
- **固定预期**：测试只断言结果包含 `isRemovable = true`；完整格式与容量文本未固定。
- **边界**：依赖 `DawnBridge.app`，未初始化会空指针；`formatFileSize` 的输出受系统版本与区域设置影响，不能把完整字符串当稳定契约；容量是构造时快照。
- **测试与证据**：`JavaFileExtrasCatalogTest#sdCardInfoJavaVisibleConstructorPreservesPathAndState`（`:134`）断言 `assertTrue(info.toString().contains("isRemovable = true"))`。

## SDCardUtils 属性

### SDCardUtils.isSDCardEnableByEnvironment

- **用途**：判断环境外部存储状态是否为 `MEDIA_MOUNTED`。
- **调用与参数**：Kotlin 属性 `SDCardUtils.isSDCardEnableByEnvironment: Boolean`，JVM getter `isSDCardEnableByEnvironment()Z`，无参数。
- **固定预期**：影子环境设为 `MEDIA_UNMOUNTED` 时为 `false`；设为 `MEDIA_MOUNTED` 时为 `true`。
- **边界**：只读环境状态，不代表应用拥有共享存储读写权限，也不代表卷可写；这是同步系统查询；未初始化 `DawnBridge` 也可读取。
- **测试与证据**：`PathCatalogTest#isSDCardEnableByEnvironmentBoundary`（`examples/gradual-integration/app/src/test/java/com/example/duskmvx/catalog/io/PathCatalogTest.kt:608-613`）先设 `MEDIA_UNMOUNTED` 断言 `false`，再设 `MEDIA_MOUNTED` 断言 `true`；仅模拟环境，不是真机插拔。

### SDCardUtils.sDCardPathByEnvironment

- **用途**：返回环境外部存储目录路径；未挂载时返回空字符串。
- **调用与参数**：`SDCardUtils.sDCardPathByEnvironment: String`，JVM getter `getSDCardPathByEnvironment()Ljava/lang/String;`，无参数。
- **固定预期**：`MEDIA_UNMOUNTED` 时等于 `""`；`MEDIA_MOUNTED` 时等于 `Environment.getExternalStorageDirectory().absolutePath`。
- **边界**：返回路径有值不等于可读写；分区存储与权限仍由调用方处理；未初始化 `DawnBridge` 也可读取。
- **测试与证据**：`PathCatalogTest#sDCardPathByEnvironmentBoundary`（`:617-624`）分别断言空串与平台目录绝对路径。

### SDCardUtils.externalTotalSize

- **用途**：返回外部存储文件系统的总容量。
- **调用与参数**：属性 `SDCardUtils.externalTotalSize: Long`，JVM getter `getExternalTotalSize()J`，无参数；内部对 `sDCardPathByEnvironment` 调 `StatFs`。
- **固定预期**：挂载影子环境下返回值 `>= 0`。
- **边界**：路径为空（未挂载）时 `getFsTotalSize` 返回 `0`；路径非空但不可用可能抛 `IllegalArgumentException`；测试只断言非负，不锁定具体容量；同步 `StatFs`。
- **测试与证据**：`PathCatalogTest#externalTotalSizeBoundary`（`:626-630`）断言 `assertTrue(SDCardUtils.externalTotalSize >= 0L)`；未挂载返回 0 是源码分支，未在该用例断言。

### SDCardUtils.externalAvailableSize

- **用途**：返回外部存储文件系统的可用容量。
- **调用与参数**：属性 `SDCardUtils.externalAvailableSize: Long`，JVM getter `getExternalAvailableSize()J`，无参数；内部对 `sDCardPathByEnvironment` 调 `StatFs`。
- **固定预期**：挂载影子环境下返回值 `>= 0`。
- **边界**：未挂载时路径为空，返回 `0`；不可用路径可能抛非受检异常；非负断言不等于容量准确；同步 `StatFs`。
- **测试与证据**：`PathCatalogTest#externalAvailableSizeBoundary`（`:633-637`）断言 `assertTrue(SDCardUtils.externalAvailableSize >= 0L)`。

### SDCardUtils.internalTotalSize

- **用途**：返回内部数据分区总容量。
- **调用与参数**：属性 `SDCardUtils.internalTotalSize: Long`，JVM getter `getInternalTotalSize()J`，无参数；路径固定为 `Environment.getDataDirectory().absolutePath`。
- **固定预期**：返回值 `>= 0`。
- **边界**：数据目录始终存在，但仍可能因平台实现或存储异常失败；只断言非负，不锁定容量；同步 `StatFs`。
- **测试与证据**：`PathCatalogTest#internalTotalSizeBoundary`（`:640-644`）断言 `assertTrue(SDCardUtils.internalTotalSize >= 0L)`。

### SDCardUtils.internalAvailableSize

- **用途**：返回内部数据分区可用容量。
- **调用与参数**：属性 `SDCardUtils.internalAvailableSize: Long`，JVM getter `getInternalAvailableSize()J`，无参数；路径固定为 `Environment.getDataDirectory().absolutePath`。
- **固定预期**：返回值 `>= 0`。
- **边界**：只断言非负，不锁定容量；同步 `StatFs`；不涉及应用私有缓存配额。
- **测试与证据**：`PathCatalogTest#internalAvailableSizeBoundary`（`:647-651`）断言 `assertTrue(SDCardUtils.internalAvailableSize >= 0L)`。

### SDCardUtils.mountedSDCardPath

- **用途**：从 `sDCardInfo` 中筛出状态为 `"mounted"`（忽略大小写）的卷路径。
- **调用与参数**：属性 `SDCardUtils.mountedSDCardPath: List<String>`，JVM getter `getMountedSDCardPath()Ljava/util/List;`，无参数；内部先读取 `sDCardInfo`。
- **固定预期**：返回类型是 `List<String>`；当 `sDCardInfo` 为空时返回空列表；测试断言其大小等于 `sDCardInfo` 中状态为 `MEDIA_MOUNTED` 的条目数。
- **边界**：依赖 `sDCardInfo`，因此依赖 `DawnBridge.init`；反射 `StorageVolume.getPath` 失败时 `sDCardInfo` 为空或部分为空，本属性随之变空；只比较 `"mounted"`，不判断可读写；不覆盖真实插拔。
- **测试与证据**：`SDCardRemainingFinal27Test#mountedPathsAndStorageInfosAreLists`（`examples/gradual-integration/app/src/testCandidate/java/com/example/duskmvx/catalog/final27/SDCardRemainingFinal27Test.kt:57-60`）断言 `is List<String>` 与数量一致。覆盖表该条仍带 `reason: 移植自0.0.32但当前候选验证未通过，待重新绑定`；归档 XML `build/wbuild/20261201-232710-caafdcc1/.../TEST-com.example.duskmvx.catalog.final27.SDCardRemainingFinal27Test.xml` 显示 5 项通过，但该次运行的源码摘要未登记进该条覆盖记录，本指南不据此改变状态。

### SDCardUtils.sDCardInfo

- **用途**：通过 `StorageManager.storageVolumes` 枚举存储卷，构造 `SDCardInfo` 列表。
- **调用与参数**：属性 `SDCardUtils.sDCardInfo: List<SDCardInfo>`，JVM getter `getSDCardInfo()Ljava/util/List;`，无参数；内部用反射调用隐藏方法 `StorageVolume.getPath`。
- **固定预期**：返回类型是 `List<SDCardInfo>`；测试断言它是列表，并与 `mountedSDCardPath` 的数量关系一致。
- **边界**：必须先 `DawnBridge.init`，否则 `DawnBridge.app` 空指针；反射遇到 `NoSuchMethodException`/`IllegalAccessException`/`InvocationTargetException` 时捕获并返回已收集的部分或空列表；`StorageManager` 查询本身的异常不在捕获范围；每个 `SDCardInfo` 构造都会对卷路径调 `StatFs`，卷不可访问时可能抛非受检异常；隐藏 API 在更高系统版本上的可用性未在本组验证；不覆盖真实插拔或真机卷列表。
- **测试与证据**：同 `SDCardRemainingFinal27Test#mountedPathsAndStorageInfosAreLists`（`:57-60`）；初始化夹具为同类 `:31` 的 `initializeBridge()`。覆盖表该条同样保留待重新绑定原因，归档通过记录不改变该状态。

## 资源与清理

- `JavaFileExtrasCatalogTest` 在 `build/reports/java-extras/fixtures/<UUID>/` 建立每个用例独占目录，目录保留为报告证据，没有 `@After` 回收。
- `FileUtilitiesNormalPathsTest` 使用 `Files.createTempDirectory` 建立自有根目录，`@After` 校验根目录未漂移后送入回收站/废纸篓；校验失败时拒绝回收并保留目录。
- `PathCatalogTest` 在 `build/reports/io-catalog/fixtures/<UUID>` 建立独占目录并保留为证据；`SDCardRemainingFinal27Test` 不使用文件夹具。

## 未覆盖范围

- 不覆盖真实设备、真实 SD 卡插拔、真实共享存储权限、分区存储授权与媒体扫描回调。
- 不覆盖并发写同一文件、进程崩溃恢复、原子替换、事务回滚与磁盘写满。
- 不覆盖 `SDCardInfo` 在真实 `StorageVolume` 隐藏 API 被限制时的行为，也不覆盖多卷设备的顺序与数量。
- 不覆盖带进度监听、带字符集、路径字符串等未列入这 25 个 ID 的其他重载。

本文只描述调用方式、预期与边界，不声称本轮执行构建、测试、门禁或设备操作。
