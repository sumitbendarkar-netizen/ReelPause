// Classic scripts let the content script, PWA and extension page use one engine.
(function () {
  const defaults = {
    goal: 30,
    limit: 10,
    rest: 30,
    early: true,
    enabled: true,
  };
  function featureVector(w) {
    const [a, b, c, d, e] = w;
    return [
      a + b + c + d + e,
      e,
      d + e - a - b,
      w.filter((x) => x > 0).length,
      Math.max(...w),
      Math.abs(b - a) + Math.abs(c - b) + Math.abs(d - c) + Math.abs(e - d),
    ];
  }
  function score(w) {
    const z = featureVector(w).reduce(
      (s, x, i) => s + x * MODEL.weights[i],
      MODEL.bias,
    );
    return 1 / (1 + Math.exp(-z));
  }
  function activity(times, elapsed) {
    const b = [0, 0, 0, 0, 0];
    for (const t of times) {
      const j = 4 - Math.floor((elapsed - t) / 10000);
      if (j >= 0 && j <= 4) b[j] = Math.min(10, b[j] + 1);
    }
    return {
      bins: b,
      fast: b[3] + b[4],
      prob: elapsed >= 50000 ? score(b) : null,
    };
  }
  function reason(state, elapsed, settings) {
    if (elapsed >= settings.limit * 60000) return "limit";
    if (!settings.early) return "";
    if (state.fast >= 8) return "rapid";
    if (state.prob !== null && state.prob >= MODEL.threshold) return "forecast";
    return "";
  }
  function siteFor(host, path) {
    if (host === "www.youtube.com" && /^\/shorts\/[^/]+/.test(path))
      return "YouTube Shorts";
    if (host === "www.instagram.com" && /^\/reels?(?:\/|$)/.test(path))
      return "Instagram Reels";
    if (
      host === "www.tiktok.com" &&
      /^\/(?:$|foryou(?:\/|$)|following(?:\/|$)|@[^/]+\/video\/)/.test(path)
    )
      return "TikTok";
    return "";
  }
  function retain(entries, now = Date.now()) {
    return entries
      .filter((item) => item.at > now - 30 * 86400000)
      .sort((a, b) => b.at - a.at)
      .slice(0, 500);
  }
  globalThis.RP = {
    defaults,
    featureVector,
    score,
    activity,
    reason,
    siteFor,
    retain,
  };
})();
