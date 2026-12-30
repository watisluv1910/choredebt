(function () {
    document.addEventListener("change", function (event) {
        let input = event.target;
        if (!(input instanceof HTMLInputElement) || input.name !== "type") return;

        let form = input.closest("[data-personal-form]");
        if (form) form.elements.category.setAttribute("list", "categories-" + input.value);
    });

    document.addEventListener("submit", function (event) {
        let question = event.target.dataset.confirm;
        if (question && !window.confirm(question)) event.preventDefault();
    });
})();
