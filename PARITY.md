# ClipFinder Web Parity Matrix (`PARITY.md`)

Authoritative behavior source: Android Kotlin/Jetpack Compose source in `/app/src/main/java/com/example/`.
Authoritative appearance source: Compose theme tokens in `/app/src/main/java/com/example/ui/theme/`.

---

## Resolved Ambiguities & Source Findings

1. **Floating document button** (`ClipFinderApp.kt`, `FloatingNavBar.kt`): Shown only on the Chat tab beside the bottom navigation pill. Imports a local TwitchDownloader `.json` chat file (`SpikeDetector.readChat`). Ported as a 56–64px circular button on mobile `<640px` and an inline import button in the rail/Chat header on wider layouts.
2. **`"clipped"` label on the chart** (`SpikeGraphCard.kt` L488–523, L596–615): Means the activity value exceeded the Y-axis ceiling. The axis scales to `p95 * 1.10` (95th percentile of non-zero plotted values + 10% headroom) so giant arrival/raid spikes do not flatten the rest of the curve. When `rawMax > scaledMax`, a short horizontal cap bar and `"clipped"` pill mark the highest clamped outlier.
3. **Top-peak ring truncation (`"154."`)** (`MetricRing.kt` L136–165): Android uses a fixed `112.dp` ring with `32.sp` numeral font and `maxLines = 1`, clipping values like `154.2x`. Web dynamically scales font size based on character length so `154.2x` and `1234.5x` never clip.
4. **Peak numbering** (`SpikeDetector.kt` L480, `ChatTab.kt`): `selectedBuckets.sort()` orders detected peaks **chronologically** (by timestamp), and Android numbers them `#1`, `#2`, ... in chronological order rather than score rank. Web preserves chronological numbering and visibly marks the **highest-scoring peak** on both peak cards and the activity chart.
5. **Chat-loading bug (8 bursts ~31m22s apart with zero between)** (`ChatFetcher.kt` L160–196, L227–273):
   - **Confirmed real bug mechanism**: For `spanLen > 7200s`, `workerCount = 8` and `step = spanLen / 8` (a ~4h11m span ÷ 8 ≈ 31m22s).
   - Inside `fetchSlice`, the loop breaks immediately whenever `pageInfo.hasNextPage` is false/missing OR `cursor == null`, even if `lastOffset < stopAfterSec`. Additionally, `noIdMsgs` are appended without deduplication.
   - **Web fix** (`/src/domain/chatCoverage.ts` + `/src/services/chatLoader.ts`): Loads chat in small resumable pages via `/api/twitch/chat-page` with progress, cancel, and retry. Pages every chunk until `lastOffset >= nextChunkStart` (or VOD/range end), advancing `offsetSec = Math.floor(lastOffset) + 1` as a stall-guarded fallback if cursor pagination ends early before `stopAfterSec`. Deduplicates by message ID (with composite fallback `offset|userHash|text` when ID is absent). Tracks exact loaded intervals per chunk and renders any missing/unloaded/failed/cancelled regions explicitly as `"not loaded"`, never zero activity.

---

## Screens & Navigation

