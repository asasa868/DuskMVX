<!--
@projectName DuskMVX.consumer27
@author Lzq
@date Created by Lzq on 2026/12/16
@version 2.7.0
@description 旧宿主公开契约消费夹具
-->
# consumer-2.7 外部消费夹具

此夹具保留 2.7 宿主使用的主库与界面库 API、主题和模块调用。升级验证只从候选仓库传入 2.8.0 版本与仓库路径，不改夹具源码，验证单测、Debug/Release 组装、POM 依赖和消费者混淆规则。

~~~bash
bash scripts/fixtures/consumer-2.7/verify.sh <渠道候选仓库绝对路径>
~~~

脚本同时回归 2.4 聚合坐标旧宿主和 2.6、2.7 两个宿主的聚合及直接双坐标接入。候选仓库应由 JITPACK=true 形态生成，完整报告位于各夹具 build/reports/。
