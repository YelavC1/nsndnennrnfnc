#!/usr/bin/env python3
"""Add the integer BuildVars.BUILD_VERSION field required by pinned ExteraGram SDK.

This utility edits only a decoded Smali file. It does not patch APK/DEX bytes.
Always use it on a disposable Apktool workspace and rebuild/test that workspace
before considering any integration into the primary Opexless application.
"""
from __future__ import annotations

import argparse
import json
import os
import re
import stat
import tempfile
from pathlib import Path

CLASS_RE = re.compile(r"^\.class\s+.*Lorg/telegram/messenger/BuildVars;\s*$", re.MULTILINE)
FIELD_RE = re.compile(
    r"^\s*\.field\s+public\s+static\s+BUILD_VERSION:I(?:\s*=\s*(0x[0-9a-fA-F]+|[-+]?[0-9]+))?\s*$",
    re.MULTILINE,
)
VERSION_FIELD_RE = re.compile(
    r"^\s*\.field\s+public\s+static\s+BUILD_VERSION_STRING:Ljava/lang/String;.*$",
    re.MULTILINE,
)
CONST_STRING_RE = re.compile(
    r'^\s*const-string(?:/jumbo)?\s+\w+,\s*"([^"]+)"\s*$',
    re.MULTILINE,
)


class PatchError(ValueError):
    """Raised when the target Smali file is not the expected source class."""


def patch_build_version(
    smali_text: str,
    build_version: int,
    expected_version_name: str,
) -> tuple[str, bool]:
    if (
        not isinstance(build_version, int)
        or isinstance(build_version, bool)
        or not (1 <= build_version <= 0x7FFFFFFF)
    ):
        raise PatchError("build_version must be a positive signed 32-bit integer")
    if (
        not expected_version_name
        or "\n" in expected_version_name
        or '"' in expected_version_name
    ):
        raise PatchError("expected_version_name must be a non-empty single-line string")

    if len(CLASS_RE.findall(smali_text)) != 1:
        raise PatchError(
            "target is not exactly one org.telegram.messenger.BuildVars Smali class"
        )

    # Refuse to patch another app revision under a familiar filename.
    version_literals = CONST_STRING_RE.findall(smali_text)
    if expected_version_name not in version_literals:
        raise PatchError(
            f"BuildVars does not contain expected version string "
            f"{expected_version_name!r}; refusing to patch"
        )

    existing_fields = list(FIELD_RE.finditer(smali_text))
    if len(existing_fields) > 1:
        raise PatchError("duplicate BUILD_VERSION fields found")
    if existing_fields:
        current_value = existing_fields[0].group(1)
        if current_value is None:
            raise PatchError("BUILD_VERSION already exists without an explicit static value")
        try:
            current_int = int(current_value, 0)
        except ValueError as exc:
            raise PatchError("existing BUILD_VERSION has an invalid value") from exc
        if current_int != build_version:
            raise PatchError(
                f"BUILD_VERSION already exists with {current_int}; requested {build_version}"
            )
        return smali_text, False

    version_fields = list(VERSION_FIELD_RE.finditer(smali_text))
    if len(version_fields) != 1:
        raise PatchError("expected exactly one BUILD_VERSION_STRING field declaration")

    # Keep DEX field order stable: BUILD_VERSION precedes BUILD_VERSION_STRING.
    insertion = f".field public static BUILD_VERSION:I = 0x{build_version:x}\n"
    position = version_fields[0].start()
    patched = smali_text[:position] + insertion + smali_text[position:]

    field_match = FIELD_RE.search(patched)
    if field_match is None or len(FIELD_RE.findall(patched)) != 1:
        raise PatchError("internal verification failed: exactly one field was not produced")
    if int(field_match.group(1), 0) != build_version:
        raise PatchError("internal verification failed: patched field has the wrong value")
    return patched, True


def patch_file(path: Path, build_version: int, expected_version_name: str) -> bool:
    original = path.read_text(encoding="utf-8")
    patched, changed = patch_build_version(original, build_version, expected_version_name)
    if not changed:
        return False

    mode = stat.S_IMODE(path.stat().st_mode)
    fd, temporary_name = tempfile.mkstemp(
        prefix=f".{path.name}.", suffix=".tmp", dir=path.parent
    )
    try:
        with os.fdopen(fd, "w", encoding="utf-8", newline="") as stream:
            stream.write(patched)
            stream.flush()
            os.fsync(stream.fileno())
        os.chmod(temporary_name, mode)
        os.replace(temporary_name, path)
    except Exception:
        try:
            os.unlink(temporary_name)
        except FileNotFoundError:
            pass
        raise
    return True


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "smali_file",
        type=Path,
        help="BuildVars.smali inside a disposable Apktool decode",
    )
    parser.add_argument("--build-version", type=int, required=True)
    parser.add_argument("--expected-version-name", required=True)
    args = parser.parse_args()

    changed = patch_file(args.smali_file, args.build_version, args.expected_version_name)
    print(
        json.dumps(
            {
                "path": str(args.smali_file),
                "build_version": args.build_version,
                "build_version_hex": f"0x{args.build_version:x}",
                "expected_version_name": args.expected_version_name,
                "changed": changed,
                "status": "patched" if changed else "already_patched",
            },
            indent=2,
        )
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
