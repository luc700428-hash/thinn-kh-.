#!/usr/bin/env python3
"""Generate public OTA metadata shipped as a GitHub Release asset.

All APK files are already signed. Do not create the manifest for unsigned APKs.
"""
import argparse
import hashlib
import json
import re
from pathlib import Path

REPOSITORY = "luc700428-hash/thinn-kh-."
PACKAGE = "io.atmos.weather"


def validate_concise_notes(text: str) -> None:
    """Stable releases list only a few current, user-facing changes."""
    start="<!-- THINN_INCREMENTAL_CHANGES -->";end="<!-- END_THINN_INCREMENTAL_CHANGES -->"
    if text.count(start)!=1 or text.count(end)!=1:
        raise ValueError("Concise release notes require one current changes block")
    body=text.split(start,1)[1].split(end,1)[0]
    raw=[line for line in body.splitlines() if line.strip()]
    lines=[line.strip() for line in raw]
    # Notes: an optional short lead before the first section, "### " section titles, and 1–6
    # bullets. r127 layout (asked by the owner): a line breaks after every "，" and a paragraph
    # ends at "。", so the lead is a few short lines that each end in "，", "。" or "：", and a
    # bullet carries on in indented lines.
    lead=0
    while lead<len(lines) and lead<12 and not lines[lead].startswith(("- ","### ")) \
            and lines[lead].endswith(("，","。","：")) and len(lines[lead])<=40:
        lead+=1
    raw=raw[lead:];lines=lines[lead:]
    kept=[]
    for original,line in zip(raw,lines):
        if original[:1].isspace() and kept and kept[-1].startswith("- ") and not line.startswith(("- ","### ")):
            if len(line)>90:raise ValueError("Release notes must have 1–6 short user-facing bullets, at most 88 characters each")
            continue
        kept.append(line)
    lines=kept
    # r130: an optional short note at the very end (after the sections), in the same layout.
    tail=0
    while tail<len(lines) and tail<12 and not lines[-1-tail].startswith(("- ","### ")) \
            and lines[-1-tail].endswith(("，","。","：")) and len(lines[-1-tail])<=40:
        tail+=1
    lines=lines[:len(lines)-tail]
    bullets=[line for line in lines if line.startswith("- ")]
    headings=[line for line in lines if line.startswith("### ")]
    if not 1<=len(bullets)<=6 or len(headings)>5 or any(len(line)>90 for line in bullets) \
            or any(len(line)>24 for line in headings) or len(bullets)+len(headings)!=len(lines):
        raise ValueError("Release notes must have 1–6 short user-facing bullets, at most 88 characters each")
    outside=text.split(start,1)[0]+text.split(end,1)[1]
    if any(line.strip() and not line.startswith("# ") for line in outside.splitlines()) or len(text)>900:
        raise ValueError("Keep release notes to a title and the current short changes")
    # The notes describe this app on its own: never compare it with another platform or brand.
    if re.search(r"(?i)\bi\s*os\b|iphone|ipad|apple|蘋果|苹果|安卓|android", text):
        raise ValueError("Release notes must not mention iOS, Apple or other platforms")


def make_manifest(apk: Path, notes: Path, version: str, version_code: int, preview: bool = False, concise: bool = False) -> dict:
    if not re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+", version):
        raise ValueError("version must be a safe x.y.z string")
    if version_code < 1:
        raise ValueError("version_code must be positive")
    if not apk.is_file() or apk.stat().st_size == 0:
        raise ValueError("signed APK is missing or empty")
    checksum = hashlib.sha256()
    with apk.open("rb") as fp:
        for block in iter(lambda: fp.read(1024 * 1024), b""):
            checksum.update(block)
    if preview and not version.startswith("25.0."):
        raise ValueError("preview release must use V25 version")
    release_tag = "v25-preview" if preview else f"v{version}"
    manifest = {
        "schema": 1,
        "apk_size": apk.stat().st_size,
        "version": version,
        "version_code": version_code,
        "package_name": PACKAGE,
        "apk_url": f"https://github.com/{REPOSITORY}/releases/download/{release_tag}/thinn-khi.apk",
        "sha256": checksum.hexdigest(),
        "notes": notes.read_text(encoding="utf-8"),
    }
    if concise:
        validate_concise_notes(manifest["notes"])
    if len((json.dumps(manifest,ensure_ascii=False,indent=2)+"\n").encode("utf-8")) > 131072:
        raise ValueError("OTA manifest exceeds 128 KiB; shorten release notes explicitly instead of silent truncation")
    return manifest


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--apk", type=Path, required=True)
    parser.add_argument("--notes", type=Path, required=True)
    parser.add_argument("--version", required=True)
    parser.add_argument("--version-code", type=int, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--preview", action="store_true", help="Signed rolling test-channel OTA; not a stable release")
    args = parser.parse_args()
    data = make_manifest(args.apk, args.notes, args.version, args.version_code, preview=args.preview, concise=True)
    args.output.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"Public OTA manifest created: {data['version']} SHA256={data['sha256']}")


if __name__ == "__main__":
    main()
