#!/usr/bin/env python3
"""Builds the store's catalog from catalog/apps.json.

    build-catalog.py catalog/apps.json index.json [previous-index.json]

A source that does not answer fails the whole run, so the last good catalog stays online. A single app that cannot be
offered is only reported. Needs a JDK to check F-Droid's signature, and `aapt2` from ANDROID_HOME for GitHub apps.
"""
import glob
import hashlib
import json
import os
import re
import subprocess
import sys
import tempfile
import urllib.parse
import urllib.request

FDROID = "https://f-droid.org/repo"
# From https://f-droid.org/docs/Release_Channels_and_Signing_Keys/
FDROID_CERTIFICATE = "43238D512C1E5EB2D6569F4A3AFBF5523418B82E0A3ED1552770ABB9A9C9CCAB"
SDK = 37
OLDEST_TARGET = 24  # Android refuses to install apps made for older versions.
ABI = "arm64-v8a"


def fetch(address, token=None):
    headers = {"User-Agent": "Treehouse"}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    with urllib.request.urlopen(urllib.request.Request(address, headers=headers), timeout=120) as answer:
        return answer.read()


def run(*command):
    return subprocess.run(command, capture_output=True, check=True).stdout


def english(texts):
    """F-Droid gives every text in many languages."""
    return next((texts[k] for k in ("en-US", "en", "en-GB") if k in texts), None) if texts else None


def newest(versions):
    """The newest stable version that runs on the devices, or None."""
    def fits(version):
        manifest = version["manifest"]
        sdk = manifest.get("usesSdk", {})
        return (
            not version.get("releaseChannels")
            and (not manifest.get("nativecode") or ABI in manifest["nativecode"])
            and sdk.get("minSdkVersion", 1) <= SDK
            and sdk.get("targetSdkVersion", 1) >= OLDEST_TARGET
        )
    return max(filter(fits, versions), key=lambda v: v["manifest"]["versionCode"], default=None)


def fdroid_app(package, category, app):
    version = newest(app["versions"].values())
    if version is None:
        return None
    about, file = app["metadata"], version["file"]
    icon = english(about.get("icon"))
    return {
        "packageName": package,
        "name": english(about.get("name")) or package,
        "summary": english(about.get("summary")) or "",
        "category": category,
        "versionCode": version["manifest"]["versionCode"],
        "icon": FDROID + urllib.parse.quote(icon["name"]) if icon else None,
        "apk": FDROID + urllib.parse.quote(file["name"]),
        "sha256": file["sha256"],
        "size": file["size"],
    }


def fdroid_index():
    """F-Droid's list of all apps. A small signed file holds the checksum of the big one."""
    with tempfile.TemporaryDirectory() as folder:
        jar = os.path.join(folder, "entry.jar")
        with open(jar, "wb") as file:
            file.write(fetch(f"{FDROID}/entry.jar"))
        checked = run("jarsigner", "-verify", jar).decode()
        printed = run("keytool", "-printcert", "-jarfile", jar).decode()
        if "jar verified" not in checked or FDROID_CERTIFICATE not in printed.replace(":", ""):
            sys.exit("F-Droid's index is not signed by F-Droid")
        entry = json.loads(run("unzip", "-p", jar, "entry.json"))
    text = fetch(FDROID + entry["index"]["name"])
    if hashlib.sha256(text).hexdigest() != entry["index"]["sha256"]:
        sys.exit("F-Droid's index does not match its checksum")
    return json.loads(text)["packages"]


def badging(apk):
    """Package name and version code of an APK."""
    tools = sorted(glob.glob(os.path.join(os.environ["ANDROID_HOME"], "build-tools/*/aapt2")))
    with tempfile.NamedTemporaryFile(suffix=".apk") as file:
        file.write(apk)
        file.flush()
        about = run(tools[-1], "dump", "badging", file.name).decode()
    package, version = re.match(r"package: name='([^']+)' versionCode='(\d+)'", about).groups()
    return package, int(version)


def github_app(wanted, previous, token):
    """The APK of a project's latest release. It is only downloaded when it is a new one."""
    release = json.loads(fetch(f"https://api.github.com/repos/{wanted['repo']}/releases/latest", token))
    pattern = re.compile(wanted.get("file", r".*\.apk"))
    file = next((a for a in release["assets"] if pattern.fullmatch(a["name"])), None)
    if file is None:
        return None
    entry = {
        "packageName": wanted["package"],
        "name": wanted["name"],
        "summary": wanted.get("summary", ""),
        "category": wanted["category"],
        "icon": wanted.get("icon"),
        "apk": file["browser_download_url"],
        "size": file["size"],
    }
    old = previous.get(wanted["package"])
    if old and (old["apk"], old["size"]) == (entry["apk"], entry["size"]):
        return entry | {"versionCode": old["versionCode"], "sha256": old["sha256"]}
    apk = fetch(entry["apk"])
    package, version = badging(apk)
    if package != wanted["package"]:
        return None
    return entry | {"versionCode": version, "sha256": hashlib.sha256(apk).hexdigest(), "size": len(apk)}


def catalog_apps(wanted):
    """All apps of another catalog in the same format, except those left out."""
    for app in json.loads(fetch(wanted["url"]))["apps"]:
        if app["packageName"] in wanted.get("except", []):
            continue
        entry = {k: app[k] for k in ("packageName", "name", "summary", "versionCode", "sha256", "size")}
        for key in ("icon", "apk"):
            entry[key] = urllib.parse.urljoin(wanted["url"], app[key]) if app[key] else None
        yield entry | {"category": app.get("category") or wanted["category"]}


def build(wanted, previous, token=None):
    apps = {}

    def add(package, entry):
        if entry is None or package in apps:
            print(f"::warning::{package} {'is in the list twice' if entry else 'has no version that can be offered'}")
        else:
            apps[package] = entry

    for catalog in wanted.get("catalogs", []):
        for entry in catalog_apps(catalog):
            add(entry["packageName"], entry)
    for project in wanted.get("github", []):
        try:
            entry = github_app(project, previous, token)
        except OSError as error:
            print(f"::warning::{project['repo']} did not answer: {error}")
            entry = previous.get(project["package"])
        add(project["package"], entry)
    if wanted.get("fdroid"):
        index = fdroid_index()
        for category, packages in wanted["fdroid"].items():
            for package in packages:
                app = index.get(package)
                add(package, app and fdroid_app(package, category, app))
    return {"format": 1, "apps": sorted(apps.values(), key=lambda a: a["packageName"])}


def main():
    with open(sys.argv[1], encoding="utf-8") as file:
        wanted = json.load(file)
    previous = {}
    if len(sys.argv) > 3 and os.path.exists(sys.argv[3]):
        with open(sys.argv[3], encoding="utf-8") as file:
            previous = {a["packageName"]: a for a in json.load(file)["apps"]}
    index = build(wanted, previous, os.environ.get("GH_TOKEN"))
    with open(sys.argv[2], "w", encoding="utf-8") as file:
        json.dump(index, file, ensure_ascii=False, indent=1)
    print(f"{len(index['apps'])} apps in {len({a['category'] for a in index['apps']})} categories")


if __name__ == "__main__":
    main()
