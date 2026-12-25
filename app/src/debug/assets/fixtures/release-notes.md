# ivLyrics Android v2.0.34

- Android version: `2.0.34` (`120`)
- Previous release: `v2.0.33`
- Compare: https://github.com/ivLis-Studio/ivLyrics-Android/compare/v2.0.33...v2.0.34

## 한국어

### 요약
v2.0.34은 한국어 곡 안에 포함된 외국어 가사의 번역을 보완하고, 커뮤니티 싱크 가사가 앨범·싱글 등 서로 다른 에디션에서도 기록된 시점에 맞춰 재생되도록 개선했습니다. 발음 우선 표시에서 일부 번역이 사라지던 문제도 수정했습니다. Android 버전Name 2.0.34 및 버전Code 120으로 출시 정보를 갱신했습니다.

### 가사 번역
- **한국어 곡의 외국어 구절 번역 지원**: 한국어로 읽는 곡의 영어 등 외국어 줄도 이제 별도로 번역을 요청하여 번역을 표시합니다. AI 제공업체에는 줄 전체를 보내고, Google·Bing·DeepL·Local AI에는 외국어 구절만 보내어 원래 줄에 다시 반영합니다. "oh yeah" 같은 감탄사는 제외하며, 외국어 단어가 없는 곡은 번역 요청을 보내지 않습니다.

### 재생 및 가사 싱크
- **에디션 간 커뮤니티 싱크 시점 정확도 개선**: 같은 ISRC를 공유하지만 재생 시간이 다른 싱글과 앨범 에디션에서도 커뮤니티 싱크 가사를 녹음된 원래 시점에 맞춰 재생합니다. 길이 차이를 기준으로 적용하던 추정 지연을 제거해, 노래 구간의 실제 시점이 같은 경우 가사가 늦게 표시되는 현상을 줄였습니다. 이전 지연값으로 캐시된 가사는 한 번 다시 불러와 새 동작을 적용합니다.

### 가사 표시
- **발음 우선 표시의 번역 누락 수정**: 발음 우선 표시를 사용할 때 시간 정보가 있는 음성이 하나인 줄에서 읽기와 원문은 보이지만 번역이 사라지던 문제를 수정했습니다. 해당 조건의 가사도 이제 번역을 함께 표시합니다.

### 유지 관리
- **2.0.34 (120) 출시 정보 갱신**: Android 및 LSPatch용 2.0.34 출시 정보를 반영하고 Android versionCode를 120으로 올렸습니다.

### 다운로드
- `ivLyrics-Android-v2.0.34-release.apk`: 독립 Android 앱입니다. v2.0.34 (120). 서명된 릴리즈 APK입니다.
- `ivLyrics-LSPatch-v2.0.34.apk`: Spotify용 LSPosed/LSPatch 모듈입니다. 모듈 로더에서 활성화해야 합니다. v2.0.34 (120). 서명된 릴리즈 APK입니다.

## English

### Summary
v2.0.34 improves translations for foreign-language lines within Korean songs and makes community-synced lyrics play at their recorded times across different editions, such as albums and singles. It also fixes missing translations in a pronunciation-first display case. Release metadata has been updated to Android versionName 2.0.34 and versionCode 120.

### Lyrics Translation
- **Translate foreign phrases in Korean songs**: Foreign-language lines, such as English lines, in songs read as Korean can now be translated through separate requests and display their translations. AI providers receive the full line, while Google, Bing, DeepL, and Local AI receive only the foreign phrases, which are inserted back into the original line. Interjections such as "oh yeah" are excluded, and songs without foreign words do not send a translation request.

### Playback and Lyrics Sync
- **Improve community sync timing across editions**: Community-synced lyrics now play at their recorded times even when a single and album edition share an ISRC but have different durations. The estimated delay previously based on the duration difference has been removed, reducing late lyric display when the sung portions occur at the same times. Lyrics cached with the previous delay are reloaded once to apply the new behavior.

### Lyrics Display
- **Fix missing translations in pronunciation-first view**: Fixed an issue where a line with one timed voice showed its reading and original text but omitted its translation when pronunciation-first display was enabled. Translations are now shown for this case as well.

### Maintenance
- **Update release metadata for 2.0.34 (120)**: Updated release bookkeeping for Android and LSPatch version 2.0.34, with Android versionCode raised to 120.

### Downloads
- `ivLyrics-Android-v2.0.34-release.apk`: Standalone Android app. v2.0.34 (120). Signed release APK.
- `ivLyrics-LSPatch-v2.0.34.apk`: Spotify module for LSPosed/LSPatch. Enable it in your module loader. v2.0.34 (120). Signed release APK.

## APK SHA-256
- `ivLyrics-Android-v2.0.34-release.apk`: `f30595e0739301c48f0298c6604c93a48530661227783809013026cf6d72e9ff`
- `ivLyrics-LSPatch-v2.0.34.apk`: `972816b40f385aa1d0a3b37896f091b5e455bee17fca7faaa2986e66f2e7b938`

**Full Changelog**: https://github.com/ivLis-Studio/ivLyrics-Android/compare/v2.0.33...v2.0.34

