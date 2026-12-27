#!/usr/bin/env python3
import hashlib
import json
import os
import re
import subprocess
import sys
import textwrap
import time
import urllib.error
import urllib.request
from collections import Counter
from http.client import IncompleteRead, InvalidURL
from pathlib import Path


TEMPLATE_PATH = Path(".github/release-notes-template.md")
# Notes written for one release, named after its tag. A release with many changes takes
# the AI longer than its server keeps a request open.
WRITTEN_NOTES_DIR = Path(".github/release-notes")


def run_git(args, allow_fail=False):
    result = subprocess.run(
        ["git", *args],
        check=False,
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
        text=True,
    )
    if result.returncode != 0 and not allow_fail:
        raise RuntimeError(result.stderr.strip() or "git command failed")
    return result.stdout.strip()


def version_key(tag):
    value = tag[1:] if tag.startswith("v") else tag
    parts = []
    for chunk in re.split(r"[^0-9A-Za-z]+", value):
        if not chunk:
            continue
        if chunk.isdigit():
            parts.append((0, int(chunk)))
        else:
            parts.append((1, chunk.lower()))
    return parts


def previous_tag(current_tag):
    tags = [
        tag
        for tag in run_git(["tag", "--list", "v*"]).splitlines()
        if tag and tag != current_tag
    ]
    older = []
    current_key = version_key(current_tag)
    for tag in tags:
        key = version_key(tag)
        if key < current_key:
            older.append(tag)
    if older:
        return sorted(older, key=version_key)[-1]
    return ""


def commit_range(previous, current):
    if previous:
        return f"{previous}..{current}"
    return current


def resolve_commit(ref):
    output = run_git(["rev-parse", "--verify", f"{ref}^{{commit}}"], allow_fail=True)
    if output:
        return output.splitlines()[0]
    return run_git(["rev-parse", "HEAD"])


def resolve_range_ref(ref):
    if run_git(["rev-parse", "--verify", f"{ref}^{{commit}}"], allow_fail=True):
        return ref
    return "HEAD"


def git_diff_stat(range_spec):
    return run_git(["diff", "--stat", range_spec], allow_fail=True)


def parse_numstat(text):
    files = []
    for line in text.splitlines():
        parts = line.split("\t", 2)
        if len(parts) != 3:
            continue
        added, deleted, path = parts
        files.append({
            "path": path.strip(),
            "added": int(added) if added.isdigit() else None,
            "deleted": int(deleted) if deleted.isdigit() else None,
        })
    return files


def release_commits(range_spec, current_ref):
    raw = run_git([
        "log",
        "--no-merges",
        "--pretty=format:%h%x1f%s%x1f%b%x1e",
        range_spec,
    ], allow_fail=True)
    commits = []
    for record in raw.split("\x1e"):
        record = record.strip()
        if not record:
            continue
        parts = record.split("\x1f", 2)
        if len(parts) < 2:
            continue
        commit_hash = parts[0].strip()
        subject = parts[1].strip()
        body = parts[2].strip() if len(parts) > 2 else ""
        files = parse_numstat(
            run_git(["show", "--format=", "--numstat", commit_hash], allow_fail=True)
        )
        commits.append({
            "hash": commit_hash,
            "subject": subject,
            "body": body,
            "files": files,
        })
    if commits:
        return commits
    return [{
        "hash": run_git(["rev-parse", "--short", current_ref], allow_fail=True)
        or "HEAD",
        "subject": "Build and release APK assets.",
        "body": "",
        "files": [],
    }]


def commit_evidence(commits):
    blocks = []
    for commit in commits:
        file_lines = []
        for item in commit["files"][:40]:
            if item["added"] is None or item["deleted"] is None:
                stats = "binary"
            else:
                stats = f"+{item['added']}/-{item['deleted']}"
            file_lines.append(f"  - {item['path']} ({stats})")
        if len(commit["files"]) > 40:
            file_lines.append(
                f"  - ... and {len(commit['files']) - 40} more files"
            )
        blocks.append("\n".join([
            f"Commit: {commit['hash']}",
            f"Subject: {commit['subject']}",
            f"Body: {commit['body'][:2000].strip() or '(none)'}",
            "Files:",
            *(file_lines or ["  - (no file stats)"]),
        ]))
    return "\n\n".join(blocks)


