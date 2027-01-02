const CACHE_NAME = "hollahard-spades-v1";
const PRECACHE_URLS = [
  "/play/",
  "/play/index.html",
  "/play/manifest.webmanifest",
  "/play/icon-192.png",
  "/play/icon-512.png",
  "/play/apple-touch-icon.png",
  "/play/card_back.png",
  "/play/welcome_splash.jpg"
];

self.addEventListener("install", (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME).then((cache) => cache.addAll(PRECACHE_URLS)).then(() => self.skipWaiting())
  );
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches.keys().then((keys) =>
      Promise.all(keys.filter((k) => k !== CACHE_NAME).map((k) => caches.delete(k)))
    ).then(() => self.clients.claim())
  );
});

self.addEventListener("fetch", (event) => {
  const req = event.request;
  if (req.method !== "GET") return;
  const url = new URL(req.url);
  if (url.origin !== self.location.origin) return;
  if (url.pathname.startsWith("/auth/") || url.pathname.startsWith("/ws/") || url.pathname.startsWith("/health")) return;

  // Network-first for HTML/JS/CSS so updates ship instantly; cache-first for static media
  const isMedia = url.pathname.includes("/audio/") || /\.(png|jpg|jpeg|webp|m4a|svg)$/i.test(url.pathname);
  if (isMedia) {
    event.respondWith(
      caches.match(req).then((cached) => {
        if (cached) return cached;
        return fetch(req).then((resp) => {
          if (resp.ok) {
            const copy = resp.clone();
            caches.open(CACHE_NAME).then((c) => c.put(req, copy));
          }
          return resp;
        });
      })
    );
    return;
  }

  event.respondWith(
    fetch(req)
      .then((resp) => {
        if (resp.ok) {
          const copy = resp.clone();
          caches.open(CACHE_NAME).then((c) => c.put(req, copy));
        }
        return resp;
      })
      .catch(() => caches.match(req).then((cached) => cached || caches.match("/play/index.html")))
  );
});
