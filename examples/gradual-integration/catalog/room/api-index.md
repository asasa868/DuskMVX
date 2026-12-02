# 数据库公开候选调用索引

本索引仅描述已审阅候选和真实源码位置，不是冻结分母或通过数。运行结果以贡献文件和证据索引为准，代码中的全部断言必须实际执行。

## 1 · com.lzq.dawn.room.BaseDao

用途：构造或消费公开数据库类型，实际写入读回验证生成与初始化边界

完整稳定标识：`com.lzq.dawn.room.BaseDao`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomCrudTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomCrudTest.inheritedCrudSupportsSingleVarargListAndEmptyInputs`

调用：`val dao: BaseDao<RoomCatalogNote> = db.notes()`

预期断言：`assertEquals(listOf(first, second, third, fourth), db.notes().all())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 2 · com.lzq.dawn.room.BaseDao#delete(vararg entity: kotlin.Array<out T>): kotlin.Unit

用途：按主键删除实体，不存在的主键不报删除成功数量

完整稳定标识：`com.lzq.dawn.room.BaseDao#delete([Ljava/lang/Object;Lkotlin/coroutines/Continuation;)Ljava/lang/Object;`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomCrudTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomCrudTest.inheritedCrudSupportsSingleVarargListAndEmptyInputs`

调用：`dao.delete(second, third)`

预期断言：`assertEquals(listOf(fourth), db.notes().all())`

参数：

- `entity`：实体可变参数；空数组合法，插入主键冲突默认中止整个批次

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 3 · com.lzq.dawn.room.BaseDao#insert(vararg entity: kotlin.Array<out T>): kotlin.Unit

用途：按可变参数插入实体，默认主键冲突中止整个批次

完整稳定标识：`com.lzq.dawn.room.BaseDao#insert([Ljava/lang/Object;Lkotlin/coroutines/Continuation;)Ljava/lang/Object;`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomCrudTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomCrudTest.inheritedCrudSupportsSingleVarargListAndEmptyInputs`

调用：`dao.insert(second, third)`

预期断言：`assertEquals(listOf(first, second, third, fourth), db.notes().all())`

参数：

- `entity`：实体可变参数；空数组合法，插入主键冲突默认中止整个批次

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 4 · com.lzq.dawn.room.BaseDao#insertAll(entities: kotlin.collections.List<T>): kotlin.Unit

用途：按列表批量插入实体，空列表不写入

完整稳定标识：`com.lzq.dawn.room.BaseDao#insertAll(Ljava/util/List;Lkotlin/coroutines/Continuation;)Ljava/lang/Object;`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomCrudTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomCrudTest.inheritedCrudSupportsSingleVarargListAndEmptyInputs`

调用：`dao.insertAll(listOf(fourth))`

预期断言：`assertEquals(listOf(first, second, third, fourth), db.notes().all())`

参数：

- `entities`：实体列表；空列表合法，批量操作保持原子性

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 5 · com.lzq.dawn.room.BaseDao#update(vararg entity: kotlin.Array<out T>): kotlin.Unit

用途：按主键更新实体，不存在的主键不隐式插入

完整稳定标识：`com.lzq.dawn.room.BaseDao#update([Ljava/lang/Object;Lkotlin/coroutines/Continuation;)Ljava/lang/Object;`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomCrudTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomCrudTest.inheritedCrudSupportsSingleVarargListAndEmptyInputs`

调用：`dao.update(second.copy(title = "已改批量"), third.copy(title = "已改批量"))`

预期断言：`assertEquals(listOf("已改单条", "已改批量", "已改批量", "第四条"),`

参数：

- `entity`：实体可变参数；空数组合法，插入主键冲突默认中止整个批次

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 6 · com.lzq.dawn.room.DatabaseConfig

用途：构造或消费公开数据库类型，实际写入读回验证生成与初始化边界

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.databaseConfigConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`val config = DatabaseConfig(`

预期断言：`assertTrue(config.equals(duplicate))`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 7 · com.lzq.dawn.room.DatabaseConfig#DatabaseConfig(name: kotlin.String, allowMainThreadQueries: kotlin.Boolean = …, inMemory: kotlin.Boolean = …, destructiveMigration: kotlin.Boolean = …, migrations: kotlin.collections.List<androidx.room.migration.Migration> = …, callback: androidx.room.RoomDatabase.Callback? = …, journalMode: androidx.room.RoomDatabase.JournalMode? = …, queryExecutor: java.util.concurrent.Executor? = …, transactionExecutor: java.util.concurrent.Executor? = …, enableMultiInstanceInvalidation: kotlin.Boolean = …, autoCloseTimeoutMs: kotlin.Long? = …, autoCloseTimeUnit: java.util.concurrent.TimeUnit? = …, enforceReleaseSafety: kotlin.Boolean = …, queryCallback: androidx.room.RoomDatabase.QueryCallback? = …, queryCallbackExecutor: java.util.concurrent.Executor? = …)

用途：构造或消费公开数据库类型，实际写入读回验证生成与初始化边界

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#<init>(Ljava/lang/String;ZZZLjava/util/List;Landroidx/room/RoomDatabase$Callback;Landroidx/room/RoomDatabase$JournalMode;Ljava/util/concurrent/Executor;Ljava/util/concurrent/Executor;ZLjava/lang/Long;Ljava/util/concurrent/TimeUnit;ZLandroidx/room/RoomDatabase$QueryCallback;Ljava/util/concurrent/Executor;)V`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.databaseConfigConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`val config = DatabaseConfig(`

预期断言：`assertTrue(config.equals(duplicate))`

参数：

- `name`：持久化文件名或内存实例键；持久化不能为空，内存库可以使用默认空键
- `allowMainThreadQueries`：请求允许同步主线程访问；只有安全守卫显式关闭才生效，生产应用应保持关闭；有语言默认值
- `inMemory`：仅在进程内保存数据；关闭实例后数据丢失，不能组合自动关闭；有语言默认值
- `destructiveMigration`：迁移缺失时删除并重建受数据库管理的表；需要显式关闭安全守卫，会丢失业务数据；有语言默认值
- `migrations`：升级路径列表；同一迁移对象去重；必须在首次构建前注册类型级迁移；有语言默认值
- `callback`：数据库创建与打开回调；自动关闭后的重开会再次执行打开回调；有语言默认值
- `journalMode`：日志模式；截断模式关闭预写日志，底层默认还受安卓系统属性影响；有语言默认值
- `queryExecutor`：查询与部分数据库内部工作的执行器；由创建者负责关闭，不能提前终止；有语言默认值
- `transactionExecutor`：挂起事务写入的执行器；由创建者负责关闭，不等同事务块调用线程；有语言默认值
- `enableMultiInstanceInvalidation`：对同名持久化文件启用跨实例失效通知；需要真实安卓服务验证；有语言默认值
- `autoCloseTimeoutMs`：空闲自动关闭时长；名称虽含毫秒，实际数值与时间单位原样传递，必须非负且与单位一起提供；有语言默认值
- `autoCloseTimeUnit`：自动关闭的时间单位；仅超时与单位都非空时配置才生效；有语言默认值
- `enforceReleaseSafety`：默认真；无条件禁用主线程访问和破坏性迁移，并不检查构建是否发布版；有语言默认值
- `queryCallback`：真实查询的语句和绑定参数观察者；必须同时提供观察执行器，注意敏感数据；有语言默认值
- `queryCallbackExecutor`：查询观察者的执行器；没有观察者时不使用，由创建者释放；有语言默认值

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 8 · com.lzq.dawn.room.DatabaseConfig#component1(): kotlin.String