def read_gradle_version(gradle_path="app/build.gradle"):
    gradle = Path(gradle_path)
    text = gradle.read_text(encoding="utf-8") if gradle.exists() else ""
    # Both Android products read the checked-in root properties. Resolve relative
    # to the supplied module, so absolute paths also work outside the checkout.
    properties_path = gradle.parent.parent / "gradle.properties"
    properties = {}
    if properties_path.exists():
        for line in properties_path.read_text(encoding="utf-8").splitlines():
            match = re.match(r"^\s*([^#!\s:=]+)\s*[:=]\s*(.*?)\s*$", line)
            if match:
                properties[match.group(1)] = match.group(2)

    def value(field):
        # Keep historical literal build.gradle releases readable. Only resolve
        # explicitly referenced properties; their presence must not override a
        # product that still declares its own literal version.
        declaration = re.search(rf"^\s*{field}\s+(?:=\s*)?([^\r\n]+)", text, re.MULTILINE)
        if not declaration:
            return None
        expression = declaration.group(1).strip()
        reference = re.match(
            r'''providers\s*\.\s*gradleProperty\s*\(\s*(["'])([^"']+)\1\s*\)'''
            r"\s*\.\s*get\s*\(\s*\)", expression)
        if reference:
            key = reference.group(2)
            suffix = expression[reference.end():]
            conversion = r"\s*\.\s*toInteger\s*\(\s*\)" if field == "versionCode" else ""
            if not re.fullmatch(conversion + r"\s*;?\s*(?://.*)?", suffix):
                raise ValueError(f"Unsupported {field} property expression in {gradle}")
            if not properties.get(key):
                raise ValueError(f"Missing {field} property {key} in {properties_path}")
            return properties[key]
        if field == "versionCode":
            literal = re.match(r"([0-9]+)\b", expression)
        else:
            literal = re.match(r'''(["'])([^"']+)\1''', expression)
        return literal.group(1 if field == "versionCode" else 2) if literal else None

    code = value("versionCode")
    name = value("versionName")
    if code is not None and not re.fullmatch(r"[0-9]+", code):
        raise ValueError(f"Invalid versionCode in {gradle}")
    return {
        "versionCode": int(code) if code is not None else None,
        "versionName": name or "",
    }


def apk_product(name):
    normalized = name.lower()
    if normalized.startswith("ivlyrics-lspatch-"):
        return "spotify-module", "ivLyrics for Spotify (LSPosed/LSPatch)", "spotify-module/build.gradle"
    if normalized.startswith("ivlyrics-android-"):
        return "standalone", "ivLyrics Android", "app/build.gradle"
    return "unknown", "Android APK", None


def apk_identity(name):
    product, label, gradle_path = apk_product(name)
    identity = {"product": product, "label": label, "packageName": "",
                "versionName": "", "versionCode": None}
    if gradle_path is not None:
        gradle = Path(gradle_path)
        text = gradle.read_text(encoding="utf-8") if gradle.exists() else ""
        package_match = re.search(r'applicationId\s+"([^"]+)"', text)
        identity["packageName"] = package_match.group(1) if package_match else ""
        identity.update(read_gradle_version(gradle_path))
    return identity


def apk_assets(apk_dir):
    assets = []
    for path in sorted(Path(apk_dir).glob("*.apk")):
        digest = hashlib.sha256(path.read_bytes()).hexdigest()
        assets.append({
            "name": path.name,
            "path": str(path),
            "size": path.stat().st_size,
            "sha256": digest,
            **apk_identity(path.name),
        })
    return assets


def compare_url(current_tag, previous):
    if previous:
        return f"https://github.com/ivLis-Studio/ivLyrics-Android/compare/{previous}...{current_tag}"
    return f"https://github.com/ivLis-Studio/ivLyrics-Android/commits/{current_tag}"


