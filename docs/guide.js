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
  const platforms = all("[data-os] button");
  function choosePlatform(value) {
    if (!platforms.some(b => b.value === value)) value = "unix";
    select(platforms, value);
    for (const panel of all("[data-platform]")) panel.hidden = panel.dataset.platform !== value;
  }
  choosePlatform(read("os") || (/Win/.test(navigator.platform) ? "windows" : "unix"));
  for (const button of platforms) {
    button.onclick = () => { choosePlatform(button.value); save("os", button.value); };
  }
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

  // Timing demo. Six source frames at two refresh rates, slowed for inspection.
  const rateButtons = all("[data-rates] button");
  const lanes = all(".tape");
  const run = $("#run");
  const step = $("#step");
  const format = number => number.toLocaleString(root.lang, {maximumFractionDigits: 3});
  let durations = [];
  let frame = 0;
  let playing = false;
  let timer = 0;
  const active = (lane, i) => Array.from(lane.children).forEach((cell, j) => cell.classList.toggle("active", j === i));
  function pause() {
    playing = false;
    cancelAnimationFrame(timer);
    run.querySelector("span").textContent = t("Play slowly", "Lire au ralenti");
    run.setAttribute("aria-pressed", "false");
    run.querySelector("path").setAttribute("d", "M6 3v18l15-9z");
  }
  function showRate(value) {
    pause();
    frame = 0;
    select(rateButtons, value);
    const fps = value === "23.976" ? 24000 / 1001 : Number(value);
    const multiplier = {"23.976": 5, "24": 1, "25": 2, "30": 2}[value];
    const mode = fps * multiplier;
    const counts = Array.from({length: 6}, (_, i) =>
      Math.round((i + 1) * 60 / fps) - Math.round(i * 60 / fps));
    $("#cycles").textContent = counts.join(" · ") + t(" refreshes", " cycles");
    $("#mode").textContent = format(mode) + " Hz";
    $("#equal").textContent = format(1000 / fps) + t(" ms per frame", " ms par image");
    $("#explain").textContent = value === "30"
      ? t("At 30 fps each frame already lasts exactly two refreshes at 60 Hz. No switch is needed.",
          "À 30 i/s, chaque image dure déjà deux cycles à 60 Hz. Aucune bascule n’est nécessaire.")
      : t("At 60 Hz, each frame lasts either 33.3 or 50 ms. At " + format(mode) + " Hz every frame lasts " + format(1000 / fps) + " ms.",
          "À 60 Hz, chaque image dure 33,3 ou 50 ms. À " + format(mode) + " Hz, toutes les images durent " + format(1000 / fps) + " ms.");
    durations = [counts.map(n => n / 60), counts.map(() => 1 / fps)];
    lanes.forEach((lane, i) => {
      lane.replaceChildren();
      durations[i].forEach((seconds, index) => {
        const block = document.createElement("span");
        block.textContent = index + 1;
        block.style.flex = seconds * 1000 + " 1 0";
        block.title = format(seconds * 1000) + " ms";
        lane.append(block);
      });
      active(lane, 0);
    });
  }
  run.onclick = () => {
    if (playing) { pause(); return; }
    run.querySelector("span").textContent = t("Pause", "Pause");
    run.querySelector("path").setAttribute("d", "M7 4v16M17 4v16");
    playing = true;
    run.setAttribute("aria-pressed", "true");
    const start = performance.now();
    function draw(now) {
      if (!playing) return;
      const elapsed = Math.max(0, now - start) / 16000;
      for (let lane = 0; lane < lanes.length; lane++) {
        const row = durations[lane];
        let time = elapsed % row.reduce((sum, d) => sum + d, 0);
        let index = 0;
        while (index < row.length - 1 && time >= row[index]) time -= row[index++];
        active(lanes[lane], index);
        if (lane === 1) frame = index;
      }
      timer = requestAnimationFrame(draw);
    }
    timer = requestAnimationFrame(draw);
  };
  step.onclick = () => {
    pause();
    frame = (frame + 1) % 6;
    lanes.forEach(lane => active(lane, frame));
  };
  for (const b of rateButtons) b.onclick = () => showRate(b.value);
  document.addEventListener("visibilitychange", () => { if (document.hidden) pause(); });
  showRate("24");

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
    const page = pages.find(a => a.id === id) || pages[0];
    pause();
    reset();
    for (const item of pages) item.hidden = item !== page;
    for (const link of [...links, ...all("#modes a")]) {
      const selected = link.closest("#modes") ? (page.id === "demo" ? "demo" : "start") : page.id;
      if (link.hash === "#" + selected) link.setAttribute("aria-current", "page");
      else link.removeAttribute("aria-current");
    }
    locale.hash = "#" + page.id;
    document.title = page.dataset.title + " · Raccord";
    page.focus({preventScroll: true});
    window.scrollTo(0, 0);
  }
  window.addEventListener("hashchange", route);
  route();
  root.dataset.ready = "";
})();
