import 'dotenv/config';
import express, { type Request as ExpressRequest, type Response as ExpressResponse } from 'express';
import path from 'node:path';
import { Readable } from 'node:stream';
import { fileURLToPath } from 'node:url';
import {
  handleChatPage,
  handleHlsProxy,
  handleQualities,
  handleThumbnailProxy,
  handleVodInfo,
  type TwitchEnv,
} from './functions/lib/twitchApi.ts';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const PORT = Number(process.env.PORT || 3000);
const isProduction = process.env.NODE_ENV === 'production';

const twitchEnv: TwitchEnv = {
  TWITCH_WEB_CLIENT_ID: process.env.TWITCH_WEB_CLIENT_ID,
  TWITCH_CHAT_CLIENT_ID: process.env.TWITCH_CHAT_CLIENT_ID,
  TWITCH_COMMENTS_QUERY_HASH: process.env.TWITCH_COMMENTS_QUERY_HASH,
};

async function readRawBody(req: ExpressRequest): Promise<Uint8Array | undefined> {
  if (req.method === 'GET' || req.method === 'HEAD' || req.method === 'OPTIONS') {
    return undefined;
  }
  const chunks: Buffer[] = [];
  for await (const chunk of req) {
    chunks.push(Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk));
  }
  if (chunks.length === 0) return undefined;
  return new Uint8Array(Buffer.concat(chunks));
}

function adaptHandler(handler: (request: Request, env?: TwitchEnv) => Promise<Response>) {
  return async (req: ExpressRequest, res: ExpressResponse) => {
    try {
      const protocol = req.protocol || 'http';
      const host = req.get('host') || `localhost:${PORT}`;
      const fullUrl = new URL(req.originalUrl, `${protocol}://${host}`);
      const headers = new Headers();
      for (const [key, val] of Object.entries(req.headers)) {
        if (val === undefined) continue;
        if (Array.isArray(val)) {
          val.forEach((v) => headers.append(key, v));
        } else {
          headers.set(key, val);
        }
      }
      const body = await readRawBody(req);
      const webReq = new Request(fullUrl.toString(), {
        method: req.method,
        headers,
        body: body as BodyInit | undefined,
      });

      const webResp = await handler(webReq, twitchEnv);
      res.status(webResp.status);
      webResp.headers.forEach((value, key) => {
        if (key.toLowerCase() === 'transfer-encoding') return;
        res.setHeader(key, value);
      });

      if (!webResp.body) {
        res.end();
        return;
      }
      // Stream Web ReadableStream cleanly to Express response
      const nodeStream = Readable.fromWeb(webResp.body as import('node:stream/web').ReadableStream);
      nodeStream.on('error', () => {
        if (!res.headersSent) res.status(502);
        res.end();
      });
      nodeStream.pipe(res);
    } catch (err) {
      if (!res.headersSent) {
        res.status(500).json({ error: err instanceof Error ? err.message : 'Internal server error' });
      } else {
        res.end();
      }
    }
  };
}

async function main() {
  const app = express();
  app.disable('x-powered-by');
  app.set('trust proxy', 1);

  app.all('/api/twitch/vod-info', adaptHandler(handleVodInfo));
  app.all('/api/twitch/chat-page', adaptHandler(handleChatPage));
  app.all('/api/twitch/qualities', adaptHandler(handleQualities));
  app.all('/api/twitch/hls', adaptHandler((req) => handleHlsProxy(req)));
  app.all('/api/twitch/thumbnail', adaptHandler((req) => handleThumbnailProxy(req)));

  app.get('/api/health', (_req, res) => {
    res.json({ ok: true });
  });

  if (!isProduction) {
    const { createServer: createViteServer } = await import('vite');
    const vite = await createViteServer({
      server: { middlewareMode: true },
      appType: 'spa',
    });
    app.use(vite.middlewares);
  } else {
    const distPath = path.resolve(__dirname, 'dist');
    app.use(express.static(distPath));
    app.get('*', (_req, res) => {
      res.sendFile(path.join(distPath, 'index.html'));
    });
  }

  app.listen(PORT, '0.0.0.0', () => {
    console.log(`ClipFinder server running at http://localhost:${PORT}`);
  });
}

main().catch((err) => {
  console.error('Failed to start server:', err);
  process.exit(1);
});
