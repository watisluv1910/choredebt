(function () {
    function isMinus(ch) {
        return ch === "-" || ch === "−" || ch === "–";
    }

    function clampDigits(digits) {
        if (digits.length < 2) return digits;
        if (parseInt(digits.slice(0, 2), 10) <= 12) return digits;
        return digits.charAt(0) + digits.slice(2);
    }

    function stateOf(value) {
        var text = String(value || "");
        var sign = "+";
        for (var i = 0; i < text.length; i++) {
            if (isMinus(text.charAt(i))) {
                sign = "-";
                break;
            }
            if (text.charAt(i) === "+") sign = "+";
        }
        return {sign: sign, digits: clampDigits(text.replace(/\D/g, "").slice(0, 4))};
    }

    function format(state, keepSign) {
        if (!state.digits && !keepSign && state.sign === "+") return "";
        var out = "GMT" + state.sign;
        for (var i = 0; i < state.digits.length; i++) {
            if (i === 2) out += ":";
            out += state.digits[i];
        }
        return out;
    }

    function ghostOf(input) {
        var shell = input.closest(".datetime-shell");
        return shell ? shell.querySelector(".datetime-ghost") : null;
    }

    function updateGhost(input) {
        var ghost = ghostOf(input);
        if (!ghost) return;

        var filled = input.value;
        var rest = ("GMT" + stateOf(filled).sign + "00:00").slice(filled.length);
        ghost.replaceChildren();

        if (filled) {
            var filledEl = document.createElement("span");
            filledEl.className = "datetime-ghost-filled";
            filledEl.textContent = filled;
            ghost.appendChild(filledEl);
        }
        if (rest) {
            var restEl = document.createElement("span");
            restEl.className = "datetime-ghost-rest";
            restEl.textContent = rest;
            ghost.appendChild(restEl);
        }
    }

    function syncField(input, keepSign) {
        var next = format(stateOf(input.value), keepSign);
        if (input.value !== next) input.value = next;
        updateGhost(input);
    }

    function syncAll(root) {
        var scope = root.querySelectorAll ? root : document;
        scope.querySelectorAll(".timezone-offset").forEach(function (input) {
            syncField(input, true);
        });
    }

    document.addEventListener("beforeinput", function (event) {
        var el = event.target;
        if (!(el instanceof HTMLInputElement) || !el.classList.contains("timezone-offset")) return;
        if (event.inputType && event.inputType.indexOf("delete") === 0) return;
        var data = event.data == null ? "" : String(event.data);
        if (!data) return;
        for (var i = 0; i < data.length; i++) {
            var ch = data.charAt(i);
            if (!/\d/.test(ch) && ch !== "+" && !isMinus(ch)) {
                event.preventDefault();
                return;
            }
        }
    });

    document.addEventListener("input", function (event) {
        var el = event.target;
        if (!(el instanceof HTMLInputElement) || !el.classList.contains("timezone-offset")) return;
        var keepSign = /[+\-−–]/.test(el.value);
        syncField(el, keepSign);
    });

    document.addEventListener("keydown", function (event) {
        var el = event.target;
        if (!(el instanceof HTMLInputElement) || !el.classList.contains("timezone-offset")) return;
        if (event.ctrlKey || event.metaKey || event.altKey) return;

        if (event.key === "+" || isMinus(event.key)) {
            event.preventDefault();
            var state = stateOf(el.value);
            state.sign = isMinus(event.key) ? "-" : "+";
            el.value = format(state, true);
            updateGhost(el);
            return;
        }

        if (event.key.length === 1 && !/\d/.test(event.key)) event.preventDefault();
    });

    function shareInvitation(button) {
        var input = document.querySelector("[data-invite-url]");
        if (!input) return;

        if (navigator.share) {
            navigator.share({title: "ChoreDebt", text: "Присоединяйся к нашему дому", url: input.value})
                .catch(function () {
                    /* The person closed the share sheet. */
                });
            return;
        }

        input.select();
        navigator.clipboard.writeText(input.value).then(function () {
            var label = button.textContent;
            button.textContent = "Ссылка скопирована";
            setTimeout(function () {
                button.textContent = label;
            }, 2000);
        });
    }

    document.addEventListener("click", function (event) {
        var share = event.target.closest("[data-invite-share]");
        if (share) shareInvitation(share);
    });

    if (document.readyState === "loading") {
        document.addEventListener("DOMContentLoaded", function () {
            syncAll(document);
        });
    } else {
        syncAll(document);
    }
})();
