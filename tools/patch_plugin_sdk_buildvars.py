#!/usr/bin/env python3
"""Add the integer BuildVars field required by the pinned ExteraGram Python SDK.

This patches an Apktool-decoded Smali workspace only. It never edits an APK,
rebuilds DEX, or changes the source APK. The caller must pass the versionCode
verified from the target APK manifest/badging output.
"""
from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path

CLASS_DESC = "Lorg/telegram/messenger/BuildVars;"
FIELD_DECL = ".field public static BUILD_VERSION:I = 0x0"
FIELD_ASSIGNMENT = f"sput v4, {CLASS_DESC}->BUILD_VERSION:I"
VERSION_STRING_ASSIGNMENT = (
    f"sput-object v0, {CLASS_DESC}->BUILD_VERSION_STRING:Ljava/lang/String;"
)


def patch(smali_root: Path, version_code: int) -> dict[str, object]:
    if version_code <= 0:
        raise ValueError("versionCode must be a positive integer")

    candidates = list(smali_root.rglob("BuildVars.smali"))
    candidates = [
        path
        for path in candidates
        if any(
            CLASS_DESC in line
            for line in path.read_text(encoding="utf-8").splitlines()[:8]
        )
    ]
    if len(candidates) != 1:
        raise RuntimeError(
            f"Expected exactly one {CLASS_DESC} definition, found {len(candidates)}"
        )

    path = candidates[0]
    lines = path.read_text(encoding="utf-8").splitlines()
    field_lines = [i for i, line in enumerate(lines) if "BUILD_VERSION:I" in line]
    if field_lines:
        if FIELD_DECL not in lines:
            raise RuntimeError("BUILD_VERSION already exists with an unexpected declaration")
        if not any(line.strip() == FIELD_ASSIGNMENT for line in lines):
            raise RuntimeError("BUILD_VERSION exists but its expected initialization is missing")
        expected_literal = f"const v4, 0x{version_code:x}"
        if not any(line.strip() == expected_literal for line in lines):
            raise RuntimeError("BUILD_VERSION exists but uses a different versionCode")
        return {"status": "already_patched", "file": str(path), "version_code": version_code}

    try:
        field_anchor = lines.index(
            ".field public static BUILD_VERSION_STRING:Ljava/lang/String; = null"
        )
    except ValueError as exc:
        raise RuntimeError("Pinned BuildVars BUILD_VERSION_STRING field was not found") from exc
    lines.insert(field_anchor + 1, FIELD_DECL)

    try:
        assignment_anchor = next(
            i for i, line in enumerate(lines)
            if line.strip() == VERSION_STRING_ASSIGNMENT
        )
    except StopIteration as exc:
        raise RuntimeError("Pinned BuildVars version-string initialization was not found") from exc

    # The pinned APK's <clinit> declares .locals 5 (v0..v4). v4 is not live
    # at this point and is reused later for the SharedPreferences key string.
    method_start = max(
        i for i in range(assignment_anchor)
        if lines[i].startswith(".method ")
    )
    locals_line = next(
        (
            line for line in lines[method_start:assignment_anchor]
            if line.strip().startswith(".locals ")
        ),
        None,
    )
    if locals_line is None or int(locals_line.strip().split()[1]) < 5:
        raise RuntimeError("Pinned BuildVars <clinit> does not expose the expected v4 local")

    literal = f"const v4, 0x{version_code:x}"
    lines[assignment_anchor + 1:assignment_anchor + 1] = [
        "",
        f"    {literal}",
        f"    {FIELD_ASSIGNMENT}",
    ]
    patched = "\n".join(lines) + "\n"

    if patched.count(FIELD_DECL) != 1:
        raise RuntimeError("Post-patch invariant failed: field declaration count")
    if sum(line.strip() == FIELD_ASSIGNMENT for line in patched.splitlines()) != 1:
        raise RuntimeError("Post-patch invariant failed: field assignment count")
    if sum(line.strip() == VERSION_STRING_ASSIGNMENT for line in patched.splitlines()) != 1:
        raise RuntimeError("Post-patch invariant failed: version string assignment changed")

    path.write_text(patched, encoding="utf-8")
    return {
        "status": "patched",
        "file": str(path),
        "version_code": version_code,
        "field": "public static BUILD_VERSION:I",
        "assignment": FIELD_ASSIGNMENT,
        "version_string_preserved": True,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--smali-root", required=True, type=Path)
    parser.add_argument("--version-code", required=True, type=int)
    args = parser.parse_args()
    if not args.smali_root.is_dir():
        parser.error(f"Smali root does not exist: {args.smali_root}")
    try:
        print(json.dumps(patch(args.smali_root, args.version_code), indent=2))
    except Exception as error:  # noqa: BLE001 - command-line diagnostic boundary
        print(f"ERROR: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
