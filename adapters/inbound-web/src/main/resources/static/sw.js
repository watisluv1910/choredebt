/*
 * Service worker of the installed app: notifications and the page shown without a network.
 *
 * Pages hold private data, so they are never cached and always come from the
 * server. Raise the number in CACHE after changing a file listed in OFFLINE_FILES.
 */
const CACHE = "choredebt-offline-1";
const OFFLINE_PAGE = "/offline.html";
const OFFLINE_FILES = [
    OFFLINE_PAGE,
    "/css/app.css",
    "/css/fonts.css",
    "/fonts/inter-cyrillic-wght-normal.woff2",
    "/fonts/inter-latin-wght-normal.woff2",
    "/icons/icon-192.png",
];

self.addEventListener("install", function (event) {
    self.skipWaiting();
    event.waitUntil(caches.open(CACHE).then(function (cache) {
        return cache.addAll(OFFLINE_FILES);
    }));
});

self.addEventListener("activate", function (event) {
    event.waitUntil(
        caches.keys()
            .then(function (names) {
                return Promise.all(names.map(function (name) {
                    return name.startsWith("choredebt-") && name !== CACHE ? caches.delete(name) : null;
                }));
            })
            .then(function () {
                return self.clients.claim();
            }),
    );
});

self.addEventListener("fetch", function (event) {
    let request = event.request;
    if (request.method !== "GET") return;

    let saved = request.mode === "navigate" ? OFFLINE_PAGE : new URL(request.url).pathname;
    if (!OFFLINE_FILES.includes(saved)) return;
    event.respondWith(fetch(request).catch(function () {
        return caches.match(saved);
    }));
});

self.addEventListener("push", function (event) {
    let message = event.data.json();
    event.waitUntil(self.registration.showNotification(message.title, {
        body: message.body,
        tag: message.topic,
        renotify: true,
        lang: "ru",
        icon: "/icons/icon-192.png",
        badge: "/icons/badge-96.png",
        data: {page: message.page},
    }));
});

self.addEventListener("notificationclick", function (event) {
    let page = new URL(event.notification.data.page, self.location.origin).href;
    event.notification.close();
    event.waitUntil(
        self.clients.matchAll({type: "window"}).then(function (windows) {
            let open = windows.find(function (client) {
                return client.url === page;
            }) || windows[0];
            if (!open) return self.clients.openWindow(page);
            return open.focus().then(function (client) {
                return client.url === page ? client : client.navigate(page);
            });
        }),
    );
});
