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
NETWORK_PERMISSIONS = {
    "android.permission.INTERNET",
    "android.permission.ACCESS_NETWORK_STATE",
    "android.permission.ACCESS_WIFI_STATE",
    "android.permission.CHANGE_NETWORK_STATE",
    "android.permission.CHANGE_WIFI_STATE",
}
ALLOWED_MERGED_PERMISSIONS = {
    "android.permission.VIBRATE",
    "com.logicfolio.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
}
DOWNLOADABLE_FONT_RE = re.compile(
    r"\b(?:GoogleFont|FontsContractCompat|DownloadableFont)\b|fontProviderAuthority|font_certs"
)
ROUNDED_CORNER_RE = re.compile(r"\bRoundedCornerShape\s*\(")
SNAP_TO_RE = re.compile(r"\bsnapTo\s*\(")
BLUR_API_RE = re.compile(
    r"\b(?:BlurEffect|RenderEffect\.createBlurEffect|RenderEffect\.createChainEffect|hazeEffect)\b|\.blur\s*\("
)
ALLOWED_BLUR_FILES = {"app/src/main/kotlin/com/logicfolio/app/ui/FolioGlass.kt"}
ALLOWED_SNAP_TO_TARGETS = {
    ("app/src/main/kotlin/com/logicfolio/app/MainActivity.kt", "onCreate"),
    ("app/src/main/kotlin/com/logicfolio/app/board/BoardCamera.kt", "settle"),
    ("app/src/main/kotlin/com/logicfolio/app/board/PuzzleBoardCanvas.kt", "PuzzleBoardCanvas"),
    ("app/src/main/kotlin/com/logicfolio/app/ui/PlayDialogs.kt", "PresetDetentWheel"),
    ("app/src/main/kotlin/com/logicfolio/app/ui/ShareImportDialog.kt", "ShareImportContent"),
    ("app/src/main/kotlin/com/logicfolio/app/ui/TactileControls.kt", "TactileKey3D"),
    ("app/src/main/kotlin/com/logicfolio/app/ui/TactileControls.kt", "QuietGlyphButton"),
}
HOT_DRAW_FILES = {
    "app/src/main/kotlin/com/logicfolio/app/ui/AgslMaterials.kt",
    "app/src/main/kotlin/com/logicfolio/app/ui/FolioAtmosphere.kt",
    "app/src/main/kotlin/com/logicfolio/app/ui/FolioGlass.kt",
    "app/src/main/kotlin/com/logicfolio/app/ui/FolioIcons.kt",
    "app/src/main/kotlin/com/logicfolio/app/ui/FolioSheetHandle.kt",
    "app/src/main/kotlin/com/logicfolio/app/ui/FolioSheetHost.kt",
    "app/src/main/kotlin/com/logicfolio/app/ui/GalleryCards.kt",
    "app/src/main/kotlin/com/logicfolio/app/ui/GalleryMotion.kt",
    "app/src/main/kotlin/com/logicfolio/app/ui/GalleryScreen.kt",
    "app/src/main/kotlin/com/logicfolio/app/ui/InkPill.kt",
    "app/src/main/kotlin/com/logicfolio/app/ui/LivingVisuals.kt",
    "app/src/main/kotlin/com/logicfolio/app/ui/MorphPanel.kt",
    "app/src/main/kotlin/com/logicfolio/app/ui/PressScale.kt",
    "app/src/main/kotlin/com/logicfolio/app/ui/PuzzleCoverPreview.kt",
    "app/src/main/kotlin/com/logicfolio/app/ui/StatusIsland.kt",
    "app/src/main/kotlin/com/logicfolio/app/ui/UndoTimeMachine.kt",
    "app/src/main/kotlin/com/logicfolio/app/board/PuzzleBoardCanvas.kt",
    "app/src/main/kotlin/com/logicfolio/app/board/BoardOverlays.kt",
    "app/src/main/kotlin/com/logicfolio/app/board/VectorDrawSink.kt",
}
STOCK_MENU_RE = re.compile(r"\b(?:DropdownMenu|DropdownMenuItem|ExposedDropdownMenuBox)\b|\bPopup\s*\(")
STOCK_SHEET_RE = re.compile(r"\bModalBottomSheet\s*\(")
STOCK_RIPPLE_RE = re.compile(r"\b(?:rememberRipple|LocalRippleConfiguration|RippleConfiguration)\b|\bripple\s*\(")
INFINITE_MOTION_RE = re.compile(r"\b(?:rememberInfiniteTransition|infiniteRepeatable)\b")
CATEGORY_PROPERTY_WIDGET_RE = re.compile(r"\b(?:FilterChip|TabRow|SegmentedButton)\b")
PLAY_SEAM_RE = re.compile(r"\b(?:HorizontalDivider|Divider|TopAppBar|CenterAlignedTopAppBar|MediumTopAppBar|LargeTopAppBar)\s*\(|drawBottomDivider\s*=\s*true|\b36\.dp\b")
SCROLL_READ_RE = re.compile(r"\.(?:firstVisibleItemScrollOffset|firstVisibleItemIndex|layoutInfo)\b")
SCROLL_SINK_RE = re.compile(r"\b(?:graphicsLayer|drawBehind|drawWithContent|drawWithCache|offset|derivedStateOf|snapshotFlow|withoutReadObservation|LaunchedEffect|launch)\s*(?:\([^)]*\))?\s*\{")
HOT_DRAW_PREFIX = "app/src/main/kotlin/com/logicfolio/app/board/render/"
HOT_DRAW_ALLOC_RE = re.compile(
    r"\b(?:Stroke|Path|Paint|Rect|ShaderBrush|PathEffect\.(?:dash|corner)PathEffect|Brush\.(?:linear|horizontal|vertical|radial|sweep)Gradient|(?:mutableL|l)istOf)\s*\("
)
FUN_DECL_RE = re.compile(r"^[ ]{0,4}(?:(?:private|internal|public|override|suspend|inline)\s+)*fun\s+(?:[A-Za-z0-9_<>.,\s]+\.)?([A-Za-z0-9_]+)\s*\(")
DRAW_SCOPE_FUN_RE = re.compile(
    r"^[ ]{0,4}(?:(?:private|internal|public|override|suspend|inline)\s+)*fun\s+(?:(?:<[^>]+>\s+)?DrawScope\.[A-Za-z0-9_]+\s*\(|[A-Za-z0-9_]+\s*\([^)]*:\s*DrawScope\b)"
)
DRAW_LAMBDA_RE = re.compile(r"\b(?:onDrawBehind|onDrawWithContent|drawBehind|drawWithContent)\s*(?:\{|$)|\bCanvas\s*\(")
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


