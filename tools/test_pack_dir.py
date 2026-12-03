#!/usr/bin/env python3
"""tools/pack_dir.py writes essential/essential-loader.properties with autoUpdate=false (Essential's update prompt hangs
headless clients). Run: python3 tools/test_pack_dir.py"""
import hashlib
import os
import sys
import tempfile
import unittest
from unittest import mock

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import pack_dir  # noqa: E402


def empty_pack(root):
    index = "hash-format = \"sha256\"\nfiles = []\n"
    with open(os.path.join(root, "index.toml"), "w") as f:
        f.write(index)
    digest = hashlib.sha256(index.encode()).hexdigest()
    with open(os.path.join(root, "pack.toml"), "w") as f:
        f.write(f'name = "T"\nversion = "0"\n[index]\nfile = "index.toml"\nhash-format = "sha256"\nhash = "{digest}"\n'
                '[versions]\nminecraft = "1.21.1"\n')


class EssentialLoader(unittest.TestCase):
    def run_main(self, dest):
        with tempfile.TemporaryDirectory() as pack:
            empty_pack(pack)
            with mock.patch.object(pack_dir, "PACK", pack), mock.patch.object(sys, "argv", ["pack_dir.py", dest]):
                pack_dir.main()

    def test_pack_dir_writes_essential_autoupdate_false(self):
        with tempfile.TemporaryDirectory() as d:
            dest = os.path.join(d, "game")
            self.run_main(dest)
            with open(os.path.join(dest, "essential", "essential-loader.properties")) as f:
                self.assertIn("autoUpdate=false", f.read().splitlines())

    def test_pack_dir_keeps_other_essential_keys(self):
        with tempfile.TemporaryDirectory() as d:
            os.makedirs(os.path.join(d, "essential"))
            path = os.path.join(d, "essential", "essential-loader.properties")
            with open(path, "w") as f:
                f.write("autoUpdate=true\nother=1\n")
            self.run_main(d)
            with open(path) as f:
                self.assertEqual(sorted(f.read().splitlines()), ["autoUpdate=false", "other=1"])


if __name__ == "__main__":
    unittest.main()
