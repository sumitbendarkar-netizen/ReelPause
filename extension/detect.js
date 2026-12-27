// This script never reads page text, media or account data.
(() => {
  let focusing = false,
    config,
    entry,
    times = [],
    last = 0,
    quiet = 0,
    overlay,
    prev = "",
    swipe,
    breakTick;
  const now = () => Date.now();
  const active = () =>
    !document.hidden &&
    document.hasFocus() &&
    config?.enabled &&
    now() >= (config.suspend || 0) &&
    RP.siteFor(location.hostname, location.pathname);
  chrome.storage.local.get("config").then(({ config: c }) => {
    config = { ...RP.defaults, ...c };
  });
  chrome.storage.onChanged.addListener((changes) => {
    if (changes.config) {
      config = { ...RP.defaults, ...changes.config.newValue };
      if (!active()) reset();
    }
    if (changes.records && !changes.records.newValue) reset();
  });
  function send(row) {
    chrome.runtime.sendMessage({ kind: "record", row }).catch(() => {});
  }
  function dismiss() {
    focusing = false;
    overlay?.remove();
    overlay = null;
    clearInterval(breakTick);
  }
  function reset() {
    entry = null;
    last = 0;
    times = [];
    dismiss();
  }
  function promptUser(reason) {
    const host = document.createElement("div");
    overlay = host;
    const root = host.attachShadow({ mode: "closed" });
    host.style.cssText =
      "all:initial!important;position:fixed!important;inset:0!important;z-index:2147483647!important;display:grid!important;place-items:center!important;background:rgba(5,28,22,.68)!important";
    const copy = {
      limit: "Your session limit is up.",
      rapid: "Eight scrolls in twenty seconds.",
      forecast: "Your scrolling streak may continue.",
    };
    root.innerHTML = `<style>
 *{box-sizing:border-box}section{max-width:92vw;width:395px;background:#f7f8ee;color:#164635;border-radius:25px;font:16px/1.5 system-ui;padding:30px;text-align:center}
 h2{font-size:25px;margin:10px 0}b{font-size:13px;letter-spacing:1px}
 button{color:white;border:0;border-radius:40px;background:#16543e;padding:14px 20px;font:bold 15px system-ui;cursor:pointer}
 button:last-child{color:#16543e;background:none}p{margin:18px 0}</style>
 <section role="dialog" aria-label="ScrollBloom break reminder"><b>SCROLLBLOOM</b><h2>${copy[reason]}</h2><p>Would you like a short breathing break?</p><button id="rest">Take ${config.rest} seconds</button> <button id="later">Later</button></section>`;
    document.documentElement.append(host);
    root.querySelector("#later").onclick = dismiss;
    root.querySelector("#rest").onclick = () => {
      const start = now(),
        duration = config.rest;
      const text = root.querySelector("p");
      root.querySelector("h2").textContent = "A moment for you";
      root.querySelector("#later").textContent = "End early";
      root.querySelector("#rest").remove();
      entry = null;
      times = [];
      last = 0;
      function update() {
        let t = now() - start;
        text.textContent =
          (t % 10000 < 4000 ? "Breathe in" : "Breathe out") +
          " · " +
          Math.max(0, Math.ceil(duration - t / 1000)) +
          "s";
        if (t >= duration * 1000) {
          send({
            at: start,
            id: crypto.randomUUID(),
            seconds: duration,
            break: true,
            source: "Breathing break",
          });
          dismiss();
        }
      }
      breakTick = setInterval(update, 250);
      update();
    };
    root.querySelector("#rest").focus();
  }
  function enforceFocus() {
    if (!active() || !config?.focusUntil || config.focusUntil <= now()) {
      if (focusing) dismiss();
      return false;
    }
    if (!focusing) {
      reset();
      focusing = true;
      overlay = document.createElement("div");
      overlay.style.cssText =
        "all:initial!important;position:fixed!important;inset:0!important;z-index:2147483647!important;display:grid!important;place-items:center!important;background:#103c30!important";
      const root = overlay.attachShadow({ mode: "closed" });
      root.innerHTML = `<div style="max-width:340px;font:17px/1.6 system-ui;color:#e2f8cd;text-align:center"><strong>ScrollBloom</strong><h1>Focus in progress</h1><p>This short-video feed is paused until ${new Date(config.focusUntil).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" })}. Return to the extension dashboard to manage the timer.</p></div>`;
      document.documentElement.append(overlay);
    }
    return true;
  }
  function signal() {
    let site = active();
    if (!site || enforceFocus() || overlay) return;
    const t = now();
    if (t - last < 800) return;
    if (!entry || entry.source !== site || t - last > 45000) {
      entry = {
        source: site,
        at: t,
        id: crypto.randomUUID(),
        events: 0,
        prompts: 0,
      };
      times = [];
    }
    last = t;
    const elapsed = t - entry.at;
    times = times.filter((x) => x > elapsed - 50000);
    times.push(elapsed);
    entry.events++;
    entry.seconds = Math.round(elapsed / 1000);
    if (entry.events < 2) return;
    const s = RP.activity(times, elapsed);
    entry.prob = s.prob;
    const why = RP.reason(s, elapsed, config);
    if (why && t >= quiet) {
      quiet = t + 120000;
      entry.prompts++;
      promptUser(why);
    }
    send(entry);
  }
  function onWheel(e) {
    if (overlay) {
      e.preventDefault();
      return;
    }
    if (e.isTrusted && Math.abs(e.deltaY) > 8) signal();
  }
  document.addEventListener("wheel", onWheel, {
    capture: true,
    passive: false,
  });
  document.addEventListener(
    "touchstart",
    (e) => {
      swipe = e.touches[0]?.clientY;
    },
    { passive: true, capture: true },
  );
  document.addEventListener(
    "touchend",
    (e) => {
      if (e.isTrusted && Math.abs(e.changedTouches[0]?.clientY - swipe) > 40)
        signal();
    },
    { passive: true, capture: true },
  );
  document.addEventListener(
    "keydown",
    (e) => {
      if (overlay && !focusing && e.key === "Escape") {
        dismiss();
        return;
      }
      if (!["ArrowDown", "ArrowUp", "PageDown", "PageUp"].includes(e.key))
        return;
      if (overlay) {
        e.preventDefault();
        e.stopPropagation();
        return;
      }
      if (
        e.isTrusted &&
        !e.repeat &&
        !e.target.closest("input,textarea,[contenteditable=true]")
      )
        signal();
    },
    true,
  );
  document.addEventListener("visibilitychange", () => {
    if (document.hidden) reset();
  });
  setInterval(() => {
    const page = location.pathname;
    if (enforceFocus()) return;
    if (!RP.siteFor(location.hostname, page)) {
      if (entry || overlay) reset();
      prev = "";
      return;
    }
    if (prev && page !== prev) signal();
    prev = page;
  }, 650);
})();