def strip_kotlin_comments(lines: list[str]) -> list[str]:
    """Strip // and nested /* ... */ comments while respecting strings, raw strings, and chars."""
    out: list[str] = []
    block_depth = 0
    in_raw_str = False
    for raw in lines:
        buf: list[str] = []
        i = 0
        n = len(raw)
        in_str = False
        in_char = False
        while i < n:
            if block_depth > 0:
                if i + 1 < n and raw[i : i + 2] == "/*":
                    block_depth += 1
                    i += 2
                elif i + 1 < n and raw[i : i + 2] == "*/":
                    block_depth -= 1
                    i += 2
                else:
                    i += 1
                continue
            if in_raw_str:
                if i + 2 < n and raw[i : i + 3] == '"""':
                    buf.append('"""')
                    in_raw_str = False
                    i += 3
                else:
                    buf.append(raw[i])
                    i += 1
                continue
            ch = raw[i]
            if in_str:
                buf.append(ch)
                if ch == "\\" and i + 1 < n:
                    buf.append(raw[i + 1])
                    i += 2
                    continue
                if ch == '"':
                    in_str = False
                i += 1
                continue
            if in_char:
                buf.append(ch)
                if ch == "\\" and i + 1 < n:
                    buf.append(raw[i + 1])
                    i += 2
                    continue
                if ch == "'":
                    in_char = False
                i += 1
                continue
            if i + 1 < n and raw[i : i + 2] == "//":
                break
            if i + 1 < n and raw[i : i + 2] == "/*":
                block_depth += 1
                i += 2
                continue
            if i + 2 < n and raw[i : i + 3] == '"""':
                buf.append('"""')
                in_raw_str = True
                i += 3
                continue
            if ch == '"':
                in_str = True
            elif ch == "'":
                in_char = True
            buf.append(ch)
            i += 1
        out.append("".join(buf))
    return out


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
        elif merged and permission not in ALLOWED_MERGED_PERMISSIONS:
            errors.append(f"unexpected permission in merged offline manifest: {permission}")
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

        # 2b. Zero downloadable/remote font providers in XML resources
        if rel.endswith(".xml") and not rel.startswith("engine/"):
            xml_text = (staged_blob(root, rel) if staged_only else path.read_bytes()).decode(
                "utf-8", errors="replace"
            )
            for lineno, line in enumerate(xml_text.splitlines(), start=1):
                if DOWNLOADABLE_FONT_RE.search(line):
                    errors.append(
                        f"{rel}:{lineno}: forbidden downloadable font declaration in offline app"
                    )

        if not rel.endswith(".kt"):
            continue

        data = staged_blob(root, rel) if staged_only else path.read_bytes()
        text = data.decode("utf-8", errors="replace")
        lines = text.splitlines()
        code_lines = strip_kotlin_comments(lines)
        clean_text = "\n".join(code_lines)

        if not rel.startswith("engine/") and "/test/" not in f"/{rel}":
            for lineno, line in enumerate(lines, start=1):
                code = strip_kotlin_line_comment(line)
                if DOWNLOADABLE_FONT_RE.search(code):
                    errors.append(
                        f"{rel}:{lineno}: forbidden downloadable font API in offline app: "
                        f"{line.strip()}"
                    )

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

        if "/test/" in f"/{rel}" or "/androidTest/" in f"/{rel}" or rel.startswith("engine/"):
            continue

        # 6. Unified squircle corner language: zero raw RoundedCornerShape in app ui/
        if rel.startswith("app/src/main/kotlin/com/logicfolio/app/ui/"):
            for lineno, line in enumerate(lines, start=1):
                code = strip_kotlin_line_comment(line)
                if ROUNDED_CORNER_RE.search(code):
                    errors.append(
                        f"{rel}:{lineno}: use FolioShapes.* instead of raw RoundedCornerShape(...): "
                        f"{line.strip()}"
                    )

        # 7. Honest glass blur allowlist: blur APIs strictly isolated to FolioGlass.kt
        if rel not in ALLOWED_BLUR_FILES:
            for lineno, line in enumerate(lines, start=1):
                code = strip_kotlin_line_comment(line)
                if BLUR_API_RE.search(code):
                    errors.append(
                        f"{rel}:{lineno}: blur API outside FolioGlass.kt allowlist: {line.strip()}"
                    )

        # 8. Zero unapproved snapTo(...) teleports outside explicit path:fn allowlist
        current_fn: str | None = None
        brace_depth = 0
        in_type_body = False
        for lineno, line in enumerate(lines, start=1):
            code = strip_kotlin_line_comment(line)
            stripped = code.strip()
            if brace_depth == 0:
                if re.match(r"^(?:(?:private|internal|public|abstract|sealed|data|open)\s+)*(?:class|object|interface)\b", stripped):
                    in_type_body = True
                    current_fn = None
                else:
                    fn_match = FUN_DECL_RE.match(code)
                    if fn_match:
                        in_type_body = False
                        current_fn = fn_match.group(1)
            elif brace_depth == 1 and in_type_body:
                fn_match = FUN_DECL_RE.match(code)
                if fn_match:
                    current_fn = fn_match.group(1)
            if SNAP_TO_RE.search(code):
                if (rel, current_fn) not in ALLOWED_SNAP_TO_TARGETS:
                    errors.append(
                        f"{rel}:{lineno}: unapproved snapTo(...) in {current_fn or '<top>'}: "
                        f"{line.strip()}"
                    )
            brace_depth = max(0, brace_depth + code.count("{") - code.count("}"))
            if brace_depth == 0:
                in_type_body = False

        # 9. Zero per-frame Stroke/Path/ShaderBrush/Gradient/PathEffect/listOf allocations in hot draw paths
        if rel in HOT_DRAW_FILES or rel.startswith(HOT_DRAW_PREFIX):
            in_draw_scope_fn = False
            draw_scope_entry_depth = 0
            draw_scope_saw_brace = False
            in_draw_lambda = False
            draw_lambda_entry_depth = 0
            draw_lambda_saw_brace = False
            depth = 0
            for lineno, code in enumerate(code_lines, start=1):
                stripped = code.strip()
                if stripped.startswith(("import ", "package ")):
                    continue
                if in_draw_scope_fn and not draw_scope_saw_brace:
                    if "{" in code:
                        draw_scope_saw_brace = True
                    elif stripped == "" or (depth == draw_scope_entry_depth and FUN_DECL_RE.match(code)):
                        in_draw_scope_fn = False
                if not in_draw_scope_fn and depth <= 1 and DRAW_SCOPE_FUN_RE.match(code):
                    in_draw_scope_fn = True
                    draw_scope_entry_depth = depth
                    draw_scope_saw_brace = "{" in code
                if in_draw_lambda and not draw_lambda_saw_brace and "{" in code:
                    draw_lambda_saw_brace = True
                if not in_draw_lambda and DRAW_LAMBDA_RE.search(code):
                    in_draw_lambda = True
                    draw_lambda_entry_depth = depth
                    draw_lambda_saw_brace = "{" in code
                if (in_draw_scope_fn or in_draw_lambda) and HOT_DRAW_ALLOC_RE.search(code):
                    errors.append(
                        f"{rel}:{lineno}: per-frame draw allocation in hot draw path: "
                        f"{stripped}"
                    )
                depth = max(0, depth + code.count("{") - code.count("}"))
                if in_draw_scope_fn and draw_scope_saw_brace and depth <= draw_scope_entry_depth:
                    in_draw_scope_fn = False
                if in_draw_lambda and draw_lambda_saw_brace and depth <= draw_lambda_entry_depth:
                    in_draw_lambda = False

        # 10. Physical-object menus: ban stock DropdownMenu/Popup in app ui/
        if rel.startswith("app/src/main/kotlin/com/logicfolio/app/ui/"):
            for lineno, code in enumerate(code_lines, start=1):
                if STOCK_MENU_RE.search(code):
                    errors.append(f"{rel}:{lineno}: use MorphPanel instead of stock menu/Popup: {lines[lineno - 1].strip()}")

        # 11. Global PressScale indication: ban stock ripple and interactive Surface(onClick/selected) in ui/
        if rel.startswith("app/src/main/kotlin/com/logicfolio/app/ui/"):
            for lineno, code in enumerate(code_lines, start=1):
                if STOCK_RIPPLE_RE.search(code):
                    errors.append(f"{rel}:{lineno}: stock ripple forbidden (use global PressScale): {lines[lineno - 1].strip()}")
            for m in re.finditer(r"\bSurface\s*\([^)]{0,220}\b(?:onClick|selected)\s*=", clean_text, re.DOTALL):
                lineno = clean_text[: m.start()].count("\n") + 1
                errors.append(
                    f"{rel}:{lineno}: interactive Surface(onClick/selected) bypasses LocalIndication PressScale; "
                    f"use non-interactive Surface + Modifier.clickable/selectable"
                )
        if rel == "app/src/main/kotlin/com/logicfolio/app/theme/Theme.kt":
            if not re.search(r"\bLocalIndication\s+provides\s+PressScale\b", clean_text):
                errors.append(f"{rel}: LogicFolioTheme must provide `LocalIndication provides PressScale`")
            if not re.search(r"\bLocalRippleConfiguration\s+provides\s+null\b", clean_text):
                errors.append(f"{rel}: LogicFolioTheme must provide `LocalRippleConfiguration provides null`")
        if rel == "app/src/main/kotlin/com/logicfolio/app/ui/PressScale.kt":
            if not re.search(r"\bobject\s+PressScale\s*:\s*IndicationNodeFactory\b", clean_text):
                errors.append(f"{rel}: PressScale must be an `object PressScale : IndicationNodeFactory`")
            if "rememberUpdatedInstance" in clean_text:
                errors.append(f"{rel}: deprecated rememberUpdatedInstance is forbidden in PressScale")

        # 12. Zero infinite animations in ui/ (enforces A6 == 0 idle churn)
        if rel.startswith("app/src/main/kotlin/com/logicfolio/app/ui/"):
            for lineno, code in enumerate(code_lines, start=1):
                if INFINITE_MOTION_RE.search(code):
                    errors.append(f"{rel}:{lineno}: infinite animation violates A6 == 0: {lines[lineno - 1].strip()}")

        # 13. Physical InkPill contract on category/theme selectors
        if rel == "app/src/main/kotlin/com/logicfolio/app/ui/GalleryScreen.kt":
            for lineno, code in enumerate(code_lines, start=1):
                if CATEGORY_PROPERTY_WIDGET_RE.search(code):
                    errors.append(f"{rel}:{lineno}: use InkPillRow instead of stock chip/tab widget: {lines[lineno - 1].strip()}")
            if "InkPillRow(" not in clean_text:
                errors.append(f"{rel}: GalleryScreen must use physical InkPillRow for category selection")
        if rel == "app/src/main/kotlin/com/logicfolio/app/ui/InkPill.kt":
            if len(re.findall(r"\bAnimatable\s*\(", clean_text)) < 2:
                errors.append(f"{rel}: InkPill must drive >= 2 independent Animatable edges (lead & trail)")
            # A clipped foreground row can use a native outline instead of a draw-time path.
            ink_mask = re.search(
                r"\.testTag\(pillTestTag\)\s*(?:\.clearAndSetSemantics\s*\{\s*\}\s*)?\.clip\(CircleShape\)",
                clean_text,
            )
            if not ink_mask and not re.search(r"\bclipRect\s*\(", clean_text):
                errors.append(f"{rel}: InkPill needs a clipped foreground row or clipRect")
            if re.search(r"\bclipPath\s*\(", clean_text):
                errors.append(f"{rel}: avoid clipPath on moving pills")

        # 14. Gallery must use LazyVerticalGrid with stable keys (never LazyColumn of Row-pairs)
        if rel == "app/src/main/kotlin/com/logicfolio/app/ui/GalleryScreen.kt":
            if re.search(r"\bLazyColumn\b", clean_text):
                errors.append(f"{rel}: GalleryScreen must use LazyVerticalGrid, not LazyColumn")
            if "LazyVerticalGrid(" not in clean_text:
                errors.append(f"{rel}: GalleryScreen must render cards in LazyVerticalGrid")
            for m in re.finditer(r"\b(?:item|items|itemsIndexed)\s*\(", clean_text):
                call_head = clean_text[m.start() : m.start() + 180]
                if not re.search(r"\bkey\s*=", call_head):
                    errors.append(f"{rel}: LazyVerticalGrid item/items call missing explicit `key =`")

        # 15. Scroll state reads strictly inside deferred sinks (graphicsLayer/draw/offset/LaunchedEffect)
        if rel in {
            "app/src/main/kotlin/com/logicfolio/app/ui/GalleryScreen.kt",
            "app/src/main/kotlin/com/logicfolio/app/ui/GalleryCards.kt",
            "app/src/main/kotlin/com/logicfolio/app/ui/GalleryMotion.kt",
        }:
            sink_depths: list[int] = []
            s_depth = 0
            for lineno, code in enumerate(code_lines, start=1):
                if SCROLL_SINK_RE.search(code):
                    sink_depths.append(s_depth)
                if SCROLL_READ_RE.search(code) and not sink_depths:
                    errors.append(
                        f"{rel}:{lineno}: scroll state read outside graphicsLayer/draw/offset/LaunchedEffect sink: "
                        f"{lines[lineno - 1].strip()}"
                    )
                s_depth = max(0, s_depth + code.count("{") - code.count("}"))
                while sink_depths and s_depth <= sink_depths[-1]:
                    sink_depths.pop()

        # 16. Seamless PlayTopBar & zero dead status strip
        if rel in {
            "app/src/main/kotlin/com/logicfolio/app/ui/PlayChrome.kt",
            "app/src/main/kotlin/com/logicfolio/app/ui/PlayScreen.kt",
        }:
            for lineno, code in enumerate(code_lines, start=1):
                if PLAY_SEAM_RE.search(code):
                    errors.append(f"{rel}:{lineno}: seamless Play chrome forbids dividers/TopAppBar/36.dp strip: {lines[lineno - 1].strip()}")

        # 17. StatusIsland physical morphing contract
        if rel == "app/src/main/kotlin/com/logicfolio/app/ui/StatusIsland.kt":
            if "AnimatedContent(" not in clean_text or not re.search(r"contentKey\s*=\s*\{\s*it::class\s*\}", clean_text):
                errors.append(f"{rel}: StatusIsland must use AnimatedContent with `contentKey = {{ it::class }}`")
            if "SizeTransform" not in clean_text:
                errors.append(f"{rel}: StatusIsland must morph bounds via SizeTransform")
            if "Crossfade(" in clean_text:
                errors.append(f"{rel}: StatusIsland must not use flat Crossfade")

        # 18. Built-in FolioSheetHost (ban stock Dialog-based ModalBottomSheet) & optical header dissolve
        if rel.startswith("app/src/main/kotlin/com/logicfolio/app/ui/"):
            for lineno, code in enumerate(code_lines, start=1):
                if STOCK_SHEET_RE.search(code):
                    errors.append(
                        f"{rel}:{lineno}: use FolioSheet instead of stock ModalBottomSheet: {lines[lineno - 1].strip()}"
                    )
        if rel == "app/src/main/kotlin/com/logicfolio/app/ui/FolioSheetHost.kt":
            if "withFrameNanos" not in clean_text or "NestedScrollConnection" not in clean_text:
                errors.append(f"{rel}: FolioSheetHost must use warm-start withFrameNanos and NestedScrollConnection")
        if rel == "app/src/main/kotlin/com/logicfolio/app/ui/GalleryMotion.kt":
            if "rememberGridCollapseProgress" not in clean_text or "FolioElementBlurCache" not in clean_text:
                errors.append(f"{rel}: GalleryMotion must use hysteresis rememberGridCollapseProgress and FolioElementBlurCache")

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
