(function () {
  var root = document.documentElement;
  var button = document.getElementById("theme-toggle");
  var icon = document.getElementById("theme-icon");
  var themeColor = document.getElementById("theme-color");
  if (!button || !icon) return;

  var systemTheme = window.matchMedia("(prefers-color-scheme: dark)");
  var themes = ["light", "pink", "dark"];
  var themeNames = { light: "светлая", pink: "розовая", dark: "тёмная" };
  var themeTargets = { light: "светлую", pink: "розовую", dark: "тёмную" };
  var themeIcons = { light: "☀", pink: "🌸", dark: "☾" };
  var themeColors = { light: "#f8f7fb", pink: "#fff4f8", dark: "#121019" };

  function currentTheme() {
    return root.dataset.theme || (systemTheme.matches ? "dark" : "light");
  }

  function renderTheme() {
    var theme = currentTheme();
    var next = themes[(themes.indexOf(theme) + 1) % themes.length];
    button.setAttribute(
      "aria-label",
      "Тема: " + themeNames[theme] + ". Переключить на " + themeTargets[next],
    );
    button.title = "Переключить на " + themeTargets[next] + " тему";
    icon.textContent = themeIcons[theme];
    if (themeColor) themeColor.content = themeColors[theme];
  }

  button.addEventListener("click", function () {
    var theme = currentTheme();
    root.dataset.theme = themes[(themes.indexOf(theme) + 1) % themes.length];
    try {
      localStorage.setItem("choredebt-theme", root.dataset.theme);
    } catch (_) {}
    renderTheme();
  });

  systemTheme.addEventListener("change", function () {
    if (!root.dataset.theme) renderTheme();
  });

  button.hidden = false;
  renderTheme();
})();
