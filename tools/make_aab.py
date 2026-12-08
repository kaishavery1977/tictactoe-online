#!/usr/bin/env python3
"""Builds the base module zip for bundletool from aapt2 --proto-format output."""
import argparse
import os
import shutil
import zipfile


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--proto-apk", required=True)
    ap.add_argument("--dex", required=True)
    ap.add_argument("--out", required=True)
    ap.add_argument("--work", required=True)
    args = ap.parse_args()

    if os.path.isdir(args.work):
        shutil.rmtree(args.work)
    base = os.path.join(args.work, "base")
    os.makedirs(os.path.join(base, "manifest"))
    os.makedirs(os.path.join(base, "dex"))

    with zipfile.ZipFile(args.proto_apk) as z:
        names = z.namelist()
        for name in names:
            if name == "AndroidManifest.xml":
                with z.open(name) as src, open(os.path.join(base, "manifest", "AndroidManifest.xml"), "wb") as dst:
                    shutil.copyfileobj(src, dst)
            elif name == "resources.pb":
                with z.open(name) as src, open(os.path.join(base, "resources.pb"), "wb") as dst:
                    shutil.copyfileobj(src, dst)
            elif name.startswith("res/"):
                target = os.path.join(base, name)
                os.makedirs(os.path.dirname(target), exist_ok=True)
                with z.open(name) as src, open(target, "wb") as dst:
                    shutil.copyfileobj(src, dst)

    shutil.copyfile(args.dex, os.path.join(base, "dex", "classes.dex"))

    with zipfile.ZipFile(args.out, "w", zipfile.ZIP_DEFLATED) as out:
        for root, _dirs, files in os.walk(base):
            for f in sorted(files):
                full = os.path.join(root, f)
                rel = os.path.relpath(full, base).replace("\\", "/")
                out.write(full, rel)
    print("module zip:", args.out, os.path.getsize(args.out), "bytes")


if __name__ == "__main__":
    main()
