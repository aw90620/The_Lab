const V = 'wolf-v46';
const FILES = ['./', 'index.html', 'app.js', 'engine.js', 'garmin.js', 'sync.js', 'manifest.webmanifest', 'plans/athx.json', 'lib/library.json', 'plans/fullbody.json', 'plans/hyrox.json', 'plans/fcut.json', 'plans/foods.json', 'plans/meals.json', 'plans/exercises.json', 'plans/bodymap.json', 'plans/diagrams.json', 'icons/wolf.png', 'icons/wolf_done.png', 'icons/wolf_white.png', 'icons/wolf_done_white.png', 'icons/icon-192.png', 'icons/icon-512.png', 'icons/apple-touch-icon.png'];
self.addEventListener('install', e => { e.waitUntil(caches.open(V).then(c => c.addAll(FILES)).then(() => self.skipWaiting())); });
self.addEventListener('activate', e => { e.waitUntil(caches.keys().then(ks => Promise.all(ks.filter(k => k !== V && k !== V + '-img').map(k => caches.delete(k)))).then(() => self.clients.claim())); });
self.addEventListener('fetch', e => {
  const u = new URL(e.request.url);
  if (u.origin !== location.origin) return;
  if (u.pathname.includes('/lib/img/')) { e.respondWith(caches.match(e.request).then(r => r || fetch(e.request).then(x => { const c = x.clone(); caches.open(V + '-img').then(k => k.put(e.request, c)); return x; }))); return; }
  // Network first for the app files (so updates arrive), cache fallback for offline.
  e.respondWith(fetch(e.request).then(r => { const c = r.clone(); caches.open(V).then(x => x.put(e.request, c)); return r; }).catch(() => caches.match(e.request).then(r => r || caches.match('index.html'))));
});