def markdown_bullets(values):
    items = [str(value).strip() for value in values if str(value).strip()]
    if not items:
        items = ["No notable changes."]
    return "\n".join(f"- {item}" for item in items)


def asset_downloads(assets, lang):
    if not assets:
        return ["APK assets were not found." if lang == "en" else "APK 파일을 찾지 못했습니다."]
    lines = []
    for asset in assets:
        name = asset["name"]
        product = asset.get("product") or apk_product(name)[0]
        if product == "spotify-module":
            description = (
                "Spotify용 LSPosed/LSPatch 모듈입니다. 모듈 로더에서 활성화해야 합니다."
                if lang == "ko" else
                "Spotify module for LSPosed/LSPatch. Enable it in your module loader."
            )
        elif product == "standalone":
            description = "독립 Android 앱입니다." if lang == "ko" else "Standalone Android app."
        else:
            description = "Android APK입니다." if lang == "ko" else "Android APK."
        version_name = asset.get("versionName")
        version_code = asset.get("versionCode")
        if version_name:
            description += f" v{version_name}"
            if version_code is not None:
                description += f" ({version_code})"
            description += "."
        if lang == "ko":
            if "unsigned" in name:
                note = "서명되지 않은 릴리즈 APK입니다."
            elif "debug" in name:
                note = "설치 테스트용 디버그 APK입니다."
            else:
                note = "서명된 릴리즈 APK입니다."
            lines.append(f"`{name}`: {description} {note}")
        else:
            if "unsigned" in name:
                note = "Unsigned release APK."
            elif "debug" in name:
                note = "Debug APK for install testing."
            else:
                note = "Signed release APK."
            lines.append(f"`{name}`: {description} {note}")
    return lines


def checksum_lines(assets):
    if not assets:
        return ["No APK assets."]
    return [
        f"`{asset['name']}`: `{asset['sha256']}`"
        for asset in assets
    ]


def parse_commit_subject(subject):
    match = re.match(
        r"^(?P<type>build|chore|ci|docs|feat|fix|perf|refactor|revert|style|test)"
        r"(?:\([^)]+\))?!?:\s*",
        subject,
        re.IGNORECASE,
    )
    if not match:
        return "", subject.strip()
    return match.group("type").lower(), subject[match.end():].strip()


def fallback_category(subject):
    value = subject.lower()
    if re.search(
        r"lyrics?|translation|pronunciation|cultural|provider|open[- ]lyrics|"
        r"instrumental|karaoke|overlay|language",
        value,
    ):
        return "lyrics"
    if re.search(
        r"playback|now playing|vinyl|\blp\b|player|video|scroll|track|spotify dj",
        value,
    ):
        return "playback"
    if re.search(r"\bui\b|dialog|notice|popup|settings?|layout|design", value):
        return "ui"
    return "maintenance"


def fallback_item(commit, language):
    commit_type, text = parse_commit_subject(commit["subject"])
    files = commit["files"]
    additions = sum(item["added"] or 0 for item in files)
    deletions = sum(item["deleted"] or 0 for item in files)
    paths = ", ".join(f"`{item['path']}`" for item in files[:4])
    if len(files) > 4:
        paths += f", +{len(files) - 4}"
    if language == "ko":
        details = (
            f"{len(files)}개 파일에서 +{additions}/-{deletions}줄을 변경했습니다."
            + (f" 주요 범위: {paths}." if paths else "")
        )
    else:
        details = (
            f"Changed {len(files)} files with +{additions}/-{deletions} lines."
            + (f" Main scope: {paths}." if paths else "")
        )
    if commit_type in {"build", "chore", "ci", "docs", "style", "test"}:
        details += (
            " 사용자 기능 외의 유지보수 변경입니다."
            if language == "ko"
            else " This is a maintenance change outside the main user features."
        )
    return {
        "title": text or commit["subject"],
        "details": details,
        "commits": [commit["hash"]],
    }


