// Lets the installed app open without internet. Online, the newest version always wins.
const CACHE = 'daygrid-5';
const FILES = [
  './', 'style.css', 'manifest.webmanifest', 'fonts/outfit.woff2', 'fonts/plus-jakarta-sans.woff2', 'icons/icon-192.png',
  ...['ai', 'app', 'dates', 'food', 'forms', 'grades', 'icons', 'install', 'live', 'merge', 'notes', 'notetext', 'sentence', 'store', 'sync', 'theme', 'vendor/editor', 'views'].map((f) => `js/${f}.js`),
];
self.addEventListener('install', (e) => e.waitUntil(caches.open(CACHE).then((c) => c.addAll(FILES)).then(() => self.skipWaiting())));
self.addEventListener('activate', (e) => e.waitUntil(
  caches.keys().then((keys) => Promise.all(keys.filter((k) => k.startsWith('daygrid-') && k !== CACHE).map((k) => caches.delete(k)))).then(() => self.clients.claim()),
));
self.addEventListener('fetch', (e) => {
  if (e.request.method !== 'GET' || new URL(e.request.url).origin !== location.origin) return;
  e.respondWith(
    fetch(e.request, { cache: 'no-cache' })
      .then((response) => {
        if (response.ok) {
          const copy = response.clone();
          e.waitUntil(caches.open(CACHE).then((c) => c.put(e.request, copy)));
        }
        return response;
      })
      .catch(async () => (await caches.match(e.request, { ignoreSearch: true })) ?? Response.error()),
  );
});
