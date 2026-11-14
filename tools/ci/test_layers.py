#!/usr/bin/env python3
"""Unit tests for tools/ci/check_layers.py."""

from __future__ import annotations

import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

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


if __name__ == "__main__":
    unittest.main()