def fallback_sections(commits, language):
    labels = {
        "ko": {
            "lyrics": "가사, AI 및 오버레이",
            "playback": "재생 및 LP 모드",
            "ui": "UI 및 설정",
            "maintenance": "안정성 및 유지보수",
        },
        "en": {
            "lyrics": "Lyrics, AI, and Overlay",
            "playback": "Playback and LP Mode",
            "ui": "UI and Settings",
            "maintenance": "Reliability and Maintenance",
        },
    }
    grouped = {key: [] for key in labels[language]}
    for commit in commits:
        grouped[fallback_category(commit["subject"])].append(
            fallback_item(commit, language)
        )
    return [
        {"title": labels[language][key], "items": grouped[key]}
        for key in labels[language]
        if grouped[key]
    ]


def fallback_content(current_tag, commits):
    count = len(commits)
    return {
        "ko": {
            "summary": (
                f"{current_tag}는 이전 릴리스 이후의 {count}개 변경을 기능별로 "
                "정리하고 설치용 APK를 함께 제공하는 업데이트입니다."
            ),
            "sections": fallback_sections(commits, "ko"),
        },
        "en": {
            "summary": (
                f"{current_tag} contains {count} changes since the previous release, "
                "organized by product area and accompanied by installable APK assets."
            ),
            "sections": fallback_sections(commits, "en"),
        },
    }


def load_template():
    if TEMPLATE_PATH.exists():
        return TEMPLATE_PATH.read_text(encoding="utf-8")
    return textwrap.dedent("""
        # ivLyrics Android {tag}

        ## 한국어
        {ko_summary}

        {ko_sections}

        ## English
        {en_summary}

        {en_sections}

        **Full Changelog**: {compare_url}
    """).strip() + "\n"


def written_release_content(tag):
    path = WRITTEN_NOTES_DIR / f"{tag}.json"
    if not path.is_file():
        return {}
    content = json.loads(path.read_text(encoding="utf-8"))
    for language in ("ko", "en"):
        notes = content.get(language) or {}
        sections = notes.get("sections")
        if not notes.get("summary") or not sections or not all(
            section.get("title") and section.get("items") for section in sections
        ):
            raise RuntimeError(f"{path} needs a summary and sections with items in {language}.")
    return content


def markdown_sections(sections, fallback_title, fallback_text):
    rendered = []
    for section in sections:
        title = str(section.get("title") or "").strip()
        items = section.get("items") or []
        if not title or not items:
            continue
        bullets = []
        for item in items:
            if isinstance(item, str):
                bullets.append(f"- {item.strip()}")
                continue
            item_title = str(item.get("title") or "").strip()
            details = str(item.get("details") or "").strip()
            if item_title and details:
                bullets.append(f"- **{item_title}**: {details}")
        if bullets:
            rendered.append(f"### {title}\n" + "\n".join(bullets))
    return "\n\n".join(rendered) or f"### {fallback_title}\n- {fallback_text}"


def render_notes(current_tag, previous, version, assets, content):
    ko = content.get("ko") or {}
    en = content.get("en") or {}
    return load_template().format(
        tag=current_tag,
        version_name=version.get("versionName") or "unknown",
        version_code=version.get("versionCode") or "unknown",
        previous_tag=previous or "None",
        compare_url=compare_url(current_tag, previous),
        ko_summary=ko.get("summary") or "릴리즈 노트가 생성되었습니다.",
        ko_sections=markdown_sections(
            ko.get("sections") or [],
            "변경 사항",
            "이전 릴리스 이후의 변경 사항을 정리했습니다.",
        ),
        ko_downloads=markdown_bullets(asset_downloads(assets, "ko")),
        en_summary=en.get("summary") or "Release notes were generated.",
        en_sections=markdown_sections(
            en.get("sections") or [],
            "Changes",
            "Changes since the previous release are listed here.",
        ),
        en_downloads=markdown_bullets(asset_downloads(assets, "en")),
        checksums=markdown_bullets(checksum_lines(assets)),
    )


def normalize_chat_url(base_url):
    base = (base_url or "").strip().rstrip("/")
    if not base:
        return ""
    if base.endswith("/chat/completions"):
        return base
    if base.endswith("/v1"):
        return base + "/chat/completions"
    return base + "/v1/chat/completions"


