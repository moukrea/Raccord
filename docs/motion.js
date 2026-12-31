"use strict";
/* A short original tracking shot. All comparisons use the same integer time base.
   A source frame is eligible at its presentation time, then held until the next display refresh. */
function createRaccordDemo({$, all, t, select, language}) {
  const second = 120000; // divisible by 60, 50, 30, 25, 24 and 24000
  const scenarios = {
    judder: {period: 5000, vsync: 2000, hz: "24", length: 40000, show: 5400,
      text: t("24 fps at 60 Hz. Watch the windows hesitate every other frame. The top row alternates 50 and 33.3 ms. The bottom row holds each frame for 41.7 ms.",
              "Film à 24 i/s sur 60 Hz. En haut, les fenêtres hésitent une image sur deux, pendant 50 puis 33,3 ms. En bas, chaque image dure 41,7 ms.")},
    micro: {period: 5005, vsync: 5000, hz: "23.976", length: 45000, start: 996 * 5000, show: 32500,
      text: t("23.976 fps at exactly 24 Hz. Follow the highlighted frame. It stays for a second refresh on top, 83.3 ms in all. This brief hold recurs about every 41.7 seconds if playback follows the original clock.",
              "Film à 23,976 i/s sur 24 Hz pile. En haut, l’image marquée reste un cycle de plus, soit 83,3 ms au total. Cet accroc peut revenir toutes les 41,7 secondes si le lecteur garde la vitesse d’origine.")},
    pacing: {period: 4800, vsync: 2000, hz: "50", length: 48000, show: 5350,
      text: t("25 fps at 60 Hz. Count the refreshes per frame above, 3 · 2 · 3 · 2 · 2. That last pair breaks the rhythm. At 50 Hz every frame gets two refreshes, exactly 40 ms.",
              "Vidéo à 25 i/s sur 60 Hz. En haut, compte les balayages par image, 3 · 2 · 3 · 2 · 2. Les deux pas courts consécutifs cassent le rythme. À 50 Hz, chaque image dure deux balayages, soit 40 ms.")},
    control: {period: 4000, vsync: 2000, hz: "60", length: 32000, show: 4500,
      text: t("30 fps already fits 60 Hz. The windows stay together, even when you step through the scene. Each frame lasts two refreshes, 33.3 ms. Raccord can leave this mode alone.",
              "Le 30 i/s convient déjà à 60 Hz. Les fenêtres restent alignées, même pas à pas. Chaque image dure deux balayages, soit 33,3 ms. Raccord peut garder ce mode.")}
  };
  const tracks = all(".track").map(el => ({
    el, canvas: el.querySelector("canvas"), strip: el.querySelector(".tape"),
    label: el.querySelector("[data-reading]"), hz: el.querySelector("[data-hz]")
  }));
  const run = $("#run");
  const slider = $("#scrub");
  const number = (n, digits = 1) => n.toLocaleString(language, {maximumFractionDigits: digits});
  const ms = ticks => number(1000 * ticks / second) + " ms";
  let scenario, key, time, cycle, stops, speed = 0.125, tick = 0, playing = false, previous;
  const film = new Map();

  // Layered vector scenery. The camera moves much more slowly than the train.
  function panorama(ctx, frame) {
    const w = 1100, h = 162;
    const rect = (x, y, a, b, color) => { ctx.fillStyle = color; ctx.fillRect(x, y, a, b); };
    const disc = (x, y, r, color) => {
      ctx.fillStyle = color; ctx.beginPath(); ctx.arc(x, y, r, 0, Math.PI * 2); ctx.fill();
    };
    const polygon = (points, color) => {
      ctx.fillStyle = color; ctx.beginPath();
      for (const [x,y] of points) ctx.lineTo(x, y);
      ctx.closePath(); ctx.fill();
    };
    const gradient = (from, to, top, bottom) => {
      const g = ctx.createLinearGradient(0, top, 0, bottom);
      g.addColorStop(0, from); g.addColorStop(1, to); return g;
    };
    const wrap = (n, p) => (n % p + p) % p;
    const distance = frame * 540 * scenario.period / second;
    rect(0, 0, w, h, gradient("#38527d", "#ffa989", 0, 90));
    const xSun = 792;
    disc(xSun, 56, 32, "#ffe4b2");
    for (let i=0; i<30; i++) {
      const x = wrap(76 * i + 137 - distance * .017, w + 110) - 65;
      const y = 8 + ((i * 197) % 46);
      rect(x, y, 15 + i * 7 % 66, i % 3 + 1, "#ffc4af60");
    }
    for (let i=0; i<3; i++) {
      const x = wrap(-distance * .034, 620) - 620 + i*620;
      const ridge = [[-1,86],[100,39],[146,62],[207,29],[229,41],[260,35],[356,75],[483,47],[621,86],[621,100],[-1,100]];
      polygon(ridge.map(([a,b]) => [a+x,b]), "#535076");
      polygon([[x+167,51],[x+207,29],[x+229,41],[x+260,35],[x+289,47],[x+259,42],[x+237,49],[x+205,39]], "#d8989b");
    }
    rect(0, 89, w, h, gradient("#50758b", "#192d47", 89, h));
    for (let i=0; i<55; i++) {
      rect(wrap(i*197-distance*.08,w+54)-36, 90 + (i*19 % 65), 14+i%40, 2, "#7ca2b455");
    }
    for (let i=0; i<37; i++) {
      const x = wrap(35*i-distance*.112,1295)-50;
      const top = 88-(i*7%25);
      rect(x,top,36,93-top,"#293854");
      for (let j=0; j<5; j++) if ((i+j)%3) rect(x+3+6*j,top+5,3,3,"#fbd699");
      if (i%4 === 1) rect(x+18,top-12,2,12,"#293854");
    }
    // A repeating steel viaduct over the bay.
    for (let i=0; i<10; i++) {
      const x = i*156 - wrap(distance*.24,156);
      rect(x,133,11,29,"#122137");
      polygon([[x,138],[x+34,138],[x,155]],"#122137");
      polygon([[x,138],[x,155],[x-33,138]],"#122137");
    }
    rect(0,131,w,8,"#101a2d");
    rect(0,132,w,2,"#517187");
    // Discrete positions come from the source frames. Never interpolate between them.
    for (let i=-1; i<=3; i++) {
      const x = i*456+wrap(distance+40,456);
      rect(x-12,97,36,24,"#162637");
      rect(x+20,123,412,7,"#122339");
      for (const dx of [33,54,395,416]) {
        disc(x+dx,124,8,"#101a2d"); disc(x+dx,124,4,"#537080");
      }
      polygon([[x,95],[x+7,83],[x+27,79],[x+422,79],[x+443,84],[x+448,92],[x+448,122],
               [x+442,125],[x+7,125],[x,120]], gradient("#ecffeb","#b6e3d8",79,125));
      rect(x+54,75,90,4,"#234259"); rect(x+310,74,60,5,"#29415b");
      rect(x+11,85,426,2,"#ffffff"); rect(x,114,448,8,"#167e79");
      rect(x,115,448,3,"#56e0c3");
      for (let j=0; j<10; j++) {
        const a=x+50+36*j;
        rect(a,90,29,19,"#132c41"); rect(a+2,92,25,14,"#ffdf9a");
        rect(a+4,94,21,3,"#fff4c9");
        if (j%3) {
          const b=a+10+(j*7%10);
          disc(b,101,3.8,"#704857"); rect(b-5,104,10,3,"#704857");
        }
        rect(a+4,92,4,14,"#ffffff50");
      }
      for (const a of [x+14,x+411]) {
        rect(a,87,24,37,"#1f4d61"); rect(a+3,90,18,16,"#86cfcd");
        rect(a+11,88,2,35,"#203948"); rect(a+1,112,22,6,"#43b9ae");
      }
    }
    // Near-side posts make the camera's pan visible even on narrow screens.
    for (let i=0; i<=6; i++) {
      const x = 225*i-wrap(distance*.54+48,225);
      rect(x,49,6,118,"#0d2135");
      rect(x-5,47,17,5,"#0d2135");
      rect(x-4,44,15,4,"#99abb6");
      rect(x+5,52,1,77,"#71a09b");
    }
    rect(0,55,w,1.3,"#132338c0");
    rect(0,145,w,3,"#0b1729");
    rect(0,153,w,3,"#0b1729");
    for (let i=0;i<34;i++) rect(36*i-wrap(distance*.7,36),143,3,20,"#0b1729");
  }

  function draw(canvas, frame) {
    const r = canvas.getBoundingClientRect();
    if (!r.width || !r.height) return;
    const ratio = Math.min(window.devicePixelRatio || 1, 2);
    const w = Math.round(r.width*ratio), h = Math.round(r.height*ratio);
    if (canvas.width !== w || canvas.height !== h) {
      canvas.width = w; canvas.height = h;
    }
    // Reuse the same image whenever both tracks show the same frame.
    const cacheKey = [frame, w, h, key].join("/");
    if (canvas.dataset.frame === cacheKey) return;
    if (!film.has(cacheKey)) {
      const cel = document.createElement("canvas");
      cel.width = w; cel.height = h;
      const ctx = cel.getContext("2d", {alpha:false});
      const scale = Math.max(w/1100, h/162);
      ctx.setTransform(scale, 0, 0, scale, (w-1100*scale)/2, (h-162*scale)/2);
      panorama(ctx, frame);
      if (film.size >= 4) film.delete(film.keys().next().value);
      film.set(cacheKey, cel);
    }
    canvas.getContext("2d", {alpha:false}).drawImage(film.get(cacheKey),0,0);
    canvas.dataset.frame = cacheKey;
  }

  function buildTrack(track, matched) {
    const {period, vsync, length, start = 0} = scenario;
    const first = Math.floor(start / period);
    const begins = i => matched ? i*period : Math.ceil(i*period/vsync)*vsync;
    track.hz.textContent = number(matched ? Number(scenario.hz) : second/vsync, 3) + " Hz";
    track.strip.replaceChildren();
    track.frames = [];
    // Clip only the drawing at the two ends of the window. Readouts use full durations.
    for (let i=first; begins(i)<start+length; i++) {
      const on = begins(i), off = begins(i+1);
      const from = Math.max(on - start, 0), to = Math.min(off - start, length);
      if (to <= from) continue;
      const block = document.createElement("span");
      block.textContent = number((off-on)*1000/second);
      block.title = t("Frame ", "Image ") + (i-first+1) + " · " + ms(off-on);
      block.style.flex = (to-from) + " 1 0";
      if (!matched && off-on > period*1.6) block.className = "hold";
      track.strip.append(block);
      track.frames.push({from, to, index:i-first, duration:off-on, block});
      stops.add(from);
    }
  }

  function present() {
    const percent = time/scenario.length;
    const value = Math.round(percent*10000);
    slider.value = value;
    const seconds = (time + (scenario.start || 0))/second;
    $("#clock").textContent = number(seconds,3) + " s";
    for (const track of tracks) {
      const shown = track.frames.find(f => f.from <= time && f.to > time) || track.frames.at(-1);
      // A repeated close-up always starts at the same source frame in the micro-stutter scene.
      const source = shown.index + cycle * scenario.length / scenario.period;
      draw(track.canvas, source);
      if (track.current !== shown) {
        track.current?.block.classList.remove("active");
        shown.block.classList.add("active");
        track.current = shown;
        const reading = t("Frame ", "Image ") + (shown.index+1) + " · " + ms(shown.duration);
        track.label.textContent = reading;
        track.canvas.setAttribute("aria-label", track.hz.textContent + " · " + reading);
      }
      track.strip.style.setProperty("--at", (percent*100)+"%");
    }
    slider.setAttribute("aria-valuetext", $("#clock").textContent + " · " + tracks.map(t => t.label.textContent).join(" / "));
  }

  function pause() {
    playing = false;
    cancelAnimationFrame(tick);
    run.querySelector("span").textContent = t("Play", "Lire");
    run.setAttribute("aria-pressed", "false");
    run.querySelector("path").setAttribute("d", "M6 3v18l15-9z");
  }
  function frame(now) {
    if (!playing) return;
    const elapsed = Math.max(0,now-previous);
    previous = now;
    time += elapsed * (second/1000) * speed;
    if (time >= scenario.length) {
      if (key === "micro") {
        // Stop at the end of the short excerpt so it cannot imply a constantly repeating hitch.
        pause();
        time = scenario.length-1;
      } else {
        cycle += Math.floor(time/scenario.length);
        time %= scenario.length;
      }
    }
    present();
    if (playing) tick = requestAnimationFrame(frame);
  }

  function show(value) {
    pause();
    key = Object.hasOwn(scenarios, value) ? value : "judder";
    scenario = scenarios[key];
    select(all("[data-scene] button"), key);
    stops = new Set();
    tracks.forEach((track,i) => buildTrack(track, Boolean(i)));
    stops = Array.from(stops).sort((a,b) => a-b);
    time = scenario.show;
    cycle = 0;
    $("#explain").textContent = scenario.text;
    $("#event").hidden = key !== "micro";
    $("#window").textContent = key === "micro"
      ? t("Close-up · 41.500 – 41.875 s", "Extrait · 41,500 – 41,875 s")
      : t("Loop · frame durations in ms","Boucle · durées en ms");
    $("#timing").dataset.example = key;
    present();
  }
  run.onclick = () => {
    if (playing) { pause(); return; }
    if (key === "micro" && (time === scenario.show || time >= scenario.length-1)) time = 0;
    run.querySelector("span").textContent = t("Pause", "Pause");
    run.querySelector("path").setAttribute("d", "M7 4v16M17 4v16");
    run.setAttribute("aria-pressed","true");
    playing = true;
    previous = performance.now();
    tick = requestAnimationFrame(frame);
  };
  $("#step").onclick = () => {
    pause();
    const next = stops.find(n => n > time+0.001);
    if (next === undefined && key !== "micro") cycle++;
    time = next || 0;
    present();
  };
  $("#event").onclick = () => { pause(); time = scenario.show; present(); };
  slider.oninput = () => {
    pause();
    time = Math.min(scenario.length-1, Math.round(slider.valueAsNumber*scenario.length/10000));
    present();
  };
  const speeds = all("[data-speed] button");
  select(speeds,"slow");
  for (const b of speeds) b.onclick = () => {
    speed = b.value === "real" ? 1 : .125;
    select(speeds,b.value);
  };
  for (const b of all("[data-scene] button")) b.onclick = () => {
    show(b.value);
    const hash = "#demo-" + b.value;
    $("#locale").hash = hash;
    try { history.replaceState(null,"",hash); } catch { /* Local pages may restrict history. */ }
  };
  document.addEventListener("visibilitychange", () => { if (document.hidden) pause(); });
  new ResizeObserver(() => { if (scenario && !$("#demo").hidden) present(); }).observe(tracks[0].canvas);
  return {show, pause};
}
