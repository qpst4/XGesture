#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""`scripts/check-notices-sync.py` 的行读取。

两份声明文件分别由不同工具写（根目录 Markdown、assets 里的副本），Windows 上很容易
一边 CRLF 一边 LF。比较必须只看内容、不看行尾；写成"逐字节比较"就会在 Windows 上
稳定红，而且看起来像是声明真的不一致。
"""

from __future__ import annotations

import importlib.util
import tempfile
import unittest
from pathlib import Path

SCRIPT = Path(__file__).resolve().parents[1] / "check-notices-sync.py"
_spec = importlib.util.spec_from_file_location("check_notices_sync", SCRIPT)
notices = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(notices)


class ReadLinesTest(unittest.TestCase):
    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self._tmp.cleanup)
        self.dir = Path(self._tmp.name)

    def write(self, name: str, data: bytes) -> Path:
        path = self.dir / name
        path.write_bytes(data)
        return path

    def test_crlf_and_lf_compare_equal(self):
        lf = self.write("a.md", b"line one\nline two\n")
        crlf = self.write("b.md", b"line one\r\nline two\r\n")
        self.assertEqual(notices.read_lines(lf), notices.read_lines(crlf))

    def test_content_difference_is_still_detected(self):
        a = self.write("a.md", b"line one\n")
        b = self.write("b.md", b"line one\nline two\n")
        self.assertNotEqual(notices.read_lines(a), notices.read_lines(b))

    def test_invalid_utf8_is_replaced_not_raised(self):
        path = self.write("bad.md", b"ok\n\xff\xfe broken\n")
        lines = notices.read_lines(path)
        # 末尾换行会多切出一个空串：["ok", "<替换字符> broken", ""]
        self.assertEqual(3, len(lines))
        self.assertIn("broken", lines[1])
        self.assertIn("\ufffd", lines[1])

    def test_missing_trailing_newline_is_a_real_difference(self):
        with_newline = self.write("a.md", b"line\n")
        without = self.write("b.md", b"line")
        self.assertNotEqual(notices.read_lines(with_newline), notices.read_lines(without))


if __name__ == "__main__":
    unittest.main()
