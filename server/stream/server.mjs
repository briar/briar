import { createServer } from 'node:http';
import { initializeApp } from 'firebase-admin/app';
import { getAuth } from 'firebase-admin/auth';
import { StreamClient } from '@stream-io/node-sdk';
import { issue } from './token.mjs';
if (!process.env.STREAM_SECRET) throw Error('Missing STREAM_SECRET');
const stream = new StreamClient('strm_pk_vwcbwtm8z77f', process.env.STREAM_SECRET);
if (process.argv[2] === 'apply-reviewed-policy') {
  const { readFile } = await import('node:fs/promises');
  await stream.moderation.upsertConfig(JSON.parse(await readFile(new URL('policy.json', import.meta.url))));
} else {
  initializeApp();
  createServer(async (req, res) => {
    res.setHeader('Cache-Control', 'no-store');
    res.setHeader('Content-Type', 'application/json');
    if (req.method !== 'POST' || req.url !== '/token') return res.writeHead(404).end();
    try {
      const data = await issue(req.headers.authorization, t => getAuth().verifyIdToken(t, true), stream);
      res.end(JSON.stringify(data));
    } catch { res.writeHead(401).end(); }
  }).listen(Number(process.env.PORT || 8080));
}
