"""Offline verification of the README's Obtainium badge and APK selector.

The decoder mirrors Obtainium's current redirect.astro path validation:
query r -> require obtainium://app/ -> decodeComponent -> JSON.
It does not launch Obtainium, download APKs or install anything.
"""
import json
from pathlib import Path
import re
import unittest
from urllib.parse import parse_qs, unquote, urlsplit

ROOT = Path(__file__).resolve().parents[1]
README = (ROOT / "README.md").read_text(encoding="utf-8")
RELEASE_APKS = ["app-debug.apk", "FixVol-v1.5.3.apk"]


def config():
    match = re.search(r'href="(https://apps\.obtainium\.imranr\.dev/redirect\?r=[^"]+)"', README)
    if not match:
        raise AssertionError("Missing Obtainium redirect badge")
    target = parse_qs(urlsplit(match.group(1)).query)["r"][0]
    prefix = "obtainium://app/"
    if not target.startswith(prefix):
        raise AssertionError("Invalid Obtainium config-link prefix")
    return json.loads(unquote(target[len(prefix):]))


class ObtainiumBadgeTests(unittest.TestCase):
    def test_redirect_payload_matches_app_and_source(self):
        data = config()
        package = re.search(
            r'applicationId\s*=\s*"([^"]+)"',
            (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8"),
        ).group(1)
        self.assertEqual(data["id"], package)
        self.assertEqual(data["url"], "https://github.com/ziuus/FixVol")
        self.assertEqual(data["author"], "ziuus")
        self.assertEqual(data["name"], "FixVol")
        # Obtainium App.fromJson decodes this field separately as JSON.
        self.assertIsInstance(data["additionalSettings"], str)

    def test_filter_selects_only_named_stable_release_apk(self):
        settings = json.loads(config()["additionalSettings"])
        pattern = re.compile(settings["apkFilterRegEx"])
        self.assertFalse(settings["includePrereleases"])
        self.assertEqual(
            [name for name in RELEASE_APKS if pattern.search(name)],
            ["FixVol-v1.5.3.apk"],
        )
        self.assertTrue(pattern.search("FixVol-v2.10.0.apk"))
        for name in [
            "app-debug.apk", "FixVol-v1.5.3-debug.apk",
            "FixVol-v1.5.3-beta.apk", "FixVol-v1.5.3.apk.sha256",
            "Other-FixVol-v1.5.3.apk",
        ]:
            self.assertIsNone(pattern.search(name), name)

    def test_manual_setup_agrees_with_badge(self):
        settings = json.loads(config()["additionalSettings"])
        self.assertIn("`" + settings["apkFilterRegEx"] + "`", README)
        self.assertIn("signing-certificate mismatch", README)
        self.assertIn("do not uninstall your existing app", README)


if __name__ == "__main__":
    unittest.main()
