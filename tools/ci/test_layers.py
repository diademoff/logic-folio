#!/usr/bin/env python3
"""Unit tests for tools/ci/check_layers.py."""

from __future__ import annotations

import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from check_layers import check_files, load_config


def manifest(declarations: str) -> str:
    return (
        '<manifest xmlns:android="http://schemas.android.com/apk/res/android" '
        'xmlns:tools="http://schemas.android.com/tools">'
        f"{declarations}</manifest>"
    )


class CheckLayersTests(unittest.TestCase):
    def setUp(self) -> None:
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)
        # A caller running in a Git hook may have an explicit repository or index.
        self.env = {k: v for k, v in os.environ.items() if not k.startswith("GIT_")}
        self.env.update(GIT_CONFIG_NOSYSTEM="1", GIT_CONFIG_GLOBAL=os.devnull)
        (self.root / "tools/ci").mkdir(parents=True)
        (self.root / "tools/ci/long-modules.toml").write_text(
            """
[defaults]
max_kotlin_lines = 500
warn_kotlin_lines = 350
max_fixture_bytes = 51200

[exempt_prefixes]
kotlin_loc = ["engine/src/"]

[module_exceptions]
"feature/play/src/main/kotlin/AllowedLong.kt" = { max_lines = 600, reason = "test" }

[fixture_exceptions]
""",
            encoding="utf-8",
        )
        self.config = load_config(self.root)

    def tearDown(self) -> None:
        self.tmp.cleanup()

    def write(self, rel: str, content: str) -> str:
        path = self.root / rel
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content, encoding="utf-8")
        return rel

    def test_blocks_android_import_in_pure_jvm_modules(self) -> None:
        rel = self.write(
            "core/showcase-api/src/main/kotlin/Leak.kt",
            "package com.logicfolio.showcase\nimport androidx.compose.runtime.Immutable\n",
        )
        errors, _ = check_files(self.root, [rel], self.config)
        self.assertEqual(len(errors), 1)
        self.assertIn("pure-JVM", errors[0])

    def test_allows_long_file_in_vendored_engine_only(self) -> None:
        engine_rel = self.write("engine/src/commonMain/kotlin/BigPort.kt", "val x = 1\n" * 800)
        feature_rel = self.write("feature/play/src/main/kotlin/TooLong.kt", "val x = 1\n" * 520)
        allowed_rel = self.write("feature/play/src/main/kotlin/AllowedLong.kt", "val x = 1\n" * 550)
        errors, _ = check_files(self.root, [engine_rel, feature_rel, allowed_rel], self.config)
        self.assertEqual(len(errors), 1)
        self.assertIn("TooLong.kt", errors[0])

    def test_blocks_network_permission_in_manifest(self) -> None:
        for declaration in (
            '<uses-permission android:name="android.permission.INTERNET"/>',
            '<uses-permission-sdk-m android:name="android.permission.&#73;NTERNET"/>',
        ):
            with self.subTest(declaration=declaration):
                rel = self.write("app/src/main/AndroidManifest.xml", manifest(declaration))
                errors, _ = check_files(self.root, [rel], self.config)
                self.assertEqual(len(errors), 1)
                self.assertIn("network permission", errors[0])

    def test_allows_source_comments_and_permission_removals(self) -> None:
        rel = self.write(
            "app/src/main/AndroidManifest.xml",
            manifest(
                '<!-- android.permission.INTERNET -->'
                '<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" '
                'tools:node="remove"/>'
            ),
        )
        errors, _ = check_files(self.root, [rel], self.config)
        self.assertEqual(errors, [])

    def run_checker(self, *args: str | Path) -> subprocess.CompletedProcess[str]:
        checker = Path(__file__).with_name("check_layers.py").resolve()
        return subprocess.run(
            [sys.executable, checker, *args],
            cwd=self.root,
            env=self.env,
            text=True,
            capture_output=True,
        )

    def test_checks_permissions_added_only_to_the_merged_manifest(self) -> None:
        self.write("app/src/main/AndroidManifest.xml", manifest(""))
        path = self.root / self.write(
            "app/build/merged/AndroidManifest.xml",
            manifest('<uses-permission android:name="android.permission.VIBRATE"/>'),
        )
        allowed = self.run_checker("--merged-manifest", path)
        self.assertEqual(allowed.returncode, 0, allowed.stderr)

        for declaration, permission in (
            (
                '<uses-permission xmlns:p="http://schemas.android.com/apk/res/android" '
                'p:name="android.permission.&#73;NTERNET"/>',
                "INTERNET",
            ),
            (
                '<uses-permission-sdk-23 android:name="android.permission.ACCESS_NETWORK_STATE"/>',
                "ACCESS_NETWORK_STATE",
            ),
            (
                '<uses-permission android:name="android.permission.ACCESS_WIFI_STATE"/>',
                "ACCESS_WIFI_STATE",
            ),
            (
                '<uses-permission android:name="android.permission.CHANGE_NETWORK_STATE"/>',
                "CHANGE_NETWORK_STATE",
            ),
            (
                '<uses-permission android:name="android.permission.CHANGE_WIFI_STATE"/>',
                "CHANGE_WIFI_STATE",
            ),
        ):
            with self.subTest(permission=permission):
                path.write_text(manifest(declaration), encoding="utf-8")
                blocked = self.run_checker("--merged-manifest", path)
                self.assertEqual(blocked.returncode, 1, blocked.stderr)
                self.assertIn(f"android.permission.{permission}", blocked.stderr)

    def test_missing_or_invalid_merged_manifest_fails(self) -> None:
        path = self.root / "AndroidManifest.xml"
        self.assertEqual(self.run_checker("--merged-manifest", path).returncode, 1)
        for xml in ("<manifest>", "<resources/>"):
            path.write_text(xml, encoding="utf-8")
            self.assertEqual(self.run_checker("--merged-manifest", path).returncode, 1)

    def git(self, *args: str) -> None:
        subprocess.run(["git", *args], cwd=self.root, env=self.env, check=True)

    def test_staged_checks_read_index_even_when_worktree_differs(self) -> None:
        self.git("init", "--quiet")
        rel = "app/src/feature demo/AndroidManifest.xml"
        forbidden = manifest('<uses-permission android:name="android.permission.INTERNET"/>')
        self.write(rel, forbidden)
        self.git("add", "--", rel)
        self.write(rel, manifest(""))
        blocked = self.run_checker("--staged")
        self.assertEqual(blocked.returncode, 1, blocked.stderr)
        self.assertIn("android.permission.INTERNET", blocked.stderr)

        self.git("add", "--", rel)
        self.write(rel, forbidden)
        allowed = self.run_checker("--staged")
        self.assertEqual(allowed.returncode, 0, allowed.stderr)

    def test_staged_checks_use_index_for_kotlin_fixtures_and_exceptions(self) -> None:
        self.git("init", "--quiet")
        config = "tools/ci/long-modules.toml"
        allowed = self.write("feature/play/src/main/kotlin/AllowedLong.kt", "val x = 1\n" * 550)
        leak = self.write("engine/src/commonMain/kotlin/Café.kt", "import android.view.View\n")
        fixture = self.write("engine/src/test/resources/corpus.tsv", "a" * 60000)
        kmp_fixture = self.write("engine/src/commonTest/resources/corpus.tsv", "a" * 51201)
        self.git("add", "--", config, allowed, leak, fixture, kmp_fixture)
        for path in (config, leak, fixture, kmp_fixture):
            self.write(path, "")
        result = self.run_checker("--staged")
        self.assertEqual(result.returncode, 1, result.stderr)
        self.assertIn(f"{leak}:1: forbidden Android", result.stderr)
        self.assertIn(f"{fixture}: fixture size is 60000", result.stderr)
        self.assertIn(f"{kmp_fixture}: fixture size is 51201", result.stderr)
        self.assertNotIn(allowed, result.stderr)

    def test_blocks_hex_color_in_ui_but_allows_in_theme_and_palette(self) -> None:
        bad = self.write(
            "feature/gallery/src/main/kotlin/Card.kt",
            "val c = Color(0xFF123456)\n",
        )
        ok_theme = self.write(
            "feature/gallery/src/main/kotlin/theme/Tokens.kt",
            "val c = Color(0xFF123456)\n",
        )
        ok_palette = self.write(
            "feature/play/src/main/kotlin/palette/MinesPalette.kt",
            "val c = Color(0xFF123456)\n",
        )
        errors, _ = check_files(self.root, [bad, ok_theme, ok_palette], self.config)
        self.assertEqual(len(errors), 1)
        self.assertIn("Card.kt", errors[0])

    def test_blocks_oversized_fixture(self) -> None:
        rel = self.write("core/showcase-api/src/test/resources/huge.json", "a" * 60000)
        errors, _ = check_files(self.root, [rel], self.config)
        self.assertEqual(len(errors), 1)
        self.assertIn("fixture size", errors[0])

    def test_checks_resource_size_in_platform_test_source_sets(self) -> None:
        oversized = [
            self.write(f"engine/src/{source_set}/resources/data/sample.tsv", "x" * 51201)
            for source_set in ("commonTest", "jvmTest", "androidTest", "testDebug")
        ]
        self.write("engine/src/jvmTest/resources/limit.tsv", "x" * 51200)
        self.write("engine/src/commonMain/resources/data.tsv", "x" * 51201)
        result = self.run_checker()
        self.assertEqual(result.returncode, 1, result.stderr)
        for path in oversized:
            self.assertIn(f"{path}: fixture size is 51201", result.stderr)
        self.assertNotIn("limit.tsv", result.stderr)
        self.assertNotIn("commonMain", result.stderr)

    def test_merged_manifest_enforces_exact_permission_allowlist(self) -> None:
        path = self.root / self.write(
            "app/build/merged/AndroidManifest.xml",
            manifest(
                '<uses-permission android:name="android.permission.VIBRATE"/>'
                '<uses-permission android:name="com.logicfolio.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"/>'
            ),
        )
        self.assertEqual(self.run_checker("--merged-manifest", path).returncode, 0)

        path.write_text(
            manifest('<uses-permission android:name="android.permission.CAMERA"/>'),
            encoding="utf-8",
        )
        blocked = self.run_checker("--merged-manifest", path)
        self.assertEqual(blocked.returncode, 1)
        self.assertIn("unexpected permission", blocked.stderr)

    def test_blocks_downloadable_fonts_in_kotlin_and_xml(self) -> None:
        kt_rel = self.write(
            "app/src/main/kotlin/Font.kt",
            "import androidx.compose.ui.text.googlefonts.GoogleFont\n",
        )
        xml_rel = self.write(
            "app/src/main/res/font/remote.xml",
            '<font-family app:fontProviderAuthority="com.google.android.gms.fonts"/>\n',
        )
        errors, _ = check_files(self.root, [kt_rel, xml_rel], self.config)
        self.assertEqual(len(errors), 2)
        self.assertTrue(all("downloadable font" in e for e in errors))

    def test_blocks_raw_rounded_corner_shape_in_ui(self) -> None:
        rel = self.write(
            "app/src/main/kotlin/com/logicfolio/app/ui/Card.kt",
            "val s = RoundedCornerShape(12.dp)\n",
        )
        errors, _ = check_files(self.root, [rel], self.config)
        self.assertEqual(len(errors), 1)
        self.assertIn("FolioShapes", errors[0])

    def test_blocks_blur_api_outside_folio_glass(self) -> None:
        bad = self.write(
            "app/src/main/kotlin/com/logicfolio/app/ui/PlayChrome.kt",
            "val m = Modifier.blur(16.dp)\n",
        )
        ok = self.write(
            "app/src/main/kotlin/com/logicfolio/app/ui/FolioGlass.kt",
            "val e = BlurEffect(20f, 20f)\n",
        )
        errors, _ = check_files(self.root, [bad, ok], self.config)
        self.assertEqual(len(errors), 1)
        self.assertIn("FolioGlass.kt", errors[0])

    def test_blocks_unapproved_snap_to_and_hot_draw_allocations(self) -> None:
        bad_snap = self.write(
            "app/src/main/kotlin/com/logicfolio/app/ui/Bounce.kt",
            "fun trigger() { anim.snapTo(10f) }\n",
        )
        bad_draw = self.write(
            "app/src/main/kotlin/com/logicfolio/app/board/render/Sample.kt",
            "fun DrawScope.paint() {\n"
            "    fun centerOf(x: Int) = x\n"
            "    val p = Path()\n"
            "    drawCircle(Color.Red, style = Stroke(2f))\n"
            "}\n",
        )
        bad_blur = self.write(
            "app/src/main/kotlin/com/logicfolio/app/ui/Header.kt",
            "val m = Modifier.hazeEffect()\n",
        )
        bad_gallery = self.write(
            "app/src/main/kotlin/com/logicfolio/app/ui/GalleryScreen.kt",
            "fun RowDemo() {\n"
            "    LazyVerticalGrid(columns = GridCells.Fixed(2)) { item(key = \"a\") {} }\n"
            "    InkPillRow(labels = emptyList(), selectedIndex = 0, onSelect = {}, pillColor = { Color.Red })\n"
            "    Modifier.drawWithCache {\n"
            "        val okBrush = Brush.horizontalGradient(listOf(Color.Red, Color.Blue))\n"
            "        onDrawWithContent { drawRect(okBrush) }\n"
            "    }\n"
            "    Modifier.drawWithContent {\n"
            "        val badBrush = Brush.horizontalGradient(listOf(Color.Red, Color.Blue))\n"
            "        drawRect(badBrush)\n"
            "    }\n"
            "}\n",
        )
        ok_expr_draw = self.write(
            "app/src/main/kotlin/com/logicfolio/app/board/BoardOverlays.kt",
            "fun DrawScope.helper() = drawCircle(Color.Red)\n"
            "\n"
            "fun setupCache(): DrawScope.() -> Unit {\n"
            "    val cached = Stroke(2f)\n"
            "    return { drawCircle(Color.Red, style = cached) }\n"
            "}\n",
        )
        bad_canvas = self.write(
            "app/src/main/kotlin/com/logicfolio/app/ui/FolioIcons.kt",
            "fun BadIcon() {\n"
            "    Canvas(modifier = Modifier) {\n"
            "        val p = Paint()\n"
            "        val b = Brush.sweepGradient(mutableListOf(Color.Red))\n"
            "        drawCircle(b)\n"
            "    }\n"
            "}\n"
            "fun drawHelper(scope: DrawScope) {\n"
            "    val r = Rect(0f, 0f, 1f, 1f)\n"
            "}\n",
        )
        errors, _ = check_files(
            self.root, [bad_snap, bad_draw, bad_blur, bad_gallery, ok_expr_draw, bad_canvas], self.config
        )
        self.assertEqual(len(errors), 8, errors)
        self.assertTrue(any("snapTo" in e for e in errors))
        self.assertEqual(sum("draw allocation" in e for e in errors), 6)
        self.assertTrue(any("GalleryScreen.kt" in e for e in errors))
        self.assertTrue(any("FolioIcons.kt" in e for e in errors))
        self.assertFalse(any("BoardOverlays.kt" in e for e in errors))
        self.assertTrue(any("FolioGlass.kt" in e for e in errors))

    def test_enforces_physical_object_motion_invariants_r10_through_r17(self) -> None:
        bad_files = [
            self.write("app/src/main/kotlin/com/logicfolio/app/ui/Menu.kt", "val x = DropdownMenu(true, {})\nval s = ModalBottomSheet({}) {}\n"),
            self.write("app/src/main/kotlin/com/logicfolio/app/ui/Rip.kt", "val r = rememberRipple()\nval s = Surface(onClick = {}) {}\n"),
            self.write("app/src/main/kotlin/com/logicfolio/app/theme/Theme.kt", "fun LogicFolioTheme() {}\n"),
            self.write("app/src/main/kotlin/com/logicfolio/app/ui/PressScale.kt", "class Bad { fun rememberUpdatedInstance() {} }\n"),
            self.write("app/src/main/kotlin/com/logicfolio/app/ui/Shimmer.kt", "val t = rememberInfiniteTransition()\n"),
            self.write("app/src/main/kotlin/com/logicfolio/app/ui/InkPill.kt", "val a = Animatable(0f)\n"),
            self.write(
                "app/src/main/kotlin/com/logicfolio/app/ui/GalleryScreen.kt",
                "fun G(s: LazyGridState) {\n"
                "    val bad = s.firstVisibleItemScrollOffset\n"
                "    LazyColumn { item { FilterChip(true, {}, {}) } }\n"
                "}\n",
            ),
            self.write(
                "app/src/main/kotlin/com/logicfolio/app/ui/PlayChrome.kt",
                "fun Bar() { HorizontalDivider(); val h = 36.dp }\n",
            ),
            self.write(
                "app/src/main/kotlin/com/logicfolio/app/ui/StatusIsland.kt",
                "fun Island(s: Any) { Crossfade(s) {} }\n",
            ),
        ]
        errors, _ = check_files(self.root, bad_files, self.config)
        self.assertTrue(any("MorphPanel" in e for e in errors), errors)
        self.assertTrue(any("FolioSheet" in e for e in errors), errors)
        self.assertTrue(any("stock ripple" in e for e in errors), errors)
        self.assertTrue(any("interactive Surface" in e for e in errors), errors)
        self.assertTrue(any("LocalIndication provides PressScale" in e for e in errors), errors)
        self.assertTrue(any("LocalRippleConfiguration provides null" in e for e in errors), errors)
        self.assertTrue(any("IndicationNodeFactory" in e for e in errors), errors)
        self.assertTrue(any("infinite animation" in e for e in errors), errors)
        self.assertTrue(any("2 independent Animatable" in e for e in errors), errors)
        self.assertTrue(any("clipped foreground row" in e for e in errors), errors)
        self.assertTrue(any("LazyVerticalGrid" in e for e in errors), errors)
        self.assertTrue(any("scroll state read outside" in e for e in errors), errors)
        self.assertTrue(any("seamless Play chrome" in e for e in errors), errors)
        self.assertTrue(any("contentKey = { it::class }" in e for e in errors), errors)

        for mask, reason in (("Modifier.clip(CircleShape)", "clipped foreground row"),
                             ("canvas.clipPath(p)", "avoid clipPath")):
            pill = self.write(
                "app/src/main/kotlin/com/logicfolio/app/ui/InkPill.kt",
                "val a = Animatable(0f); val b = Animatable(0f); fun d() { " + mask + " }\n",
            )
            errors, _ = check_files(self.root, [pill], self.config)
            self.assertTrue(any(reason in e for e in errors), errors)

        good_files = [
            self.write(
                "app/src/main/kotlin/com/logicfolio/app/theme/Theme.kt",
                "CompositionLocalProvider(LocalIndication provides PressScale, LocalRippleConfiguration provides null) {}\n",
            ),
            self.write("app/src/main/kotlin/com/logicfolio/app/ui/PressScale.kt", "object PressScale : IndicationNodeFactory { override fun create(s: InteractionSource) = TODO() }\n"),
            self.write("app/src/main/kotlin/com/logicfolio/app/ui/InkPill.kt", "val a = Animatable(0f); val b = Animatable(0f); fun d() { Modifier.testTag(pillTestTag).clip(CircleShape) }\n"),
            self.write(
                "app/src/main/kotlin/com/logicfolio/app/ui/GalleryScreen.kt",
                "fun G(s: LazyGridState) {\n"
                "    Modifier.graphicsLayer { val ok = s.firstVisibleItemScrollOffset }\n"
                "    LazyVerticalGrid(columns = GridCells.Fixed(2)) { item(key = \"daily\") {}; itemsIndexed(list, key = { _, g -> g }) { _, _ -> } }\n"
                "    InkPillRow(labels, 0, {}, { Color.Red })\n"
                "}\n",
            ),
            self.write("app/src/main/kotlin/com/logicfolio/app/ui/PlayChrome.kt", "fun PlayTopBar() {}\n"),
            self.write(
                "app/src/main/kotlin/com/logicfolio/app/ui/StatusIsland.kt",
                "fun StatusIsland(s: Any) { AnimatedContent(s, contentKey = { it::class }, transitionSpec = { fadeIn() togetherWith fadeOut() using SizeTransform() }) {} }\n",
            ),
        ]
        good_errors, _ = check_files(self.root, good_files, self.config)
        self.assertEqual(good_errors, [])


if __name__ == "__main__":
    unittest.main()
