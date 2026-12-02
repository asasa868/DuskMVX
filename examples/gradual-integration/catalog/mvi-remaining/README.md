# MVI 剩余公开契约消费者

本组补充 architecture 已关联 12 项之外的 30 项公开 JVM 契约。源码位于消费者 mviremaining 包，包含 Java 直接调用桥、7 个流测试和 4 个页面测试。当前已采用源码，尚未编译或执行，没有 covered 结论。

Java 桥通过正常外部子类访问 protected 声明，通过接口静态类型调用接口 ABI；没有反射或框架同包可见性绕过。AcknowledgedIntentFlow 与 loadingState 按公开 JVM 入口调用，不因 Kotlin internal 元数据自动豁免。

固定断言覆盖状态引用、continuation 挂起、无重放、背压、发布与收集取消、懒仓库、主线程调度及活动/片段视图生命周期。完整贡献记录逐项保留精确调用与独立断言。抽象继承调用 owner、混编泛型和实际生命周期结果仍待原门禁与真实编译、JUnit XML 核验。

运行必须使用主实施冻结的新候选完整消费者参数。旧候选身份只作为实现来源，不能替代新运行时验收。两个类为 com.example.duskmvx.catalog.mviremaining.MviRemainingFlowTest 和 MviRemainingPageTest。
