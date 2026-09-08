(function () {
    const easing = "cubic-bezier(0.25, 0.1, 0.25, 1)";
    const reducedMotion = window.matchMedia("(prefers-reduced-motion: reduce)");

    function animationDuration(open, startHeight, endHeight) {
        let distance = Math.abs(endHeight - startHeight);
        let minimum = open ? 320 : 220;
        let maximum = open ? 520 : 360;
        return Math.min(maximum, Math.round(minimum + distance * 0.2));
    }

    function directSummary(details) {
        return Array.from(details.children).find(function (child) {
            return child instanceof HTMLElement && child.tagName === "SUMMARY";
        });
    }

    function setup(details) {
        if (details.dataset.detailsAnimated === "true") return;

        var summary = directSummary(details);
        if (!summary) return;

        details.dataset.detailsAnimated = "true";
        var animation = null;
        var targetOpen = details.open;

        function finish(open, currentAnimation) {
            if (animation !== currentAnimation) return;
            details.open = open;
            details.style.height = "";
            details.style.overflow = "";
            details.style.willChange = "";
            animation = null;
            targetOpen = open;
        }

        function animate(open) {
            var startHeight = details.getBoundingClientRect().height;
            if (animation) animation.cancel();

            details.style.height = "auto";
            if (open) {
                details.open = true;
            } else {
                details.open = false;
            }
            var endHeight = details.getBoundingClientRect().height;

            // Keep the content rendered while the closing height animation runs.
            details.open = true;
            details.style.height = startHeight + "px";
            details.style.overflow = "hidden";
            details.style.willChange = "height";

            var currentAnimation = details.animate(
                {
                    height: [startHeight + "px", endHeight + "px"],
                },
                {
                    duration: animationDuration(open, startHeight, endHeight),
                    easing: easing,
                },
            );
            animation = currentAnimation;
            currentAnimation.onfinish = function () {
                finish(open, currentAnimation);
            };
        }

        summary.addEventListener("click", function (event) {
            if (event.defaultPrevented || reducedMotion.matches || typeof details.animate !== "function") {
                return;
            }
            event.preventDefault();
            targetOpen = !targetOpen;
            animate(targetOpen);
        });

        details.addEventListener("toggle", function () {
            if (!animation) targetOpen = details.open;
        });
    }

    function initialize(root) {
        if (root instanceof HTMLDetailsElement) setup(root);
        if (!(root instanceof Element) && root !== document) return;
        root.querySelectorAll("details").forEach(setup);
    }

    if (document.readyState === "loading") {
        document.addEventListener("DOMContentLoaded", function () {
            initialize(document);
        });
    } else {
        initialize(document);
    }

    document.addEventListener("htmx:afterSwap", function (event) {
        initialize(event.target);
    });
})();
