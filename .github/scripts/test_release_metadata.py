"""Offline release metadata checks; APK bytes are synthetic hash fixtures."""
import contextlib
import hashlib
import io
import json
import os
from pathlib import Path
import tempfile
import unittest
from unittest import mock

import generate_release_metadata as release


REPOSITORY = Path(__file__).resolve().parents[2]


class ReleaseMetadataTest(unittest.TestCase):
    def setUp(self):
        self.original_cwd = Path.cwd()
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.addCleanup(os.chdir, self.original_cwd)
        os.chdir(self.directory.name)
        for project, package_name, version_name, version_code in (
            ("app", "kr.ivlis.ivlyricsandroid", "1.3.6", 66),
            ("spotify-module", "dev.ivlyrics.spotify.module", "1.0.5", 6),
        ):
            Path(project).mkdir()
            Path(project, "build.gradle").write_text(
                "android { defaultConfig {\n"
                f'    applicationId "{package_name}"\n'
                f'    versionName "{version_name}"\n'
                f"    versionCode {version_code}\n"
                "} }\n",
                encoding="utf-8",
            )
        Path("release-apks").mkdir()
        self.payloads = {
            "ivLyrics-Android-v1.3.6-release.apk": b"standalone APK fixture",
            "ivLyrics-LSPatch-v1.3.6.apk": b"Spotify module APK fixture",
        }
        for name, payload in self.payloads.items():
            Path("release-apks", name).write_bytes(payload)
        Path(".github").mkdir()
        Path(".github/release-notes-template.md").write_text(
            (REPOSITORY / ".github/release-notes-template.md").read_text(encoding="utf-8"),
            encoding="utf-8",
        )

    def assets_by_product(self):
        return {asset["product"]: asset for asset in release.apk_assets("release-apks")}

    def use_shared_versions(self):
        Path("gradle.properties").write_text(
            "# Release identity shared by both APKs\n"
            "ivLyricsVersionName=1.3.8\n"
            "ivLyricsVersionCode=68\n", encoding="utf-8")
        for project in ("app", "spotify-module"):
            path = Path(project, "build.gradle")
            text = path.read_text(encoding="utf-8")
            text = release.re.sub(r'versionName "[^"]+"',
                'versionName providers.gradleProperty("ivLyricsVersionName").get()', text)
            text = release.re.sub(r"versionCode [0-9]+",
                'versionCode providers.gradleProperty("ivLyricsVersionCode").get().toInteger()', text)
            path.write_text(text, encoding="utf-8")

    def test_products_keep_independent_package_and_version(self):
        assets = self.assets_by_product()
        self.assertEqual({"standalone", "spotify-module"}, set(assets))
        standalone, module = assets["standalone"], assets["spotify-module"]
        self.assertEqual("kr.ivlis.ivlyricsandroid", standalone["packageName"])
        self.assertEqual(("1.3.6", 66), (standalone["versionName"], standalone["versionCode"]))
        self.assertEqual("dev.ivlyrics.spotify.module", module["packageName"])
        self.assertEqual(("1.0.5", 6), (module["versionName"], module["versionCode"]))
        self.assertIn("LSPosed/LSPatch", module["label"])
        self.assertNotIn("-release", module["name"].lower())

    def test_existing_asset_fields_and_checksums_are_preserved(self):
        for asset in release.apk_assets("release-apks"):
            with self.subTest(asset=asset["name"]):
                payload = self.payloads[asset["name"]]
                self.assertEqual(str(Path("release-apks", asset["name"])), asset["path"])
                self.assertEqual(len(payload), asset["size"])
                self.assertEqual(hashlib.sha256(payload).hexdigest(), asset["sha256"])

    def test_default_gradle_version_remains_standalone(self):
        self.assertEqual({"versionName": "1.3.6", "versionCode": 66}, release.read_gradle_version())
        self.assertEqual({"versionName": "1.0.5", "versionCode": 6},
                         release.read_gradle_version("spotify-module/build.gradle"))

    def test_shared_release_version_preserves_both_package_identities(self):
        self.use_shared_versions()
        assets = self.assets_by_product()
        for product, package in (("standalone", "kr.ivlis.ivlyricsandroid"),
                                 ("spotify-module", "dev.ivlyrics.spotify.module")):
            with self.subTest(product=product):
                self.assertEqual(package, assets[product]["packageName"])
                self.assertEqual(("1.3.8", 68),
                                 (assets[product]["versionName"], assets[product]["versionCode"]))
        # Changing the one shared source changes both products in the next metadata run.
        Path("gradle.properties").write_text(
            "ivLyricsVersionName = 1.3.9\nivLyricsVersionCode : 69\n", encoding="utf-8")
        for asset in self.assets_by_product().values():
            self.assertEqual(("1.3.9", 69), (asset["versionName"], asset["versionCode"]))

    def test_shared_properties_do_not_override_historical_product_literals(self):
        Path("gradle.properties").write_text(
            "ivLyricsVersionName=99.9.9\nivLyricsVersionCode=999\n", encoding="utf-8")
        self.test_products_keep_independent_package_and_version()

    def test_absolute_gradle_path_uses_its_project_properties_not_working_directory(self):
        self.use_shared_versions()
        path = Path("spotify-module/build.gradle").resolve()
        Path("unrelated").mkdir()
        os.chdir("unrelated")
        Path("gradle.properties").write_text(
            "ivLyricsVersionName=99.9.9\nivLyricsVersionCode=999\n", encoding="utf-8")
        self.assertEqual({"versionName": "1.3.8", "versionCode": 68}, release.read_gradle_version(path))

    def test_missing_or_invalid_shared_version_fails_instead_of_publishing_unknown(self):
        self.use_shared_versions()
        for properties in ("ivLyricsVersionName=1.3.8\n", "ivLyricsVersionCode=68\n",
                           "ivLyricsVersionName=1.3.8\nivLyricsVersionCode=invalid\n"):
            with self.subTest(properties=properties):
                Path("gradle.properties").write_text(properties, encoding="utf-8")
                with self.assertRaises(ValueError):
                    release.read_gradle_version()
        Path("gradle.properties").unlink()
        with self.assertRaises(ValueError):
            release.read_gradle_version()

    def test_current_checked_in_products_use_the_same_release_version(self):
        for relative in ("gradle.properties", "app/build.gradle", "spotify-module/build.gradle"):
            Path(relative).write_text((REPOSITORY / relative).read_text(encoding="utf-8"), encoding="utf-8")
        properties = dict(line.split("=", 1) for line in Path("gradle.properties").read_text().splitlines()
                          if line.startswith(("ivLyricsVersionName=", "ivLyricsVersionCode=")))
        expected = (properties["ivLyricsVersionName"], int(properties["ivLyricsVersionCode"]))
        assets = self.assets_by_product()
        self.assertEqual({"kr.ivlis.ivlyricsandroid", "dev.ivlyrics.spotify.module"},
                         {asset["packageName"] for asset in assets.values()})
        self.assertEqual({expected}, {(asset["versionName"], asset["versionCode"]) for asset in assets.values()})

    def test_unsupported_property_arithmetic_fails_instead_of_misreporting_version(self):
        self.use_shared_versions()
        path = Path("app/build.gradle")
        original = path.read_text(encoding="utf-8")
        for expression, replacement in (
            ('gradleProperty("ivLyricsVersionName").get()', 'gradleProperty("ivLyricsVersionName").get() + "-beta"'),
            ('gradleProperty("ivLyricsVersionCode").get().toInteger()', 'gradleProperty("ivLyricsVersionCode").get().toInteger() + 1'),
        ):
            with self.subTest(expression=expression):
                path.write_text(original.replace(expression, replacement), encoding="utf-8")
                with self.assertRaisesRegex(ValueError, "Unsupported"):
                    release.read_gradle_version()

    def test_unknown_asset_does_not_inherit_either_product_identity(self):
        Path("release-apks/other.apk").write_bytes(b"other")
        asset = self.assets_by_product()["unknown"]
        self.assertEqual("", asset["packageName"])
        self.assertEqual("", asset["versionName"])
        self.assertIsNone(asset["versionCode"])

    def test_download_descriptions_distinguish_products_in_both_languages(self):
        assets = list(self.assets_by_product().values())
        for language, app_phrase, module_phrase in (
            ("ko", "독립 Android 앱", "Spotify용 LSPosed/LSPatch 모듈"),
            ("en", "Standalone Android app", "Spotify module for LSPosed/LSPatch"),
        ):
            with self.subTest(language=language):
                lines = release.asset_downloads(assets, language)
                app_line = next(line for line in lines if "ivLyrics-Android-" in line)
                module_line = next(line for line in lines if "ivLyrics-LSPatch-" in line)
                self.assertIn(app_phrase, app_line)
                self.assertIn(module_phrase, module_line)
                self.assertIn("v1.3.6 (66)", app_line)
                self.assertIn("v1.0.5 (6)", module_line)
                self.assertNotIn("v1.3.6", module_line.split(": ", 1)[1])

    def test_legacy_asset_records_still_render_and_keep_signature_description(self):
        records = [{"name": "ivLyrics-LSPatch-v1.3.6.apk"},
                   {"name": "ivLyrics-Android-v1.3.6-release-unsigned.apk"}]
        lines = release.asset_downloads(records, "en")
        self.assertIn("Spotify module for LSPosed/LSPatch", lines[0])
        self.assertIn("Unsigned release APK", lines[1])

    def test_main_writes_one_android_version_manifest_with_both_products(self):
        self.check_main_manifest("1.3.6", 66, "1.0.5", 6)

    def test_main_writes_shared_version_for_both_products_and_download_notes(self):
        self.use_shared_versions()
        self.check_main_manifest("1.3.8", 68, "1.3.8", 68)

    def check_main_manifest(self, version_name, version_code, module_version_name, module_version_code):
        tag = f"v{version_name}"
        commits = [{"hash": "abc1234", "subject": "build: include Spotify module APK",
                    "body": "", "files": []}]
        with mock.patch.dict(os.environ, {"RELEASE_TAG": tag}, clear=True), \
                mock.patch.multiple(release,
                    resolve_commit=mock.Mock(return_value="a" * 40),
                    previous_tag=mock.Mock(return_value="v1.3.5"),
                    resolve_range_ref=mock.Mock(return_value=tag),
                    git_diff_stat=mock.Mock(return_value=""),
                    release_commits=mock.Mock(return_value=commits),
                    run_git=mock.Mock(side_effect=AssertionError("unexpected git invocation"))), \
                mock.patch.object(release.urllib.request, "urlopen",
                                  side_effect=AssertionError("network forbidden")), \
                contextlib.redirect_stdout(io.StringIO()):
            release.main()

        manifests = list(Path("release-metadata").glob("*version.json"))
        self.assertEqual([f"ivLyrics-Android-{tag}-version.json"], [path.name for path in manifests])
        metadata = json.loads(manifests[0].read_text(encoding="utf-8"))
        self.assertEqual((version_name, version_code), (metadata["versionName"], metadata["versionCode"]))
        self.assertEqual(set(self.payloads), {asset["name"] for asset in metadata["apks"]})
        self.assertEqual({"standalone", "spotify-module"}, {asset["product"] for asset in metadata["apks"]})
        products = {asset["product"]: asset for asset in metadata["apks"]}
        self.assertEqual((module_version_name, module_version_code),
                         (products["spotify-module"]["versionName"], products["spotify-module"]["versionCode"]))
        self.assertEqual("kr.ivlis.ivlyricsandroid", products["standalone"]["packageName"])
        self.assertEqual("dev.ivlyrics.spotify.module", products["spotify-module"]["packageName"])
        notes = Path("release-metadata/release-notes.md").read_text(encoding="utf-8")
        self.assertIn("Spotify용 LSPosed/LSPatch 모듈", notes)
        self.assertIn("Spotify module for LSPosed/LSPatch", notes)
        self.assertIn(f"v{version_name} ({version_code})", notes)
        self.assertIn(f"v{module_version_name} ({module_version_code})", notes)
        for payload in self.payloads.values():
            self.assertIn(hashlib.sha256(payload).hexdigest(), notes)