用途：按构造参数顺序提取数据类属性，用于显式配置或状态解构

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#component1()Ljava/lang/String;`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.databaseConfigConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`config.component1()`

预期断言：`assertEquals("完整配置", config.component1())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 9 · com.lzq.dawn.room.DatabaseConfig#component10(): kotlin.Boolean

用途：按构造参数顺序提取数据类属性，用于显式配置或状态解构

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#component10()Z`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.databaseConfigConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`config.component10()`

预期断言：`assertTrue(config.component10())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 10 · com.lzq.dawn.room.DatabaseConfig#component11(): kotlin.Long?

用途：按构造参数顺序提取数据类属性，用于显式配置或状态解构

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#component11()Ljava/lang/Long;`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.databaseConfigConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`config.component11()`

预期断言：`assertEquals(13L, config.component11())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 11 · com.lzq.dawn.room.DatabaseConfig#component12(): java.util.concurrent.TimeUnit?

用途：按构造参数顺序提取数据类属性，用于显式配置或状态解构

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#component12()Ljava/util/concurrent/TimeUnit;`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.databaseConfigConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`config.component12()`

预期断言：`assertEquals(TimeUnit.SECONDS, config.component12())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 12 · com.lzq.dawn.room.DatabaseConfig#component13(): kotlin.Boolean

用途：按构造参数顺序提取数据类属性，用于显式配置或状态解构

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#component13()Z`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.databaseConfigConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`config.component13()`

预期断言：`assertFalse(config.component13())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 13 · com.lzq.dawn.room.DatabaseConfig#component14(): androidx.room.RoomDatabase.QueryCallback?

用途：按构造参数顺序提取数据类属性，用于显式配置或状态解构

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#component14()Landroidx/room/RoomDatabase$QueryCallback;`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.databaseConfigConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`config.component14()`

预期断言：`assertSame(observer, config.component14())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 14 · com.lzq.dawn.room.DatabaseConfig#component15(): java.util.concurrent.Executor?

用途：按构造参数顺序提取数据类属性，用于显式配置或状态解构

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#component15()Ljava/util/concurrent/Executor;`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.databaseConfigConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`config.component15()`

预期断言：`assertSame(observerExecutor, config.component15())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 15 · com.lzq.dawn.room.DatabaseConfig#component2(): kotlin.Boolean

用途：按构造参数顺序提取数据类属性，用于显式配置或状态解构

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#component2()Z`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.databaseConfigConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`config.component2()`

预期断言：`assertTrue(config.component2())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 16 · com.lzq.dawn.room.DatabaseConfig#component3(): kotlin.Boolean

用途：按构造参数顺序提取数据类属性，用于显式配置或状态解构

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#component3()Z`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.databaseConfigConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`config.component3()`

预期断言：`assertTrue(config.component3())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 17 · com.lzq.dawn.room.DatabaseConfig#component4(): kotlin.Boolean

用途：按构造参数顺序提取数据类属性，用于显式配置或状态解构

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#component4()Z`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.databaseConfigConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`config.component4()`

预期断言：`assertTrue(config.component4())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 18 · com.lzq.dawn.room.DatabaseConfig#component5(): kotlin.collections.List<androidx.room.migration.Migration>

用途：按构造参数顺序提取数据类属性，用于显式配置或状态解构

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#component5()Ljava/util/List;`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.databaseConfigConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`config.component5()`

预期断言：`assertEquals(listOf(ROOM_MIGRATION_1_2), config.component5())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 19 · com.lzq.dawn.room.DatabaseConfig#component6(): androidx.room.RoomDatabase.Callback?

用途：按构造参数顺序提取数据类属性，用于显式配置或状态解构

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#component6()Landroidx/room/RoomDatabase$Callback;`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.databaseConfigConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`config.component6()`

预期断言：`assertSame(callback, config.component6())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 20 · com.lzq.dawn.room.DatabaseConfig#component7(): androidx.room.RoomDatabase.JournalMode?

用途：按构造参数顺序提取数据类属性，用于显式配置或状态解构

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#component7()Landroidx/room/RoomDatabase$JournalMode;`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.databaseConfigConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`config.component7()`

预期断言：`assertEquals(RoomDatabase.JournalMode.TRUNCATE, config.component7())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 21 · com.lzq.dawn.room.DatabaseConfig#component8(): java.util.concurrent.Executor?

用途：按构造参数顺序提取数据类属性，用于显式配置或状态解构

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#component8()Ljava/util/concurrent/Executor;`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.databaseConfigConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`config.component8()`

预期断言：`assertSame(query, config.component8())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 22 · com.lzq.dawn.room.DatabaseConfig#component9(): java.util.concurrent.Executor?

用途：按构造参数顺序提取数据类属性，用于显式配置或状态解构

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#component9()Ljava/util/concurrent/Executor;`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.databaseConfigConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`config.component9()`

预期断言：`assertSame(transaction, config.component9())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 23 · com.lzq.dawn.room.DatabaseConfig#copy(name: kotlin.String = …, allowMainThreadQueries: kotlin.Boolean = …, inMemory: kotlin.Boolean = …, destructiveMigration: kotlin.Boolean = …, migrations: kotlin.collections.List<androidx.room.migration.Migration> = …, callback: androidx.room.RoomDatabase.Callback? = …, journalMode: androidx.room.RoomDatabase.JournalMode? = …, queryExecutor: java.util.concurrent.Executor? = …, transactionExecutor: java.util.concurrent.Executor? = …, enableMultiInstanceInvalidation: kotlin.Boolean = …, autoCloseTimeoutMs: kotlin.Long? = …, autoCloseTimeUnit: java.util.concurrent.TimeUnit? = …, enforceReleaseSafety: kotlin.Boolean = …, queryCallback: androidx.room.RoomDatabase.QueryCallback? = …, queryCallbackExecutor: java.util.concurrent.Executor? = …): com.lzq.dawn.room.DatabaseConfig

用途：复制数据类各属性，允许显式覆盖，引用属性不深拷贝

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#copy(Ljava/lang/String;ZZZLjava/util/List;Landroidx/room/RoomDatabase$Callback;Landroidx/room/RoomDatabase$JournalMode;Ljava/util/concurrent/Executor;Ljava/util/concurrent/Executor;ZLjava/lang/Long;Ljava/util/concurrent/TimeUnit;ZLandroidx/room/RoomDatabase$QueryCallback;Ljava/util/concurrent/Executor;)Lcom/lzq/dawn/room/DatabaseConfig;`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.databaseConfigConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`val duplicate = config.copy(`

预期断言：`assertTrue(config.equals(duplicate))`

参数：

