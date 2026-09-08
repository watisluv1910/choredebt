(function () {
    const MASK = "дд.ММ.гггг ЧЧ:мм";

    function digitsOf(value) {
        return String(value || "").replace(/\D/g, "").slice(0, 12);
    }

    function formatDigits(digits) {
        var out = "";
        for (var i = 0; i < digits.length; i++) {
            if (i === 2 || i === 4) out += ".";
            if (i === 8) out += " ";
            if (i === 10) out += ":";
            out += digits[i];
        }
        return out;
    }

    function toDatetimeLocal(digits) {
        if (digits.length < 12) return "";

        return (
            digits.slice(4, 8) +
            "-" +
            digits.slice(2, 4) +
            "-" +
            digits.slice(0, 2) +
            "T" +
            digits.slice(8, 10) +
            ":" +
            digits.slice(10, 12)
        );
    }

    function fromDatetimeLocal(value) {
        const match = String(value || "").match(/^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})/);
        if (!match) return "";

        return formatDigits(match[3] + match[2] + match[1] + match[4] + match[5]);
    }

    function calendarOf(textInput) {
        const field = textInput.closest(".datetime-field");
        return field ? field.querySelector(".history-datetime-cal") : null;
    }

    function ghostOf(textInput) {
        const shell = textInput.closest(".datetime-shell");
        return shell ? shell.querySelector(".datetime-ghost") : null;
    }

    function updateGhost(textInput) {
        let ghost = ghostOf(textInput);
        if (!ghost) return;

        let filled = textInput.value;
        let rest = MASK.slice(filled.length);

        ghost.replaceChildren();

        if (filled) {
            let filledEl = document.createElement("span");
            filledEl.className = "datetime-ghost-filled";
            filledEl.textContent = filled;
            ghost.appendChild(filledEl);
        }
        if (rest) {
            let restEl = document.createElement("span");
            restEl.className = "datetime-ghost-rest";
            restEl.textContent = rest;
            ghost.appendChild(restEl);
        }
    }

    function syncCalendar(textInput) {
        let cal = calendarOf(textInput);
        if (!cal) return;

        cal.value = toDatetimeLocal(digitsOf(textInput.value));
    }

    function syncField(textInput) {
        updateGhost(textInput);
        syncCalendar(textInput);
    }

    function syncAll(root) {
        (root.querySelectorAll ? root : document)
            .querySelectorAll(".history-datetime")
            .forEach(syncField);
    }

    function applyCalendarValue(cal) {
        let text = cal.closest(".datetime-field") &&
            cal.closest(".datetime-field").querySelector(".history-datetime");
        if (!text) return;

        let next = fromDatetimeLocal(cal.value);
        if (!next) return;

        text.value = next;
        syncField(text);
    }

    function openCalendar(field) {
        let text = field.querySelector(".history-datetime");
        let cal = field.querySelector(".history-datetime-cal");

        if (text) syncCalendar(text);
        if (!cal) return;

        try {
            if (typeof cal.showPicker === "function") {
                cal.showPicker();
                return;
            }
        } catch (_) {
            /* showPicker throws if the element is treated as hidden; fall back. */
        }

        cal.focus({preventScroll: true});
        cal.click();
    }

    document.addEventListener("input", function (e) {
        let el = e.target;

        if (!(el instanceof HTMLInputElement)) return;

        if (el.classList.contains("history-datetime")) {
            let formatted = formatDigits(digitsOf(el.value));
            if (el.value !== formatted) el.value = formatted;
            syncField(el);
            return;
        }

        if (el.classList.contains("history-datetime-cal")) applyCalendarValue(el);
    });

    document.addEventListener("change", function (e) {
        let el = e.target;
        if (el instanceof HTMLInputElement && el.classList.contains("history-datetime-cal")) {
            applyCalendarValue(el);
        }
    });

    document.addEventListener("keydown", function (e) {
        let el = e.target;

        if (!(el instanceof HTMLInputElement) || !el.classList.contains("history-datetime")) return;
        if (e.ctrlKey || e.metaKey || e.altKey) return;

        if (e.key.length === 1 && !/\d/.test(e.key)) e.preventDefault();
    });

    document.addEventListener("click", function (e) {
        const calendarBtn = e.target.closest(".datetime-calendar-btn");
        if (calendarBtn) {
            e.preventDefault();
            let field = calendarBtn.closest(".datetime-field");
            if (field) openCalendar(field);
            return;
        }

        let open = e.target.closest("[data-history-cancel-open]");
        if (open) {
            let dialog = document.getElementById("history-cancel-dialog");
            if (dialog && typeof dialog.showModal === "function") dialog.showModal();
            return;
        }

        if (e.target.closest("[data-history-cancel-close]")) {
            let current = e.target.closest("dialog");
            if (current) current.close();
        }
    });

    function syncHistoryRoot() {
        syncAll(document.getElementById("history-root") || document);
    }

    document.body.addEventListener("htmx:afterSwap", syncHistoryRoot);
    document.body.addEventListener("htmx:afterSettle", syncHistoryRoot);

    if (document.readyState === "loading") {
        document.addEventListener("DOMContentLoaded", function () {
            syncAll(document);
        });
    } else {
        syncAll(document);
    }
})();