| Feature / Screen | Android Source | Web File | Status |
|---|---|---|---|
| Top header (logo, ClipFinder wordmark, theme toggle, settings button) | `ui/components/ShellComponents.kt`, `ClipFinderApp.kt` | `src/components/TopHeaderBar.tsx` | Implemented |
| Floating bottom pill nav (Chat, Video, Clips + badge count) `<640px` | `ui/components/FloatingNavBar.kt` | `src/components/Navigation.tsx` | Implemented |
| Floating document button (Import TwitchDownloader JSON on Chat tab) | `ui/components/FloatingNavBar.kt`, `ClipFinderApp.kt` | `src/components/Navigation.tsx`, `src/components/ChatTab.tsx` | Implemented |
| Responsive nav rail (`640–1023px` two-pane, `>=1024px` three-pane, short landscape phones) | Web requirement | `src/App.tsx`, `src/components/Navigation.tsx` | Implemented |
| Running/Completed cancellable status pill | `ui/components/StatusPill.kt` | `src/components/StatusPill.tsx` | Implemented |
| Error banner / inline dismissible error feedback | `ClipFinderApp.kt` | `src/App.tsx`, `src/components/ErrorBoundary.tsx` | Implemented |
| **Chat Tab**: VOD input, Paste, Analyze, clear | `ui/tabs/ChatTab.kt` | `src/components/ChatTab.tsx` | Implemented |
| **Chat Tab**: Dismissible timeframe bar + range-only badge | `ui/tabs/ChatTab.kt` | `src/components/ChatTab.tsx` | Implemented |
| **Chat Tab**: VOD metadata card (thumbnail, title, channel, length) | `ui/tabs/ChatTab.kt` | `src/components/ChatTab.tsx` | Implemented |
| **Chat Tab**: Stats block (Messages, Stream length + total, Top-peak ring) | `ui/tabs/ChatTab.kt`, `ui/components/MetricRing.kt` | `src/components/ChatTab.tsx`, `src/components/MetricRing.tsx` | Implemented |
| **Chat Tab**: Status chips (Smart filter, Window, remaining/coverage status) | `ui/tabs/ChatTab.kt` | `src/components/ChatTab.tsx` | Implemented |
| **Chat Tab**: Activity chart (max-pool 240, p95+10% scale, `"clipped"` cap, `"not loaded"` bands, selectable peaks, tooltip, time axis, Zoomed/Full toggle, highest-scoring marker) | `ui/components/SpikeGraphCard.kt` | `src/components/SpikeGraphCard.tsx` | Implemented |
| **Chat Tab**: Keyword search bar + clear + search button | `ui/tabs/ChatTab.kt` | `src/components/ChatTab.tsx` | Implemented |
| **Chat Tab**: Preset chips (Funny, Hype, Shock, Clip it) | `ui/tabs/ChatTab.kt` L130–135 | `src/components/ChatTab.tsx` | Implemented |
| **Chat Tab**: Search sort toggle (Rank / Time) | `ui/tabs/ChatTab.kt` | `src/components/ChatTab.tsx` | Implemented |
| **Chat Tab**: Peak cards (`#N`, time, msg count, range, multiplier, category tag, top words, Play, Clip, highest-scoring badge) | `ui/components/PeakCard.kt` | `src/components/PeakCard.tsx` | Implemented |
| **Chat Tab**: Multi-select mode (Select/Done, Select All/Clear, floating Batch CTA) | `ui/tabs/ChatTab.kt`, `ClipFinderApp.kt` | `src/components/ChatTab.tsx` | Implemented |
| **Chat Tab**: Export peaks CSV / JSON | Web requirement | `src/components/ChatTab.tsx`, `src/domain/exporters.ts` | Implemented |
| **Chat Tab**: Retry failed chat chunks / progress / cancel | Web requirement | `src/components/ChatTab.tsx`, `src/services/chatLoader.ts` | Implemented |
| **Video Tab**: Peak title, timeframe, resolution & estimated size button | `ui/tabs/VideoTab.kt` | `src/components/VideoTab.tsx` | Implemented |
| **Video Tab**: Live HLS preview (`hls.js`, 360p/480p preferred, seek/loop trim) | `ui/tabs/VideoTab.kt`, `VodDownloader.kt` | `src/components/VideoTab.tsx`, `src/services/vodService.ts` | Implemented |
| **Video Tab**: Aspect toggle (`16:9` / `9:16`) | `ui/tabs/VideoTab.kt` | `src/components/VideoTab.tsx` | Implemented |
| **Video Tab**: Start / End displays (clickable numeric dialog) + `-5s` / `+5s` + live duration | `ui/tabs/VideoTab.kt` | `src/components/VideoTab.tsx`, `src/components/Modals.tsx` | Implemented |
| **Video Tab**: Create clip / remote MP4 export | `ClipExporter.kt`, `VodDownloader.kt` | `src/domain/hlsClip.ts`, `src/services/hlsExporter.ts`, `src/services/localTrim.ts` | Implemented (browser-side `mux.js` MP4 remux for 16:9; `MediaRecorder` crop for 9:16) |
| **Video Tab**: Open VOD at timestamp (`?t=XhYmZs`) | Web fallback | `src/components/VideoTab.tsx`, `src/domain/exporters.ts` | Implemented |
| **Video Tab**: Local video file trim (`<video>` + `MediaRecorder`/`captureStream`, honest resolution & format) | Web fallback | `src/components/VideoTab.tsx`, `src/services/localTrim.ts` | Implemented |
| **Video Tab**: Export single peak CSV / JSON | Web fallback | `src/components/VideoTab.tsx`, `src/domain/exporters.ts` | Implemented |
| **Clips Tab**: Sub-tabs with counts (Queue, Saved, History) | `ui/tabs/ClipsTab.kt` | `src/components/ClipsTab.tsx` | Implemented |
| **Clips Tab**: Queue jobs (status, retry/cancel/dismiss) + Unsaved clips (Save/Download/Preview/Delete) | `ui/tabs/ClipsTab.kt`, `UnsavedClipsStore.kt` | `src/components/ClipsTab.tsx`, `src/services/storage.ts` | Implemented |
| **Clips Tab**: Saved clips grouped by VOD (Download/Preview/Delete) | `ui/tabs/ClipsTab.kt`, `SavedClipsStore.kt` | `src/components/ClipsTab.tsx`, `src/services/storage.ts` | Implemented |
| **Clips Tab**: History cards (thumbnail, title, channel, length, messages, peaks, range, load cached/re-analyze, delete) | `ui/tabs/ClipsTab.kt`, `HistoryStore.kt` | `src/components/ClipsTab.tsx`, `src/services/storage.ts` | Implemented |
| **Settings Screen**: Immediate Theme toggle (Light/Dark) | `ui/screens/SettingsScreen.kt` | `src/components/SettingsScreen.tsx` | Implemented |
| **Settings Screen**: Immediate Visual Effects (`Rich`, `Balanced`, `Lite`) | `ui/screens/SettingsScreen.kt`, `ui/theme/Effects.kt` | `src/components/SettingsScreen.tsx`, `src/index.css` | Implemented |
| **Settings Screen**: Draft detection settings (`smartFilter`, `top`, `autoBucket`, `bucket`, `gap`, `maxGap`, `before`, `after`, `clampToTimeframe`, `fetchOnlyTimeframe`) | `ui/screens/SettingsScreen.kt` | `src/components/SettingsScreen.tsx` | Implemented |
| **Settings Screen**: Draft `historyLimit` (`5, 10, 20, 50`) | `ui/screens/SettingsScreen.kt` | `src/components/SettingsScreen.tsx` | Implemented |
| **Settings Screen**: Draft `fastLandscapeExport` toggle + explainer | `ui/screens/SettingsScreen.kt` | `src/components/SettingsScreen.tsx`, `src/services/hlsExporter.ts` | Implemented (toggles fast lossless `mux.js` remux vs exact-second re-recording) |
| **Settings Screen**: Apply disabled when no draft changes; re-scores cached chat without re-downloading | `ui/screens/SettingsScreen.kt`, `ClipFinderViewModel.kt` | `src/components/SettingsScreen.tsx`, `src/App.tsx` | Implemented |
| **Settings Screen**: About section & version `3.0` | `ui/screens/SettingsScreen.kt`, `app/build.gradle.kts` | `src/components/SettingsScreen.tsx` | Implemented |
| **Sheets / Modals**: Timeframe Sheet (Start/End, presets, duration check, Clear, Apply) | `ui/components/TimeframeSheet.kt` | `src/components/Modals.tsx` | Implemented |
| **Sheets / Modals**: Quality Picker Sheet (name, res, fps, estimated MB, refresh) | `ui/components/Sheets.kt` | `src/components/Modals.tsx` | Implemented |
| **Sheets / Modals**: Batch Clip Sheet (global pre/post-roll, per-peak trim, aspect, quality, queue) | `ui/components/Sheets.kt` | `src/components/Modals.tsx` | Implemented |
| **Sheets / Modals**: Trim Numeric Dialog (flexible timestamp parsing + validation) | `ui/tabs/VideoTab.kt` | `src/components/Modals.tsx` | Implemented |

