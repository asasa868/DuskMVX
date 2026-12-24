# @projectName DuskMVX.scripts.tests
# @author Lzq
# @date Created by Lzq on 2026/12/24 12:11
# @version 2.11.0
# @description 为使用临时目录的脚本测试提供类级暂存目录，类结束时一次性送入系统回收站
"""测试临时目录的类级暂存：用例目录集中在暂存目录下，类结束时整棵暂存树只回收一次。"""
from pathlib import Path
import tempfile
import unittest

from scripts.recycle import RecycledTemporaryDirectory


class RecycledTestCase(unittest.TestCase):
    """临时目录建在类级暂存目录下，类结束时一次性送入系统回收站。

    系统回收入口单次调用有固定开销（macOS 的 trash 约 0.3 秒），逐用例回收会让脚本测试慢数倍；
    暂存只是集中存放，不删除任何内容，用例之间仍各自独占子目录。
    """

    staging_prefix = "duskmvx-staging-"

    @classmethod
    def setUpClass(cls):
        super().setUpClass()
        cls.staging = RecycledTemporaryDirectory(prefix=cls.staging_prefix)

    @classmethod
    def tearDownClass(cls):
        cls.staging.cleanup()
        super().tearDownClass()

    def temporary_directory(self, prefix):
        """新建本用例独占的临时目录并返回路径。"""
        return Path(tempfile.mkdtemp(prefix=prefix, dir=self.staging.name))
