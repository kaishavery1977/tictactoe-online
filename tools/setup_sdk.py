#!/usr/bin/env python3
"""Downloads the minimal Android SDK packages needed to build this game.

Avoids sdkmanager (which mis-parses this project's path because it contains
spaces) by resolving the official repository XML directly.
"""
import os
import shutil
import sys
import urllib.request
import xml.etree.ElementTree as ET
import zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SDK = os.path.join(ROOT, ".build", "sdk")
DL = os.path.join(ROOT, ".build", "dl")
REPO_URL = "https://dl.google.com/android/repository/repository2-3.xml"

WANTED = {
    "platforms;android-35": os.path.join(SDK, "platforms", "android-35"),
    "build-tools;35.0.0": os.path.join(SDK, "build-tools", "35.0.0"),
}


def fetch(url, dest):
    if os.path.exists(dest) and os.path.getsize(dest) > 1024:
        print("cached", os.path.basename(dest))
        return dest
    print("download", url)
    tmp = dest + ".part"
    req = urllib.request.Request(url, headers={"User-Agent": "neon-build/1.0"})
    with urllib.request.urlopen(req, timeout=120) as r, open(tmp, "wb") as f:
        shutil.copyfileobj(r, f)
    os.replace(tmp, dest)
    return dest


def main():
    os.makedirs(DL, exist_ok=True)
    os.makedirs(SDK, exist_ok=True)
    xml_path = fetch(REPO_URL, os.path.join(DL, "repository2-3.xml"))
    tree = ET.parse(xml_path)
    found = {}
    for pkg in tree.getroot().iter("remotePackage"):
        path = pkg.get("path")
        if path not in WANTED:
            continue
        url = None
        for archive in pkg.iter("archive"):
            host = archive.findtext("host-os")
            if host not in (None, "windows"):
                continue
            complete = archive.find("complete")
            if complete is not None:
                url = complete.findtext("url")
                if url and url.startswith("/"):
                    url = "https://dl.google.com" + url
                elif url and not url.startswith("http"):
                    url = "https://dl.google.com/android/repository/" + url
                break
        if url:
            found[path] = url

    missing = [p for p in WANTED if p not in found]
    if missing:
        print("ERROR: package not found in repository:", missing)
        return 1

    for path, url in found.items():
        target = WANTED[path]
        if os.path.isdir(target) and os.listdir(target):
            print("already installed:", path)
            continue
        zip_path = fetch(url, os.path.join(DL, os.path.basename(url)))
        tmp = os.path.join(DL, "extract_" + os.path.basename(url).replace(".zip", ""))
        if os.path.isdir(tmp):
            shutil.rmtree(tmp)
        os.makedirs(tmp)
        print("unzip", zip_path)
        with zipfile.ZipFile(zip_path) as z:
            z.extractall(tmp)
        entries = [e for e in os.listdir(tmp) if not e.startswith(".")]
        src = os.path.join(tmp, entries[0]) if len(entries) == 1 and os.path.isdir(os.path.join(tmp, entries[0])) else tmp
        if os.path.isdir(target):
            shutil.rmtree(target)
        os.makedirs(os.path.dirname(target), exist_ok=True)
        shutil.move(src, target)
        shutil.rmtree(tmp, ignore_errors=True)
        print("installed", path, "->", target)

    jar = os.path.join(SDK, "platforms", "android-35", "android.jar")
    aapt2 = os.path.join(SDK, "build-tools", "35.0.0", "aapt2.exe")
    print("android.jar:", os.path.exists(jar))
    print("aapt2:", os.path.exists(aapt2))
    return 0 if os.path.exists(jar) and os.path.exists(aapt2) else 1


if __name__ == "__main__":
    sys.exit(main())