---

## Detection Engine, Constants & Algorithms

| Item | Android Source | Web File | Exact Constant / Behavior |
|---|---|---|---|
| Default `TuneParams` | `ClipFinderModels.kt` L95–106 | `src/domain/types.ts` | `top=10, bucket=10, autoBucket=true, gap=90, before=20, after=10, smartFilter=true, maxGap=0, clampToTimeframe=true, fetchOnlyTimeframe=true` |
| Default prefs | `ClipFinderViewModel.kt` L2460–2461 | `src/domain/types.ts` | `historyLimit=10` (`[5,10,20,50]`), `fastLandscapeExport=true`, `effectsLevel='rich'`, `isDarkTheme=false`, `MIN_TIMEFRAME_SEC=10` |
| `parseVodId` | `ChatFetcher.kt` L33–43 | `src/domain/spikeDetector.ts` | `videos/(\d+)` or all digits len `<= 12` (else `"That looks like two VOD IDs stuck together..."`) |
| `readChat` (TwitchDownloader JSON) | `SpikeDetector.kt` L96–193 | `src/domain/spikeDetector.ts` | Parses `comments[].content_offset_seconds`, `commenter._id|id`, `message.body`, `message.fragments[].emoticon`, `video.length` |
| `isGreeting` | `SpikeDetector.kt` L84–94 | `src/domain/spikeDetector.ts` | `GREET_CORE` regex, `GREET_FILLER`, max 3 tokens, no reaction words, `unknown <= 1` |
| `isSpamOrGiveaway` | `SpikeDetector.kt` L54–58, L202–211 | `src/domain/spikeDetector.ts` | `!` prefix, giveaway phrases, `im in`/`i'm in`, `me`/`mememe`/`y`/`n`, `<=3` digits, single letter != w/l/f, `@handle` |
| `hasCapsOrPunctEnergy` | `SpikeDetector.kt` L213–224 | `src/domain/spikeDetector.ts` | `!!`/`??` or `>=4` letters with `>=70%` uppercase |
| `containsReaction` | `SpikeDetector.kt` L74, L226–235 | `src/domain/spikeDetector.ts` | Reaction phrases, emoji set, `REACTION_WORDS` token check |
| `summarizePeak` | `SpikeDetector.kt` L237–294 | `src/domain/spikeDetector.ts` | Giveaway `>0.6`, Greetings `>0.4`, Clip It `>=3`, Funny `>=3`, Shock `>hype && >=3`, Hype `>=3`, else Burst; top 3 words uppercase joined by `" · "` |
| `findPeaks` | `SpikeDetector.kt` L296–525 | `src/domain/spikeDetector.ts` | Rolling median window `round(300/bucket)` clamped to fetched bounds; smart score `basePeople * spamFactor * greetFactor * organicBoost * clonePenalty`; min 5 msgs, min 3.0 effective; gap spacing; `maxGap` guard 50; chronological sort |
| `searchKeywords` | `SpikeDetector.kt` L528–627 | `src/domain/spikeDetector.ts` | Split on `,`/`;`, `minUsers=2`, `gap=60`, plain exact/startsWith(len>=4), score `users * (0.5 + share)`, tag `"🔎 N users"`, rank order |
| `suggestBucket` | `SpikeDetector.kt` L630–658 | `src/domain/spikeDetector.ts` | `>=20/min -> 10`, `>=10 -> 20`, `>=5 -> 30`, else `40` (uses active timeframe or fetched bounds) |
| `extendPeaksForWindow` | `ClipFinderViewModel.kt` L2396–2420 | `src/domain/spikeDetector.ts` | `extraEnd = max(0, bucketSec - 10)` clamped to `clampEndSec` |
| `TimeFormat` | `TimeFormat.kt` L1–82 | `src/domain/timeFormat.ts` | `parseTimestamp`, `formatTimestamp`, `formatCompactDuration`, `parseFlexibleTimestamp` |
| `estimateClipSizeMb` / formatters | `ClipFinderModels.kt` L251–268 | `src/domain/types.ts` | `(bandwidth / 8) * durationSec / 1048576` |
| Chart math (`downsampleCountsMaxPool`, `computePercentileAxisMax`) | `SpikeGraphCard.kt` L596–642 | `src/domain/chartMath.ts` | Max-pool to 240 buckets; `p95 * 1.10` axis ceiling |
| Chunk planning & coverage fix | `ChatFetcher.kt` L227–310 | `src/domain/chatCoverage.ts` | `<=300s:1`, `<=1800s:3`, `<=7200s:5`, `else:8`; pages until chunk end with stall-guarded offset advance; ID+composite dedup; explicit missing intervals |
| Preset search chips | `ChatTab.kt` L130–135 | `src/domain/types.ts` | Funny (`kekw, lul, lmao, 💀`), Hype (`pog, holy, insane, w`), Shock (`nah, no way, bruh, cooked`), Clip it (`clip it, clipped`) |

