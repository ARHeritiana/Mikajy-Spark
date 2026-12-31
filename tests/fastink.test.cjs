const test = require('node:test');
const assert = require('node:assert/strict');
const FastInk = require('../web/fastink.js');

/** A pen moving through `path(t)`, sampled every `dt` ms. */
function run(path, ms, dt = 8) {
  const tip = FastInk.tracker();
  let t = 0;
  for (; t <= ms; t += dt) tip.add(...path(t), t);
  t -= dt;
  return {tip, t, at: path(t)};
}

test('a steady line is predicted ahead along the line', () => {
  const {tip, t, at} = run(u => [u * .5, 100], 100);
  const p = tip.predict(t);
  assert.ok(Math.abs(p[0] - (at[0] + .5 * FastInk.HORIZON)) < 1e-6 && Math.abs(p[1] - 100) < 1e-6, String(p));
});

test('the predicted piece is capped', () => {
  const {tip, t, at} = run(u => [u * 5, 0], 100);
  assert.ok(Math.abs(tip.predict(t)[0] - at[0] - FastInk.MAX_AHEAD) < 1e-6);
});

test('nothing is predicted for a slow pen, a stopped pen, a sharp turn or a single touch', () => {
  assert.equal(run(u => [u * .05, 0], 100).tip.predict(96), null);
  const moving = run(u => [u * .5, 0], 100);
  assert.equal(moving.tip.predict(moving.t + FastInk.STALE + 1), null);
  const corner = run(u => u <= 80 ? [u * .5, 0] : [40, (u - 80) * .5], 96);
  assert.equal(corner.tip.predict(corner.t), null);
  const one = FastInk.tracker();
  one.add(1, 1, 0);
  assert.equal(one.predict(0), null);
});

test('out of order and repeated time stamps do not disturb the guess', () => {
  const {tip, t, at} = run(u => [u * .5, 0], 100);
  tip.add(0, 500, t - 50);
  tip.add(at[0], at[1], t);
  assert.ok(Math.abs(tip.predict(t)[1]) < 1e-6);
});

/* How far the drawn tip is from where the pen will be one frame later, on the strokes traced from real handwriting.
 * The fixture has no timing, so each stroke is replayed at a steady speed, sampled at 120 Hz: a model, not a device. */
test('the predicted tip is closer to where the pen is going than the last sample', () => {
  const strokes = require('./fixtures/handwriting.json');
  const all = [];
  (function collect(v) {
    if (Array.isArray(v) && v.length > 1 && Array.isArray(v[0]) && typeof v[0][0] === 'number') all.push(v);
    else if (v && typeof v === 'object') Object.values(v).forEach(collect);
  })(strokes);
  assert.ok(all.length > 20);
  for (const speed of [.3, .6]) {
    let plain = 0, guessed = 0, n = 0;
    for (const s of all) {
      const len = [0];
      for (let i = 1; i < s.length; i++) len.push(len[i - 1] + Math.hypot(s[i][0] - s[i - 1][0], s[i][1] - s[i - 1][1]));
      const at = d => {
        let i = 1;
        while (i < s.length - 1 && len[i] < d) i++;
        const u = Math.max(0, Math.min(1, (d - len[i - 1]) / (len[i] - len[i - 1] || 1)));
        return [s[i - 1][0] + u * (s[i][0] - s[i - 1][0]), s[i - 1][1] + u * (s[i][1] - s[i - 1][1])];
      };
      const tip = FastInk.tracker(), end = len[len.length - 1] / speed;
      for (let t = 0; t <= end; t += 1000 / 120) {
        const now = at(t * speed), next = at((t + FastInk.HORIZON) * speed);
        tip.add(now[0], now[1], t);
        const p = tip.predict(t) || now;
        plain += Math.hypot(next[0] - now[0], next[1] - now[1]);
        guessed += Math.hypot(next[0] - p[0], next[1] - p[1]);
        n++;
      }
    }
    console.log(`speed ${speed} px/ms: tip ${(plain / n).toFixed(1)} px behind without prediction, ${(guessed / n).toFixed(1)} px off with it (${n} samples, ${all.length} strokes)`);
    assert.ok(guessed < .75 * plain);
  }
});
