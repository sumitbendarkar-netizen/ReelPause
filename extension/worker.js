importScripts("model.js", "engine.js");
chrome.action.onClicked.addListener(() => chrome.runtime.openOptionsPage());
chrome.runtime.onInstalled.addListener((info) => {
  if (info.reason === "install") chrome.runtime.openOptionsPage();
});
let chain = Promise.resolve();
chrome.runtime.onMessage.addListener((msg, sender, respond) => {
  if (sender.id !== chrome.runtime.id || !sender.tab || msg.kind !== "record")
    return;
  chain = chain
    .catch(() => {})
    .then(async () => {
      const { records = [] } = await chrome.storage.local.get("records");
      const rows = records.filter((r) => r.id !== msg.row.id);
      await chrome.storage.local.set({
        records: RP.retain([msg.row, ...rows]),
      });
      respond({ saved: true });
    });
  return true;
});
