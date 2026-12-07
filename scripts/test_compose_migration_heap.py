"""堆遍历必须区分模型字段、弱引用与借用的类元数据。"""
import struct
import unittest

from compose_migration_heap import audit


def fixture(relation):
    """生成最小堆，不依赖某个设备地址或真实业务对象数量。"""
    u4 = lambda value: struct.pack('>I', value)
    strings = {1: 'com/example/main_compose/content/ContentListViewModel',
               2: 'android/app/Activity', 3: 'com/lzq/dusk/content/ContentBindingActivity',
               4: 'java/lang/System', 5: 'java/lang/ref/Reference', 6: 'owned', 7: 'global', 8: 'referent'}
    records = []
    def record(tag, payload):
        records.append(struct.pack('>BII', tag, 0, len(payload)) + payload)
    for identity, value in strings.items():
        record(1, u4(identity) + value.encode())
    for identity, string in ((101, 1), (102, 2), (103, 3), (104, 4), (105, 5)):
        record(2, u4(identity) + u4(identity) + u4(0) + u4(string))
    def clazz(identity, parent=0, fields=(), statics=()):
        payload = u4(identity) + u4(0) + u4(parent) + bytes(24) + struct.pack('>H', 0)
        payload += struct.pack('>H', len(statics))
        for name, target in statics:
            payload += u4(name) + b'\x02' + u4(target)
        payload += struct.pack('>H', len(fields))
        for name in fields:
            payload += u4(name) + b'\x02'
        return b'\x20' + payload
    heap = clazz(101, fields=(6,)) + clazz(102) + clazz(103, parent=102)
    heap += clazz(104, statics=((7, 202),)) + clazz(105, fields=(8,))
    def instance(identity, kind, references=()):
        values = b''.join(u4(value) for value in references)
        return b'\x21' + u4(identity) + u4(0) + u4(kind) + u4(len(values)) + values
    target = {'strong': 202, 'class': 104, 'weak': 203}[relation]
    heap += instance(201, 101, (target,)) + instance(202, 103) + instance(203, 105, (202,))
    heap += b'\x05' + u4(201) + b'\x05' + u4(104)
    record(0x1C, heap)
    return b'JAVA PROFILE 1.0.3\0' + u4(4) + bytes(8) + b''.join(records)


class HeapOwnershipTest(unittest.TestCase):
    def parse(self, relation):
        class HeapFixture:
            def read_bytes(self):
                return fixture(relation)

            def __str__(self):
                return '内存测试堆'

        return audit(HeapFixture(), diagnose=True)

    def test_direct_activity_field_fails_and_reports_root(self):
        result = self.parse('strong')
        self.assertFalse(result['passed'])
        self.assertTrue(result['forbiddenPaths'])
        self.assertTrue(result['activityRetainers'][0]['paths'])

    def test_borrowed_class_does_not_imply_model_ownership_but_reports_static_root(self):
        result = self.parse('class')
        self.assertTrue(result['passed'])
        self.assertIn('类：java.lang.System', result['borrowedBoundaries'])
        self.assertTrue(any('global' in str(path) for path in result['activityRetainers'][0]['paths']))

    def test_weak_referent_is_not_a_strong_field(self):
        result = self.parse('weak')
        self.assertTrue(result['passed'])
        self.assertFalse(any('referent' in str(path) for path in result['activityRetainers'][0]['paths']))


if __name__ == '__main__':
    unittest.main()
