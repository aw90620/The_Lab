/**
 * The Wolf sync relay: one encrypted blob per sync key. The server never sees a passphrase or plaintext.
 *   GET  /v1/<id>  → { updatedAt, data }   (404 when nothing is stored)
 *   PUT  /v1/<id>  ← body = ciphertext     → { ok, updatedAt }
 * Deploy on Cloudflare Workers (free plan is plenty): see README.md in this folder.
 */
const CORS = { 'Access-Control-Allow-Origin': '*', 'Access-Control-Allow-Methods': 'GET, PUT, OPTIONS', 'Access-Control-Allow-Headers': 'Content-Type' };
export default {
  async fetch(req, env) {
    if (req.method === 'OPTIONS') return new Response(null, { headers: CORS });
    const m = /^\/v1\/([a-f0-9]{32})$/.exec(new URL(req.url).pathname);
    if (!m) return new Response('not found', { status: 404, headers: CORS });
    const id = m[1];
    if (req.method === 'GET') {
      const v = await env.WOLF.getWithMetadata(id);
      if (!v || v.value == null) return new Response('nothing stored', { status: 404, headers: CORS });
      return new Response(JSON.stringify({ updatedAt: (v.metadata && v.metadata.updatedAt) || 0, data: v.value }), { headers: { ...CORS, 'Content-Type': 'application/json' } });
    }
    if (req.method === 'PUT') {
      const body = await req.text();
      if (body.length > 20 * 1024 * 1024) return new Response('too big', { status: 413, headers: CORS });
      const updatedAt = Date.now();
      await env.WOLF.put(id, body, { metadata: { updatedAt } });
      return new Response(JSON.stringify({ ok: true, updatedAt }), { headers: { ...CORS, 'Content-Type': 'application/json' } });
    }
    return new Response('method', { status: 405, headers: CORS });
  },
};