- `name`：持久化文件名或内存实例键；持久化不能为空，内存库可以使用默认空键；有语言默认值
- `allowMainThreadQueries`：请求允许同步主线程访问；只有安全守卫显式关闭才生效，生产应用应保持关闭；有语言默认值
- `inMemory`：仅在进程内保存数据；关闭实例后数据丢失，不能组合自动关闭；有语言默认值
- `destructiveMigration`：迁移缺失时删除并重建受数据库管理的表；需要显式关闭安全守卫，会丢失业务数据；有语言默认值
- `migrations`：升级路径列表；同一迁移对象去重；必须在首次构建前注册类型级迁移；有语言默认值
- `callback`：数据库创建与打开回调；自动关闭后的重开会再次执行打开回调；有语言默认值
- `journalMode`：日志模式；截断模式关闭预写日志，底层默认还受安卓系统属性影响；有语言默认值
- `queryExecutor`：查询与部分数据库内部工作的执行器；由创建者负责关闭，不能提前终止；有语言默认值
- `transactionExecutor`：挂起事务写入的执行器；由创建者负责关闭，不等同事务块调用线程；有语言默认值
- `enableMultiInstanceInvalidation`：对同名持久化文件启用跨实例失效通知；需要真实安卓服务验证；有语言默认值
- `autoCloseTimeoutMs`：空闲自动关闭时长；名称虽含毫秒，实际数值与时间单位原样传递，必须非负且与单位一起提供；有语言默认值
- `autoCloseTimeUnit`：自动关闭的时间单位；仅超时与单位都非空时配置才生效；有语言默认值
- `enforceReleaseSafety`：默认真；无条件禁用主线程访问和破坏性迁移，并不检查构建是否发布版；有语言默认值
- `queryCallback`：真实查询的语句和绑定参数观察者；必须同时提供观察执行器，注意敏感数据；有语言默认值
- `queryCallbackExecutor`：查询观察者的执行器；没有观察者时不使用，由创建者释放；有语言默认值

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 24 · com.lzq.dawn.room.DatabaseConfig#equals(other: kotlin.Any?): kotlin.Boolean

用途：按数据类全部构造属性比较，空对象或不同属性不相等

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#equals(Ljava/lang/Object;)Z`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.databaseConfigConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`config.equals(duplicate)`

预期断言：`assertTrue(config.equals(duplicate))`

参数：

- `other`：比较对象；数据类按全部构造属性比较，执行器和回调仍按其自身相等语义处理

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 25 · com.lzq.dawn.room.DatabaseConfig#hashCode(): kotlin.Int

用途：为相等的数据类属性值生成一致哈希，用于集合键

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#hashCode()I`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.databaseConfigConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`config.hashCode()`

预期断言：`assertEquals(config.hashCode(), duplicate.hashCode())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 26 · com.lzq.dawn.room.DatabaseConfig#val allowMainThreadQueries: kotlin.Boolean

用途：请求允许同步主线程访问；只有安全守卫显式关闭才生效，生产应用应保持关闭

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#property:allowMainThreadQueries():kotlin.Boolean`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`config.allowMainThreadQueries`

预期断言：`assertTrue(config.allowMainThreadQueries)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 27 · com.lzq.dawn.room.DatabaseConfig#val autoCloseTimeUnit: java.util.concurrent.TimeUnit?

用途：自动关闭的时间单位；仅超时与单位都非空时配置才生效

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#property:autoCloseTimeUnit():java.util.concurrent.TimeUnit?`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`config.autoCloseTimeUnit`

预期断言：`assertEquals(TimeUnit.SECONDS, config.autoCloseTimeUnit)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 28 · com.lzq.dawn.room.DatabaseConfig#val autoCloseTimeoutMs: kotlin.Long?

用途：空闲自动关闭时长；名称虽含毫秒，实际数值与时间单位原样传递，必须非负且与单位一起提供

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#property:autoCloseTimeoutMs():kotlin.Long?`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`config.autoCloseTimeoutMs`

预期断言：`assertEquals(11L, config.autoCloseTimeoutMs)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 29 · com.lzq.dawn.room.DatabaseConfig#val callback: androidx.room.RoomDatabase.Callback?

用途：数据库创建与打开回调；自动关闭后的重开会再次执行打开回调

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#property:callback():androidx.room.RoomDatabase.Callback?`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`config.callback`

预期断言：`assertSame(callback, config.callback)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 30 · com.lzq.dawn.room.DatabaseConfig#val destructiveMigration: kotlin.Boolean

用途：迁移缺失时删除并重建受数据库管理的表；需要显式关闭安全守卫，会丢失业务数据

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#property:destructiveMigration():kotlin.Boolean`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`config.destructiveMigration`

预期断言：`assertTrue(config.destructiveMigration)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 31 · com.lzq.dawn.room.DatabaseConfig#val enableMultiInstanceInvalidation: kotlin.Boolean

用途：对同名持久化文件启用跨实例失效通知；需要真实安卓服务验证

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#property:enableMultiInstanceInvalidation():kotlin.Boolean`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`config.enableMultiInstanceInvalidation`

预期断言：`assertTrue(config.enableMultiInstanceInvalidation)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 32 · com.lzq.dawn.room.DatabaseConfig#val enforceReleaseSafety: kotlin.Boolean

用途：默认真；无条件禁用主线程访问和破坏性迁移，并不检查构建是否发布版

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#property:enforceReleaseSafety():kotlin.Boolean`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`config.enforceReleaseSafety`

预期断言：`assertFalse(config.enforceReleaseSafety)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 33 · com.lzq.dawn.room.DatabaseConfig#val inMemory: kotlin.Boolean

用途：仅在进程内保存数据；关闭实例后数据丢失，不能组合自动关闭

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#property:inMemory():kotlin.Boolean`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`config.inMemory`

预期断言：`assertTrue(config.inMemory)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 34 · com.lzq.dawn.room.DatabaseConfig#val journalMode: androidx.room.RoomDatabase.JournalMode?

用途：日志模式；截断模式关闭预写日志，底层默认还受安卓系统属性影响

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#property:journalMode():androidx.room.RoomDatabase.JournalMode?`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`config.journalMode`

预期断言：`assertEquals(RoomDatabase.JournalMode.TRUNCATE, config.journalMode)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 35 · com.lzq.dawn.room.DatabaseConfig#val migrations: kotlin.collections.List<androidx.room.migration.Migration>

用途：升级路径列表；同一迁移对象去重；必须在首次构建前注册类型级迁移

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#property:migrations():kotlin.collections.List<androidx.room.migration.Migration>`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`config.migrations`

预期断言：`assertEquals(listOf(ROOM_MIGRATION_1_2), config.migrations)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 36 · com.lzq.dawn.room.DatabaseConfig#val name: kotlin.String

用途：持久化文件名或内存实例键；持久化不能为空，内存库可以使用默认空键

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#property:name():kotlin.String`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`config.name`

预期断言：`assertEquals("配置快照", config.name)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 37 · com.lzq.dawn.room.DatabaseConfig#val queryCallback: androidx.room.RoomDatabase.QueryCallback?

用途：真实查询的语句和绑定参数观察者；必须同时提供观察执行器，注意敏感数据

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#property:queryCallback():androidx.room.RoomDatabase.QueryCallback?`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`config.queryCallback`

预期断言：`assertSame(observer, config.queryCallback)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 38 · com.lzq.dawn.room.DatabaseConfig#val queryCallbackExecutor: java.util.concurrent.Executor?

用途：查询观察者的执行器；没有观察者时不使用，由创建者释放

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#property:queryCallbackExecutor():java.util.concurrent.Executor?`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`config.queryCallbackExecutor`

预期断言：`assertSame(observerExecutor, config.queryCallbackExecutor)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 39 · com.lzq.dawn.room.DatabaseConfig#val queryExecutor: java.util.concurrent.Executor?

用途：查询与部分数据库内部工作的执行器；由创建者负责关闭，不能提前终止

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#property:queryExecutor():java.util.concurrent.Executor?`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`config.queryExecutor`

