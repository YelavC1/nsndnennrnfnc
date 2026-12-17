#!/usr/bin/env python3
"""Create a deterministic inventory of an APK ZIP container."""
import argparse
import hashlib
import json
import zipfile
from collections import Counter

parser = argparse.ArgumentParser()
parser.add_argument("apk")
args = parser.parse_args()

digest = hashlib.sha256()
with open(args.apk, "rb") as stream:
    for chunk in iter(lambda: stream.read(1024 * 1024), b""):
        digest.update(chunk)

with zipfile.ZipFile(args.apk) as archive:
    entries = archive.infolist()
    names = [entry.filename for entry in entries]
    report = {
        "sha256": digest.hexdigest(),
        "zip_entries": len(entries),
        "uncompressed_bytes": sum(entry.file_size for entry in entries),
        "dex_files": [
            {"path": entry.filename, "bytes": entry.file_size}
            for entry in entries if entry.filename.endswith(".dex")
        ],
        "native_libraries": [
            {"path": entry.filename, "bytes": entry.file_size}
            for entry in entries if entry.filename.endswith(".so")
        ],
        "resource_entries": sum(name.startswith("res/") for name in names),
        "asset_entries": sum(name.startswith("assets/") for name in names),
        "top_level_counts": dict(Counter(name.split("/")[0] for name in names)),
    }

print(json.dumps(report, ensure_ascii=False, indent=2))