---

## Network Calls & Server Routes

All handlers are written once using Web-standard `Request` / `Response` and `fetch` in `/functions/lib/twitchApi.ts` with zero Node `fs`, `express`, `app.listen`, or native `ffmpeg` dependencies.

| Upstream Call | Android Source | Shared Handler & Pages Route | AI Studio Preview Route |
|---|---|---|---|
| `POST https://gql.twitch.tv/gql` (VOD metadata query) | `ChatFetcher.kt` L101–117 | `functions/api/twitch/vod-info.ts` | `/api/twitch/vod-info` (via `server.ts`) |
| `POST https://gql.twitch.tv/gql` (`VideoCommentsByOffsetOrCursor`, persisted query hash `b70a3591ff0f4e0313d126c6a1502d79a1c02baebb288227c582044aa76adf6a`) | `ChatFetcher.kt` L45–61, L121–199 | `functions/api/twitch/chat-page.ts` | `/api/twitch/chat-page` (via `server.ts`) |
| `POST https://gql.twitch.tv/gql` (`PlaybackAccessToken_Template`) + `GET https://usher.ttvnw.net/vod/v2/{id}.m3u8` | `VodDownloader.kt` L148–241 | `functions/api/twitch/qualities.ts` | `/api/twitch/qualities` (via `server.ts`) |
| `GET` HLS media playlist (`.m3u8` rewritten through proxy) & `.ts`/`.m4s`/`.mp4` segments | `VodDownloader.kt` L270–441 | `functions/api/twitch/hls.ts` | `/api/twitch/hls` (via `server.ts`) |
| `GET` Twitch VOD thumbnail (`static-cdn.jtvnw.net`) | `ClipFinderViewModel.kt` | `functions/api/twitch/thumbnail.ts` | `/api/twitch/thumbnail` (via `server.ts`) |

