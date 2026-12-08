#!/usr/bin/env python3
"""Injects classes.dex into the aapt2 output APK, keeping resources.arsc stored."""
import argparse
import zipfile
import shutil
import os


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--unsigned", required=True)
    ap.add_argument("--dex", required=True)
    ap.add_argument("--out", required=True)
    args = ap.parse_args()

    shutil.copyfile(args.unsigned, args.out)
    dex_name = os.path.basename(args.dex)

    existing = set()
    with zipfile.ZipFile(args.out, "r") as z:
        existing = set(z.namelist())

    with zipfile.ZipFile(args.out, "a", zipfile.ZIP_DEFLATED) as z:
        if dex_name in existing:
            raise SystemExit("classes.dex already present")
        z.write(args.dex, dex_name)

    # resources.arsc must stay uncompressed for modern Android installers
    if "resources.arsc" in existing:
        tmp = args.out + ".tmp"
        with zipfile.ZipFile(args.out, "r") as src, zipfile.ZipFile(tmp, "w") as dst:
            for item in src.infolist():
                data = src.read(item.filename)
                if item.filename == "resources.arsc":
                    store = zipfile.ZipInfo(item.filename, item.date_time)
                    store.compress_type = zipfile.ZIP_STORED
                    store.external_attr = item.external_attr
                    dst.writestr(store, data)
                else:
                    dst.writestr(item, data)
        os.replace(tmp, args.out)
    print("packaged", args.out)


if __name__ == "__main__":
    main()
