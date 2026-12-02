# 算法、格式与常量公开 API

这些示例针对 Maven 坐标 com.github.asasa868:DuskMVX:0.0.32，SHA-256 为 8fda04b965ef46033f7803f112f7a6830fef3f6a74a56dcae271d12aca21affe。JUnit 示例直接调用已发布依赖的公开类型；依赖和测试初始化由 examples/quick-start/app 的消费者配置负责。

## 字符串、日期、正则与摘要

导入 com.lzq.dawn.util.string.StringUtils、time.TimeUtils、regex.RegexUtils 和 encrypt.EncryptUtils 后可调用纯 JVM 工具。依赖 Android Application 的资源字符串重载须先完成应用初始化；日期格式请显式提供 DateFormat 或模式，并在跨时区任务中给 formatter 设置时区。string2Millis 对空字符串与解析错误分别返回 0 和 -1，调用方应区分两者。

正则工具接收 CharSequence?，常见格式校验如 RegexUtils.isEmail("person@example.com")；身份证精确校验会同时检查地区码和校验位。自定义手机号段重载要求输入为 11 位数字。通用匹配对空输入返回 false，正则为空且输入非空会抛出 NullPointerException。

摘要示例：EncryptUtils.encryptSHA256ToString("abc") 返回固定大写十六进制摘要 BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD。文件摘要只读调用方给出的文件；文件必须存在且可读。MD2、MD5、SHA-1 仅用于兼容或校验用途，不适合密码存储或新协议的安全认证。HMAC 需要调用方保管密钥；DES/3DES/AES 示例显式给出转换名称、密钥和 IV，RSA 示例用临时测试密钥对验证往返，均不应直接照搬为生产密钥管理方案。

## 常量

DawnConstants.MemoryConstants 提供 BYTE/KB/MB/GB；DawnConstants.NetWorkConstants 提供连接与读取超时、HTTP 状态码、错误码、JSON MediaType 和 UTF-8 Charset。这些常量是只读值，无初始化、权限或线程限制；超时单位为毫秒。

## 转换与编码

ConvertUtils 的字节、十六进制、位串、字符集、流和单位转换可以在 JVM 单元测试中运行。空白或不支持的字符集名称会回退到 UTF-8；需要固定协议编码时仍应显式传 UTF-8。流所有权按方法区分：`input2OutputStream` 会关闭输入流，`inputStream2Bytes` 和 `inputStream2String` 经由该方法也会关闭输入流；`inputStream2Lines` 在 finally 中关闭 reader 和输入流。正常的两行 UTF-8 输入目前触发 NPE，测试保留期望列表的回归断言并将此行为记录为发布版缺陷，不把异常本身当作通过示例。Bitmap、Drawable、Parcelable 和 dp/sp 转换依赖 Android 运行时、资源或框架类型，使用 Robolectric 或设备环境验证；它们不属于纯 JVM 结论。

EncodeUtils 提供 URL、Base64、HTML 和二进制编码。URL 编码请为外部协议固定字符集；Base64 是编码不是加密，不能用来保护秘密。HTML 编码结果应按文本内容显示，切勿把不可信内容直接当作可信标记。

## Gson、反射与 ZIP

GsonUtils 可以将对象与 JSON 字符串互转；泛型集合需要 Type，例如 TypeToken<List<User>> 的匿名子类。反序列化失败会由 Gson 抛出解析异常；自定义 Gson 或命名实例会影响共享配置，调用前应明确配置归属，示例不修改全局 delegate。

ReflectUtils.reflect(value).field("name").get(String::class.java) 可读取字段，field("name", value) 设置字段，method("methodName", args...) 调用方法。只反射应用自己控制的类型；字段或方法不存在、参数不匹配时会抛 ReflectException，返回值转换还可能抛 ClassCastException。反射不提供生命周期托管。

ZIP 示例先在单独临时根目录创建文件，再将它压缩和解压回该目录；归档内容不应包含敏感信息。目标目录须由调用方控制并校验，不能直接解压不可信归档到共享目录。ZIP API 不接管调用方源文件生命周期；测试不占设备、不访问网络，也不需要系统权限。

