# @projectName DuskMVX.scripts
# @author Lzq
# @date Created by Lzq on 2026/12/15 16:36
# @version 2.8.0
# @description 校验对齐门禁的正反例
"""覆盖两种位宽、多个装载段、错误偏移及截断。"""
import struct
import unittest

from scripts.check_page_alignment import load_alignments


def library(wide, align, address=0):
    data = bytearray(256)
    data[:6] = b'ELF' + bytes([2 if wide else 1, 1])
    size = 56 if wide else 32
    struct.pack_into('<I', data, 32 if wide else 28, 64)
    struct.pack_into('<HH', data, 54 if wide else 42, size, 2)
    for index, value in enumerate((16384, align)):
        start = 64 + index * size
        struct.pack_into('<I', data, start, 1)
        struct.pack_into('<I', data, start + (16 if wide else 8), address)
        struct.pack_into('<I', data, start + (48 if wide else 28), value)
    return data


class PageAlignmentTest(unittest.TestCase):
    def test_loads(self):
        for wide in (False, True):
            self.assertEqual([16384, 65536], load_alignments(library(wide, 65536)))
            self.assertEqual([16384, 65536], load_alignments(library(wide, 65536, 65536)))
            self.assertEqual([16384, 16384], load_alignments(library(wide, 16384, 16384)))

    def test_rejects_offsets_not_congruent_modulo_each_segment_alignment(self):
        for data in (library(True, 16384, 4), library(False, 16384, 4),
                     library(True, 65536, 16384), library(False, 65536, 16384),
                     library(True, 32768, 16384)):
            with self.assertRaisesRegex(ValueError, '同余'):
                load_alignments(data)

    def test_rejects_invalid_loads_and_alignment_values(self):
        for data in (b'', library(True, 4096), library(False, 24576),
                     library(True, 0), library(False, 8192),
                     library(False, 16384)[:70]):
            with self.assertRaises(ValueError):
                load_alignments(data)
