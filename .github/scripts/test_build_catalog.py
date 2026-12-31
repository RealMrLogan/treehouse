#!/usr/bin/env python3
import importlib.util
import os
import unittest

spec = importlib.util.spec_from_file_location("catalog", os.path.join(os.path.dirname(__file__), "build-catalog.py"))
catalog = importlib.util.module_from_spec(spec)
spec.loader.exec_module(catalog)


def version(code, **more):
    channels = more.pop("channels", None)
    manifest = {"versionCode": code, "usesSdk": {"minSdkVersion": 21, "targetSdkVersion": 34}} | more
    file = {"name": f"/games.hop_{code}.apk", "sha256": "a" * 64, "size": 9}
    return {"manifest": manifest, "file": file} | ({"releaseChannels": channels} if channels else {})


class NewestTest(unittest.TestCase):
    def code(self, *versions):
        found = catalog.newest(versions)
        return found and found["manifest"]["versionCode"]

    def test_takes_the_newest_that_fits(self):
        self.assertEqual(2, self.code(version(1), version(2)))
        self.assertEqual(1, self.code(version(1), version(2, channels=["Beta"])))
        self.assertEqual(1, self.code(version(1, nativecode=["arm64-v8a"]), version(2, nativecode=["x86_64"])))
        self.assertEqual(1, self.code(version(1), version(2, usesSdk={"minSdkVersion": 99})))

    def test_leaves_out_what_android_refuses(self):
        self.assertIsNone(self.code(version(1, usesSdk={"minSdkVersion": 9, "targetSdkVersion": 19})))
        self.assertIsNone(self.code())


class FdroidTest(unittest.TestCase):
    def test_entry(self):
        app = {
            "metadata": {
                "name": {"de": "Hüpf", "en-US": "Hop"},
                "summary": {"en-US": "Fun"},
                "icon": {"en-US": {"name": "/games.hop/en-US/icon_a=.png"}},
            },
            "versions": {"x": version(3)},
        }
        entry = catalog.fdroid_app("games.hop", "Games", app)
        self.assertEqual(("Hop", "Fun", "Games", 3), tuple(entry[k] for k in ("name", "summary", "category", "versionCode")))
        self.assertEqual("https://f-droid.org/repo/games.hop_3.apk", entry["apk"])
        self.assertEqual("https://f-droid.org/repo/games.hop/en-US/icon_a%3D.png", entry["icon"])


class IconTest(unittest.TestCase):
    def test_takes_the_sharpest_picture_of_the_right_icon(self):
        badging = "package: name='a.b' versionCode='1'\napplication: label='B' icon='res/i.xml'"
        resources = """
    resource 0x1 mipmap/other
      (xxxhdpi) (file) res/x.png type=PNG
    resource 0x2 mipmap/icon
      (mdpi) (file) res/m.png type=PNG
      (xxhdpi) (file) res/l.webp type=WEBP
      (hdpi) (file) res/h.png type=PNG
      (anydpi-v26) (file) res/i.xml type=XML"""
        self.assertEqual("res/l.webp", catalog.largest_picture(badging, resources))
        self.assertIsNone(catalog.largest_picture(badging.replace("i.xml", "none.xml"), resources))


if __name__ == "__main__":
    unittest.main()
