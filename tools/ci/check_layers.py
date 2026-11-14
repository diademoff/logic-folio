#!/usr/bin/env python3
"""Mechanical boundary, modularity, permission, UI-token, and fixture-size checks.

Supports repository scans, staged changes, and Android's merged manifest.
Zero third-party dependencies (Python 3.11+ stdlib).
"""

from __future__ import annotations

import argparse
import os
import re
import subprocess
import sys
import tomllib
import xml.etree.ElementTree as ET
from io import BytesIO
from pathlib import Path

PURE_JVM_PREFIXES = ("engine/src/", "core/showcase-api/src/")
ANDROID_IMPORT_RE = re.compile(
    r"^\s*import\s+(android\.|androidx\.|[A-Za-z0-9_.]+\.R(\.|\s|$))"
)
NETWORK_PERMISSIONS = {"android.permission.INTERNET", "android.permission.ACCESS_NETWORK_STATE"}
ANDROID_NAME = "{http://schemas.android.com/apk/res/android}name"
TOOLS_NODE = "{http://schemas.android.com/tools}node"
HEX_COLOR_RE = re.compile(r"\bColor\s*\(\s*0[xX][0-9A-Fa-f]{6,8}")
# Test resources include KMP source sets (commonTest, jvmTest) and Android variants (testDebug).
FIXTURE_PATH_RE = re.compile(r"/(?:testdata|fixtures|(?:test|[^/]+Test)(?:[A-Z][^/]*)?/resources)/")
TOKEN_ALLOWED_SEGMENTS = ("/theme/", "/palette/", "/test/", "/androidTest/")


def staged_blob(root: Path, rel: str) -> bytes:
    return subprocess.check_output(["git", "cat-file", "blob", f":{rel}"], cwd=root)


def load_config(root: Path, *, staged_only: bool = False) -> dict:
    rel = "tools/ci/long-modules.toml"
    if staged_only:
        if subprocess.check_output(["git", "ls-files", "--", rel], cwd=root):
            return tomllib.loads(staged_blob(root, rel).decode("utf-8"))
    elif (root / rel).is_file():
        with (root / rel).open("rb") as fh:
            return tomllib.load(fh)
    return {}


def list_files(root: Path, staged_only: bool) -> list[str]:
    if staged_only:
        out = subprocess.check_output(
            ["git", "diff", "--cached", "--name-only", "-z", "--diff-filter=ACMRT"],
            cwd=root,
        )
        return [os.fsdecode(name) for name in out.split(b"\0") if name]
    files: list[str] = []
    for path in root.rglob("*"):
        if not path.is_file():
            continue
        rel = path.relative_to(root).as_posix()
        if rel.startswith(".") or rel.startswith("build/"):
            continue
        if "/build/" in rel or "/__pycache__/" in rel:
            continue
        files.append(rel)
    return sorted(files)


def strip_kotlin_line_comment(line: str) -> str:
    idx = line.find("//")
    return line[:idx] if idx >= 0 else line


def check_manifest(source: Path | BytesIO, *, merged: bool) -> list[str]:
    try:
        manifest = ET.parse(source).getroot()
    except (OSError, ET.ParseError, LookupError) as error:
        return [f"cannot read Android manifest: {error}"]
    if manifest.tag != "manifest":
        return ["expected a <manifest> root element"]

    errors = []
    for node in manifest:
        if node.tag != "uses-permission" and not node.tag.startswith("uses-permission-sdk-"):
            continue
        if not merged and node.get(TOOLS_NODE) in {"remove", "removeAll"}:
            continue
        permission = node.get(ANDROID_NAME)
        if permission in NETWORK_PERMISSIONS:
            errors.append(f"forbidden network permission in offline app: {permission}")
    return errors


