# ClipFinder Web

Web rebuild of the Android ClipFinder app using **React, TypeScript, Vite, and Tailwind CSS**.

ClipFinder analyzes Twitch VOD chat in resumable pages, detects organic hype/funny/shock/clip-it spikes, lets you preview HLS segments and trim local video files, and stores history, saved clips, and queued plans in IndexedDB.

See [`PARITY.md`](./PARITY.md) for the complete Kotlin-to-Web parity matrix, resolved ambiguities, and explicit web limitations.

## Local Development

```bash
npm install
npm run dev
```

This runs the thin Express + Vite dev middleware adapter (`server.ts`) on `http://localhost:3000`, mounting the Web-standard API handlers from `functions/lib/twitchApi.ts` under `/api/twitch/*`.

### Useful Commands

```bash
npm run lint                                                            # TypeScript type check (tsc --noEmit)
npx tsx --test src/domain/domain.test.ts src/domain/hlsClip.test.ts     # Pure TypeScript detection, coverage & HLS tests
npm run build                                                           # Production static bundle -> dist/
```

## Architecture

- **`/src/domain/`**: Pure TypeScript spike detection engine, flexible timestamp parsing, chart math, resumable chunk coverage & deduplication state machine, and CSV/JSON exporters (with `node:test` suite).
- **`/functions/lib/twitchApi.ts`**: Shared Web-standard (`Request`/`Response` + `fetch`) Twitch metadata, chat page, quality, HLS, and thumbnail proxy handlers. Zero Express, `app.listen`, local filesystem, or native `ffmpeg` dependencies.
- **`/functions/api/twitch/*.ts`**: Thin Cloudflare Pages Function exports delegating to `/functions/lib/twitchApi.ts`.
- **`/server.ts`**: Thin AI Studio preview / Node Express adapter delegating to the same Web-standard handlers.
- **`/src/services/`**: IndexedDB persistence (`clipfinder_db`), resumable chat loader, VOD quality/preview helpers, browser-side Twitch HLS → MP4 exporter (`mux.js` stream-copy remuxing + `MediaRecorder` 9:16 crop), and local video trimming.
- **`/src/components/`**: Responsive UI matching the Android Compose theme tokens (`<640px` floating bottom pill + JSON import button, `640–1023px` rail + two panes, `>=1024px` rail + three panes, short landscape rail).

## Environment Variables

All variables are **optional** server-side overrides and must **never** be prefixed with `VITE_`:

| Variable | Purpose | Required? |
|---|---|---|
| `TWITCH_WEB_CLIENT_ID` | Server-side Twitch GQL Client-ID for VOD metadata & playback tokens | Optional (defaults to Android source value) |
| `TWITCH_CHAT_CLIENT_ID` | Server-side Twitch GQL Client-ID for chat comment pages | Optional (defaults to Android source value) |
| `TWITCH_COMMENTS_QUERY_HASH` | Persisted query SHA-256 hash for `VideoCommentsByOffsetOrCursor` | Optional (defaults to Android source value) |

Copy `.env.example` to `.env` locally if you wish to override any of them.

## Manual GitHub & Cloudflare Pages Deployment

This repo does **not** deploy automatically. To publish manually:

1. **Push to GitHub**:
   - Create a new GitHub repository and push this project folder.
2. **Create a Cloudflare Pages project**:
   - Connect your GitHub repository in **Workers & Pages → Create → Pages → Connect to Git**.
   - **Production branch**: `main` (or your default branch).
   - **Framework preset**: `Vite`.
   - **Build command**: `npm run build`
   - **Build output directory**: `dist`
   - Cloudflare Pages automatically discovers and deploys `/functions/api/twitch/*.ts` as serverless Functions alongside `dist/`.
3. **Optional Environment Variables**:
   - In **Settings → Environment variables**, add `TWITCH_WEB_CLIENT_ID`, `TWITCH_CHAT_CLIENT_ID`, or `TWITCH_COMMENTS_QUERY_HASH` only if you want to override the defaults.
4. **Deploy & Verify**:
   - Trigger a deploy and verify `/api/twitch/vod-info?vodId=<id>` responds with JSON metadata.

## Browser-Side Video Export (No Paid Server)

- **16:9 Landscape (`Fast landscape export` ON)**: Fetches only the HLS segments covering your clip through `/api/twitch/hls` and remuxes them directly into a playable `.mp4` in your browser via `mux.js` (or direct fMP4 concatenation for `.m4s` streams). Zero re-encoding, lossless quality, zero server cost. Trade-off: cut points snap to the nearest segment boundary (typically ~2s).
- **9:16 Vertical (or `Fast landscape export` OFF)**: Center-crops / records the selected segment range in real time via `<video>` + `<canvas>` + `MediaRecorder` at actual source dimensions (never upscaling). Output format depends on browser support (`video/mp4` or `video/webm`).
- **Additional options**: Live HLS preview via `hls.js`, **Open VOD at timestamp** link (`https://www.twitch.tv/videos/<id>?t=XhYmZs`), **Trim a local video file**, and **Export peaks as CSV / JSON**.
