(function () {
  function updateWeekdaySummary(picker) {
    var selected = Array.from(picker.querySelectorAll('input[name="weekdays"]:checked'))
      .map(function (input) {
        return input.parentElement.textContent.trim();
      });
    var summary = picker.querySelector("[data-weekday-summary]");
    if (summary) summary.textContent = selected.length ? selected.join(", ") : "Выберите дни";
  }

  function syncForm(form) {
    var kind = form.querySelector("[data-chore-kind]");
    if (!kind) return;
    form.querySelectorAll("[data-schedule-field]").forEach(function (field) {
      field.hidden = field.dataset.scheduleField !== kind.value;
    });
    form.querySelectorAll("[data-weekday-picker]").forEach(updateWeekdaySummary);
  }

  function syncAll() {
    document.querySelectorAll("form").forEach(syncForm);
  }

  document.addEventListener("change", function (event) {
    var target = event.target;
    if (!(target instanceof HTMLInputElement) && !(target instanceof HTMLSelectElement)) return;
    var form = target.closest("form");
    if (!form) return;
    if (target.matches("[data-chore-kind]")) syncForm(form);
    if (target.matches('input[name="weekdays"]')) {
      var picker = target.closest("[data-weekday-picker]");
      if (picker) updateWeekdaySummary(picker);
    }
  });

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", syncAll);
  } else {
    syncAll();
  }
})();