预期断言：`assertSame(query, config.queryExecutor)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 40 · com.lzq.dawn.room.DatabaseConfig#val transactionExecutor: java.util.concurrent.Executor?

用途：挂起事务写入的执行器；由创建者负责关闭，不等同事务块调用线程

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#property:transactionExecutor():java.util.concurrent.Executor?`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`config.transactionExecutor`

预期断言：`assertSame(transaction, config.transactionExecutor)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 41 · com.lzq.dawn.room.DatabaseConfig#toString(): kotlin.String

用途：提供数据类属性快照文本，不应用于含敏感数据的无控制日志

完整稳定标识：`com.lzq.dawn.room.DatabaseConfig#toString()Ljava/lang/String;`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.databaseConfigConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`config.toString()`

预期断言：`assertEquals(expectedText, config.toString())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 42 · com.lzq.dawn.room.DawnDatabaseManager

用途：构造或消费公开数据库类型，实际写入读回验证生成与初始化边界

完整稳定标识：`com.lzq.dawn.room.DawnDatabaseManager`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomRegistrationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomRegistrationTest.managerSimpleAndFullGetReusePersistentDataAfterNamedClose`

调用：`DawnDatabaseManager.get(RoomCatalogDatabase::class.java, name)`

预期断言：`assertEquals(listOf(RoomCatalogNote(1, "持久数据", 1)), reopened.notes().all())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 43 · com.lzq.dawn.room.DawnDatabaseManager#clear(dbClass: java.lang.Class<out androidx.room.RoomDatabase>): kotlin.Unit

用途：按接收者执行清表或注销实例；精确生命周期区别见主说明

完整稳定标识：`com.lzq.dawn.room.DawnDatabaseManager#clear(Ljava/lang/Class;)V`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomRegistrationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomRegistrationTest.managerSimpleAndFullGetReusePersistentDataAfterNamedClose`

调用：`DawnDatabaseManager.clear(RoomCatalogDatabase::class.java)`

预期断言：`assertFalse(reopened.isOpen)`

参数：

- `dbClass`：带数据库注解且处理器已生成实现的公开抽象数据库类型

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 44 · com.lzq.dawn.room.DawnDatabaseManager#clear(dbClass: java.lang.Class<out androidx.room.RoomDatabase>, name: kotlin.String): kotlin.Unit

用途：按接收者执行清表或注销实例；精确生命周期区别见主说明

完整稳定标识：`com.lzq.dawn.room.DawnDatabaseManager#clear(Ljava/lang/Class;Ljava/lang/String;)V`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomRegistrationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomRegistrationTest.managerSimpleAndFullGetReusePersistentDataAfterNamedClose`

调用：`DawnDatabaseManager.clear(RoomCatalogDatabase::class.java, name)`

预期断言：`assertFalse(first.isOpen)`

参数：

- `dbClass`：带数据库注解且处理器已生成实现的公开抽象数据库类型
- `name`：持久化文件名或内存实例键；持久化不能为空，内存库可以使用默认空键

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 45 · com.lzq.dawn.room.DawnDatabaseManager#get(dbClass: java.lang.Class<T>, config: com.lzq.dawn.room.DatabaseConfig): T

用途：按完整重载的类型和名称取实例；管理器与门面注册前提不同

完整稳定标识：`com.lzq.dawn.room.DawnDatabaseManager#get(Ljava/lang/Class;Lcom/lzq/dawn/room/DatabaseConfig;)Landroidx/room/RoomDatabase;`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomRegistrationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomRegistrationTest.managerSimpleAndFullGetReusePersistentDataAfterNamedClose`

调用：`DawnDatabaseManager.get(RoomCatalogDatabase::class.java, changedConfig)`

预期断言：`assertSame(first, DawnDatabaseManager.get(RoomCatalogDatabase::class.java, changedConfig))`

参数：

- `dbClass`：带数据库注解且处理器已生成实现的公开抽象数据库类型
- `config`：完整配置；相同数据库类型和名称已存在时复用旧实例，新配置不会重新应用

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 46 · com.lzq.dawn.room.DawnDatabaseManager#get(dbClass: java.lang.Class<T>, name: kotlin.String): T

用途：按完整重载的类型和名称取实例；管理器与门面注册前提不同

完整稳定标识：`com.lzq.dawn.room.DawnDatabaseManager#get(Ljava/lang/Class;Ljava/lang/String;)Landroidx/room/RoomDatabase;`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomRegistrationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomRegistrationTest.managerSimpleAndFullGetReusePersistentDataAfterNamedClose`

调用：`DawnDatabaseManager.get(RoomCatalogDatabase::class.java, name)`

预期断言：`assertEquals(listOf(RoomCatalogNote(1, "持久数据", 1)), reopened.notes().all())`

参数：

- `dbClass`：带数据库注解且处理器已生成实现的公开抽象数据库类型
- `name`：持久化文件名或内存实例键；持久化不能为空，内存库可以使用默认空键

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 47 · com.lzq.dawn.room.DawnDatabaseManager#registerMigrations(dbClass: java.lang.Class<out androidx.room.RoomDatabase>, vararg items: kotlin.Array<out androidx.room.migration.Migration>): kotlin.Unit

用途：首次构建前为指定数据库类型登记升级路径

完整稳定标识：`com.lzq.dawn.room.DawnDatabaseManager#registerMigrations(Ljava/lang/Class;[Landroidx/room/migration/Migration;)V`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomMigrationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomMigrationTest.managerRegisteredMigrationsAreAppliedBeforeFirstConstruction`

调用：`DawnDatabaseManager.registerMigrations(RoomMigrationDatabase::class.java,`

预期断言：`assertEquals(listOf(RoomCatalogNote(7, "迁移前", 0)), db.notes().all())`

参数：

- `dbClass`：带数据库注解且处理器已生成实现的公开抽象数据库类型
- `items`：类型级迁移可变参数；该类型首次构建后冻结，按名称清理不会解冻

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 48 · com.lzq.dawn.room.DawnRoom

用途：构造或消费公开数据库类型，实际写入读回验证生成与初始化边界

完整稳定标识：`com.lzq.dawn.room.DawnRoom`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomRegistrationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomRegistrationTest.namedDatabasesReuseSameKeyAndKeepDifferentNamesIsolated`

调用：`DawnRoom.register<RoomCatalogDatabase>`

预期断言：`assertNotSame(first, second)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 49 · com.lzq.dawn.room.DawnRoom#clear(cls: java.lang.Class<out androidx.room.RoomDatabase>): kotlin.Unit

用途：按接收者执行清表或注销实例；精确生命周期区别见主说明

完整稳定标识：`com.lzq.dawn.room.DawnRoom#clear(Ljava/lang/Class;)V`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomRegistrationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomRegistrationTest.initializedRegistrationIsIgnoredAndNamedClearLeavesOtherNameAlive`

调用：`DawnRoom.clear(RoomCatalogDatabase::class.java)`

预期断言：`assertFalse(second.isOpen)`

参数：

- `cls`：数据库类型；清理只针对该类型，不扫描其他应用或文件

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 50 · com.lzq.dawn.room.DawnRoom#clear(cls: java.lang.Class<out androidx.room.RoomDatabase>, name: kotlin.String): kotlin.Unit

用途：按接收者执行清表或注销实例；精确生命周期区别见主说明

完整稳定标识：`com.lzq.dawn.room.DawnRoom#clear(Ljava/lang/Class;Ljava/lang/String;)V`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomRegistrationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomRegistrationTest.initializedRegistrationIsIgnoredAndNamedClearLeavesOtherNameAlive`

