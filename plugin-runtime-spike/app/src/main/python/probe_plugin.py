"""Android smoke test for the pinned ExteraGram Python SDK and plugin formats."""

from __future__ import annotations

import json
import sys
import zipfile


def run(sdk_directory_path: str, sdk_version_path: str, plugin_path: str, elyx_archive_path: str) -> str:
    if sdk_directory_path not in sys.path:
        sys.path.insert(0, sdk_directory_path)

    # The asset path and embedded version marker mirror ExteraGram's SDK bootstrap.
    with open(sdk_version_path, "r", encoding="utf-8") as version_file:
        sdk_version = version_file.read().strip()
    if not sdk_version or "|" in sdk_version:
        raise AssertionError(f"Unexpected APK SDK asset marker: {sdk_version!r}")

    # Import the real SDK metadata parser and BasePlugin from the ABI-selected archive.
    from extera_utils.metadata_parser import get_metadata
    import base_plugin

    if not hasattr(base_plugin, "BasePlugin"):
        raise AssertionError("Pinned Python SDK did not define BasePlugin")

    plugin = get_metadata(plugin_path)
    required_plugin_fields = {
        "id": "opexless_python_probe",
        "name": "Opexless Python Probe",
        "version": "1.0.0",
        "app_version": ">=13.4.6",
    }
    for key, expected in required_plugin_fields.items():
        actual = plugin.get(key)
        if actual != expected:
            raise AssertionError(f".plugin metadata mismatch for {key}: {actual!r} != {expected!r}")

    # Check the documented Elyx archive layout: refmap -> metainfo + main entrypoint.
    with zipfile.ZipFile(elyx_archive_path, "r") as archive:
        if archive.testzip() is not None:
            raise AssertionError("Elyx archive contains a corrupt member")
        names = set(archive.namelist())
        if not {"refmap.json", "metainfo.json", "main.py"}.issubset(names):
            raise AssertionError("Elyx archive is missing the refmap, metainfo or main module")
        refmap = json.loads(archive.read("refmap.json").decode("utf-8"))
        metainfo = json.loads(archive.read(refmap["metainfo"]).decode("utf-8"))
        main_file = refmap["main"]
        if main_file not in names:
            raise AssertionError(f"Elyx main file {main_file!r} is missing")
        if metainfo.get("id") != "opexless_elyx_probe":
            raise AssertionError("Unexpected Elyx plugin id")
        if metainfo.get("name") != "Opexless Elyx Runtime Probe":
            raise AssertionError("Unexpected Elyx plugin name")

    return json.dumps(
        {
            "python": sys.version.split()[0],
            "sdk_version": sdk_version,
            "sdk_install_directory": "chaquopy/plugins-sdk",
            "sdk_import": ["extera_utils.metadata_parser", "base_plugin.BasePlugin"],
            "plugin": plugin,
            "elyx": {
                "id": metainfo["id"],
                "name": metainfo["name"],
                "entrypoint": main_file,
                "refmap": refmap,
            },
        },
        ensure_ascii=False,
        sort_keys=True,
    )
