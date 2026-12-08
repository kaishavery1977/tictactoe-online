#!/usr/bin/env python3
"""Resolves bundletool's runtime dependency closure from Google Maven / Maven Central.

The GitHub bundletool-all jar is unreachable from this network, and the Google Maven
artifact is not shaded, so we assemble an equivalent classpath ourselves.
"""
import os
import sys
import urllib.request
import xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, ".build", "deps")
REPOS = [
    "https://dl.google.com/dl/android/maven2/",
    "https://repo1.maven.org/maven2/",
]
NS = "{http://maven.apache.org/POM/4.0.0}"
ROOT_DEP = ("com.android.tools.build", "bundletool", "1.17.2")
SKIP_GROUPS = set()
SKIP_ARTIFACTS = {"gradle", "builder", "bundletool"}  # AGP-only artifacts

seen = set()
jars = []


def download(url, dest):
    if os.path.exists(dest) and os.path.getsize(dest) > 0:
        return True
    os.makedirs(os.path.dirname(dest), exist_ok=True)
    try:
        req = urllib.request.Request(url, headers={"User-Agent": "neon-build/1.0"})
        with urllib.request.urlopen(req, timeout=60) as r, open(dest + ".part", "wb") as f:
            f.write(r.read())
        os.replace(dest + ".part", dest)
        return True
    except Exception:
        return False


def coord_path(group, artifact, version, ext):
    return f"{group.replace('.', '/')}/{artifact}/{version}/{artifact}-{version}.{ext}"


def find(group, artifact, version, ext):
    local = os.path.join(OUT, group.replace(".", "_"), f"{artifact}-{version}.{ext}")
    if os.path.exists(local) and os.path.getsize(local) > 0:
        return local
    for repo in REPOS:
        if download(repo + coord_path(group, artifact, version, ext), local):
            return local
    return None


def props_of(pom, group, artifact, version):
    props = {
        "project.version": version,
        "project.groupId": group,
        "project.artifactId": artifact,
        "version": version,
    }
    node = pom.find(NS + "properties")
    if node is not None:
        for child in node:
            tag = child.tag.replace(NS, "")
            props[tag] = (child.text or "").strip()
    parent = pom.find(NS + "parent")
    if parent is not None:
        for key in ("version", "groupId", "artifactId"):
            props.setdefault("project.parent." + key, (parent.findtext(NS + key) or "").strip())
            props.setdefault("parent." + key, (parent.findtext(NS + key) or "").strip())
    return props


def subst(value, props):
    if value is None:
        return None
    out = value
    for _ in range(4):
        if "${" not in out:
            break
        for key, val in props.items():
            out = out.replace("${" + key + "}", val or "")
    return out if "${" not in out else None


def resolve(group, artifact, version, depth=0):
    key = (group, artifact, version)
    if key in seen:
        return
    seen.add(key)
    pom_path = find(group, artifact, version, "pom")
    if not pom_path:
        print("  ! pom missing", key, file=sys.stderr)
        return
    pom = ET.parse(pom_path).getroot()
    props = props_of(pom, group, artifact, version)
    packaging = (pom.findtext(NS + "packaging") or "jar").strip()

    if packaging in ("jar", "bundle"):
        jar = find(group, artifact, version, "jar")
        if jar:
            jars.append((group, artifact, version, jar))
        else:
            print("  ! jar missing", key, file=sys.stderr)

    deps = pom.find(NS + "dependencies")
    if deps is None:
        return
    for dep in deps.findall(NS + "dependency"):
        g = subst((dep.findtext(NS + "groupId") or "").strip(), props)
        a = subst((dep.findtext(NS + "artifactId") or "").strip(), props)
        v = subst((dep.findtext(NS + "version") or "").strip(), props)
        scope = (dep.findtext(NS + "scope") or "compile").strip()
        optional = (dep.findtext(NS + "optional") or "false").strip()
        if not g or not a or not v:
            continue
        if scope in ("test", "provided", "system") or optional == "true":
            continue
        if g in SKIP_GROUPS or a in SKIP_ARTIFACTS:
            continue
        resolve(g, a, v, depth + 1)


def vkey(version):
    parts = []
    for chunk in version.replace("-", ".").split("."):
        parts.append(int(chunk) if chunk.isdigit() else 0)
    return tuple(parts + [0] * 4)[:4]


def main():
    os.makedirs(OUT, exist_ok=True)
    resolve(*ROOT_DEP)
    best = {}
    for group, artifact, version, path in jars:
        key = (group, artifact)
        if key not in best or vkey(version) > vkey(best[key][0]):
            best[key] = (version, path)
    chosen = [path for _, path in best.values()]
    cp = ";".join(chosen)
    with open(os.path.join(ROOT, ".build", "bundletool_cp.txt"), "w") as f:
        f.write(cp)
    print("resolved", len(chosen), "jars")
    for j in chosen:
        print(" ", os.path.basename(j))
    return 0


if __name__ == "__main__":
    sys.exit(main())
