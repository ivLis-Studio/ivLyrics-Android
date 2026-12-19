# Spotify lyrics UI mapping

## Spotify 9.2.x

The hashes below identify the Spotify-signed base APKs used to verify the bindings. The 9.2.4 through 9.2.8 mappings were checked on 2026-12-12.

| Version | Android build | APK SHA-256 |
| --- | ---: | --- |
| 9.2.4.2659 | 148916405 | `d8d18386b3a02db6530264b8cb981e42692603898d91a9b1ac65f4b1d3fad840` |
| 9.2.6.2785 | 149179431 | `c046380c5cf0c069cd6ac13e645b99bd808ca59996c07ba3559762b217e465de` |
| 9.2.8.2987 | 149442989 | `e1e2008e305724928f16db980cce2fdea03b6bc4ad3a4747c1ca89c60d7fcd9f` |
| 9.2.12.3767 | 149972737 | `bf9370940a12345c76b241630e8670fcc91463ae81c9fbe94889f6a300d78a2d` |

In all four builds the card renderer has 11 arguments and AndroidView takes the declared Composer interface. The card provider and scroll-sections-ready event continue to supply a card for eligible music tracks even without native lyrics. The full-page Activity remains the same. Session and metadata bindings vary by build. Class names and signatures are maintained in [SpotifyHostProfile.java](src/main/java/dev/ivlyrics/spotify/SpotifyHostProfile.java).

The inline renderer consumes an empty model safely. Its presentation callback respects the saved Lyrics On/Off setting, Canvas, and the native playback gate; mixing alone does not suppress lyrics. The 9.2.x playback-availability flow also feeds native video behavior. Do not replace it with the legacy availability hook or override the native Lyrics menu gate on these builds. Tracks without native inline availability still have the card and full page. 9.2.8 combines three inputs and uses its last flag for mixing. Older profiles have a separate playback flag. [SpotifyMetadataProfile.java](src/main/java/kr/ivlis/ivlyricsandroid/SpotifyMetadataProfile.java) binds TrackV4 for all four builds and 9.1.80. If the recording ID is missing, the module can also ask ivLyrics for a unique match by exact Spotify track ID. Video-switch hiding remains specific to 9.1.80.

### 9.2.12.3767 changes

- The card renderer is `p.mjx1.f` and the Compose adapter is `p.sz5.a`. Observe the result of `p.f4k0.d` without changing Spotify's repository. Use the empty model in `p.buj0.k` to add an independent ivLyrics card if the completed song section list omits it.
- The inline renderer is `p.ohg0.e`, branch 24. Only the loaded state `p.y1k0` mounts an ivLyrics preview. The host controls visibility and handles placeholders.
- The classic Track parser still accepts a byte array. The other Track and MultiResponse classes no longer expose direct byte parsers. ContextTrack and TrackV4 provide additional public track identifiers.
- Test both the first login and a cold start with an existing login. The music session can switch from `spotify-media-session` to `androidx.media3.session.id.spotify-media3-session-id-<number>`. Route both to playback, metadata and SingAlong.
- SingAlong reads Spotify's feature flags and native playback eligibility stream. A missing service, track or positive permission keeps the control inactive.

#### Verification on 2026-12-19

An Android 16 emulator verified startup with the embedded module. On a Galaxy S25
running Android 17, the original v1.2 (487) loader crashed before module startup.
The test used a local build of [LSPatch PR 133](https://github.com/JingMatrix/LSPatch/pull/133)
(`ba20bce`, core `c4a701aa`) and an embedded module. Playback, ISRC resolution, the
card, full lyrics and playback highlighting worked after sign-in and after a
force-stop and relaunch. Inline composition is covered by the fixture. Canvas
was active during the on-device check. Spotify's native Sing feature check
returned false, so audio changes could only be tested with fixtures.

### SingAlong on earlier builds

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
