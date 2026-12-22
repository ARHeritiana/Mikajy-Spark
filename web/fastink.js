/* Fast ink: a short guess of where the pen is heading, so that the line being written keeps up with it.
 * The prediction covers part of the time between a touch and the ink appearing on the screen. Predicted points are
 * only drawn: they are never stored and never read by the recogniser. Pure: no DOM or canvas.
 * Coordinates are screen (CSS) pixels, times are event time stamps in milliseconds. */
const FastInk = (() => {
  'use strict';
  const WINDOW = 40;       // ms of recent samples the movement is taken from
  const HORIZON = 16;      // ms predicted ahead (one frame at 60 Hz)
  const MAX_AHEAD = 18;    // px: the longest predicted piece
  const MIN_SPEED = .12;   // px per ms: slower than this, the line is drawn as written
  const MAX_TURN = .7;     // radians: a pen turning more sharply than this is not predicted
  const STALE = 45;        // ms without a sample: the pen has stopped

  function tracker() {
    let pts = [];
    return {
      reset() { pts = []; },
      add(x, y, t) {
        const last = pts[pts.length - 1];
        if (last && t < last[2]) return;                  // out of order: ignore
        if (last && t === last[2]) pts.pop();             // same instant: keep the newest position
        pts.push([x, y, t]);
        while (pts.length > 2 && t - pts[1][2] >= WINDOW) pts.shift();
      },
      /** The point the pen is expected to reach next, or null when there is nothing worth guessing. */
      predict(now) {
        const n = pts.length;
        if (n < 3) return null;
        const b = pts[n - 1], a = pts[0];
        if (now - b[2] > STALE) return null;
        // the movement in the older and in the newer half of the window: their difference is the turn
        let m = n - 2;
        while (m > 1 && b[2] - pts[m][2] < (b[2] - a[2]) / 2) m--;
        const mid = pts[m], dt = b[2] - mid[2], vx = b[0] - mid[0], vy = b[1] - mid[1], len = Math.hypot(vx, vy);
        const ux = mid[0] - a[0], uy = mid[1] - a[1], old = Math.hypot(ux, uy);
        if (!(dt > 0) || len / dt < MIN_SPEED || !old) return null;
        const turn = Math.abs(Math.atan2(ux * vy - uy * vx, ux * vx + uy * vy));
        if (turn >= MAX_TURN) return null;
        const d = Math.min(MAX_AHEAD, len / dt * HORIZON) * (1 - turn / MAX_TURN);
        if (d < 1) return null;
        return [b[0] + vx / len * d, b[1] + vy / len * d];
      }
    };
  }
  return Object.freeze({tracker, HORIZON, MAX_AHEAD, STALE});
})();
if (typeof module !== 'undefined' && module.exports) module.exports = FastInk;
