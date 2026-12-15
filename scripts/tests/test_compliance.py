# @projectName DuskMVX
# @author Lzq
# @date Created by Lzq on 2026/12/15 08:20
# @version 2.7.0
# @description 验证清单漂移、公告与不完整响应会阻止交付。
"""使用确定性响应验证联网检查的拒绝路径。"""
import unittest
from unittest.mock import Mock, patch

from scripts import compliance


class ComplianceTest(unittest.TestCase):
    def test_drift_blocks_without_overwriting(self):
        baseline = Mock()
        baseline.read_text.return_value = '{}'
        with self.assertRaises(ValueError):
            compliance.verify({'advisories': {}, 'permissions': ['CAMERA']}, baseline)
        baseline.write_text.assert_not_called()

    @patch.object(compliance, 'request', return_value=b'{"results":[]}')
    def test_short_response_fails(self, request):
        with self.assertRaises(ValueError):
            compliance.advisories(['group:artifact:1'])

    @patch.object(compliance, 'request', side_effect=[b'{"results":[{"vulns":[{"id":"A"}]}]}',
                                                     b'{"aliases":["CVE-test"]}'])
    def test_finding_even_blocks_regeneration(self, request):
        report = compliance.advisories(['group:artifact:1'])
        with self.assertRaisesRegex(ValueError, 'CVE-test'):
            compliance.verify({'advisories': report}, Mock(), True)

    @patch.object(compliance, 'request', return_value=b'{"results":[{}]}')
    def test_zero_findings(self, request):
        self.assertEqual({}, compliance.advisories(['group:artifact:1']))
