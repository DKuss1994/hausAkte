// hausAkte Service Worker – bewusst minimal.
// Zwischengespeichert werden NUR Design, Skripte und Symbole. Seiten, Dokumente, Vorschaubilder und
// Suchergebnisse gehen immer direkt an den Server und bleiben nie auf dem Handy liegen.
const SPEICHER = 'hausakte-statisch-v1';
const STATISCH = ['/css/', '/js/', '/icons/'];

self.addEventListener('install', () => self.skipWaiting());

self.addEventListener('activate', (e) => {
    e.waitUntil(caches.keys()
        .then((namen) => Promise.all(namen.filter((n) => n !== SPEICHER).map((n) => caches.delete(n))))
        .then(() => self.clients.claim()));
});

self.addEventListener('fetch', (e) => {
    const url = new URL(e.request.url);
    if (e.request.method !== 'GET' || url.origin !== self.location.origin
        || !STATISCH.some((p) => url.pathname.startsWith(p))) {
        return; // nicht abfangen: normaler Weg zum Server
    }
    // Erst aus dem Speicher (schnell), im Hintergrund auffrischen
    e.respondWith(caches.open(SPEICHER).then(async (speicher) => {
        const vorhanden = await speicher.match(e.request);
        const frisch = fetch(e.request).then((antwort) => {
            if (antwort.ok) speicher.put(e.request, antwort.clone());
            return antwort;
        }).catch(() => vorhanden);
        return vorhanden || frisch;
    }));
});
