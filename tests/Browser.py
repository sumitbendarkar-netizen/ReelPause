"""Exercise the production assets. Run a local server in site/ first."""

import json
import os
from pathlib import Path
from tempfile import TemporaryDirectory

from playwright.sync_api import sync_playwright

base = os.environ.get("URL", "http://127.0.0.1:3973/")
args = dict(
    executable_path=os.getenv("CHROMIUM", "/usr/bin/chromium"),
    headless=True,
    args=["--no-sandbox"],
)
shots = Path(os.environ.get("SHOTS", "build/screenshots"))
shots.mkdir(parents=True, exist_ok=True)


def test_ui(b, width):
    p = b.new_page(viewport={"width": width, "height": 910}, has_touch=width < 600)
    p.set_default_timeout(4000)
    errors = []
    p.on("pageerror", lambda e: errors.append(str(e)))
    p.clock.install()
    p.goto(base)
    p.evaluate("document.fonts.ready")
    click = lambda k: p.locator(f'[data-do="{k}"]').first.click()

    def shot(name, full=False):
        assert p.evaluate("document.body.scrollWidth<=innerWidth")
        p.screenshot(path=shots / f"{width}-{name}.png", full_page=full)

    shot("home", True)
    p.locator('nav [data-go="garden"]').click()
    shot("garden", True)
    click("grow")
    assert p.locator("#focusClock").is_visible()
    p.clock.fast_forward(1801000)
    assert "30 min today" in p.inner_text("main")
    p.locator('nav [data-go="home"]').click()
    click("sample")
    shot("sample", True)
    assert "fictional" in p.inner_text("#chart")
    p.select_option("#range", "week")
    p.locator('nav [data-go="settings"]').click()
    p.select_option("[data-key=rest]", "10")
    p.select_option("[data-key=limit]", "1")
    p.select_option("[data-key=goal]", "15")
    p.reload()
    assert "15 min goal" in p.inner_text(".hero")
    click("practice")
    shot("practice")
    for i in range(8):
        p.clock.fast_forward(700)
        click("next")
    assert "quick streak" in p.inner_text("dialog")
    shot("nudge")
    p.locator("dialog [data-do=break]").click()
    shot("break")
    p.clock.fast_forward(11000)
    assert "Break complete" in p.inner_text("dialog")
    click("close")
    click("timer")
    p.clock.fast_forward(61000)
    assert "session limit" in p.inner_text("dialog")
    click("close")
    p.locator("nav [data-go=activity]").click()
    assert "Manual timer" in p.inner_text("main")
    with p.expect_download() as dl:
        click("export")
    records = json.loads(dl.value.path().read_text())["sessions"]
    assert sorted(r["seconds"] for r in records) == [10, 60, 1800]
    p.locator("nav [data-go=settings]").click()
    click("erase")
    click("confirm")
    p.locator("nav [data-go=home]").click()
    assert "No sessions" in p.inner_text("main")
    click("get")
    assert p.locator("dialog a[download]").count() == 2
    assert not errors, errors
    print("Passed browser checks", width, flush=True)
    p.close()


def test_extension(pw, profile):
    path = Path("build/extension").resolve()
    ctx = pw.chromium.launch_persistent_context(
        profile,
        ignore_default_args=["--disable-extensions"],
        **{
            **args,
            "args": args["args"]
            + [f"--disable-extensions-except={path}", f"--load-extension={path}"],
        },
    )
    worker = (
        ctx.service_workers[0]
        if ctx.service_workers
        else ctx.wait_for_event("serviceworker", timeout=10000)
    )
    page = ctx.new_page()
    page.set_default_timeout(5000)
    # Intercept all external requests. These are local blank fixtures.
    page.route(
        "**/*",
        lambda r: r.fulfill(
            status=200,
            content_type="text/html",
            body="<html><body>ScrollBloom test fixture</body></html>",
        ),
    )
    page.goto("https://www.youtube.com/watch")
    page.bring_to_front()
    page.wait_for_timeout(450)
    page.keyboard.press("ArrowDown")
    page.wait_for_timeout(850)
    page.keyboard.press("ArrowDown")
    assert not worker.evaluate(
        "async()=> (await chrome.storage.local.get('records')).records"
    )
    page.goto("https://www.youtube.com/shorts/fixture")
    page.bring_to_front()
    page.wait_for_timeout(500)
    for i in range(8):
        page.keyboard.press("ArrowDown")
        page.wait_for_timeout(850)
    rows = worker.evaluate(
        "async()=> (await chrome.storage.local.get('records')).records"
    )
    print("Extension records", rows, flush=True)
    assert len(rows) == 1 and rows[0]["events"] == 8 and rows[0]["prompts"] == 1
    assert "fixture" not in json.dumps(rows)
    page.screenshot(path=shots / "prompt.png")
    page.keyboard.press("Escape")
    worker.evaluate(
        "async()=>chrome.storage.local.set({config:{enabled:true,focusUntil:Date.now()+60000}})"
    )
    page.wait_for_timeout(1500)
    assert page.locator("html > div").count() == 1
    page.keyboard.press("Escape")
    assert page.locator("html > div").count() == 1
    worker.evaluate(
        "async()=>chrome.storage.local.set({config:{enabled:true,focusUntil:0}})"
    )
    page.wait_for_timeout(1500)
    assert page.locator("html > div").count() == 0
    ctx.close()


if __name__ == "__main__":
    with sync_playwright() as pw, TemporaryDirectory() as tmp:
        browser = pw.chromium.launch(**args)
        test_ui(browser, 1440)
        test_ui(browser, 390)
        browser.close()
        if not os.getenv("UI_ONLY"):
            test_extension(pw, tmp)
