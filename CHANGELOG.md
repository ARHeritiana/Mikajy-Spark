# Changelog

All notable changes to Mikajy. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/)
and versions follow `MAJOR.MINOR` or `MAJOR.MINOR.PATCH` (the Android `versionName`).

## [Unreleased]

## [5.10] - 2026-12-31

Updates 5.9 in place from the app. `versionCode` 26.

### Added
- **Fast ink**, on by default (menu → App): the line you are writing has a layer of its own and is drawn as soon as the pen
  moves, with a short predicted tip, instead of waiting for the next redraw of the whole board. The Android app also asks
  for the pen's movements as they happen. Predicted points are never stored or read. `web/fastink.js`, `web/app.js`.

### Fixed
- `log 10³`, `ln x²` and `sin x²` are read as the function of the power (`log 10³` is `3`, not `1`). Brackets keep the
  other meaning: `(sin x)²`, `sin² x`.
- Whole numbers are written with every digit up to 36 (`12345678901234×1000` showed `≈12345678900000000`).

## [5.9] - 2026-11-17

Updates 5.8 in place from the app. `versionCode` 25.

### Fixed
Found by replaying real finger-written expressions (traced from screenshots, now `tests/fixtures/handwriting.json`):
- **`2² − 4×3×7` was read `2^(2−) 4×3×7`.** A − written at the middle of the base, after an exponent, is above the
  base's foot, and that was enough to continue the exponent. An operator now continues an exponent only when it is level
  with the exponent itself (`2^(n−1)` still works). Written a little higher, just after and below the exponent, the −
  was grouped with the exponent's 2 into one symbol and disappeared (`2²4×3×7`): a dash clearly above or below a symbol
  is now a symbol of its own (the bars of π, 5, 7 and + touch or cross theirs).