class InvalidAIReply(ValueError):
    def __init__(self, reason, feedback=None):
        super().__init__(reason)
        self.feedback = feedback or reason


def normalize_note_item(item, location):
    if not isinstance(item, dict):
        raise InvalidAIReply(f"{location} is missing title, details, and commits")
    fields = ("title", "details")
    missing = [field for field in fields
               if not isinstance(item.get(field), str) or not item[field].strip()]
    commits = item.get("commits")
    if not isinstance(commits, list) or not commits or any(
        not isinstance(commit, str) or not commit.strip() for commit in commits
    ):
        missing.append("commits")
    if missing:
        raise InvalidAIReply(f"{location} is missing valid {', '.join(missing)}")
    return {
        "title": item["title"].strip(),
        "details": item["details"].strip(),
        "commits": [commit.strip() for commit in commits],
    }


def normalize_note_section(section, language):
    groups = section.get("sections", [])
    if not isinstance(groups, list):
        raise InvalidAIReply(f"{language}: sections must be an array")
    sections = []
    for group_index, group in enumerate(groups, 1):
        location = f"{language} section {group_index}"
        title = group.get("title") if isinstance(group, dict) else None
        if not isinstance(title, str) or not title.strip():
            raise InvalidAIReply(f"{location} is missing a valid title")
        items = group.get("items")
        if not isinstance(items, list) or not items:
            raise InvalidAIReply(f"{location} is missing a non-empty items array")
        sections.append({
            "title": title.strip(),
            "items": [
                normalize_note_item(item, f"{location}, item {item_index}")
                for item_index, item in enumerate(items, 1)
            ],
        })
    return {
        "summary": str(section.get("summary") or "").strip(),
        "sections": sections,
    }


def validate_commit_coverage(content, commits):
    expected = {commit["hash"] for commit in commits}
    reasons = []
    feedback = []
    for language in ("ko", "en"):
        counts = Counter(
            commit
            for group in content[language]["sections"]
            for item in group["items"]
            for commit in item["commits"]
        )
        missing = expected.difference(counts)
        unknown = counts.keys() - expected
        repeated = {commit for commit, count in counts.items() if count > 1}
        for label, hashes in (
            ("missing hashes", missing),
            ("unknown hashes", unknown),
            ("hashes listed more than once", repeated),
        ):
            if hashes:
                # Only trusted Git hashes may appear in logs. Model values can contain secrets.
                logged = ", ".join(sorted(hashes & expected))
                count = len(hashes)
                reasons.append(f"{language}: {label} ({count})" + (f": {logged}" if logged else ""))
                feedback.append(f"{language}: {label}: {json.dumps(sorted(hashes))}")
    if reasons:
        raise InvalidAIReply("; ".join(reasons), "; ".join(feedback))


def parse_ai_json(text, commits):
    value = re.sub(r"^```(?:json)?\s*", "", text.strip(), flags=re.IGNORECASE)
    value = re.sub(r"\s*```$", "", value)
    try:
        data = json.loads(value)
    except (ValueError, RecursionError):
        raise InvalidAIReply("invalid JSON") from None
    if not isinstance(data, dict):
        raise InvalidAIReply("JSON must contain the ko and en objects")
    missing = [language for language in ("ko", "en") if not isinstance(data.get(language), dict)]
    if missing:
        raise InvalidAIReply(f"missing language object(s): {', '.join(missing)}")

    content = {}
    problems = []
    for language in ("ko", "en"):
        try:
            content[language] = normalize_note_section(data[language], language)
        except InvalidAIReply as exc:
            problems.append(str(exc))
    if problems:
        raise InvalidAIReply("; ".join(problems))
    validate_commit_coverage(content, commits)
    return content