调用：`DawnRoom.clear(RoomCatalogDatabase::class.java, firstName)`

预期断言：`assertFalse(first.isOpen)`

参数：

- `cls`：数据库类型；清理只针对该类型，不扫描其他应用或文件
- `name`：持久化文件名或内存实例键；持久化不能为空，内存库可以使用默认空键

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 51 · com.lzq.dawn.room.DawnRoom#get(): T

用途：按完整重载的类型和名称取实例；管理器与门面注册前提不同

完整稳定标识：`com.lzq.dawn.room.DawnRoom#get()Landroidx/room/RoomDatabase;`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomRegistrationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomRegistrationTest.defaultEmptyNameWorksOnlyForExplicitInMemoryRegistration`

调用：`DawnRoom.get<RoomCatalogDatabase>()`

预期断言：`assertSame(db, DawnRoom.get<RoomCatalogDatabase>(""))`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。 本声明被编译器内联，需公开产物映射与消费者编译调试属性绑定，不能伪造普通调用指令。

## 52 · com.lzq.dawn.room.DawnRoom#get(name: kotlin.String): T

用途：按完整重载的类型和名称取实例；管理器与门面注册前提不同

完整稳定标识：`com.lzq.dawn.room.DawnRoom#get(Ljava/lang/String;)Landroidx/room/RoomDatabase;`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomRegistrationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomRegistrationTest.namedDatabasesReuseSameKeyAndKeepDifferentNamesIsolated`

调用：`DawnRoom.get<RoomCatalogDatabase>(firstName)`

预期断言：`assertNotSame(first, second)`

参数：

- `name`：持久化文件名或内存实例键；持久化不能为空，内存库可以使用默认空键

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。 本声明被编译器内联，需公开产物映射与消费者编译调试属性绑定，不能伪造普通调用指令。

## 53 · com.lzq.dawn.room.DawnRoom#merge(a: com.lzq.dawn.room.DatabaseConfig?, b: com.lzq.dawn.room.DatabaseConfig): com.lzq.dawn.room.DatabaseConfig

用途：合并首次构建前的两份配置；当前公开版三个字段回归仍失败

完整稳定标识：`com.lzq.dawn.room.DawnRoom#merge(Lcom/lzq/dawn/room/DatabaseConfig;Lcom/lzq/dawn/room/DatabaseConfig;)Lcom/lzq/dawn/room/DatabaseConfig;`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.mergePreservesExplicitReleaseSafetyOverride`

调用：`DawnRoom.merge(previous, next)`

预期断言：`assertFalse("显式关闭安全守卫的配置在合并后应保留", merged.enforceReleaseSafety)`

参数：

- `a`：合并前配置，可以为空；为空时直接复用新配置对象
- `b`：后注册的完整配置；布尔项和可空项的合并规则见主说明，当前公开版存在三字段丢失缺陷

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 54 · com.lzq.dawn.room.DawnRoom#prewarm(): kotlin.Unit

用途：提前构建已注册数据库实例，不保证打开底层连接

完整稳定标识：`com.lzq.dawn.room.DawnRoom#prewarm()V`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomRegistrationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomRegistrationTest.prewarmBuildsInstanceButOpeningAndStatusHaveSeparateEffects`

调用：`DawnRoom.prewarm<RoomCatalogDatabase>()`

预期断言：`assertEquals(2, status.version)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。 本声明被编译器内联，需公开产物映射与消费者编译调试属性绑定，不能伪造普通调用指令。

## 55 · com.lzq.dawn.room.DawnRoom#val configs: kotlin.collections.MutableMap<kotlin.Pair<java.lang.Class<out androidx.room.RoomDatabase>, kotlin.String>, com.lzq.dawn.room.DatabaseConfig>

用途：读取数据库入口管理状态；不直接修改共享容器

完整稳定标识：`com.lzq.dawn.room.DawnRoom#property:configs():kotlin.collections.MutableMap<kotlin.Pair<java.lang.Class<out androidx.room.RoomDatabase>, kotlin.String>, com.lzq.dawn.room.DatabaseConfig>`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomRegistrationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomRegistrationTest.defaultEmptyNameWorksOnlyForExplicitInMemoryRegistration`

调用：`DawnRoom.configs`

预期断言：`assertTrue(DawnRoom.configs.containsKey(RoomCatalogDatabase::class.java to ""))`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 56 · com.lzq.dawn.room.DawnRoom#val initialized: kotlin.collections.MutableSet<kotlin.Pair<java.lang.Class<out androidx.room.RoomDatabase>, kotlin.String>>

用途：入口是否通过取库记录过该键；状态查询本身能开库但不写入此标记

完整稳定标识：`com.lzq.dawn.room.DawnRoom#property:initialized():kotlin.collections.MutableSet<kotlin.Pair<java.lang.Class<out androidx.room.RoomDatabase>, kotlin.String>>`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomRegistrationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomRegistrationTest.defaultEmptyNameWorksOnlyForExplicitInMemoryRegistration`

调用：`DawnRoom.initialized`

预期断言：`assertTrue(DawnRoom.initialized.contains(RoomCatalogDatabase::class.java to ""))`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 57 · com.lzq.dawn.room.DawnRoom#val manager: com.lzq.dawn.room.DawnDatabaseManager

用途：读取数据库入口管理状态；不直接修改共享容器

完整稳定标识：`com.lzq.dawn.room.DawnRoom#property:manager():com.lzq.dawn.room.DawnDatabaseManager`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomRegistrationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomRegistrationTest.facadeRequiresRegistrationBeforeBothGetOverloadsAndStatus`

调用：`DawnRoom.manager`

预期断言：`assertSame(DawnDatabaseManager, DawnRoom.manager)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 58 · com.lzq.dawn.room.DawnRoom#register(builder: kotlin.Function1<com.lzq.dawn.room.DawnRoomBuilder, kotlin.Unit>): kotlin.Unit

用途：首次取库前注册完整命名配置和升级路径

完整稳定标识：`com.lzq.dawn.room.DawnRoom#register(Lkotlin/jvm/functions/Function1;)V`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomRegistrationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomRegistrationTest.namedDatabasesReuseSameKeyAndKeepDifferentNamesIsolated`

调用：`DawnRoom.register<RoomCatalogDatabase>`

预期断言：`assertNotSame(first, second)`

参数：

- `builder`：配置代码块；首次取库前完整注册，不在并发线程修改公开配置容器

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。 本声明被编译器内联，需公开产物映射与消费者编译调试属性绑定，不能伪造普通调用指令。

## 59 · com.lzq.dawn.room.DawnRoom#status(cls: java.lang.Class<out androidx.room.RoomDatabase>, name: kotlin.String): com.lzq.dawn.room.DawnRoom.DawnRoomStatus

用途：在工作线程开库并返回名称、初始化标记、迁移数、日志配置及实际版本快照

