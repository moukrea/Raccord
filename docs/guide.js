/* The guide uses local files only. No analytics, remote images or device discovery. */
(() => {
  "use strict";
  const root = document.documentElement;
  const $ = sel => document.querySelector(sel);
  const all = sel => Array.from(document.querySelectorAll(sel));
  const fr = root.lang === "fr";
  const t = (en, french) => fr ? french : en;
  const save = (key, value) => {
    try { localStorage.setItem("raccord-" + key, value); } catch { /* Private or file browsing. */ }
  };
  const read = key => {
    try { return localStorage.getItem("raccord-" + key); } catch { return null; }
  };
  const dark = matchMedia("(prefers-color-scheme: dark)");
  const narrow = matchMedia("(max-width: 900px)");
  const theme = $("#theme");
  theme.value = root.dataset.theme || "system";
  function applyTheme() {
    const current = theme.value === "system" ? (dark.matches ? "dark" : "light") : theme.value;
    root.dataset.theme = current;
    for (const img of all("[data-shot]")) {
      img.src = "../screenshots/" + img.dataset.shot + "-" + current + "-" + root.lang + ".png";
    }
  }
  theme.onchange = () => { save("theme", theme.value); applyTheme(); };
  dark.addEventListener("change", applyTheme);
  applyTheme();
  const viewer = $("#viewer");
  for (const button of all(".zoom")) {
    button.onclick = () => {
      const screenshot = button.querySelector("img");
      const image = viewer.querySelector("img");
      image.alt = screenshot.alt;
      image.src = screenshot.src;
      if (viewer.showModal) viewer.showModal();
      else location.assign(image.src);
    };
  }
  viewer.onclick = event => { if (event.target === viewer) viewer.close(); };

  function select(buttons, value) {
    for (const b of buttons) b.setAttribute("aria-pressed", String(b.value === value));
  }
  // Everything, including the example addresses, stays on this page.
  const platforms = all("[data-os] button");
  const routes = all("[data-channel] button");
  const stages = all("[data-stage]");
  const progress = all(".stage-links button");
  const walk = $("#walkthrough");
  let stage = 0;
  let expanded = false;
  function showOption(buttons, selector, property, key, initial) {
    function choose(value) {
      if (!buttons.some(b => b.value === value)) value = initial;
      select(buttons, value);
      for (const panel of all(selector)) panel.hidden = panel.dataset[property] !== value;
    }
    choose(read(key));
    for (const b of buttons) b.onclick = () => { choose(b.value); save(key, b.value); };
  }
  showOption(platforms, "[data-platform]", "platform", "os",
    /Mac/.test(navigator.platform) ? "mac" : /Linux/.test(navigator.platform) && !/Android/.test(navigator.userAgent) ? "linux" : "windows");
  showOption(routes, "[data-route]", "route", "connection", "network");
  function displayStep(number, focus = true) {
    stage = Math.max(0, Math.min(number, stages.length - 1));
    stages.forEach((s, i) => s.hidden = !expanded && i !== stage);
    progress.forEach((b, i) => {
      if (i === stage) b.setAttribute("aria-current", "step");
      else b.removeAttribute("aria-current");
    });
    $("#expand").textContent = expanded ? t("One step", "Par étape") : t("All steps", "Tout voir");
    $("#expand").setAttribute("aria-pressed", String(expanded));
    $(".stage-nav").hidden = expanded;
    $("#previous").hidden = !stage;
    $("#advance").hidden = stage === stages.length - 1;
    if (focus) {
      stages[stage].querySelector("h2").focus({preventScroll: true});
      walk.scrollIntoView({block: "start"});
    }
  }
  $(".steps-bar").hidden = false;
  progress.forEach((button, i) => button.onclick = () => { expanded = false; displayStep(i); });
  $("#advance").onclick = () => displayStep(stage + 1);
  $("#previous").onclick = () => displayStep(stage - 1);
  $("#expand").onclick = () => { expanded = !expanded; displayStep(stage); };
  displayStep(0, false);
  for (const button of all("[data-copy]")) {
    button.onclick = async () => {
      const code = button.parentNode.querySelector("code");
      const label = button.querySelector("span");
      label.setAttribute("aria-live", "polite");
      try {
        await navigator.clipboard.writeText(code.textContent);
        label.textContent = t("Copied", "Copié");
      } catch {
        const range = document.createRange();
        range.selectNodeContents(code);
        const selection = window.getSelection();
        selection.removeAllRanges();
        selection.addRange(range);
        label.textContent = t("Selected · copy manually", "Sélectionné · copie le texte");
      }
      clearTimeout(button.reset);
      button.reset = setTimeout(() => { label.textContent = t("Copy", "Copier"); }, 2800);
    };
  }

  const demo = createRaccordDemo({$, all, t, select, language: root.lang});

  const menu = $("#menu");
  const chapters = $("#chapters");
  const search = $("#find");
  const fold = text => text.normalize("NFD").replace(/[\u0300-\u036f]/g, "").toLowerCase();
  const pages = all("article");
  const links = all(".navGroup a");
  const index = pages.map(page => fold(page.textContent + " " + page.id));
  const showMenu = open => {
    chapters.classList.toggle("open", open);
    menu.setAttribute("aria-expanded", String(open));
  };
  function filter() {
    const query = fold(search.value.trim());
    links.forEach((link, i) => link.hidden = !index[i].includes(query));
    for (const group of all(".navGroup")) group.hidden = !group.querySelector("a:not([hidden])");
    $("#none").hidden = links.some(link => !link.hidden);
  }
  const reset = () => { search.value = ""; filter(); showMenu(false); };
  menu.onclick = () => {
    const opening = !chapters.classList.contains("open");
    showMenu(opening);
    if (opening) search.focus();
  };
  search.oninput = filter;
  search.onkeydown = event => {
    if (event.key === "Enter") links.find(link => !link.hidden)?.click();
  };
  narrow.addEventListener("change", () => showMenu(false));
  document.addEventListener("click", event => {
    if (!menu.contains(event.target) && !chapters.contains(event.target)) showMenu(false);
    if (event.target.closest('a[href^="#"]')) reset();
  });
  document.addEventListener("keydown", event => {
    if (viewer.open || event.metaKey || event.ctrlKey || event.altKey) return;
    if (event.key === "/" && event.target !== search) {
      event.preventDefault();
      if (narrow.matches) showMenu(true);
      search.focus();
    } else if (event.key === "Escape") {
      reset();
      if (narrow.matches) menu.focus(); else search.blur();
    }
  });
  const locale = $("#locale");
  locale.onclick = () => save("language", locale.lang);
  function route() {
    const id = location.hash.slice(1);
    const scene = /^demo-(judder|micro|pacing|control)$/.exec(id);
    const page = pages.find(a => a.id === (scene ? "demo" : id)) || pages[0];
    demo.pause();
    reset();
    for (const item of pages) item.hidden = item !== page;
    for (const link of [...links, ...all("#modes a")]) {
      const selected = link.closest("#modes") ? (page.id === "demo" ? "demo" : "start") : page.id;
      if (link.hash === "#" + selected) link.setAttribute("aria-current", "page");
      else link.removeAttribute("aria-current");
    }
    locale.hash = "#" + (scene ? id : page.id);
    if (page.id === "demo") demo.show(scene?.[1] || "judder");
    document.title = page.dataset.title + " · Raccord";
    page.focus({preventScroll: true});
    window.scrollTo(0, 0);
  }
  window.addEventListener("hashchange", route);
  route();
  root.dataset.ready = "";
})();
