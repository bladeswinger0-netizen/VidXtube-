#!/usr/bin/env python3
"""Create a reproducible, structural inventory of an Android APK (not an SBOM)."""
from __future__ import annotations

import argparse
import hashlib
import json
import re
import subprocess
import zipfile
from collections import Counter, defaultdict
from pathlib import Path


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--aapt", type=Path, required=True)
    parser.add_argument("--expected-package", required=True)
    args = parser.parse_args()

    apk = args.apk
    if not apk.is_file() or apk.stat().st_size == 0:
        raise SystemExit(f"FAIL: APK missing or empty: {apk}")

    badging = subprocess.run(
        [str(args.aapt), "dump", "badging", str(apk)],
        check=True, capture_output=True, text=True,
    ).stdout
    package_match = re.search(r"^package: name='([^']+)' versionCode='([^']*)' versionName='([^']*)'", badging, re.M)
    if not package_match:
        raise SystemExit("FAIL: aapt did not return a parseable package record")
    package_name, version_code, version_name = package_match.groups()
    if package_name != args.expected_package:
        raise SystemExit(f"FAIL: package {package_name!r} != expected {args.expected_package!r}")

    with zipfile.ZipFile(apk) as archive:
        corrupt_member = archive.testzip()
        if corrupt_member is not None:
            raise SystemExit(f"FAIL: APK ZIP CRC error in {corrupt_member}")
        entries = archive.infolist()
        names = [entry.filename for entry in entries]
        duplicates = sorted(name for name, count in Counter(names).items() if count > 1)
        if duplicates:
            raise SystemExit("FAIL: duplicate APK paths: " + ", ".join(duplicates[:20]))

        native_by_abi: dict[str, list[dict[str, object]]] = defaultdict(list)
        license_candidates: list[str] = []
        for entry in entries:
            match = re.fullmatch(r"lib/([^/]+)/([^/]+\.so)", entry.filename)
            if match:
                abi, filename = match.groups()
                content = archive.read(entry)
                native_by_abi[abi].append({
                    "path": entry.filename,
                    "size_bytes": entry.file_size,
                    "sha256": hashlib.sha256(content).hexdigest(),
                })
            base = Path(entry.filename).name.lower()
            if any(token in base for token in ("license", "licence", "notice", "copying")):
                license_candidates.append(entry.filename)

    native_summary = {
        abi: {
            "library_count": len(libraries),
            "total_size_bytes": sum(int(item["size_bytes"]) for item in libraries),
            "libraries": sorted(libraries, key=lambda item: str(item["path"])),
        }
        for abi, libraries in sorted(native_by_abi.items())
    }
    report = {
        "report_type": "APK structural inventory; not an SBOM or license determination",
        "apk": apk.name,
        "apk_size_bytes": apk.stat().st_size,
        "apk_sha256": sha256_file(apk),
        "package": {
            "application_id": package_name,
            "version_code": version_code,
            "version_name": version_name,
        },
        "archive": {
            "zip_crc_check": "passed",
            "entry_count": len(entries),
            "uncompressed_size_bytes": sum(entry.file_size for entry in entries),
            "duplicate_paths": [],
        },
        "native_libraries": native_summary,
        "license_notice_path_candidates_only": sorted(license_candidates),
        "limitations": [
            "Native library names and paths do not establish their licenses.",
            "Presence or absence of notice-like paths does not establish compliance.",
            "This inventory does not replace a complete resolved-dependency SBOM or source/license audit.",
        ],
    }
    args.output.write_text(json.dumps(report, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    print(f"PASS: APK inventory written to {args.output}")
    print(f"APK SHA-256: {report['apk_sha256']}")
    print(f"Package: {package_name} {version_name} (versionCode {version_code})")
    for abi, summary in native_summary.items():
        print(f"Native ABI {abi}: {summary['library_count']} libraries, {summary['total_size_bytes']} bytes")
    if not native_summary:
        print("Native ABI inventory: no packaged .so libraries")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