完整稳定标识：`com.lzq.dawn.room.DawnRoom#status(Ljava/lang/Class;Ljava/lang/String;)Lcom/lzq/dawn/room/DawnRoom$DawnRoomStatus;`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomRegistrationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomRegistrationTest.prewarmBuildsInstanceButOpeningAndStatusHaveSeparateEffects`

调用：`DawnRoom.status(RoomCatalogDatabase::class.java, name)`

预期断言：`assertEquals(2, status.version)`

参数：

- `cls`：数据库类型；清理只针对该类型，不扫描其他应用或文件
- `name`：持久化文件名或内存实例键；持久化不能为空，内存库可以使用默认空键

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 60 · com.lzq.dawn.room.DawnRoom$DawnRoomStatus

用途：构造或消费公开数据库类型，实际写入读回验证生成与初始化边界

完整稳定标识：`com.lzq.dawn.room.DawnRoom$DawnRoomStatus`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.statusConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`DawnRoom.DawnRoomStatus("状态快照", true, 1, RoomDatabase.JournalMode.TRUNCATE, 2)`

预期断言：`assertTrue(status.equals(duplicate))`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 61 · com.lzq.dawn.room.DawnRoom$DawnRoomStatus#DawnRoom.DawnRoomStatus(name: kotlin.String, initialized: kotlin.Boolean, migrationsCount: kotlin.Int, journalMode: androidx.room.RoomDatabase.JournalMode?, version: kotlin.Int)

用途：构造或消费公开数据库类型，实际写入读回验证生成与初始化边界

完整稳定标识：`com.lzq.dawn.room.DawnRoom$DawnRoomStatus#<init>(Ljava/lang/String;ZILandroidx/room/RoomDatabase$JournalMode;I)V`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.statusConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`DawnRoom.DawnRoomStatus("状态快照", true, 1, RoomDatabase.JournalMode.TRUNCATE, 2)`

预期断言：`assertTrue(status.equals(duplicate))`

参数：

- `name`：持久化文件名或内存实例键；持久化不能为空，内存库可以使用默认空键
- `initialized`：入口是否通过取库记录过该键；状态查询本身能开库但不写入此标记
- `migrationsCount`：当前配置迁移列表数量，不是类型级迁移注册表总量
- `journalMode`：日志模式；截断模式关闭预写日志，底层默认还受安卓系统属性影响
- `version`：模式版本快照，不会随数据库未来变化而自动更新

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 62 · com.lzq.dawn.room.DawnRoom$DawnRoomStatus#component1(): kotlin.String

用途：按构造参数顺序提取数据类属性，用于显式配置或状态解构

完整稳定标识：`com.lzq.dawn.room.DawnRoom$DawnRoomStatus#component1()Ljava/lang/String;`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.statusConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`status.component1()`

预期断言：`assertEquals("状态快照", status.component1())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 63 · com.lzq.dawn.room.DawnRoom$DawnRoomStatus#component2(): kotlin.Boolean

用途：按构造参数顺序提取数据类属性，用于显式配置或状态解构

完整稳定标识：`com.lzq.dawn.room.DawnRoom$DawnRoomStatus#component2()Z`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.statusConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`status.component2()`

预期断言：`assertTrue(status.component2())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 64 · com.lzq.dawn.room.DawnRoom$DawnRoomStatus#component3(): kotlin.Int

用途：按构造参数顺序提取数据类属性，用于显式配置或状态解构

完整稳定标识：`com.lzq.dawn.room.DawnRoom$DawnRoomStatus#component3()I`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.statusConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`status.component3()`

预期断言：`assertEquals(1, status.component3())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 65 · com.lzq.dawn.room.DawnRoom$DawnRoomStatus#component4(): androidx.room.RoomDatabase.JournalMode?

用途：按构造参数顺序提取数据类属性，用于显式配置或状态解构

完整稳定标识：`com.lzq.dawn.room.DawnRoom$DawnRoomStatus#component4()Landroidx/room/RoomDatabase$JournalMode;`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.statusConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`status.component4()`

预期断言：`assertEquals(RoomDatabase.JournalMode.TRUNCATE, status.component4())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 66 · com.lzq.dawn.room.DawnRoom$DawnRoomStatus#component5(): kotlin.Int

用途：按构造参数顺序提取数据类属性，用于显式配置或状态解构

完整稳定标识：`com.lzq.dawn.room.DawnRoom$DawnRoomStatus#component5()I`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.statusConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`status.component5()`

预期断言：`assertEquals(2, status.component5())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 67 · com.lzq.dawn.room.DawnRoom$DawnRoomStatus#copy(name: kotlin.String = …, initialized: kotlin.Boolean = …, migrationsCount: kotlin.Int = …, journalMode: androidx.room.RoomDatabase.JournalMode? = …, version: kotlin.Int = …): com.lzq.dawn.room.DawnRoom.DawnRoomStatus

用途：复制数据类各属性，允许显式覆盖，引用属性不深拷贝

完整稳定标识：`com.lzq.dawn.room.DawnRoom$DawnRoomStatus#copy(Ljava/lang/String;ZILandroidx/room/RoomDatabase$JournalMode;I)Lcom/lzq/dawn/room/DawnRoom$DawnRoomStatus;`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.statusConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`status.copy("状态快照", true, 1, RoomDatabase.JournalMode.TRUNCATE, 2)`

预期断言：`assertTrue(status.equals(duplicate))`

参数：

- `name`：持久化文件名或内存实例键；持久化不能为空，内存库可以使用默认空键；有语言默认值
- `initialized`：入口是否通过取库记录过该键；状态查询本身能开库但不写入此标记；有语言默认值
- `migrationsCount`：当前配置迁移列表数量，不是类型级迁移注册表总量；有语言默认值
- `journalMode`：日志模式；截断模式关闭预写日志，底层默认还受安卓系统属性影响；有语言默认值
- `version`：模式版本快照，不会随数据库未来变化而自动更新；有语言默认值

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 68 · com.lzq.dawn.room.DawnRoom$DawnRoomStatus#equals(other: kotlin.Any?): kotlin.Boolean

用途：按数据类全部构造属性比较，空对象或不同属性不相等

完整稳定标识：`com.lzq.dawn.room.DawnRoom$DawnRoomStatus#equals(Ljava/lang/Object;)Z`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.statusConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`status.equals(duplicate)`

预期断言：`assertTrue(status.equals(duplicate))`

参数：

- `other`：比较对象；数据类按全部构造属性比较，执行器和回调仍按其自身相等语义处理

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 69 · com.lzq.dawn.room.DawnRoom$DawnRoomStatus#hashCode(): kotlin.Int

用途：为相等的数据类属性值生成一致哈希，用于集合键

完整稳定标识：`com.lzq.dawn.room.DawnRoom$DawnRoomStatus#hashCode()I`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.statusConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`status.hashCode()`

预期断言：`assertEquals(status.hashCode(), duplicate.hashCode())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 70 · com.lzq.dawn.room.DawnRoom$DawnRoomStatus#val initialized: kotlin.Boolean

用途：入口是否通过取库记录过该键；状态查询本身能开库但不写入此标记

完整稳定标识：`com.lzq.dawn.room.DawnRoom$DawnRoomStatus#property:initialized():kotlin.Boolean`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.statusConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`status.initialized`

预期断言：`assertTrue(status.initialized)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 71 · com.lzq.dawn.room.DawnRoom$DawnRoomStatus#val journalMode: androidx.room.RoomDatabase.JournalMode?

用途：日志模式；截断模式关闭预写日志，底层默认还受安卓系统属性影响

完整稳定标识：`com.lzq.dawn.room.DawnRoom$DawnRoomStatus#property:journalMode():androidx.room.RoomDatabase.JournalMode?`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.statusConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`status.journalMode`