def check_files(
    root: Path, rel_paths: list[str], config: dict, *, staged_only: bool = False
) -> tuple[list[str], list[str]]:
    errors: list[str] = []
    warnings: list[str] = []

    defaults = config.get("defaults", {})
    max_loc = int(defaults.get("max_kotlin_lines", 500))
    warn_loc = int(defaults.get("warn_kotlin_lines", 350))
    max_fixture_bytes = int(defaults.get("max_fixture_bytes", 51200))

    exempt_loc_prefixes = tuple(
        config.get("exempt_prefixes", {}).get("kotlin_loc", ["engine/src/"])
    )
    module_exceptions = config.get("module_exceptions", {})
    fixture_exceptions = config.get("fixture_exceptions", {})

    for rel in rel_paths:
        path = root / rel
        if not staged_only and not path.is_file():
            continue

        # 1. Fixture size ceiling (<= 50 KB default)
        if FIXTURE_PATH_RE.search(f"/{rel}"):
            if staged_only:
                size = int(subprocess.check_output(["git", "cat-file", "-s", f":{rel}"], cwd=root))
            else:
                size = path.stat().st_size
            exc = fixture_exceptions.get(rel)
            limit = int(exc["max_bytes"]) if exc else max_fixture_bytes
            if size > limit:
                errors.append(
                    f"{rel}: fixture size is {size} bytes (limit: {limit} bytes). "
                    "Keep fixtures compact or generate test corpora in memory."
                )

        # 2. Offline-only manifest guard (zero network permissions)
        if rel.endswith("AndroidManifest.xml"):
            source = BytesIO(staged_blob(root, rel)) if staged_only else path
            errors.extend(f"{rel}: {error}" for error in check_manifest(source, merged=False))

        if not rel.endswith(".kt"):
            continue

        data = staged_blob(root, rel) if staged_only else path.read_bytes()
        text = data.decode("utf-8", errors="replace")
        lines = text.splitlines()

        # 3. 500-line ceiling on non-vendored Kotlin sources
        if not rel.startswith(exempt_loc_prefixes) and "/generated/" not in f"/{rel}":
            line_count = len(lines)
            exc = module_exceptions.get(rel)
            limit = int(exc["max_lines"]) if exc else max_loc
            if line_count > limit:
                errors.append(
                    f"{rel}: {line_count} lines exceeds limit ({limit}). "
                    "Split into cohesive modules or document an exception in "
                    "tools/ci/long-modules.toml."
                )
            elif exc is None and line_count > warn_loc:
                warnings.append(f"{rel}: {line_count} lines (soft warning > {warn_loc}).")

        # 4. Pure-JVM boundary: zero Android/Compose/R imports in :engine & :core:showcase-api
        if rel.startswith(PURE_JVM_PREFIXES):
            for lineno, line in enumerate(lines, start=1):
                if ANDROID_IMPORT_RE.match(line):
                    errors.append(
                        f"{rel}:{lineno}: forbidden Android/Compose/R import in pure-JVM "
                        f"module: {line.strip()}"
                    )

        # 5. Zero hardcoded hex Color(0x...) in UI feature/app code outside theme/palette/tests
        if (rel.startswith("feature/") or rel.startswith("app/")) and not any(
            seg in f"/{rel}" for seg in TOKEN_ALLOWED_SEGMENTS
        ):
            for lineno, line in enumerate(lines, start=1):
                code = strip_kotlin_line_comment(line)
                if HEX_COLOR_RE.search(code):
                    errors.append(
                        f"{rel}:{lineno}: hardcoded hex Color(...) outside theme/palette: "
                        f"{line.strip()}"
                    )

    return errors, warnings


def main() -> int:
    parser = argparse.ArgumentParser(description="Check Logic Folio architecture boundaries.")
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument(
        "--staged",
        action="store_true",
        help="Check only git-staged files (used by pre-commit hook).",
    )
    mode.add_argument(
        "--merged-manifest",
        type=Path,
        help="Check permissions in the merged Android manifest, including library declarations.",
    )
    parser.add_argument(
        "--root",
        type=Path,
        default=Path.cwd(),
        help="Repository root directory.",
    )
    args = parser.parse_args()

    root = args.root.resolve()
    if args.merged_manifest is not None:
        manifest = root / args.merged_manifest
        errors = [f"{manifest}: {error}" for error in check_manifest(manifest, merged=True)]
        warnings = []
    else:
        config = load_config(root, staged_only=args.staged)
        rel_paths = list_files(root, staged_only=args.staged)
        errors, warnings = check_files(root, rel_paths, config, staged_only=args.staged)

    for w in warnings:
        print(f"WARNING: {w}", file=sys.stderr)
    for e in errors:
        print(f"ERROR: {e}", file=sys.stderr)

    if errors:
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
