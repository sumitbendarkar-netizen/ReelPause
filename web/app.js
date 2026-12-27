"use strict";
const $ = (id) => document.getElementById(id),
  main = $("main"),
  modal = $("dialog");
const ext = location.protocol === "chrome-extension:";
const ico = (name, size = 18) =>
  `<svg width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${icons[name]}</svg>`;
const btn = (id, title, icon = "", cls = "primary") =>
  `<button class="${cls}" data-do="${id}">${icon ? ico(icon) : ""}${title}</button>`;
const txt = (s) =>
  String(s).replace(/[&<>"']/g, (x) => "&#" + x.charCodeAt(0) + ";");
const length = (s) =>
  s >= 3600
    ? Math.floor(s / 3600) + "h " + Math.floor((s % 3600) / 60) + "m"
    : s >= 60
      ? Math.floor(s / 60) + "m " + Math.floor(s % 60) + "s"
      : s + "s";
const clock = (s) =>
  [Math.floor(s / 60), Math.floor(s % 60)]
    .map((v) => ("" + v).padStart(2, "0"))
    .join(":");
const day = (d) => new Date(d).toDateString();
const stamp = (d, opts) => new Date(d).toLocaleDateString("en-GB", opts);
const sum = (rows, key) => rows.reduce((acc, r) => acc + (r[key] || 0), 0);
const dateAt = (i) => {
  let d = new Date();
  d.setDate(d.getDate() + i);
  return d;
};
function load() {
  try {
    return JSON.parse(localStorage.getItem("reelpause.v1")) || {};
  } catch {
    return {};
  }
}
let saved = load(),
  settings = { ...RP.defaults, ...saved.settings },
  historyRows = RP.retain(saved.rows || []),
  timer = saved.timer || null,
  rest = saved.rest || null,
  gardenTimer = saved.gardenTimer || null,
  device = {},
  page = "home",
  demo = null,
  range = "week",
  toastTimeout,
  activeDialog = "";
const navItems = [
  ["home", "Today", "Sun"],
  ["garden", "Focus", "Leaf"],
  ["activity", "Activity", "ChartColumn"],
  ["settings", "Settings", "Settings2"],
];
function notify(text) {
  $("toast").textContent = text;
  $("toast").className = "active";
  clearTimeout(toastTimeout);
  toastTimeout = setTimeout(() => ($("toast").className = ""), 2800);
}
function persist() {
  historyRows = RP.retain(historyRows);
  try {
    localStorage.setItem(
      "reelpause.v1",
      JSON.stringify({ rows: historyRows, settings, timer, rest, gardenTimer }),
    );
  } catch {
    notify("Storage is unavailable. Changes may be lost.");
  }
  const config = {
    ...settings,
    focusUntil: gardenTimer?.end || 0,
    suspend: rest?.end || timer?.end || 0,
  };
  if (ext) chrome.storage.local.set({ config });
}
function log(row) {
  historyRows.unshift(row);
  persist();
}
const all = () => RP.retain([...historyRows, ...(device.rows || [])]);
function draw() {
  document.querySelector("nav").innerHTML = navItems
    .map(
      ([k, t, icon]) =>
        `<button data-go="${k}" class="${page === k ? "on" : ""}" ${page === k ? 'aria-current="page"' : ""}>${ico(icon)}${t}</button>`,
    )
    .join("");
  $("device").innerHTML = ext
    ? btn("setup", "Extension", "ShieldCheck", "pill")
    : btn("get", "Get the app", "Download", "pill");
  $("privacy").innerHTML =
    ico("LockKeyhole", 15) + " &nbsp; Your data stays on this device";
  if (page === "garden") garden();
  else if (page === "home") home();
  else if (page === "activity") activityPage();
  else settingsPage();
}
const goals = [
  ["Study", 30],
  ["Coding", 30],
  ["Reading", 20],
  ["Pomodoro", 25],
  ["Deep work", 60],
  ["Exam", 90],
];
function garden() {
  const minutes = Math.floor(
    sum(
      all().filter((r) => r.focus && day(r.at) === day(Date.now())),
      "seconds",
    ) / 60,
  );
  main.innerHTML = `<div class="heading"><div><h1>Focus garden</h1><p>Choose a single task and give it your attention.</p></div><span class="chip">${minutes} min today</span></div>
 <div class="columns focusgrid"><section class="card forest"><div class="plant"><img src="mark.svg" width="60" alt=""><div class="blossoms">${Array.from({ length: Math.min(12, Math.floor(minutes / 8)) }, () => "<span></span>").join("")}</div></div>
 <h2>${gardenTimer ? txt(gardenTimer.task) : "Time to grow"}</h2>
 ${gardenTimer ? `<div class="timer" id="focusClock">${clock(Math.max(0, (gardenTimer.end - Date.now()) / 1000))}</div><p>Until ${new Date(gardenTimer.end).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" })}</p>${btn("endfocus", "End early", "Pause", "secondary")}` : "<p>Each eight minutes of completed focus adds a blossom to your garden today.</p>"}
 </section><section class="card"><h2>Focus sessions</h2>
 ${goals.map(([name, mins], i) => `<button class="row task" data-do="grow" data-i="${i}" ${gardenTimer ? "disabled" : ""}><span class="flex">${ico(i === 2 ? "BookOpen" : "Clock3")} ${name}</span><span>${mins} min ${ico("ChevronRight", 15)}</span></button>`).join("")}</section></div>
 <section class="card list"><div class="split"><h2>Extreme mode on Android</h2>${btn("get", "Get the app", "Smartphone", "pill")}</div><p>${ext ? "During a focus timer, the extension pauses supported short-video routes." : "This browser timer keeps track of your focus time."} The Android version enforces limits for the apps you choose.</p><div class="range split summaryRules"><div>Daily allowance <b>30 min</b></div><div>Openings <b>5</b></div><div>Session <b>5 min or 15 signals</b></div><div>Cooldown <b>30 min</b></div></div></section>`;
}
function tickGarden() {
  if (!gardenTimer) return;
  const left = gardenTimer.end - Date.now();
  if (left <= 0) {
    const { at, end, task } = gardenTimer;
    gardenTimer = null;
    log({
      at,
      seconds: Math.round((end - at) / 1000),
      focus: true,
      source: task,
    });
    draw();
    notify("Focus complete · Your garden grew");
  } else if ($("focusClock"))
    $("focusClock").textContent = clock(Math.ceil(left / 1000));
}
function hero(total) {
  const pct = Math.min(100, (total / (settings.goal * 60)) * 100);
  return `<section class="hero"><div class="summary">
 <div class="label flex">${ico("Clock3", 19)}Scroll time today</div>
 <div class="val"><strong>${Math.floor(total / 60)}</strong><em>m</em><strong>${String(total % 60).padStart(2, "0")}</strong><em>s</em></div>
 <div class="bartext"><button data-go="settings">${settings.goal} min goal</button><span>${pct >= 100 ? "Goal reached" : Math.floor(pct) + "%"}</span></div>
 <div class="track"><div class="fill ${pct >= 100 ? "past" : ""}" style="width:${pct}%"></div></div>
 <div class="actions">${btn("timer", timer ? "View timer" : "Start timer", "Play")}${btn("break", rest ? "View break" : "Take a break", "Wind", "secondary")}</div></div></section>`;
}
function home() {
  let today = all().filter(
    (row) => day(row.at) === day(Date.now()) && !row.break && !row.focus,
  );
  const total =
    sum(today, "seconds") +
    (timer ? Math.floor((Date.now() - timer.at) / 1000) : 0);
  main.innerHTML = `${gardenTimer ? `<button class="focusmsg" data-go="garden">${ico("Leaf")}Focus in progress · ${txt(gardenTimer.task)} ${ico("ArrowRight")}</button>` : ""}<div class="heading"><h1>Your daily balance</h1><span class="date">${ico("CalendarDays", 16)}<span>${stamp(Date.now(), { weekday: "long" })}, </span>${stamp(Date.now(), { day: "numeric", month: "long", year: "numeric" })}</span></div>
 ${hero(total)}<div class="columns"><section class="card" id="chart"></section>
 <section class="card detector"><div class="split"><h2>Scroll detector</h2><span class="chip">${ext ? (settings.enabled ? "Enabled" : "Off") : "Practice"}</span></div>
 <div class="scene"><svg viewBox="0 0 320 128" aria-hidden="true">
 <ellipse cx="158" cy="113" rx="101" ry="8" fill="#f4ecd6"/>
 <circle cx="161" cy="65" r="56" fill="#f9e9b8"/><path d="M47 81C44 37 109 43 147 74S269 92 281 45" fill="none" stroke="#e1bc69" stroke-width="1.4" stroke-dasharray="5 5"/>
 <g transform="translate(116,12) rotate(-10 38 53)"><rect x="13" y="4" width="62" height="101" rx="12" fill="#164935"/><rect x="18" y="9" width="52" height="90" rx="8" fill="#e5f1df"/>
 <rect x="34" y="10" width="20" height="4" rx="2" fill="#164935"/><path d="M19 77l14-21 10 12 11-20 15 23v22H19Z" fill="#80b497"/><path d="M19 78l22-9 28 17v8H19z" fill="#3c8869"/><circle cx="52" cy="35" r="10" fill="#f5ba49"/></g>
 <g fill="#509876"><path d="M125 112Q77 116 66 78q32-11 59 34"/><path d="M125 112Q86 70 112 50q23 15 13 62"/><path d="M203 113q16-47 64-44q-10 45-64 44"/></g>
 <path d="M82 87l43 25-15-46m96 46l40-28" stroke="#d4edbc" stroke-width="2" fill="none"/><circle cx="207" cy="0" r="25" fill="#225842" transform="translate(0 70)"/>
 <path d="M201 62v16m12-16v16" stroke="#faf5da" stroke-width="5" stroke-linecap="round"/>
 <path d="M242 16l4 11 10 4-10 3-4 11-3-11-10-3 10-4zM81 36l3 7 7 3-7 3-3 7-3-7-7-3 7-3z" fill="#edaf3a"/></svg></div>
 <h3>Catch a scrolling streak</h3><p>Swipe through the practice feed to see when ScrollBloom suggests a break.</p>
 <button class="link" data-do="practice">Try the detector ${ico("ArrowRight")}</button></section></div>
 <section class="card list"><div class="split"><h2>Recent activity</h2><button class="link" data-go="activity">View all ${ico("ArrowRight", 16)}</button></div>${records(all().slice(0, 3))}</section>`;
  chart();
}
function chart() {
  const sample = range === "sample",
    rows = all();
  let days = Array.from({ length: 7 }, (_, i) => dateAt(i - 6));
  let times = days.map((d, i) =>
    sample
      ? [1100, 680, 1440, 1990, 1170, 810, 530][i]
      : sum(
          rows.filter((r) => day(r.at) === day(d) && !r.break && !r.focus),
          "seconds",
        ),
  );
  let peak = Math.max(15, settings.goal, ...times.map((x) => x / 60)),
    ceil = Math.ceil(peak / 15) * 15;
  let recent = rows.filter((r) => days.some((d) => day(r.at) === day(d)));
  $("chart").innerHTML = `<div class="split"><h2>Weekly activity</h2>
 <select id="range" aria-label="Activity data" class="select"><option value="week">Last 7 days</option><option value="sample" ${sample ? "selected" : ""}>Sample week</option></select></div>
 <div class="chart">${[0, 1, 2, 3].map((i) => `<div class="gridline" style="bottom:${(100 * i) / 3}%"><span>${(i * ceil) / 3}m</span></div>`).join("")}
 ${days.map((d, i) => `<button class="day" aria-label="${day(d)} ${length(times[i])}" data-do="bar"><span class="stick" style="height:${(100 * times[i]) / (60 * ceil)}%"></span><span class="caption">${stamp(d, { weekday: "short" })}</span><span class="figure">${length(times[i])}</span></button>`).join("")}${!sample && !times.some(Boolean) ? btn("sample", "Preview a sample week", "ChartLine", "pill preview") : ""}</div>
 <div class="range split"><div>${ico("Clock3", 16)}Daily avg <b>${length(Math.round(times.reduce((a, b) => a + b, 0) / 7))}</b></div>
 <div>${ico("Activity", 16)}Sessions <b>${sample ? 19 : recent.filter((t) => !t.break && !t.focus).length}</b></div>
 <div>${ico("Wind", 16)}Breaks <b>${sample ? 8 : recent.filter((t) => t.break).length}</b></div></div>
 ${sample ? '<div class="tip">Sample week uses fictional activity. Your own records are unchanged.</div>' : ""}`;
  $("range").onchange = (e) => {
    range = e.target.value;
    chart();
  };
}
function records(rows) {
  if (!rows.length)
    return '<p style="padding:14px 0 5px">No sessions yet. Start a timer or take a guided break to log your first activity.</p>';
  return rows
    .map(
      (
        r,
      ) => `<div class="row"><div class="flex"><div class="mark ${r.break ? "yellow" : ""}">${ico(r.break ? "Wind" : r.source === "Manual timer" ? "Clock3" : "Activity")}</div><div><h3>${txt(r.source)}</h3><small>${stamp(r.at, { day: "numeric", month: "short", hour: "2-digit", minute: "2-digit" })}${r.events ? " · " + Number(r.events) + " scroll signals" : ""}</small></div></div>
 <div class="right"><b>${length(r.seconds)}</b><small>${r.break || r.focus ? "Completed" : r.prompts ? Number(r.prompts) + " reminder" + (r.prompts === 1 ? "" : "s") : "Session"}</small></div></div>`,
    )
    .join("");
}
function activityPage() {
  const rows = all(),
    scroll = rows.filter((t) => !t.break && !t.focus);
  main.innerHTML = `<div class="heading"><div><h1>Activity</h1><p>Up to 30 days of local history</p></div>${btn("export", "Export", "Download", "pill")}</div>
 <section class="card"><div class="split"><div><small>Total scroll time</small><h2>${length(sum(scroll, "seconds"))}</h2></div>
 <div><small>Reminders</small><h2>${sum(scroll, "prompts")}</h2></div><div><small>Breaks</small><h2>${rows.filter((r) => r.break).length}</h2></div></div>
 <div class="tip">Times are estimates. Manual timers measure elapsed time. Activity from other devices or installations stays separate.</div></section>
 <section class="card list history"><h2>Sessions and breaks</h2>${records(rows)}</section>`;
}
const toggle = (key, title, detail) =>
  `<label class="row"><div><h3>${title}</h3><small>${detail}</small></div><input type="checkbox" data-key="${key}" ${settings[key] ? "checked" : ""}></label>`;
const pick = (k, name, options, unit) =>
  `<label class="row"><span>${name}</span><select class="select" data-key="${k}">${options.map((n) => `<option value="${n}" ${settings[k] === n ? "selected" : ""}>${n} ${unit}</option>`).join("")}</select></label>`;
function settingsPage() {
  main.innerHTML = `<div class="heading"><div><h1>Settings</h1><p>Changes are saved on this device.</p></div></div>
 <div class="opts"><section><div class="card"><h2>Goals and reminders</h2>${pick("goal", "Daily scroll goal", [5, 10, 15, 20, 30, 45, 60, 90, 120], "min")}${pick("limit", "Session limit", [1, 2, 3, 5, 10, 15, 20, 30, 45, 60], "min")}${pick("rest", "Breathing break", [10, 30, 60, 120], "sec")}
 ${toggle("early", "Early reminders", "Use rapid scroll detection and a local forecast before the time limit.")}
 <div class="tip">The daily goal is a progress indicator. New timers use the session limit. Breaks are always optional.</div></div></section>
 <section><div class="card"><h2>${ext ? "Browser tracking" : "Automatic tracking"}</h2>
 ${
   ext
     ? toggle(
         "enabled",
         "Track short-video sites",
         "Count scroll signals on Instagram Reels, YouTube Shorts and TikTok in this browser.",
       )
     : `<p>Web timers track time you start manually. For automatic scroll detection, get the Android APK or the desktop extension.</p><div class="actions">${btn("get", "Get the app", "Download", "pill")}</div>`
 }</div>
 <div class="card"><h2>Privacy</h2><p>Session summaries stay local. There is no sign-in, analytics or cloud sync. Practice sessions are discarded.</p>
 <div class="actions">${btn("export", "Export data", "Download", "link")}${btn("erase", "Clear history", "Trash2", "link danger")}</div></div></section></div>`;
}
function close() {
  activeDialog = "";
  demo = null;
  modal.close();
  modal.innerHTML = "";
}
function show(id, title, body, cls = "") {
  activeDialog = id;
  modal.innerHTML = `<div class="modal ${cls}"><div class="split"><h2>${title}</h2><button aria-label="Close" data-do="close" class="x">${ico("X", 19)}</button></div>${body}</div>`;
  if (!modal.open) modal.showModal();
  modal.scrollTop = 0;
}
function getApp() {
  show(
    "get",
    "Get ScrollBloom",
    `<p>For strict app limits, install ScrollBloom 2.0 on Android. The website and desktop extension have their own local history.</p>
 <a class="row" download href="ScrollBloom.apk"><span class="mark">${ico("Smartphone")}</span><div>Android test APK<small>Android 8+ · Extreme mode, focus tree and rewards</small></div>${ico("Download")}</a>
 <a class="row" download href="ScrollBloom-extension.zip"><span class="mark">${ico("Monitor")}</span><div>Chrome or Edge extension<small>Unzip, open the extensions page, enable Developer mode and choose Load unpacked.</small></div>${ico("Download")}</a>
 <div class="row"><span class="mark yellow">${ico("Sun")}</span><div><b>Web app</b><small>Use Add to Home Screen in your browser for the timer, practice feed and guided breaks.</small></div></div>
 <div class="tip">In the signed Android test build, open Rules, choose your apps and review the permissions. Whole-app limits require Accessibility. Some phones restrict sideloaded apps.</div>`,
  );
}
function setup() {
  page = "settings";
  draw();
}
function about() {
  show(
    "about",
    "How ScrollBloom works",
    `<p>Eight scroll signals in 20 seconds can trigger an early reminder. After 50 seconds, five ten-second counts also feed a small model that estimates whether rapid scrolling will continue for 30 seconds.</p>
 <p>The model learned from simulated sessions. Its score is experimental and cannot diagnose a condition. Your session limit still works when early reminders are off.</p>
 <p>${ext ? "This extension monitors active short-video pages in this browser." : "This website can sense the practice feed only. Start a timer to measure a session yourself. Return here to see the reminder if your browser sleeps."}</p>
 <div class="actions">${btn("practice", "Try the detector", "Play")}</div>`,
  );
}
function showTimer() {
  if (gardenTimer) {
    page = "garden";
    draw();
    return;
  }
  if (rest) return showRest();
  if (!timer) {
    const at = Date.now();
    timer = { at, end: at + settings.limit * 60000 };
    persist();
  }
  show(
    "timer",
    "Session timer",
    `<p>Aim to stop when the timer ends. Keep this page open for the reminder. Your timer tracks elapsed time, not other apps’ content.</p><div class="timer" id="remaining"></div><small>Time left in this session</small><div class="actions">${btn("stop", "End session", "Pause")}${btn("close", "Minimize", "", "secondary")}</div>`,
    "center",
  );
  draw();
  tick();
}
function endTimer(completed = false) {
  if (!timer) return;
  const { at, end } = timer;
  timer = null;
  log({
    at,
    seconds: Math.max(1, Math.floor((Math.min(end, Date.now()) - at) / 1000)),
    source: "Manual timer",
    prompts: completed ? 1 : 0,
  });
  close();
  draw();
  if (completed) nudge("limit");
  else notify("Session saved");
}
function showRest() {
  if (gardenTimer) {
    page = "garden";
    draw();
    return;
  }
  if (timer) endTimer();
  demo = null;
  if (!rest) {
    const at = Date.now();
    rest = { at, end: at + settings.rest * 1000 };
    persist();
  }
  show(
    "rest",
    "Take a breathing break",
    `<p>Follow the circle at your own pace.</p><div class="ring"><strong id="breath"></strong></div><div class="timer" id="remaining"></div><div class="actions">${btn("cancelrest", "End early", "", "secondary")}</div>`,
    "center",
  );
  draw();
  tick();
}
function tick() {
  tickGarden();
  const now = Date.now(),
    running = rest || timer;
  if (running) {
    if (now >= running.end) {
      if (timer) return endTimer(true);
      const { at, end } = rest;
      rest = null;
      log({
        at,
        seconds: (end - at) / 1000,
        source: "Breathing break",
        break: true,
      });
      close();
      draw();
      show(
        "done",
        "Break complete",
        `<p>You took ${length((end - at) / 1000)} away from scrolling. What would you like to do next?</p><div class="actions">${btn("close", "Back to today", "Check")}</div>`,
      );
      return;
    }
    if ($("remaining") && modal.open)
      $("remaining").textContent = clock(Math.ceil((running.end - now) / 1000));
    if (rest && $("breath")) {
      const elapsed = now - rest.at;
      $("breath").textContent =
        elapsed % 10000 < 4000 ? "Breathe in" : "Breathe out";
    }
  }
  if (demo && activeDialog === "practice") checkDemo();
}
function nudge(why) {
  const titles = {
    limit: "Time for a pause",
    rapid: "That was a quick streak",
    forecast: "A longer streak may follow",
  };
  const msgs = {
    limit: "You’ve reached your session limit.",
    rapid: "You made at least 8 scrolls in 20 seconds.",
    forecast: "The local model predicts continued rapid scrolling.",
  };
  show(
    "nudge",
    titles[why],
    `<p>${msgs[why]} Take ${settings.rest} seconds to breathe and decide whether to keep going.</p><div class="actions">${btn("break", "Take a break", "Wind")}${btn(demo ? "snooze" : "close", demo ? "Keep practicing" : "Dismiss", "", "secondary")}</div>`,
  );
}
const cards = [
  "A quiet morning",
  "Across the water",
  "Find the little sail",
  "A change of light",
  "Mountains in mist",
  "A slower horizon",
  "Where the river bends",
  "The evening sky",
  "Just one more?",
];
function practice() {
  if (gardenTimer) {
    page = "garden";
    draw();
    return;
  }
  if (rest) return showRest();
  if (timer) return showTimer();
  demo = { at: Date.now(), last: -1000, times: [], quiet: 0 };
  feed();
}
function feed() {
  show(
    "practice",
    "Practice feed",
    `<div class="stage" id="stage"><img src="lake.svg" alt=""><div class="words"></div>${btn("next", "Swipe up or tap", "ArrowUp", "secondary")}</div>
 <div class="bartext"><span id="count"></span><span id="speed"></span></div><small id="hint"></small>`,
    "practice",
  );
  const el = $("stage");
  let down;
  el.addEventListener("pointerdown", (e) => {
    down = e.clientY;
  });
  el.addEventListener("pointerup", (e) => {
    if (down - e.clientY > 32) advance();
    down = null;
  });
  el.addEventListener(
    "wheel",
    (e) => {
      e.preventDefault();
      if (e.deltaY > 0) advance();
    },
    { passive: false },
  );
  updateCard();
}
function updateCard() {
  const i = demo.times.length % cards.length;
  $("stage").querySelector(".words").textContent = cards[i];
  const img = $("stage").querySelector("img");
  img.style.filter = `hue-rotate(${[0, 48, 210, 297, 60, 151, 312, 128, 6][i]}deg)`;
  img.style.objectPosition = `${[75, 94, 82, 64, 96, 71, 90, 57, 76][i]}% 50%`;
  if (!matchMedia("(prefers-reduced-motion: reduce)").matches)
    img.animate(
      [
        { transform: "translateY(22%)", opacity: 0.35 },
        { transform: "translateY(0)", opacity: 1 },
      ],
      { duration: 270 },
    );
  checkDemo();
}
function advance() {
  if (!demo || activeDialog !== "practice") return;
  const elapsed = Date.now() - demo.at;
  if (elapsed - demo.last < 320) return;
  demo.last = elapsed;
  demo.times.push(elapsed);
  updateCard();
}
function checkDemo() {
  const elapsed = Date.now() - demo.at,
    s = RP.activity(demo.times, elapsed);
  $("count").textContent =
    demo.times.length + " scrolls · " + clock(elapsed / 1000);
  $("speed").textContent =
    s.prob === null
      ? s.fast + " in 20s"
      : "Forecast " + Math.round(s.prob * 100) + "%";
  $("hint").textContent = settings.early
    ? "Try 8 swipes in 20 seconds. Practice is not saved."
    : "Early reminders are off. The session limit still applies.";
  const why = RP.reason(s, elapsed, settings);
  if (why && elapsed >= demo.quiet) nudge(why);
}
function exportRows() {
  const content = JSON.stringify({ settings, sessions: all() }, null, 2);
  const a = document.createElement("a");
  a.href = URL.createObjectURL(
    new Blob([content], { type: "application/json" }),
  );
  a.download = "scrollbloom-activity.json";
  a.click();
  setTimeout(() => URL.revokeObjectURL(a.href), 2000);
}
const actions = {
  grow: (el) => {
    if (timer || rest || gardenTimer)
      return notify("Finish your current timer first");
    const [task, minutes] = goals[Number(el.dataset.i)],
      at = Date.now();
    gardenTimer = { at, end: at + minutes * 60000, task };
    persist();
    draw();
  },
  endfocus: () =>
    show(
      "stopfocus",
      "End focus early?",
      '<p>This interval will not earn focus minutes.</p><div class="actions">' +
        btn("finishEarly", "End session") +
        btn("close", "Keep going", "", "secondary") +
        "</div>",
    ),
  finishEarly: () => {
    gardenTimer = null;
    persist();
    close();
    draw();
  },
  sample: () => {
    range = "sample";
    chart();
  },
  close,
  get: getApp,
  setup,
  about,
  timer: showTimer,
  break: showRest,
  practice,
  next: advance,
  export: exportRows,
  stop: () => endTimer(),
  cancelrest: () => {
    rest = null;
    persist();
    close();
    draw();
  },
  snooze: () => {
    demo.quiet = Date.now() - demo.at + 60000;
    feed();
  },
  bar: (el) => {
    document
      .querySelectorAll(".selected")
      .forEach((n) => n.classList.remove("selected"));
    el.classList.add("selected");
  },
  erase: () =>
    show(
      "erase",
      "Clear local history?",
      `<p>This removes recorded sessions and breaks in this installation. Your preferences stay in place.</p><div class="actions">${btn("confirm", "Clear history", "Trash2")}${btn("close", "Cancel", "", "secondary")}</div>`,
    ),
  confirm: async () => {
    historyRows = [];
    device.rows = [];

    if (ext) await chrome.storage.local.remove("records");
    persist();
    close();
    draw();
    notify("History cleared");
  },
};
document.addEventListener("click", (e) => {
  const el = e.target.closest("button");
  if (!el) return;
  if (el.dataset.go) {
    page = el.dataset.go;
    draw();
    scrollTo(0, 0);
    return;
  }
  actions[el.dataset.do]?.(el);
});
document.addEventListener("change", (e) => {
  const el = e.target,
    k = el.dataset.key;
  if (!k) return;
  settings[k] = el.type === "checkbox" ? el.checked : Number(el.value);
  persist();
  notify("Saved on this device");
});
modal.addEventListener("cancel", (e) => {
  e.preventDefault();
  close();
});
document.addEventListener("keydown", (e) => {
  if (activeDialog === "practice" && e.key === "ArrowDown") {
    e.preventDefault();
    advance();
  }
});
async function refreshDevice() {
  if (ext) {
    const result = await chrome.storage.local.get("records");
    device.rows = RP.retain(result.records || []);
  }
  draw();
}
window.refreshDevice = refreshDevice;
window.addEventListener("focus", refreshDevice);
window.addEventListener("storage", (e) => {
  if (e.key === "reelpause.v1") location.reload();
});
document.addEventListener("visibilitychange", () => {
  if (!document.hidden) {
    tick();
    refreshDevice();
  }
});
document.addEventListener("backbutton", close);
if (
  !ext &&
  location.protocol.startsWith("http") &&
  "serviceWorker" in navigator
)
  navigator.serviceWorker.register("./sw.js").catch(() => {});
persist();
refreshDevice();
if (timer) showTimer();
else if (rest) showRest();
setInterval(tick, 300);
setInterval(() => {
  if (timer && !modal.open && page === "home") home();
}, 1000);