预期断言：`assertEquals(RoomDatabase.JournalMode.TRUNCATE, status.journalMode)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 72 · com.lzq.dawn.room.DawnRoom$DawnRoomStatus#val migrationsCount: kotlin.Int

用途：当前配置迁移列表数量，不是类型级迁移注册表总量

完整稳定标识：`com.lzq.dawn.room.DawnRoom$DawnRoomStatus#property:migrationsCount():kotlin.Int`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.statusConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`status.migrationsCount`

预期断言：`assertEquals(1, status.migrationsCount)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 73 · com.lzq.dawn.room.DawnRoom$DawnRoomStatus#val name: kotlin.String

用途：持久化文件名或内存实例键；持久化不能为空，内存库可以使用默认空键

完整稳定标识：`com.lzq.dawn.room.DawnRoom$DawnRoomStatus#property:name():kotlin.String`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.statusConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`status.name`

预期断言：`assertEquals("状态快照", status.name)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 74 · com.lzq.dawn.room.DawnRoom$DawnRoomStatus#val version: kotlin.Int

用途：模式版本快照，不会随数据库未来变化而自动更新

完整稳定标识：`com.lzq.dawn.room.DawnRoom$DawnRoomStatus#property:version():kotlin.Int`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.statusConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`status.version`

预期断言：`assertEquals(2, status.version)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 75 · com.lzq.dawn.room.DawnRoom$DawnRoomStatus#toString(): kotlin.String

用途：提供数据类属性快照文本，不应用于含敏感数据的无控制日志

完整稳定标识：`com.lzq.dawn.room.DawnRoom$DawnRoomStatus#toString()Ljava/lang/String;`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.statusConstructorComponentsCopyEqualityAndTextPreserveAllFields`

调用：`status.toString()`

预期断言：`assertEquals("DawnRoomStatus(name=状态快照, initialized=true, migrationsCount=1, journalMode=TRUNCATE, version=2)", status.toString())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 76 · com.lzq.dawn.room.DawnRoomBuilder

用途：构造或消费公开数据库类型，实际写入读回验证生成与初始化边界

完整稳定标识：`com.lzq.dawn.room.DawnRoomBuilder`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderDefaultsRequirePersistentNameAndKeepSafetyEnabled`

调用：`DawnRoomBuilder()`

预期断言：`assertEquals(DatabaseConfig(name = ""), config)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 77 · com.lzq.dawn.room.DawnRoomBuilder#DawnRoomBuilder()

用途：构造或消费公开数据库类型，实际写入读回验证生成与初始化边界

完整稳定标识：`com.lzq.dawn.room.DawnRoomBuilder#<init>()V`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderDefaultsRequirePersistentNameAndKeepSafetyEnabled`

调用：`DawnRoomBuilder()`

预期断言：`assertEquals(DatabaseConfig(name = ""), config)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 78 · com.lzq.dawn.room.DawnRoomBuilder#migrations(vararg m: kotlin.Array<out androidx.room.migration.Migration>): kotlin.Unit

用途：向构建器集合增加并按同一迁移对象去重

完整稳定标识：`com.lzq.dawn.room.DawnRoomBuilder#migrations([Landroidx/room/migration/Migration;)V`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`migrations(ROOM_MIGRATION_1_2, ROOM_MIGRATION_1_2)`

预期断言：`assertEquals(listOf(ROOM_MIGRATION_1_2), builder.migrations.toList())`

参数：

- `m`：迁移可变参数；构建器使用集合去重后转成不可变配置的列表

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 79 · com.lzq.dawn.room.DawnRoomBuilder#var allowMainThreadQueries: kotlin.Boolean

用途：请求允许同步主线程访问；只有安全守卫显式关闭才生效，生产应用应保持关闭

完整稳定标识：`com.lzq.dawn.room.DawnRoomBuilder#property:allowMainThreadQueries():kotlin.Boolean`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`builder.allowMainThreadQueries`

预期断言：`assertTrue(builder.allowMainThreadQueries)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 80 · com.lzq.dawn.room.DawnRoomBuilder#var autoCloseTimeUnit: java.util.concurrent.TimeUnit?

用途：自动关闭的时间单位；仅超时与单位都非空时配置才生效

完整稳定标识：`com.lzq.dawn.room.DawnRoomBuilder#property:autoCloseTimeUnit():java.util.concurrent.TimeUnit?`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`builder.autoCloseTimeUnit`

预期断言：`assertEquals(TimeUnit.SECONDS, builder.autoCloseTimeUnit)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 81 · com.lzq.dawn.room.DawnRoomBuilder#var autoCloseTimeoutMs: kotlin.Long?

用途：空闲自动关闭时长；名称虽含毫秒，实际数值与时间单位原样传递，必须非负且与单位一起提供

完整稳定标识：`com.lzq.dawn.room.DawnRoomBuilder#property:autoCloseTimeoutMs():kotlin.Long?`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`builder.autoCloseTimeoutMs`

预期断言：`assertEquals(11L, builder.autoCloseTimeoutMs)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 82 · com.lzq.dawn.room.DawnRoomBuilder#var callback: androidx.room.RoomDatabase.Callback?

用途：数据库创建与打开回调；自动关闭后的重开会再次执行打开回调

完整稳定标识：`com.lzq.dawn.room.DawnRoomBuilder#property:callback():androidx.room.RoomDatabase.Callback?`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`builder.callback`

预期断言：`assertSame(callback, builder.callback)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 83 · com.lzq.dawn.room.DawnRoomBuilder#var destructiveMigration: kotlin.Boolean

用途：迁移缺失时删除并重建受数据库管理的表；需要显式关闭安全守卫，会丢失业务数据

完整稳定标识：`com.lzq.dawn.room.DawnRoomBuilder#property:destructiveMigration():kotlin.Boolean`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`builder.destructiveMigration`

预期断言：`assertTrue(builder.destructiveMigration)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 84 · com.lzq.dawn.room.DawnRoomBuilder#var enableMultiInstanceInvalidation: kotlin.Boolean

用途：对同名持久化文件启用跨实例失效通知；需要真实安卓服务验证

完整稳定标识：`com.lzq.dawn.room.DawnRoomBuilder#property:enableMultiInstanceInvalidation():kotlin.Boolean`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`builder.enableMultiInstanceInvalidation`

预期断言：`assertTrue(builder.enableMultiInstanceInvalidation)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 85 · com.lzq.dawn.room.DawnRoomBuilder#var enforceReleaseSafety: kotlin.Boolean

用途：默认真；无条件禁用主线程访问和破坏性迁移，并不检查构建是否发布版

完整稳定标识：`com.lzq.dawn.room.DawnRoomBuilder#property:enforceReleaseSafety():kotlin.Boolean`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`builder.enforceReleaseSafety`

预期断言：`assertFalse(builder.enforceReleaseSafety)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 86 · com.lzq.dawn.room.DawnRoomBuilder#var inMemory: kotlin.Boolean

用途：仅在进程内保存数据；关闭实例后数据丢失，不能组合自动关闭

完整稳定标识：`com.lzq.dawn.room.DawnRoomBuilder#property:inMemory():kotlin.Boolean`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`builder.inMemory`

