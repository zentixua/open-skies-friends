#!/usr/bin/env python3
"""tools/pack_dir.py leaves EXCLUDED_MODS (matched by mod id, not file name) out of the game copy.
Run: python3 tools/test_pack_dir.py"""
import hashlib
import io
import os
import sys
import tempfile
import unittest
import zipfile
from unittest import mock

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import pack_dir  # noqa: E402


def sha(data):
    return hashlib.sha256(data).hexdigest()


def mods_toml(mod_id):
    return f'modLoader="javafml"\nloaderVersion="[1,)"\n[[mods]]\nmodId="{mod_id}"\nversion="1"\n'.encode()


def plain_jar(mod_id):
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w") as z:
        z.writestr("META-INF/neoforge.mods.toml", mods_toml(mod_id))
    return buf.getvalue()


def loader_jar(mod_id):
    """Like Essential: the outer jar has no neoforge.mods.toml, the mod is a nested jar."""
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w") as z:
        z.writestr("META-INF/MANIFEST.MF", "FMLModType: LIBRARY\n")
        z.writestr("inner.jar", plain_jar(mod_id))
    return buf.getvalue()


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(data)


def build_pack(root, jars):
    """jars: file name → bytes. Returns a packwiz-style pack (metafiles with file:// downloads, fresh index)."""
    entries = ""
    for name, data in jars.items():
        jar_path = os.path.join(root, "src", name)
        write(jar_path, data)
        meta = (f'name = "{name}"\nfilename = "{name}"\nside = "both"\n[download]\n'
                f'url = "file://{jar_path}"\nhash-format = "sha256"\nhash = "{sha(data)}"\n').encode()
        write(os.path.join(root, "pack", "mods", name + ".pw.toml"), meta)
        entries += f'[[files]]\nfile = "mods/{name}.pw.toml"\nhash = "{sha(meta)}"\nmetafile = true\n'
    index = ('hash-format = "sha256"\n' + entries).encode()
    write(os.path.join(root, "pack", "index.toml"), index)
    write(os.path.join(root, "pack", "pack.toml"),
          (f'name = "T"\nversion = "0"\n[index]\nfile = "index.toml"\nhash-format = "sha256"\nhash = "{sha(index)}"\n'
           '[versions]\nminecraft = "1.21.1"\n').encode())
    return os.path.join(root, "pack")


class Exclusions(unittest.TestCase):
    def copy(self, jars):
        with tempfile.TemporaryDirectory() as d:
            pack = build_pack(d, jars)
            dest = os.path.join(d, "game")
            argv = ["pack_dir.py", dest, "--cache", os.path.join(d, "cache")]
            with mock.patch.object(pack_dir, "PACK", pack), mock.patch.object(sys, "argv", argv):
                pack_dir.main()
            return sorted(os.listdir(os.path.join(dest, "mods")))

    def test_excluded_mod_does_not_reach_the_copy(self):
        for mod_id in pack_dir.EXCLUDED_MODS:
            # A neutral file name: the match is by mod id from the jar, not by name; both jar layouts.
            mods = self.copy({"a.jar": plain_jar(mod_id), "b.jar": loader_jar(mod_id), "keep.jar": plain_jar("other")})
            self.assertEqual(mods, ["keep.jar"], mod_id)

    def test_essential_is_excluded(self):
        self.assertIn("essential", pack_dir.EXCLUDED_MODS)

    def test_every_exclusion_has_a_reason(self):
        for mod_id, reason in pack_dir.EXCLUDED_MODS.items():
            self.assertTrue(reason.strip(), mod_id)


if __name__ == "__main__":
    unittest.main()
