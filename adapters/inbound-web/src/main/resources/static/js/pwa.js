/*
 * Installed app and notifications.
 *
 * Every page registers the service worker. The profile page has the controls:
 * [data-install] puts the app on the home screen, [data-push] turns
 * notifications on for this browser.
 */
(function () {
    const LOGOUT_WAIT_MS = 2000;

    let pushKey = metaContent("push-key");
    let installPrompt = null;
    let worker = registerWorker();

    function metaContent(name) {
        let meta = document.querySelector("meta[name=" + name + "]");
        return meta ? meta.content : "";
    }

    function setText(selector, text) {
        let element = document.querySelector(selector);
        if (element) element.textContent = text;
    }

    function isInstalled() {
        return navigator.standalone === true || window.matchMedia("(display-mode: standalone)").matches;
    }

    function registerWorker() {
        if (!("serviceWorker" in navigator)) return Promise.reject(new Error("no service worker"));
        return navigator.serviceWorker.register("/sw.js").then(function () {
            return navigator.serviceWorker.ready;
        });
    }

    /** Only browsers on iPhone and iPad have this property. */
    function isApplePhone() {
        return "standalone" in navigator;
    }

    /* Installation */

    function renderInstall() {
        let button = document.querySelector("[data-install]");
        if (!button) return;

        button.hidden = !installPrompt;
        if (isInstalled()) setText("[data-install-status]", "Приложение установлено");
        else if (installPrompt) setText("[data-install-status]", "Появится рядом с другими приложениями");
        else if (isApplePhone()) setText("[data-install-status]", "Нажмите «Поделиться», затем «На экран „Домой“»");
    }

    window.addEventListener("beforeinstallprompt", function (event) {
        if (!document.querySelector("[data-install]")) return;
        event.preventDefault();
        installPrompt = event;
        renderInstall();
    });

    window.addEventListener("appinstalled", function () {
        installPrompt = null;
        renderInstall();
        setText("[data-install-status]", "Приложение установлено");
    });

    /* Notifications */

    function post(path, fields) {
        return fetch(path, {
            method: "POST",
            headers: {"X-XSRF-TOKEN": metaContent("csrf-token")},
            body: new URLSearchParams(fields),
        }).then(function (response) {
            // An expired session redirects to the login page.
            if (!response.ok || response.redirected) throw new Error("HTTP " + response.status);
        });
    }

    function save(subscription, confirm) {
        let keys = subscription.toJSON().keys;
        return post("/app/push/subscribe", {
            endpoint: subscription.endpoint,
            p256dh: keys.p256dh,
            auth: keys.auth,
            confirm: confirm,
        });
    }

    function hasServerKey(subscription) {
        let bytes = new Uint8Array(subscription.options.applicationServerKey || []);
        let text = btoa(String.fromCharCode.apply(null, bytes));
        return text.replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "") === pushKey.replace(/=+$/, "");
    }

    /** Subscription of this browser; without permission there cannot be one. */
    function currentSubscription() {
        return worker.then(function (registration) {
            if (!registration.pushManager || !("Notification" in window)) throw new Error("not supported");
            return Notification.permission === "granted" ? registration.pushManager.getSubscription() : null;
        });
    }

    /** Subscribe with the current server key; a subscription made for another key is replaced. */
    function subscribe() {
        return worker.then(function (registration) {
            return registration.pushManager.getSubscription()
                .then(function (subscription) {
                    return subscription && !hasServerKey(subscription) ? subscription.unsubscribe() : true;
                })
                .then(function () {
                    return registration.pushManager.subscribe({
                        userVisibleOnly: true,
                        applicationServerKey: pushKey,
                    });
                });
        });
    }

    function turnOn() {
        return Notification.requestPermission().then(function (permission) {
            if (permission !== "granted") return null;
            return subscribe().then(function (subscription) {
                return save(subscription, true).catch(function (error) {
                    return subscription.unsubscribe().then(function () {
                        throw error;
                    });
                });
            });
        });
    }

    function turnOff() {
        return currentSubscription().then(function (subscription) {
            if (!subscription) return null;
            return Promise.all([
                subscription.unsubscribe(),
                post("/app/push/unsubscribe", {endpoint: subscription.endpoint}),
            ]);
        });
    }

    /**
     * Send the subscription again when the app is opened or somebody signs in.
     *
     * Browsers replace subscriptions from time to time, the server may have a
     * new key, and this browser may now belong to another person.
     */
    function repeatSubscription() {
        if (!pushKey || document.referrer.startsWith(location.origin + "/app/")) return null;
        return currentSubscription().then(function (subscription) {
            if (!subscription) return null;
            return subscribe().then(function (current) {
                return save(current, false);
            });
        });
    }

    function renderPush(problem) {
        let button = document.querySelector("[data-push]");
        if (!button) return;

        currentSubscription().then(function (subscription) {
            let active = Boolean(subscription);
            let text = active ? "Приходят на это устройство" : "Новые долги, дела и напоминания на этом устройстве";
            if (Notification.permission === "denied") text = "Запрещены в настройках браузера для этого сайта";
            setText("[data-push-status]", problem || text);
            setText("[data-push-label]", active ? "Включены" : "Выключены");
            button.classList.toggle("is-active", active);
            button.setAttribute("aria-checked", String(active));
            button.disabled = Notification.permission === "denied";
        }).catch(function () {
            setText("[data-push-status]", isApplePhone() && !isInstalled()
                ? "Заработают после установки на экран «Домой»"
                : "Этот браузер не показывает уведомления");
        });
    }

    function switchPush(button) {
        let active = button.getAttribute("aria-checked") === "true";
        button.disabled = true;
        (active ? turnOff() : turnOn())
            .then(function () {
                renderPush();
            })
            .catch(function () {
                renderPush(active ? "" : "Не получилось включить. Попробуйте позже");
            });
    }

    document.addEventListener("click", function (event) {
        if (event.target.closest("[data-install]") && installPrompt) {
            installPrompt.prompt();
            installPrompt = null;
            renderInstall();
        }
        let push = event.target.closest("[data-push]");
        if (push) switchPush(push);
    });

    document.addEventListener("submit", function (event) {
        let form = event.target;
        if (!form.matches(".logout-form")) return;

        // The next person at this browser must not see somebody else's notifications.
        event.preventDefault();
        let pause = new Promise(function (resolve) {
            setTimeout(resolve, LOGOUT_WAIT_MS);
        });
        Promise.race([turnOff(), pause])
            .catch(function () {
                /* The browser has dropped the subscription; the server learns it from the push service. */
            })
            .then(function () {
                form.submit();
            });
    });

    renderInstall();
    worker
        .then(repeatSubscription)
        .catch(function () {
            /* Private window, blocked storage, or no network: the pages work without notifications. */
        })
        .then(function () {
            renderPush();
        });
})();