- **Symbols written close to a narrow digit or a tall bracket were glued to it.** The rule for the flag of a 5 (a
  stroke drawn from a stem) took any stroke that started inside the stem's box: an × written tight against a 3 vanished
  into it (`4×37`), and the 1 after a tall ( became one symbol with it. That freed `0`, `×` and `(1` to be read as the
  word *exp*: `320×(1+27/100)` came out as `32exp+…`. A flag must now start where the stem's stroke ends, and a tall
  bracket's height no longer widens the room it gives the symbol next to it. A 0 after digits never starts a function
  name.
- **`(−3 − √64)/3` was read `(−3·π)/3`.** A root sign with an almost vertical rise was not recognised as one, and its
  strokes were fused with the − and the 64 into a π. With a bar after it, a steep rise is now a root. Two more faults on
  the way: a fraction bar much wider than the symbols above it was taken for a minus (the "is something written above
  it?" test ignored everything smaller than a fifth of the bar), and a bar drawn under a typeset `−3 − √64` left the
  minus signs out of the numerator (`()/3`). A dash is no longer read as a decimal point next to a large symbol.
- **A crossed 7 at the end of a numerator was read as `+`** (`(2+)/100`). A numerator, denominator, exponent or radicand
  cannot end in an operator, as the line already could not.
- Approximate results no longer show an equal sign before the approximate sign: `π/3` reads `≈1.0471975512`
  (not `=≈1.0471975512`) and an irrational root reads `x≈1.609…` (not `x=≈1.609…`).

## [5.8] - 2026-11-17

Updates 5.7 in place from the app. `versionCode` 24.

### Changed
- Typeface: the interface and the typeset ink now use Shantell Sans Light (SIL OFL 1.1) instead of Caveat, for a
  lighter, livelier look. Licence text in `licenses/OFL-ShantellSans.txt`.
- The settings sheet's title, tabs and options are a little smaller on phones narrower than 400 px, so the wider
  typeface keeps them on one line.

### Fixed
- A bar drawn under a typeset denominator to nest a fraction (`1/2` → `1/(2/3)`) could be taken for a bar around the
  whole fraction when the denominator was nearly as wide as the bar (more likely with the wider typeface). A new bar
  narrower than the fraction's bar now always goes inside; one at least as wide makes a fraction of the fraction.

## [5.7] - 2026-11-17

Updates 5.6 in place from the app. `versionCode` 23.

### Fixed
- **The settings sheet scrolled sideways when an update was available.** The update button's label ("Get Mikajy Spark 5.6",
  "Download in the browser", longer in French) kept its one line and made the sheet wider than the screen (457 px of
  content on a 411 px phone), cutting off the title, the tabs and the hint. Tool labels now wrap and the update actions
  each take a row of their own. `tests/browser_updates.py` checks that the sheet never overflows, at 411, 360 and 320 px,
  in English and French, in every update state.
- **A failed in-app update left only the browser link, without saying why.** The reason was shown in a toast for a
  second and a half; afterwards the button turned into *Download in the browser* for good. The reason now stays in the
  hint (*Last attempt: …*), and both **Try again** (in the app) and **Download in the browser** are offered. A dismissed
  Android confirmation can be started over with a tap.
- **In-app updates are more robust.** A download cut off by the network is retried once. When Android's install session
  fails for a reason that is not the package's own, the app opens Android's standard installer screen on the verified
  APK instead of giving up (served read-only by the app's content provider). Android's own outcome is now told apart:
  security settings that block apps from outside the store (for example Samsung's Auto Blocker), a package Android
  refuses, a cancelled confirmation. Android's own message (or the network error) is shown with the reason, so a
  failure can be diagnosed from one screenshot. Any `*.githubusercontent.com` download host is accepted, so a move of
  GitHub's asset storage cannot break updates again (the checksum and Android's signature check still apply).
- CI: the download of the test library `org.json` retries when Maven Central rate-limits the runner (HTTP 429).

Phones on 5.5 or 5.6 still have the previous updater: if it fails there, *Download in the browser* installs 5.7 once
(it updates in place, keeping history and settings); updates after 5.7 use the new updater.

## [5.6] - 2026-11-17

Updates 5.5 in place from the app. `versionCode` 22.

### Fixed
- **Cursive x.** An x written as two arcs back to back (`)(`, the school cursive x) was read as a closing and an
  opening bracket, so `2x=6` had no answer. The two arcs are now one symbol, the unknown x
  (`Recognizer.cursiveX`, also when the second arc comes after a pause). A one-stroke x that loops was taken for a
  root sign: a root sign never crosses itself. A `×` shape standing where only a variable can is shown as `x`, as it
  is computed. Real brackets `)(` (taller than the digits, with a `(` to close) stay brackets.
- **Fractions in fractions.** Written at once, the bars were placed in drawing order, so the inner bar drawn first
  swallowed the outer one (`1(()/(2))/(4)`); two stacked bars with a digit between them could be taken for `=`; a bar
  drawn alone before its numerator started a second line. Bars are now placed widest first, `=` needs nothing
  between its bars, and a lone bar's line reaches as far up and down as the bar is wide. A bar wider than a typeset
  fraction, under it, now makes `(1/2)/4` instead of going into its denominator.
- **Nested layout.** A fraction inside a numerator or denominator overlapped the outer bar; parts are now moved clear
  of the bar. A root over a fraction is drawn down to the foot of its denominator, and a tall line is kept on the screen.
- **First batch placed at the wrong size.** A new line placed what was written with the default size (80 px) instead
  of the size just measured from the handwriting, so parts of large fractions fell out of them.
- **Long roots.** A root drawn first, alone, was typeset at a default size and its bar shrank, so the radicand written
  afterwards fell out of it. The line now takes its size from the root sign and the bar keeps its drawn length. A
  root written right after a `+` was fused with the `+`'s bar (`√(12√16)` instead of `√(12+√16)`).
- **Parts added afterwards.** A root's bar can be lengthened later, taking what was written after the root inside; a
  symbol written just after a typeset numerator or denominator continues it (`1/2` then `+3` → `(1+3)/2`); a bar under
  a whole expression containing a root makes a fraction of the expression instead of going inside the root; the two
  bars of an `=` written after a fraction are no longer split between its numerator and denominator.
- Symbols stacked in one column (in nested fractions) were grouped into one symbol however far apart; a tall stroke
  that merely started next to a digit was glued to it.
- `2×√4`, `2²×3`, `(1/2)×3` read the `×` as the unknown x (the check for "next to an operator" matched any non-glyph
  neighbour). Letters run together are read as names, e and x (`sinx` = `sin x`).
- Limits raised so long lines keep working: 400 tokens (was 160) for the maths engine, 400 nodes (was 200) for a
  history tree; history text is capped at 400 characters instead of making the whole entry unreadable.

## [5.5] - 2026-11-12

Updates 5.4 in place from the app. `versionCode` 21.

### Fixed
- **A fraction's denominator stays in the fraction.** Written straight after the bar (before the numerator and bar are typeset), or large and well below the bar, it used to start a separate line: the fraction stayed unanswered, and the denominator was typeset alone, small and low like a subscript. A line whose fraction bar is still in ink now takes what is written under it, however tall (`web/app.js`: `region`, `underInkBar`). New test: `tests/browser_strokes.py`, *fraction, big denominator written at once*.

## [5.4] - 2026-11-11

Rewritten handwriting editing and in-app updates. Numbered 5.4 because the names 5.1–5.3 were already used by
earlier, since-reverted builds of `com.mikajy.app` (versionCodes 16–18): the updater compares version names, so a
lower name would never be offered to phones still on 5.3. `versionCode` 20.

### Added
- **In-app updates.** *Get Mikajy Spark x.y* now downloads the release APK inside the app (with progress), keeps it only if
  its SHA-256 matches the release's `SHA256SUMS.txt` and it is a newer `com.mikajy.app`, and hands it to Android's installer.
  Android asks once for *Install unknown apps* for Mikajy Spark, then shows its own update confirmation (Android 12+ may
  let the app update itself without it). On any failure the button offers the browser download instead.
  New permission `REQUEST_INSTALL_PACKAGES` (the build fails on any other permission besides `INTERNET`).
  Apps up to 5.0.1 still update through the browser once, to the first version that has this.
- Optional MathWriting InkML importer (`training/mathwriting_to_npz.py`) and opt-in mixing of real pen strokes into
  `train4.py`, with a CI smoke test on synthetic fixtures and a check that the converter draws strokes like the
  app's `feat()` (`tests/browser_raster.py`). No data is downloaded and the shipped model is unchanged;
  MathWriting is CC BY-NC-SA 4.0, so derived weights need a licence review before release
  (see `training/REAL_INK_EXPERIMENT.md`).

### Changed
- **Editing core rewritten around an expression tree** (`web/ink.js`). Every edit is now decided against what is on the
  screen (typeset symbols), not against ink that has already been replaced: new symbols, exponents written later,
  additions to a fraction or a root land where they were written.
- **Square roots keep their bar.** The pending ink keeps the bar; the typeset root keeps the reach it was drawn with
  before anything is written under it, and the bar bounds the radicand. Symbols after the root are placed after its bar.
  A root drawn around an existing number takes it as radicand; a bar added to a bare root sign takes what is under it.
- **Erasing is targeted**: a symbol is erased only when the scribble passes over its middle, with a reach scaled to the
  symbol's size (small exponents next to the scribble survive). The whole line goes only when most of its answer is
  scribbled out. Scribbling out a root sign keeps its radicand; a fraction goes with its bar.
- **Symbols finished after a pause** (second bar of `=`, stem of `+`, dot of `i`, …) complete the symbol instead of
  becoming a second one.
- Strokes of a numerator, a denominator and an exponent are never merged into one symbol.
- Smoother pen: the live stroke is drawn up to the pen tip (latest raw point plus the browser's predicted points);
  text widths are measured once per character; the recognition pause is 550 ms (was 650 ms).
- History stores the expression tree (validated by `Store.cleanTree`); older history entries still open.
- **Strokes are grouped into symbols by place, not by drawing order.** The two bars of = may be drawn with other
  symbols in between, the dot of an i before its stem, the dots of ÷ before their bar (`Recognizer.groupStrokes`).
- **A typeset symbol can be completed later.** After the 1.8 s reopen window, a stroke that unmistakably finishes the
  symbol on screen still does: a second bar under or over a typeset − makes =, a dot over a typeset 1 or l makes i.
  Other strokes that cross an older symbol are left alone, and corrections chosen by tapping are never reopened.

### Removed
- `Recognizer.assignSup` (superseded by tree placement; its fixtures now run through `web/ink.js`).

## [5.0.1] - 2026-11-09

First Mikajy Spark release: everything below up to the `v5.0` entry (rebrand, MIT licence alignment, menu tabs, English / Français, square-root fix). `versionCode` 19 so it installs over any earlier 5.x build.

### Branding
- Update the release checker and URL allowlist to the renamed `ARHeritiana/Mikajy-Spark` repository. Existing signed APKs retain their historical update code; only future builds incorporate this correction.
- Rename the app to **Mikajy Spark** in the Android launcher, web page and update messages. Package ID, signing identity and release channel stay unchanged. Previously published v5.0 assets keep their historical names.
- New launcher icon / logo for Spark (`branding/logo-spark.svg`): three white chevrons fading in from left to right across a black / red split, still black / red / white. Sources and renderer are in `branding/`.

### Licensing clarification (2026-11-09)
- The original project's first-party code on `main` is now licensed under MIT; `LICENSE`, `package.json` and `README.md` agree. This does not change the published `v5.0` tag or signed APK, which remain under their existing GPL-3.0-or-later release terms.
- Rights in third-party fonts and recogniser weights must still be verified independently, especially before commercial distribution.

### Added
- **Menu in three tabs** — *Actions* (history, copy, share, memory, clear), *Math* (results, angles, instant/on demand) and *App* (language, theme, updates) — instead of one long sheet, in the style of the later 6.x builds.
- **English / Français** (App → Language; follows the device language until chosen): the whole interface, toasts, update texts and calculator words (`undefined` / `indéfini`, `unsupported` / `non géré`). `web/i18n.js`, `tests/i18n.test.cjs`.
- The handwriting font subset now includes French accents; `tests/build_check.py` fails if an interface string uses a character the font lacks.

### Fixed
- **Square roots were often not recognised.** A root sign was only split from its bar when written in one pen-down with a long, flat bar; with a short, slanted or separate bar its strokes merged with the radicand and were read as `π`, `5`, … Now the sign is found for any bar (flat, slanted, short, absent), for a root written in several strokes (hook then bar; tick-and-down then rise-and-bar), and for a bar drawn after a pause (it extends the already-recognised sign). Two ordinary strokes (a `1` and a `/`) are never fused. `tests/browser_strokes.py` covers six ways of writing `√4 =`.

## [5.0] - 2026-11-07

### Added
- **Automatic update check.** The Android shell asks GitHub for the newest published release (at most once a day,
  only when online, switchable in Settings) and shows a dot on the menu button plus a *Get Mikajy x.y* entry.
  Nothing about the user or device is sent; the WebView itself stays offline. `INTERNET` is the only permission.
- **Exponentials and powers:** `e^x`, `e^(2x)`, `e^-1`, `10^-3`, exponents of brackets and of lower-case letters
  (the x-height `e` used to defeat the exponent detector), and a cursive `e` read as `c`/`o` before an exponent.
- **Cursive function names.** A word written in one pen-down (`sin`, `ln`, `cos`) is cut into letters at its
  ligatures by scoring every segmentation with the recogniser's own confidence; look-alike letters (`5`→`s`,
  `1`→`i`) are accepted inside words. New words: `exp`, `sqrt`, `cot`, `sec`, `csc`.
- **Maths engine:** `exp`, `sqrt`, `cot`, `sec`, `csc`; `sin2x`/`sin2π` read as `sin(2x)`/`sin(2π)`;
  exact rational powers (`8^(2/3)=4`, `4^(1/2)=2`); exact `e^0`, `ln 1`, `ln e`, `log 10`;
  equations with one `x` solved by exact inversion: `2^x=8`, `e^x=5`, `ln x=1`, `√(x+1)=3`, `5/x=2`, `x³=8`.
  Non-injective forms (`sin x=0`, `x⁴=16`, `|x|=2`) are still refused rather than answered with one "principal" value.
- Recogniser heuristics moved into a tested, DOM-free module (`web/recognizer.js`).
- Professional repository layout: docs, contribution and security policies, issue/PR templates, Dependabot,
  `package.json` scripts, wider CI (stroke-level end-to-end test, update-UI test, Java parser test).

### Changed
- Package metadata: `versionName` 5.0, `versionCode` 15.
- The multiplication-shaped glyph is now accepted as the first symbol of an exponent (`e^x`), which the old
  rule never allowed.

### Security
- The release-link guard exists twice (Java and JavaScript) and accepts only `https://github.com/ARHeritiana/Mikajy/releases/…`.
- Update answers and the stored update record are re-validated field by field before use.

## [4.5] - 2026-11-07
Initial public release of the audited offline calculator. See [docs/AUDIT.md](docs/AUDIT.md).