Security guards in `functions/lib/twitchApi.ts`:
- Strict VOD ID validation (`/^\d{1,12}$/`).
- HTTPS-only upstream URL allowlist (`gql.twitch.tv`, `usher.ttvnw.net`, `*.ttvnw.net`, `*.jtvnw.net`, `*.cloudfront.net`).
- Rejects IP literals, `localhost`, loopback, link-local, and private network hostnames.
- Server-side env vars (`TWITCH_WEB_CLIENT_ID`, `TWITCH_CHAT_CLIENT_ID`, `TWITCH_COMMENTS_QUERY_HASH`) never exposed via `VITE_`.

---

## Impossible / Limited on Web (with Specific Reasons)

| Android Feature | Android Source | Web Status & Reason | Web Alternative |
|---|---|---|---|
| Native Media3 `Transformer` hardware H.264/AAC export | `ClipExporter.kt`, `VodDownloader.kt` | **Replaced with $0 browser-side export**: no server or 30 MB `ffmpeg.wasm` needed. 16:9 uses fast lossless `mux.js` MPEG-TS → fMP4 remuxing (or direct fMP4 concatenation) snapped to segment boundaries (~2s). 9:16 center-crops in real time via `MediaRecorder` at actual resolution without upscaling. | Real downloadable `.mp4` / `.webm` clips, batch queue exporting, live `hls.js` preview, **Open VOD on Twitch at timestamp**, **Trim local video file**, and **Export peaks CSV/JSON**. |
| `MediaStore` / Android Gallery saving (`Movies/ClipFinder`) | `MediaGalleryHelper.kt` | **Not possible on web** (browsers sandbox filesystem access). | Standard browser file download (`<a download>`) + IndexedDB persistence in **Clips → Saved**. |
| Android `FLAG_KEEP_SCREEN_ON` & haptic feedback | `ClipFinderApp.kt`, `DepthModifiers.kt` | **Optional browser APIs only** (Screen Wake Lock not guaranteed in all iframes/browsers; no reliable iOS haptics). | Omitted / no-op gracefully when unsupported. |
| Android `Bitmap` / `File` cache directories | `HistoryStore.kt`, `SavedClipsStore.kt`, `UnsavedClipsStore.kt` | Replaced with **IndexedDB** (`clipfinder_db`) for analyses, cached chat messages, coverage ranges, unsaved clips, saved clips, and queue jobs, with quota-exceeded handling and interrupted-job recovery. | IndexedDB + `localStorage` for instant UI prefs. |
