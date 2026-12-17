#!/usr/bin/env python3
"""Rebrand an Apktool-decoded Opexgram APK as opexless."""
from __future__ import annotations

import argparse
import hashlib
import json
import re
import xml.etree.ElementTree as ET
from pathlib import Path

from PIL import Image

ANDROID_NS = "{http://schemas.android.com/apk/res/android}"
ICON_NAME = "opexless_launcher"
DENSITIES = {
    "mipmap-mdpi": 48,
    "mipmap-hdpi": 72,
    "mipmap-xhdpi": 96,
    "mipmap-xxhdpi": 144,
    "mipmap-xxxhdpi": 192,
}
TEXT_EXTENSIONS = {
    ".xml", ".smali", ".txt", ".json", ".properties", ".cfg", ".html",
    ".js", ".css", ".yaml", ".yml", ".mf", ".pro", ".kt", ".java",
}


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--decoded", type=Path, required=True)
    parser.add_argument("--brand", type=Path, required=True)
    parser.add_argument("--old-id", default="com.opexgram.messenger")
    parser.add_argument("--new-id", default="com.opexless.dev")
    parser.add_argument("--label", default="opexless")
    args = parser.parse_args()

    decoded = args.decoded.resolve()
    manifest = decoded / "AndroidManifest.xml"
    icon_source = args.brand.resolve() / "opexless-icon.webp"

    if not manifest.is_file() or not icon_source.is_file():
        raise SystemExit("Missing decoded AndroidManifest.xml or brand/opexless-icon.webp.")
    if args.old_id == args.new_id:
        raise SystemExit("Old and new package IDs must differ.")
    if not re.fullmatch(r"[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+", args.new_id):
        raise SystemExit(f"Invalid Android application ID: {args.new_id}")

    scanned = 0
    replaced = 0
    app_name_resources = 0
    manifest_icon_refs = 0
    label_pattern = re.compile(
        r"(<string\b[^>]*\bname=['\"]AppName['\"][^>]*>)(.*?)(</string>)",
        re.DOTALL,
    )

    for path in decoded.rglob("*"):
        if not path.is_file() or path.suffix.lower() not in TEXT_EXTENSIONS:
            continue
        try:
            original = path.read_text(encoding="utf-8")
        except (UnicodeDecodeError, OSError):
            continue

        scanned += 1
        updated = original
        replaced += updated.count(args.old_id)
        updated = updated.replace(args.old_id, args.new_id)

        if path == manifest:
            before = updated
            updated = re.sub(
                r"@mipmap/ic_launcher(?:_round)?",
                f"@mipmap/{ICON_NAME}",
                updated,
            )
            manifest_icon_refs = (
                before.count("@mipmap/ic_launcher")
                - updated.count("@mipmap/ic_launcher")
            )

        if path.suffix.lower() == ".xml" and path.parent.name.startswith("values"):
            updated, count = label_pattern.subn(
                lambda match: match.group(1) + args.label + match.group(3),
                updated,
            )
            app_name_resources += count

        if updated != original:
            path.write_text(updated, encoding="utf-8")

    if app_name_resources < 1:
        raise SystemExit("No AppName string resource was found.")
    if manifest_icon_refs < 2:
        raise SystemExit("Expected both launcher icon references to be replaced in the manifest.")

    try:
        root = ET.parse(manifest).getroot()
        application = root.find("application")
        package = root.attrib.get("package")
        app_icon = application.attrib.get(ANDROID_NS + "icon") if application is not None else None
        round_icon = application.attrib.get(ANDROID_NS + "roundIcon") if application is not None else None
        app_label = application.attrib.get(ANDROID_NS + "label") if application is not None else None
    except ET.ParseError as exc:
        raise SystemExit(f"Manifest is not valid XML after editing: {exc}") from exc

    if package != args.new_id:
        raise SystemExit(f"Manifest package is {package!r}, expected {args.new_id!r}.")
    if app_icon != f"@mipmap/{ICON_NAME}" or round_icon != f"@mipmap/{ICON_NAME}":
        raise SystemExit(f"Manifest icon refs are wrong: icon={app_icon!r}, roundIcon={round_icon!r}.")
    if app_label != "@string/AppName":
        raise SystemExit(f"Unexpected application label reference: {app_label!r}.")

    with Image.open(icon_source) as source:
        if source.width != source.height:
            raise SystemExit(f"Launcher icon must be square, got {source.size}.")
        image = source.convert("RGBA")
        icon_source_sha256 = hashlib.sha256(icon_source.read_bytes()).hexdigest()
        icon_outputs = []
        for folder, size in DENSITIES.items():
            output_dir = decoded / "res" / folder
            output_dir.mkdir(parents=True, exist_ok=True)
            output_path = output_dir / f"{ICON_NAME}.png"
            image.resize((size, size), Image.Resampling.LANCZOS).save(
                output_path, format="PNG", optimize=True
            )
            icon_outputs.append({
                "path": str(output_path.relative_to(decoded)),
                "pixels": size,
                "sha256": hashlib.sha256(output_path.read_bytes()).hexdigest(),
            })

    residuals = []
    for path in decoded.rglob("*"):
        if not path.is_file() or path.suffix.lower() not in TEXT_EXTENSIONS:
            continue
        try:
            contents = path.read_text(encoding="utf-8")
        except (UnicodeDecodeError, OSError):
            continue
        if args.old_id in contents:
            residuals.append(str(path.relative_to(decoded)))

    if residuals:
        raise SystemExit(
            "Old package ID remains in decoded text files: " + ", ".join(residuals[:25])
        )

    report = {
        "old_package_id": args.old_id,
        "new_package_id": args.new_id,
        "application_label": args.label,
        "text_files_scanned": scanned,
        "package_id_replacements": replaced,
        "app_name_resource_replacements": app_name_resources,
        "manifest_icon_reference_replacements": manifest_icon_refs,
        "old_package_id_residuals": residuals,
        "icon_source_sha256": icon_source_sha256,
        "launcher_icons": icon_outputs,
        "status": "passed",
    }
    print(json.dumps(report, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
