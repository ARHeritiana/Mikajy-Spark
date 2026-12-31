#!/usr/bin/env python3
"""Fast ink in a real browser: while the pen is down the stroke is on its own layer and the board is not redrawn;
when it lifts the stroke moves to the board; what is stored is the same with fast ink on or off; the setting works.
Also prints what one update of the line costs with and without it on a full board."""
import asyncio
from pathlib import Path
from playwright.async_api import async_playwright

PAGE = (Path(__file__).resolve().parents[1] / "android/assets/index.html").as_uri()
PATH = [(100 + 8 * i, 320 - 4 * i + (i % 5)) for i in range(30)]
PIXELS = """id => { const c = document.getElementById(id), d = c.getContext('2d').getImageData(0, 0, c.width, c.height).data;
  let n = 0; for (let i = 3; i < d.length; i += 4) if (d[i]) n++; return n; }"""

async def fresh(browser, fast):
    page = await browser.new_page(viewport={"width": 800, "height": 500})
    errors = []
    page.on("pageerror", lambda e: errors.append(str(e)))
    await page.goto(PAGE)
    await page.locator("#pad").wait_for()
    await page.evaluate("f => { localStorage.clear(); SET.fastink = f; }", fast)
    await page.wait_for_timeout(300)
    return page, errors

async def down_and_move(page):
    await page.mouse.move(*PATH[0])
    await page.mouse.down()
    await page.evaluate("() => { window.renders = 0; const r = render; render = now => { window.renders++; r(now); }; }")
    for p in PATH[1:]:
        await page.mouse.move(*p)
    await page.wait_for_timeout(120)   # past the pause after which the predicted tip is taken back

async def up(page):
    await page.mouse.up()
    return await page.evaluate("() => lines[0].ink[0].map(q => [q[0], q[1]])")

async def main():
    async with async_playwright() as p:
        browser = await p.chromium.launch(headless=True)

        page, errors = await fresh(browser, "on")
        await down_and_move(page)
        assert await page.evaluate(PIXELS, "wet") > 500, "the stroke being written is on the fast layer"
        assert await page.evaluate(PIXELS, "pad") == 0, "the board does not draw it too"
        assert await page.evaluate("() => window.renders") <= 2, "the board is not redrawn while writing"
        print("raw pointer updates used:", await page.evaluate("() => rawSeen"))
        stored_fast = await up(page)
        assert await page.evaluate(PIXELS, "wet") == 0, "the layer is emptied when the pen lifts"
        assert await page.evaluate(PIXELS, "pad") > 500, "the board has the stroke in the same frame"
        assert not errors, errors
        await page.close()

        page, errors = await fresh(browser, "off")
        await down_and_move(page)
        assert await page.evaluate(PIXELS, "wet") == 0
        assert await page.evaluate(PIXELS, "pad") > 500
        stored_plain = await up(page)
        assert stored_fast == stored_plain, ("same ink is stored either way", stored_fast, stored_plain)
        assert not errors, errors
        await page.close()

        page, errors = await fresh(browser, "on")
        await page.click("#mb")
        await page.click('#panel [data-tab="app"]')
        await page.click('#panel [data-k="fastink"][data-v="off"]')
        assert await page.evaluate("() => [SET.fastink, JSON.parse(localStorage.getItem('inkset')).fastink]") == ["off", "off"]
        assert not errors, errors
        await page.close()

        page, errors = await fresh(browser, "on")
        ms = await page.evaluate("""() => {
          for (let r = 0; r < 6; r++) for (let c = 0; c < 20; c++)
            attach(Array.from({length: 30}, (_, i) => [15 + c * 38 + i, 40 + r * 80 + 12 * Math.sin(i / 3)]));
          const stroke = Array.from({length: 120}, (_, i) => [100 + 4 * i, 250 + 30 * Math.sin(i / 8)]);
          const timed = (draw, id) => { const g = document.getElementById(id).getContext('2d'); draw(); g.getImageData(0, 0, 1, 1);
            const t = performance.now(); for (let i = 0; i < 100; i++) { draw(); g.getImageData(0, 0, 1, 1); } return (performance.now() - t) / 100; };
          started = true; cur = stroke; fast = false; const board = timed(() => render(performance.now()), 'pad');
          fast = true; const layer = timed(drawWet, 'wet'); cur = null; endWet(); return [board, layer];
        }""")
        print(f"one update of the line on a full board (120 strokes, headless Chromium): "
              f"board redraw {ms[0]:.2f} ms, fast layer {ms[1]:.2f} ms")
        assert not errors, errors
        await browser.close()
    print("Fast ink: PASS")

if __name__ == "__main__":
    asyncio.run(main())
