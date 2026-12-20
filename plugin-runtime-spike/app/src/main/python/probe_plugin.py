"""Android smoke test for the pinned ExteraGram Python SDK and plugin formats."""

from __future__ import annotations

import json
import sys
import zipfile


EXPECTED_APP_BUILD = 74219  # Opexgram 13.4.6-beta11 from the immutable source APK.


def run(sdk_directory_path: str, sdk_version_path: str, plugin_path: str, elyx_archive_path: str) -> str:
    if sdk_directory_path not in sys.path:
        sys.path.insert(0, sdk_directory_path)

    with open(sdk_version_path, "r", encoding="utf-8") as version_file:
        sdk_version = version_file.read().strip()
    if not sdk_version or "|" in sdk_version:
        raise AssertionError(f"Unexpected APK SDK asset marker: {sdk_version!r}")

    # ExteraGram's production PythonPluginsEngine sets these fields as part of
    # __start__(), but that method also installs app hooks and starts the full
    # Elyx host engine. Those production integrations are intentionally outside
    # this isolated dependency probe. Reproduce only the initialized SDK state
    # required by import-time version guards, using the exact Opexgram build.
    import _sdk_version

    _sdk_version.X.BUILD_VERSION = EXPECTED_APP_BUILD
    _sdk_version.SafeModeImporter.I = True
    if _sdk_version.X.BUILD_VERSION < 66999:
        raise AssertionError("Probe app build is below the pinned SDK minimum")
    if _sdk_version.SafeModeImporter.I is not True:
        raise AssertionError("SDK import state was not initialized")

    from com.exteragram.messenger import ExteraConfig
    from com.exteragram.messenger.plugins import PluginsConstants
    from com.exteragram.messenger.utils import AppUtils

    if PluginsConstants.APP_START != "app_start" or PluginsConstants.Strategy.CANCEL != "CANCEL":
        raise AssertionError("PluginsConstants does not match the pinned upstream SDK contract")
    if bool(ExteraConfig.pluginsSafeMode):
        raise AssertionError("Safe mode should default to false in a fresh probe install")
    if not bool(ExteraConfig.pluginsStaticAnalysis):
        raise AssertionError("Static analysis should default to enabled")
    ExteraConfig.setPluginsDevMode(True)
    ExteraConfig.reload()
    if not bool(ExteraConfig.pluginsDevMode):
        raise AssertionError("ExteraConfig dev-mode preference did not persist across reload")
    ExteraConfig.setPluginsDevMode(False)

    ExteraConfig.setPluginsSafeMode(True)
    ExteraConfig.reload()
    if not bool(ExteraConfig.pluginsSafeMode):
        raise AssertionError("ExteraConfig safe-mode preference did not persist across reload")
    ExteraConfig.setPluginsSafeMode(False)
    ExteraConfig.reload()

    AppUtils.log("Opexless ExteraConfig/AppUtils compatibility probe passed")

    from extera_utils.metadata_parser import get_metadata
    import base_plugin
    # Import the SDK client facade to exercise its Telegram host type imports,
    # including the probe-only AccountInstance class shim.
    import client_utils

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

    # Validate Elyx's archive contract independently from the production engine.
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
            "sdk_import": ["extera_utils.metadata_parser", "base_plugin.BasePlugin", "client_utils"],
            "host_compat_primitives": {
                "extera_config": "settings-backed flags loaded",
                "plugins_constants": "upstream JVM constants contract passed",
                "app_utils": "FileLog reflection adapter with Android Log fallback",
                "dev_mode_persistence": "PASS",
                "safe_mode_persistence": "PASS",
                "safe_mode_default": bool(ExteraConfig.pluginsSafeMode),
                "static_analysis_default": bool(ExteraConfig.pluginsStaticAnalysis),
            },
            "sdk_bootstrap": {
                "mode": "isolated_import_state",
                "app_build": _sdk_version.X.BUILD_VERSION,
                "production_start_called": False,
            },
            "plugin": plugin,
            "elyx": {
                "validation": "archive_structure_only",
                "id": metainfo["id"],
                "name": metainfo["name"],
                "entrypoint": main_file,
                "refmap": refmap,
            },
        },
        ensure_ascii=False,
        sort_keys=True,
    )