def ai_release_content(current_tag, previous, version, commits, stat_text, assets):
    api_key = os.environ.get("AI_API_KEY", "").strip()
    api_url = normalize_chat_url(os.environ.get("AI_BASE_URL", ""))
    model = os.environ.get("AI_MODEL", "").strip() or "gpt-4o-mini"
    if not api_key or not api_url:
        return {}

    asset_text = "\n".join(
        f"- {asset['name']} ({asset['size']} bytes, sha256={asset['sha256']})"
        for asset in assets
    )
    required_hashes = ", ".join(commit["hash"] for commit in commits)
    prompt = textwrap.dedent(f"""
        You write bilingual GitHub release note content for an Android music lyrics app named ivLyrics Android.
        Return JSON only. Do not return Markdown.

        Current tag: {current_tag}
        Previous tag: {previous or "(none)"}
        Compare URL: {compare_url(current_tag, previous)}
        Android versionName: {version.get("versionName") or "(unknown)"}
        Android versionCode: {version.get("versionCode") or "(unknown)"}

        Output JSON schema:
        {{
          "ko": {{
            "summary": "Korean summary in two to four sentences",
            "sections": [
              {{
                "title": "Korean product-area heading",
                "items": [
                  {{
                    "title": "Short Korean change title",
                    "details": "One to three detailed Korean sentences describing behavior, conditions, and user impact.",
                    "commits": ["short commit hash"]
                  }}
                ]
              }}
            ]
          }},
          "en": {{
            "summary": "Equivalent English summary in two to four sentences",
            "sections": [
              {{
                "title": "Equivalent English product-area heading",
                "items": [
                  {{
                    "title": "Short English change title",
                    "details": "One to three detailed English sentences describing behavior, conditions, and user impact.",
                    "commits": ["same short commit hash"]
                  }}
                ]
              }}
            ]
          }}
        }}

        Requirements:
        - Write both Korean and English.
        - Keep Korean and English sections semantically equivalent.
        - Compare this release against the previous tag.
        - Create descriptive product-area sections such as Lyrics and AI, Playback and LP Mode, UI and Settings, or Reliability. Use only sections supported by the changes.
        - Cover every supplied commit hash exactly once in Korean and exactly once in English. Equivalent items in both languages must list the same hashes.
        - Combine commits only when they are tightly related parts of one user-facing change. Do not cap the number of sections or items.
        - Make every details field explain what changed, when it matters, and what the user will notice. Include defaults, compatibility behavior, localization, cache handling, and edge cases when supported.
        - Put user-facing changes first and maintenance changes last.
        - The template already describes each APK and its signature state, so do not duplicate download instructions inside the change sections.
        - Do not invent changes not supported by the commit evidence.
        - Include version bumps, release bookkeeping, and CI-only commits in maintenance items in both languages.
          A release commit may summarize changes already covered by other commits. List its hash with the release bookkeeping.
        - Check both languages against the required hash list before answering. Copy each hash exactly as supplied.
        - Do not mention secrets, private URLs, or internal token endpoints.
        - Do not include a Full Changelog link; the template adds it.

        Required hashes for each language: {required_hashes}

        Commit evidence:
        {commit_evidence(commits)}

        Aggregate diff stat:
        {stat_text or "(no diff stat)"}

        APK assets:
        {asset_text or "(no APK assets)"}
    """).strip()
    payload = {
        "model": model,
        "messages": [
            {
                "role": "system",
                "content": (
                    "Generate accurate, detailed, and complete release notes from "
                    "git evidence. Never omit a supplied commit."
                ),
            },
            {"role": "user", "content": prompt},
        ],
        "temperature": 0.15,
    }
    try:
        timeout_seconds = int(os.environ.get("AI_TIMEOUT_SECONDS", "300"))
    except ValueError:
        timeout_seconds = 300
    timeout_seconds = max(60, min(timeout_seconds, 900))
    try:
        attempts = int(os.environ.get("AI_ATTEMPTS", "3"))
    except ValueError:
        attempts = 3
    attempts = max(1, min(attempts, 5))

    headers = {
        "Authorization": f"Bearer {api_key}",
        "Content-Type": "application/json",
        "Accept": "application/json",
        "User-Agent": "ivLyrics-Android-ReleaseBot/1.0",
    }
    for attempt in range(1, attempts + 1):
        retry = True
        reply = None
        try:
            request = urllib.request.Request(
                api_url, data=json.dumps(payload).encode("utf-8"), headers=headers, method="POST"
            )
            with urllib.request.urlopen(request, timeout=timeout_seconds) as response:
                try:
                    data = json.loads(response.read().decode("utf-8"))
                    reply = data["choices"][0]["message"]["content"]
                except (ValueError, RecursionError, KeyError, IndexError, TypeError):
                    raise InvalidAIReply("invalid chat response JSON or missing assistant reply") from None
            if not isinstance(reply, str):
                raise InvalidAIReply("missing assistant text")
            return parse_ai_json(reply, commits)
        except InvalidAIReply as exc:
            reason = str(exc)
            if attempt < attempts and isinstance(reply, str):
                payload["messages"].extend([
                    {"role": "assistant", "content": reply},
                    {"role": "user", "content": (
                        f"The previous reply was rejected. {exc.feedback}. "
                        "Return the complete corrected JSON for both ko and en."
                    )},
                ])
        except urllib.error.HTTPError as exc:
            reason = f"HTTP {exc.code}"
            retry = exc.code == 429 or 500 <= exc.code <= 599
            exc.close()
        except TimeoutError:
            reason = "request timed out"
        except urllib.error.URLError as exc:
            reason = "request timed out" if isinstance(exc.reason, TimeoutError) else "network error"
        except (ConnectionError, IncompleteRead):
            reason = "connection interrupted"
        except (InvalidURL, ValueError):
            reason = "invalid AI request configuration"
            retry = False

        print(f"AI release note generation failed (attempt {attempt}/{attempts}): {reason}", file=sys.stderr)
        if not retry:
            break
        if attempt < attempts:
            time.sleep(2 ** (attempt - 1))
    return {}