class AIReleaseNotesTest(unittest.TestCase):
    api_url = "https://private-provider.example.test/api"
    api_key = "private-fixture-key"
    hashes = ("abc1234", "def5678")

    def setUp(self):
        stack = contextlib.ExitStack()
        self.addCleanup(stack.close)
        directory = stack.enter_context(tempfile.TemporaryDirectory())
        self.out_dir = Path(directory) / "metadata"
        stack.enter_context(mock.patch.dict(os.environ, {
            "RELEASE_TAG": "v1.2.3",
            "RELEASE_METADATA_DIR": str(self.out_dir),
            "RELEASE_NOTES_REQUIRE_AI": "true",
            "AI_BASE_URL": self.api_url,
            "AI_API_KEY": self.api_key,
        }, clear=True))
        commits = [
            {"hash": sha, "subject": subject, "body": "", "files": []}
            for sha, subject in zip(self.hashes, ("fix: restore lyrics timing", "chore: bump release version"))
        ]
        stack.enter_context(mock.patch.multiple(
            release,
            previous_tag=mock.Mock(return_value="v1.2.2"),
            git_diff_stat=mock.Mock(return_value=""),
            release_commits=mock.Mock(return_value=commits),
            resolve_commit=mock.Mock(return_value="a" * 40),
            resolve_range_ref=mock.Mock(return_value="v1.2.3"),
            read_gradle_version=mock.Mock(return_value={"versionName": "1.2.3", "versionCode": 42}),
            apk_assets=mock.Mock(return_value=[]),
        ))
        stack.enter_context(mock.patch.object(release, "TEMPLATE_PATH", REPOSITORY / ".github/release-notes-template.md"))
        self.urlopen = stack.enter_context(mock.patch.object(release.urllib.request, "urlopen"))
        self.sleep = stack.enter_context(mock.patch.object(release.time, "sleep"))
        self.stderr = stack.enter_context(contextlib.redirect_stderr(io.StringIO()))
        stack.enter_context(contextlib.redirect_stdout(io.StringIO()))

    def notes_payload(self, ko_hashes=None):
        payload = {"title": "Lyrics timing"}
        for language, title, details, hashes in (
            ("ko", "가사 타이밍 복원", "재생 중 가사 타이밍이 정확하게 표시됩니다.",
             self.hashes if ko_hashes is None else ko_hashes),
            ("en", "Restore lyrics timing", "Lyrics stay in time during playback.", self.hashes),
        ):
            payload[language] = {
                "summary": title,
                "sections": [{"title": title, "items": [
                    {"title": title, "details": details, "commits": list(hashes)},
                ]}],
            }
        return payload

    def response(self, reply):
        return io.BytesIO(json.dumps({"choices": [{"message": {"content": reply}}]}).encode())

    def http_error(self, status):
        body = io.BytesIO(self.api_key.encode())
        return release.urllib.error.HTTPError(self.api_url, status, self.api_key, {}, body)

    def messages(self, call_index):
        request = self.urlopen.call_args_list[call_index].args[0]
        return json.loads(request.data)["messages"]

    def assert_ai_notes(self):
        notes = (self.out_dir / "release-notes.md").read_text(encoding="utf-8")
        self.assertIn("Lyrics stay in time during playback.", notes)
        self.assertIn("재생 중 가사 타이밍이 정확하게 표시됩니다.", notes)
        self.assertNotIn("Main scope:", notes)

    def assert_safe_logs(self):
        self.assertNotIn(self.api_key, self.stderr.getvalue())
        self.assertNotIn(self.api_url, self.stderr.getvalue())

    def test_retry_names_missing_hash_and_preserves_conversation(self):
        incomplete = json.dumps(self.notes_payload(self.hashes[:1]))
        complete = json.dumps(self.notes_payload())
        self.urlopen.side_effect = [self.response(incomplete), self.response(complete)]

        release.main()

        self.assert_ai_notes()
        initial, retry = self.messages(0), self.messages(1)
        self.assertIn("Required hashes for each language: abc1234, def5678", initial[-1]["content"])
        self.assertEqual(initial, retry[:-2])
        self.assertEqual({"role": "assistant", "content": incomplete}, retry[-2])
        self.assertEqual("user", retry[-1]["role"])
        self.assertIn('ko: missing hashes: ["def5678"]', retry[-1]["content"])
        self.assertIn("complete corrected JSON", retry[-1]["content"])
        self.assertIn("ko: missing hashes (1): def5678", self.stderr.getvalue())
        self.sleep.assert_called_once_with(1)

    def test_three_bad_replies_stop_without_writing_metadata(self):
        broken_item = self.notes_payload()
        # A surplus malformed item must be rejected even if valid items cover every hash.
        broken_item["en"]["sections"][0]["items"].append({"title": "Incomplete item"})
        replies = [self.api_key, '{"ko": {}}', json.dumps(broken_item)]
        self.urlopen.side_effect = [self.response(reply) for reply in replies]

        with self.assertRaisesRegex(RuntimeError, "RELEASE_NOTES_REQUIRE_AI"):
            release.main()

        self.assertFalse(self.out_dir.exists())
        self.assertEqual(3, self.urlopen.call_count)
        for attempt, reason in enumerate((
            "invalid JSON", "missing language object(s): en", "en section 1, item 2 is missing valid details, commits",
        ), 1):
            self.assertIn(f"attempt {attempt}/3): {reason}", self.stderr.getvalue())
        self.assertEqual(replies[:2], [
            message["content"] for message in self.messages(2) if message["role"] == "assistant"
        ])
        self.assertEqual([mock.call(1), mock.call(2)], self.sleep.call_args_list)
        self.assert_safe_logs()

    def test_retry_identifies_unknown_and_repeated_hashes_by_language(self):
        broken = self.notes_payload((*self.hashes, self.api_key))
        broken["en"]["sections"][0]["items"][0]["commits"].append(self.hashes[0])
        self.urlopen.side_effect = [
            self.response(json.dumps(broken)), self.response(json.dumps(self.notes_payload())),
        ]

        release.main()

        feedback = self.messages(1)[-1]["content"]
        self.assertIn(f'ko: unknown hashes: ["{self.api_key}"]', feedback)
        self.assertIn('en: hashes listed more than once: ["abc1234"]', feedback)
        self.assertIn("ko: unknown hashes (1)", self.stderr.getvalue())
        self.assertIn("en: hashes listed more than once (1): abc1234", self.stderr.getvalue())
        self.assert_safe_logs()
        self.assert_ai_notes()

    def test_notes_written_for_the_release_need_no_ai(self):
        written = {
            language: {"summary": summary, "sections": [{"title": title, "items": [item]}]}
            for language, summary, title, item in (
                ("ko", "직접 쓴 요약", "가사", "가사가 제때 나옵니다."),
                ("en", "Written summary", "Lyrics", "Lyrics stay in time."),
            )
        }
        with tempfile.TemporaryDirectory() as directory, mock.patch.object(release, "WRITTEN_NOTES_DIR", Path(directory)):
            path = Path(directory) / "v1.2.3.json"
            path.write_text(json.dumps(written), encoding="utf-8")
            release.main()

            notes = (self.out_dir / "release-notes.md").read_text(encoding="utf-8")
            self.assertIn("### 요약\n직접 쓴 요약\n\n### 가사\n- 가사가 제때 나옵니다.\n", notes)
            self.assertIn("### Summary\nWritten summary\n\n### Lyrics\n- Lyrics stay in time.\n", notes)

            path.write_text(json.dumps({"ko": written["ko"]}), encoding="utf-8")
            with self.assertRaisesRegex(RuntimeError, "in en"):
                release.main()
        self.urlopen.assert_not_called()

    def test_permanent_http_errors_do_not_retry(self):
        for status in (400, 401, 403):
            with self.subTest(status=status):
                self.urlopen.reset_mock()
                self.urlopen.side_effect = self.http_error(status)

                with self.assertRaisesRegex(RuntimeError, "RELEASE_NOTES_REQUIRE_AI"):
                    release.main()

                self.assertFalse(self.out_dir.exists())
                self.urlopen.assert_called_once()
                self.sleep.assert_not_called()
                self.assertIn(f"HTTP {status}", self.stderr.getvalue())
        self.assert_safe_logs()

    def test_transient_errors_retry_then_generate_notes(self):
        for error, reason in (
            (self.http_error(503), "HTTP 503"),
            (self.http_error(429), "HTTP 429"),
            (TimeoutError(self.api_url), "request timed out"),
            (release.urllib.error.URLError(self.api_url), "network error"),
        ):
            with self.subTest(reason=reason):
                self.urlopen.reset_mock()
                self.sleep.reset_mock()
                self.urlopen.side_effect = [error, self.response(json.dumps(self.notes_payload()))]

                release.main()

                self.assert_ai_notes()
                self.assertEqual(2, self.urlopen.call_count)
                self.assertEqual(self.messages(0), self.messages(1))
                self.sleep.assert_called_once_with(1)
                self.assertIn(f"attempt 1/3): {reason}", self.stderr.getvalue())
        self.assert_safe_logs()

    def test_attempt_count_is_clamped_and_fallback_is_available_for_dry_runs(self):
        for setting, attempts in (("0", 1), ("99", 5), ("invalid", 3)):
            with self.subTest(setting=setting), mock.patch.dict(os.environ, {
                "AI_ATTEMPTS": setting, "RELEASE_NOTES_REQUIRE_AI": "false",
            }):
                self.urlopen.reset_mock()
                self.urlopen.side_effect = [self.response("bad JSON") for _ in range(attempts)]

                release.main()

                self.assertEqual(attempts, self.urlopen.call_count)
                notes = (self.out_dir / "release-notes.md").read_text(encoding="utf-8")
                self.assertIn("Changed 0 files with +0/-0 lines.", notes)


if __name__ == "__main__":
    unittest.main()