预期断言：`assertTrue(builder.inMemory)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 87 · com.lzq.dawn.room.DawnRoomBuilder#var journalMode: androidx.room.RoomDatabase.JournalMode?

用途：日志模式；截断模式关闭预写日志，底层默认还受安卓系统属性影响

完整稳定标识：`com.lzq.dawn.room.DawnRoomBuilder#property:journalMode():androidx.room.RoomDatabase.JournalMode?`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`builder.journalMode`

预期断言：`assertEquals(RoomDatabase.JournalMode.TRUNCATE, builder.journalMode)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 88 · com.lzq.dawn.room.DawnRoomBuilder#val migrations: kotlin.collections.MutableSet<androidx.room.migration.Migration>

用途：升级路径列表；同一迁移对象去重；必须在首次构建前注册类型级迁移

完整稳定标识：`com.lzq.dawn.room.DawnRoomBuilder#property:migrations():kotlin.collections.MutableSet<androidx.room.migration.Migration>`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`builder.migrations`

预期断言：`assertEquals(listOf(ROOM_MIGRATION_1_2), builder.migrations.toList())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 89 · com.lzq.dawn.room.DawnRoomBuilder#var name: kotlin.String

用途：持久化文件名或内存实例键；持久化不能为空，内存库可以使用默认空键

完整稳定标识：`com.lzq.dawn.room.DawnRoomBuilder#property:name():kotlin.String`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`builder.name`

预期断言：`assertEquals("配置快照", builder.name)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 90 · com.lzq.dawn.room.DawnRoomBuilder#var queryCallback: androidx.room.RoomDatabase.QueryCallback?

用途：真实查询的语句和绑定参数观察者；必须同时提供观察执行器，注意敏感数据

完整稳定标识：`com.lzq.dawn.room.DawnRoomBuilder#property:queryCallback():androidx.room.RoomDatabase.QueryCallback?`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`builder.queryCallback`

预期断言：`assertSame(observer, builder.queryCallback)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 91 · com.lzq.dawn.room.DawnRoomBuilder#var queryCallbackExecutor: java.util.concurrent.Executor?

用途：查询观察者的执行器；没有观察者时不使用，由创建者释放

完整稳定标识：`com.lzq.dawn.room.DawnRoomBuilder#property:queryCallbackExecutor():java.util.concurrent.Executor?`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`builder.queryCallbackExecutor`

预期断言：`assertSame(observerExecutor, builder.queryCallbackExecutor)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 92 · com.lzq.dawn.room.DawnRoomBuilder#var queryExecutor: java.util.concurrent.Executor?

用途：查询与部分数据库内部工作的执行器；由创建者负责关闭，不能提前终止

完整稳定标识：`com.lzq.dawn.room.DawnRoomBuilder#property:queryExecutor():java.util.concurrent.Executor?`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`builder.queryExecutor`

预期断言：`assertSame(query, builder.queryExecutor)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 93 · com.lzq.dawn.room.DawnRoomBuilder#var transactionExecutor: java.util.concurrent.Executor?

用途：挂起事务写入的执行器；由创建者负责关闭，不等同事务块调用线程

完整稳定标识：`com.lzq.dawn.room.DawnRoomBuilder#property:transactionExecutor():java.util.concurrent.Executor?`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderCopiesEveryConfiguredValueAndDeduplicatesSameMigration`

调用：`builder.transactionExecutor`

预期断言：`assertSame(transaction, builder.transactionExecutor)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 94 · com.lzq.dawn.room.DawnRoomBuilder#toConfig(): com.lzq.dawn.room.DatabaseConfig

用途：将构建器各属性转成完整不可变配置快照

完整稳定标识：`com.lzq.dawn.room.DawnRoomBuilder#toConfig()Lcom/lzq/dawn/room/DatabaseConfig;`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomConfigurationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomConfigurationTest.builderDefaultsRequirePersistentNameAndKeepSafetyEnabled`

调用：`builder.toConfig()`

预期断言：`assertEquals(DatabaseConfig(name = ""), config)`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 95 · com.lzq.dawn.room.DawnRoomDatabase

用途：构造或消费公开数据库类型，实际写入读回验证生成与初始化边界

完整稳定标识：`com.lzq.dawn.room.DawnRoomDatabase`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomRegistrationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomRegistrationTest.generatedImplementationFactoryConstructsUsablePublicDatabaseAndDao`

调用：`RoomCatalogDatabase_Impl()`

预期断言：`assertEquals(listOf(RoomCatalogNote(1, "直接生成实现", 1)), db.notes().all())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 96 · com.lzq.dawn.room.DawnRoomDatabase#DawnRoomDatabase()

用途：构造或消费公开数据库类型，实际写入读回验证生成与初始化边界

完整稳定标识：`com.lzq.dawn.room.DawnRoomDatabase#<init>()V`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomRegistrationTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomRegistrationTest.generatedImplementationFactoryConstructsUsablePublicDatabaseAndDao`

调用：`RoomCatalogDatabase_Impl()`

预期断言：`assertEquals(listOf(RoomCatalogNote(1, "直接生成实现", 1)), db.notes().all())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 97 · com.lzq.dawn.room.DawnRoomDatabase#clear(): kotlin.Unit

用途：按接收者执行清表或注销实例；精确生命周期区别见主说明

完整稳定标识：`com.lzq.dawn.room.DawnRoomDatabase#clear()V`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomCrudTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomCrudTest.transactionCommitsAllWritesAndClearKeepsDatabaseOpen`

调用：`db.clear()`

预期断言：`assertEquals(emptyList<RoomCatalogNote>(), db.notes().all())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。

## 98 · com.lzq.dawn.room.DawnRoomDatabase#inTransaction(block: kotlin.Function1<T, kotlin.Unit>): kotlin.Unit

用途：对正确数据库类型执行同步事务，成功提交、异常回滚

完整稳定标识：`com.lzq.dawn.room.DawnRoomDatabase#inTransaction(Lkotlin/jvm/functions/Function1;)V`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomCrudTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomCrudTest.transactionExceptionRollsBackOnlyUncommittedRows`

调用：`db.inTransaction<RoomCatalogDatabase>`

预期断言：`assertEquals(listOf(RoomCatalogNote(1, "事务前", 1)), db.notes().all())`

参数：

- `block`：不能挂起的同步事务代码块；泛型必须与接收者真实数据库类型相符，异常向外传播并回滚

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。 本声明被编译器内联，需公开产物映射与消费者编译调试属性绑定，不能伪造普通调用指令。

## 99 · com.lzq.dawn.room.DawnRoomDatabase#version(): kotlin.Int

用途：打开数据库并返回实际模式版本，可能触发迁移

完整稳定标识：`com.lzq.dawn.room.DawnRoomDatabase#version()I`

[实际调用与完整方法](../../app/src/test/java/com/example/duskmvx/catalog/room/RoomCrudTest.kt)；测试方法：`com.example.duskmvx.catalog.room.RoomCrudTest.transactionCommitsAllWritesAndClearKeepsDatabaseOpen`

调用：`db.version()`

预期断言：`assertEquals(2, db.version())`

参数：无显式参数；接收者与初始化条件见主说明。

条件限制：配置在启动阶段串行注册；同步开库、查询、状态与事务在工作线程执行；关闭仅影响本组类型；自有执行器在数据库关闭后终止；只绑定所列具体语义，不把配置快照当成全部运行分支通过。