def main():
    current_tag = os.environ.get("RELEASE_TAG", "").strip() or run_git(["describe", "--tags", "--exact-match"], allow_fail=True)
    if not current_tag:
        current_tag = run_git(["rev-parse", "--short", "HEAD"])
    current_sha = resolve_commit(current_tag)
    previous = previous_tag(current_tag)
    current_ref = resolve_range_ref(current_tag)
    range_spec = commit_range(previous, current_ref)
    stat_text = git_diff_stat(range_spec)
    commits = release_commits(range_spec, current_ref)
    version = read_gradle_version()
    assets = apk_assets(os.environ.get("APK_DIR", "release-apks"))

    content = written_release_content(current_tag) or ai_release_content(
        current_tag, previous, version, commits, stat_text, assets
    )
    require_ai = os.environ.get("RELEASE_NOTES_REQUIRE_AI", "").strip().lower() in {"1", "true", "yes"}
    if not content and require_ai:
        raise RuntimeError(
            "AI release-note generation did not return complete bilingual notes. "
            "Release stopped because RELEASE_NOTES_REQUIRE_AI is enabled. "
            "Check the AI configuration and any attempt errors above."
        )
    if not content:
        content = fallback_content(current_tag, commits)
    notes = render_notes(current_tag, previous, version, assets, content)

    metadata = {
        "tag": current_tag,
        "commit": current_sha,
        "previousTag": previous,
        "versionName": version.get("versionName"),
        "versionCode": version.get("versionCode"),
        "compareUrl": (
            compare_url(current_tag, previous)
        ),
        "apks": assets,
        "commitCount": len(commits),
        "coveredCommits": [commit["hash"] for commit in commits],
    }

    out_dir = Path(os.environ.get("RELEASE_METADATA_DIR", "release-metadata"))
    out_dir.mkdir(parents=True, exist_ok=True)
    (out_dir / "release-notes.md").write_text(notes.strip() + "\n", encoding="utf-8")
    (out_dir / f"ivLyrics-Android-{current_tag}-version.json").write_text(
        json.dumps(metadata, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    print(f"previous_tag={previous}")
    print(f"notes={out_dir / 'release-notes.md'}")
    print(f"version_file={out_dir / f'ivLyrics-Android-{current_tag}-version.json'}")


if __name__ == "__main__":
    main()
