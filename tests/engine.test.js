const test = require("node:test");
const assert = require("node:assert/strict");
globalThis.MODEL = require("../shared/model.json");
require("../shared/engine.js");
test("matches the scikit-learn reference probabilities", () => {
  for (const example of require("../ml/results.json").checks) {
    assert.ok(Math.abs(RP.score(example.bins) - example.score) < 1e-10);
  }
});
test("bounded rolling time series includes newest boundary, drops old events", () => {
  const counts = RP.activity([0, 1, 10000, 10001, 40001, 50000], 50000);
  assert.deepEqual(counts.bins, [2, 1, 0, 0, 2]);
  assert.equal(RP.activity([1, 2, 3], 49999).prob, null);
  assert.equal(RP.activity(Array(25).fill(11), 12).fast, 10);
});
test("rapid detector and time limit do not need a trained forecast", () => {
  assert.equal(RP.reason({ fast: 8, prob: null }, 17000, RP.defaults), "rapid");
  assert.equal(RP.reason({ fast: 7, prob: null }, 17000, RP.defaults), "");
  assert.equal(
    RP.reason({ fast: 6, prob: 0.51 }, 51000, RP.defaults),
    "forecast",
  );
  assert.equal(
    RP.reason({ fast: 8, prob: 0.99 }, 51000, { ...RP.defaults, early: false }),
    "",
  );
  assert.equal(
    RP.reason({ fast: 0, prob: null }, 600000, {
      ...RP.defaults,
      early: false,
    }),
    "limit",
  );
});
test("only known short-video routes are counted", () => {
  for (const [host, path] of [
    ["www.instagram.com", "/reel/abc/"],
    ["www.instagram.com", "/reels/"],
    ["www.youtube.com", "/shorts/x"],
    ["www.tiktok.com", "/foryou"],
  ])
    assert.ok(RP.siteFor(host, path));
  for (const [host, path] of [
    ["www.instagram.com", "/direct/inbox/"],
    ["www.youtube.com", "/watch"],
    ["www.tiktok.com", "/messages"],
    ["example.org", "/shorts/x"],
  ])
    assert.equal(RP.siteFor(host, path), "");
});
test("old records expire and the list stays bounded", () => {
  const now = 50 * 86400000;
  const values = Array.from({ length: 505 }, (_, i) => ({ at: now - i }));
  assert.equal(RP.retain(values, now).length, 500);
  assert.equal(RP.retain([{ at: 0 }], now).length, 0);
});
