/*
 * Live refresh over GET /app/events.
 *
 * An event names what changed: "debts", "chores", or "members". Elements marked with
 * data-live="<name>" are fetched again and replaced one by one, so a form that
 * is being filled in, an open dialog, and one-time notices stay untouched.
 */
(function () {
    const KINDS = ["debts", "chores", "members"];
    const SETTLE_MS = 150;
    const RETRY_MS = 3000;
    const MAX_RETRY_MS = 60000;

    const stale = new Set();
    const requests = new Map();
    let timer = 0;
    let retryDelay = RETRY_MS;
    let interrupted = false;

    function checkedKeys(region) {
        return Array.from(region.querySelectorAll('input[type="checkbox"]:checked'))
            .map(function (input) {
                return input.name + "=" + input.value;
            });
    }

    function replaceRegion(current, fresh) {
        let checked = checkedKeys(current);
        fresh.querySelectorAll('input[type="checkbox"]').forEach(function (input) {
            if (checked.includes(input.name + "=" + input.value)) input.checked = true;
        });
        current.replaceWith(fresh);
        if (window.htmx) window.htmx.process(fresh);
    }

    function refreshFrom(source, ids) {
        // A late answer must not bring back what a newer one has already replaced.
        let previous = requests.get(source);
        if (previous) {
            previous.controller.abort();
            ids = Array.from(new Set(previous.ids.concat(ids)));
        }
        let request = {controller: new AbortController(), ids: ids};
        requests.set(source, request);

        fetch(source, {credentials: "same-origin", signal: request.controller.signal})
            .then(function (response) {
                return response.ok ? response.text() : "";
            })
            .then(function (html) {
                if (requests.get(source) !== request) return;
                requests.delete(source);
                let page = new DOMParser().parseFromString(html, "text/html");
                ids.forEach(function (id) {
                    let current = document.getElementById(id);
                    let fresh = page.getElementById(id);
                    if (current && fresh && !current.open) replaceRegion(current, fresh);
                });
            })
            .catch(function () {
                /* Replaced by a newer request, offline, or restarting: refreshed again after reconnecting. */
                if (requests.get(source) === request) requests.delete(source);
            });
    }

    function flush() {
        timer = 0;
        if (document.hidden) return;

        let sources = new Map();
        document.querySelectorAll("[data-live]").forEach(function (region) {
            if (!stale.has(region.dataset.live)) return;
            let source = region.dataset.liveSrc || location.pathname + location.search;
            sources.set(source, (sources.get(source) || []).concat(region.id));
        });
        stale.clear();
        sources.forEach(function (ids, source) {
            refreshFrom(source, ids);
        });
    }

    function markStale(kind) {
        stale.add(kind);
        if (!timer) timer = setTimeout(flush, SETTLE_MS);
    }

    function connect() {
        let events = new EventSource("/app/events");

        KINDS.forEach(function (kind) {
            events.addEventListener(kind, function () {
                markStale(kind);
            });
        });

        events.onopen = function () {
            retryDelay = RETRY_MS;
            // Events sent while the connection was down are lost.
            if (interrupted) KINDS.forEach(markStale);
            interrupted = false;
        };

        events.onerror = function () {
            interrupted = true;
            if (events.readyState !== EventSource.CLOSED) return;
            setTimeout(connect, retryDelay);
            retryDelay = Math.min(retryDelay * 2, MAX_RETRY_MS);
        };
    }

    document.addEventListener("visibilitychange", function () {
        if (!document.hidden && stale.size) flush();
    });

    if (window.EventSource && document.querySelector("[data-live]")) connect();
})();
