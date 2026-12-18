from __future__ import annotations

import os
import sys
import tempfile
import unittest
from pathlib import Path

TOOLS_ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(TOOLS_ROOT))

from patch_sdk_build_version import PatchError, patch_build_version, patch_file


FIXTURE = Path(__file__).parent / "fixtures" / "BuildVars.smali"
TEST_INPUT = Path(os.environ.get("OPEXLESS_BUILDDVARS_SMALI", FIXTURE))


class PatchBuildVersionTests(unittest.TestCase):
    def setUp(self) -> None:
        if not TEST_INPUT.is_file():
            self.fail(f"BuildVars test input is missing: {TEST_INPUT}")
        self.source = TEST_INPUT.read_text(encoding="utf-8")

    def test_patches_buildvars(self) -> None:
        patched, changed = patch_build_version(self.source, 74219, "13.4.6-beta11")
        self.assertTrue(changed)
        self.assertIn(".field public static BUILD_VERSION:I = 0x121eb\n", patched)
        self.assertLess(patched.index("BUILD_VERSION:I"), patched.index("BUILD_VERSION_STRING:"))
        self.assertIn('const-string v0, "13.4.6-beta11"', patched)
        self.assertNotIn("BUILD_VERSION:I", self.source)

    def test_patch_is_idempotent(self) -> None:
        once, changed_once = patch_build_version(self.source, 74219, "13.4.6-beta11")
        twice, changed_twice = patch_build_version(once, 74219, "13.4.6-beta11")
        self.assertTrue(changed_once)
        self.assertFalse(changed_twice)
        self.assertEqual(once, twice)

    def test_existing_different_value_is_rejected(self) -> None:
        patched, _ = patch_build_version(self.source, 74219, "13.4.6-beta11")
        altered = patched.replace(
            "BUILD_VERSION:I = 0x121eb", "BUILD_VERSION:I = 0x1"
        )
        with self.assertRaises(PatchError):
            patch_build_version(altered, 74219, "13.4.6-beta11")

    def test_wrong_version_name_is_rejected(self) -> None:
        with self.assertRaises(PatchError):
            patch_build_version(self.source, 74219, "13.4.7")

    def test_non_target_class_is_rejected(self) -> None:
        wrong = self.source.replace(
            "Lorg/telegram/messenger/BuildVars;", "Lexample/BuildVars;"
        )
        with self.assertRaises(PatchError):
            patch_build_version(wrong, 74219, "13.4.6-beta11")

    def test_file_patch_is_atomic_and_idempotent(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            target = Path(directory) / "BuildVars.smali"
            target.write_text(self.source, encoding="utf-8")
            self.assertTrue(patch_file(target, 74219, "13.4.6-beta11"))
            first = target.read_text(encoding="utf-8")
            self.assertFalse(patch_file(target, 74219, "13.4.6-beta11"))
            self.assertEqual(first, target.read_text(encoding="utf-8"))


if __name__ == "__main__":
    unittest.main(verbosity=2)
