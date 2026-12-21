/* Cloud sync: same scheme as the Android Sync.kt — PBKDF2 (100k, SHA-256, salt "wolf-sync-v1") → AES-256-GCM; id = sha256("id:salt:pass")[0:32]. */
const WolfSync = (() => {
  const SALT = 'wolf-sync-v1', enc = new TextEncoder(), dec = new TextDecoder();
  const hex = buf => [...new Uint8Array(buf)].map(b => b.toString(16).padStart(2, '0')).join('');
  const b64 = buf => btoa(String.fromCharCode(...new Uint8Array(buf))); const unb64 = s => Uint8Array.from(atob(s), c => c.charCodeAt(0));
  async function id(pass) { return hex(await crypto.subtle.digest('SHA-256', enc.encode(`id:${SALT}:${pass.trim()}`))).slice(0, 32); }
  async function key(pass) { const base = await crypto.subtle.importKey('raw', enc.encode(pass.trim()), 'PBKDF2', false, ['deriveKey']); return crypto.subtle.deriveKey({ name: 'PBKDF2', salt: enc.encode(SALT), iterations: 100000, hash: 'SHA-256' }, base, { name: 'AES-GCM', length: 256 }, false, ['encrypt', 'decrypt']); }
  async function encrypt(pass, plain) { const iv = crypto.getRandomValues(new Uint8Array(12)); const ct = new Uint8Array(await crypto.subtle.encrypt({ name: 'AES-GCM', iv }, await key(pass), enc.encode(plain))); const out = new Uint8Array(12 + ct.length); out.set(iv); out.set(ct, 12); return b64(out); }
  async function decrypt(pass, data) { const raw = unb64(data); return dec.decode(await crypto.subtle.decrypt({ name: 'AES-GCM', iv: raw.slice(0, 12) }, await key(pass), raw.slice(12))); }
  const endpoint = async (url, pass) => url.trim().replace(/\/+$/, '') + '/v1/' + await id(pass);
  async function push(url, pass, text) { const r = await fetch(await endpoint(url, pass), { method: 'PUT', headers: { 'Content-Type': 'text/plain' }, body: await encrypt(pass, text) }); if (!r.ok) throw new Error('Relay said ' + r.status); return (await r.json()).updatedAt; }
  async function pull(url, pass) { const r = await fetch(await endpoint(url, pass)); if (r.status === 404) return null; if (!r.ok) throw new Error('Relay said ' + r.status); const j = await r.json(); return { updatedAt: j.updatedAt, text: await decrypt(pass, j.data) }; }
  return { id, encrypt, decrypt, push, pull };
})();
