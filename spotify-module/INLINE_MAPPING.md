# Spotify lyrics UI mapping

## Spotify 9.2.4.2659, 9.2.6.2785 and 9.2.8.2987

Checked against Spotify-signed APKs on 2026-12-12. Playback on a patched device remains unverified.

| Version | Android build | APK SHA-256 |
| --- | ---: | --- |
| 9.2.4.2659 | 148916405 | `d8d18386b3a02db6530264b8cb981e42692603898d91a9b1ac65f4b1d3fad840` |
| 9.2.6.2785 | 149179431 | `c046380c5cf0c069cd6ac13e645b99bd808ca59996c07ba3559762b217e465de` |
| 9.2.8.2987 | 149442989 | `e1e2008e305724928f16db980cce2fdea03b6bc4ad3a4747c1ca89c60d7fcd9f` |

In all three builds the card renderer has 11 arguments and the AndroidView interop takes the declared Composer interface, not its runtime implementation. The card provider and scroll-sections-ready event continue to supply a card for eligible music tracks even without native lyrics. The full-page Activity, playback MediaSession tag and passive metadata parsers still match. Class names and signatures are maintained in [SpotifyHostProfile.java](src/main/java/dev/ivlyrics/spotify/SpotifyHostProfile.java).

The inline renderer consumes an empty model safely. Its presentation callback respects the saved Lyrics On/Off setting, Canvas, and the native playback gate; mixing alone does not suppress lyrics. The 9.2.x playback-availability flow also feeds native video behavior. Do not replace it with the legacy availability hook or override the native Lyrics menu gate on these builds. Tracks without native inline availability still have the card and full page. 9.2.8 combines three inputs and uses its last flag for mixing. Older profiles have a separate playback flag. [SpotifyMetadataProfile.java](src/main/java/kr/ivlis/ivlyricsandroid/SpotifyMetadataProfile.java) binds TrackV4 for all three builds and 9.1.80. If the recording ID is missing, the module can also ask ivLyrics for a unique match by exact Spotify track ID. Video-switch hiding remains specific to 9.1.80.

SingAlong reads Spotify's own per-song support and its playback gates. On 9.2.x, the captured Spotify MediaSession publishes its boolean offline setting as the `com.spotify.music.extra.OFFLINE_MODE` extra, either on the session or the PlaybackState. Audio quality still comes from native PlayerState (with a distinct Optional class per build) and playback must be local. Missing playback state does not permit activation.

The native lookup reuses the Spotify lyrics repository and the current native playback ID. It requires Spotify's vocal-removal and Sing flags, a matching song, and a positive synced-lyrics capability. On 9.2.6 and 9.2.8 the module reads Spotify's own mask version selector. In all versions the control waits for both a successful enable acknowledgement and the native `MASK_READY` event before changing volume.

## Spotify 9.1.80.2221

Verified against the locally saved host APK on 2026-09-07. Its manifest contains
version `9.1.80.2221`; SHA-256:
`f4826f9a9148b15d4a7adeb10a01603a6eca2ff29d16c9d59a320439b4ff17da`.
This document records hook contracts, not device playback validation.

| Host mapping | Native behavior | ivLyrics behavior |
| --- | --- | --- |
| `p.jm7.invokeSuspend`, branch `a == 1` | Native lyric result is `p.mx80`, permitted Connect automobile mode (`!b || d`), and audio player (`!c`) must all pass. | Return the player restrictions without requiring native lyric data. |
| `p.pca0.a` | Shares the `jm7` availability with the inline element and context menu. | Both consumers receive the independent availability result. |
| `p.cp5.invokeSuspend`, branch `a == 2` | Combines Canvas (`b`), saved preference (`c`), availability (`d`) and mixing (`e`): `!b && c && d && !e`. | Preserve Canvas, preference and availability. Mixing alone does not hide a song; the shared preview excludes DJ speech. |
| `p.dam0` | Owns `key_lyrics_on_npv_visible`. | Continue observing the host preference; no preference write or default change. |
| `p.ziw0` → `p.m6o0` → `p.b9p0.apply` | Converts `pca0.a` plus the saved preference into an optional boolean, then builds `npv_lyrics_toggle`. | Keep the native menu item and action. |
| `p.d2w0.e(ContextTrack)` inside `p.b9p0.apply` | A second menu guard requires track metadata `has_lyrics` and no `parent_episode_uri`. | Accept a `spotify:track:` without a parent episode. Override this method only within the synchronous menu call, using a per-thread depth that also clears on exceptions. Other consumers retain native lyric eligibility. |
| `p.mk0.invokeSuspend`, branch `a == 12` | Always returns `p.lba0`, including an empty model when native lyrics are absent. | The renderer already handles that empty model; fabricated Spotify lyric data is unnecessary. |
| `p.nba0.c1`, branch `a == 0` | Renders `p.lba0` in the slot above the song title. | Mount the shared ivLyrics preview through the host Compose AndroidView interop. |

`tests/run_inline_hooks_regression.py` compiles the production hook classes with
synthetic host, Android and Xposed surfaces. It covers absent/native lyrics,
the two menu gates, unrelated hook branches, nested/failed menu scopes,
saved preference toggling, mixing, video/audio transitions, host reattachment
and rendering an empty native lyric model. `tests/run_inline_gate_regression.py`
covers the full flag truth table. Neither test starts an emulator or device.
