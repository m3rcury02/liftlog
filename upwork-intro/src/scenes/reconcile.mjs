// Scene 4: two endless columns are compared, mismatches drop into a review list, 3 of 10 leave.
import { scenes } from '../../video.config.mjs';
import { C, TABLE, check, clamp, glow, label, leave, lerp, lerpRect, mix, prog, rect, rgba, settle, smooth, stock, tableRow, withAlpha } from '../lib.mjs';
import { TICKS_LEAVE, tickMatrix } from './pipeline.mjs';

const S = scenes.reconcile;
export const LIST_LEAVES = 27.62; // the cost scene picks the remaining rows up here

// ---------- a floor of rows running to the horizon ----------
const HORIZON = 436;
const VX = 960;
const K = 660;
const Z0 = 1000;
const ROW = { w: 800, h: 104, pitch: 122 };
const COLS = [-872, 72];
const PAIRS = 120;

const travel = (t) => 330 * (t - TICKS_LEAVE) + 120 * prog(t, 20.6, 23.6, smooth) * 6;

function rowMatrix(col, v, horizon) {
  const sFar = Z0 / (Z0 + v + ROW.h);
  const sNear = Z0 / (Z0 + v);
  const s = Z0 / (Z0 + v + ROW.h / 2);
  const X = COLS[col] + ROW.w / 2;
  const c = (X * (sNear - sFar)) / ROW.h;
  const d = (K * (sNear - sFar)) / ROW.h;
  return { m: [s, 0, c, d, VX + X * sFar - s * (ROW.w / 2), horizon + K * sFar], s, y: horizon + K * s };
}
const mixM = (a, b, p) => a.map((v, i) => lerp(v, b[i], p));

// which pairs do not match, and in what order they reach the list
const BASE = 9; // pairs that already scrolled past when the scan starts
const bad = [2, 5, 8, 10, 13, 17, 21, 26, 32, 39].map((k) => k + BASE);

const scanDepth = (t) => lerp(-180, PAIRS * ROW.pitch, prog(t, S.scanFrom, S.scanTo, (x) => x ** 2.6));
const scanTimeFor = (v) => S.scanFrom + (S.scanTo - S.scanFrom) * clamp((v + 180) / (PAIRS * ROW.pitch + 180)) ** (1 / 2.6);

// ---------- the review list ----------
const STACK = { x: 1330, w: 490, h: 22, pitch: 30, top: 122 };
const stackSlot = (i) => ({ x: STACK.x, y: STACK.top + (S.review.rows - 1 - i) * STACK.pitch, w: STACK.w, h: STACK.h, r: 7 });
const RESOLVED = [2, 5, 8].slice(0, S.review.resolved);
const KEPT = Array.from({ length: S.review.rows }, (_, i) => i).filter((i) => !RESOLVED.includes(i));
export const REVIEW_ROWS = KEPT.map((n, k) => ({ ...tableRow(k), data: stock[bad[n] % stock.length] })); // where the survivors end up

function badTimes(n) {
  // solve when the scan touches this pair, given that the floor is moving too
  let ta = S.scanFrom;
  for (let k = 0; k < 12; k++) ta = scanTimeFor(bad[n] * ROW.pitch - travel(ta));
  const lit = ta;
  const go = Math.max(lit + 0.2, S.scanFrom + 0.5 + n * 0.165);
  return { lit, go, land: go + 0.95 };
}
const flights = bad.map((_, n) => badTimes(n));

export function counterValue(t) {
  return Math.round(S.counterTo * prog(t, S.scanFrom - 0.85, S.scanTo, (x) => 1 - (1 - x) ** 2.2));
}

export function drawReconcile(ctx, t) {
  if (t < TICKS_LEAVE || t > LIST_LEAVES) return;
  const sink = prog(t, S.listAt, S.listAt + 0.95);
  const horizon = HORIZON + sink * 420;
  const arrive = prog(t, TICKS_LEAVE + 0.35, TICKS_LEAVE + 1.4, smooth);
  const off = travel(t);
  const depth = scanDepth(t);
  const floorA = 1 - prog(t, S.listAt, S.listAt + 0.75, smooth);

  // ---------- floor ----------
  if (floorA > 0) {
    ctx.save();
    ctx.globalAlpha *= floorA;
    for (let k = PAIRS - 1; k >= 0; k--) {
      const v = k * ROW.pitch - off;
      if (v < -330) continue;
      const left = rowMatrix(0, v, horizon);
      if (left.y > 1300) continue;
      const fog = smooth(clamp((left.s - 0.075) / 0.2));
      if (fog <= 0) continue;
      const isBad = bad.indexOf(k);
      const hit = clamp((depth - v) / 160);
      const lift = isBad >= 0 ? prog(t, flights[isBad].go, flights[isBad].go + 0.05, (x) => x) : 0;

      for (const col of [0, 1]) {
        const { m, s } = rowMatrix(col, v, horizon);
        // the nearest 30 rows per column are the clock's 60 ticks
        const tickRow = k - 2;
        const isTick = tickRow >= 0 && tickRow < 30;
        const tick = col === 0 ? 59 - tickRow : tickRow;
        const go = TICKS_LEAVE + (isTick ? tickRow * 0.012 : 0);
        const p = isTick ? prog(t, go, go + 1.0) : 1;
        const M = p < 1 ? mixM(tickMatrix(tick, ROW.w, ROW.h, t), m, p) : m;
        const alpha = isTick ? lerp(1, fog, p) : arrive * fog;
        const taken = col === 1 && isBad >= 0 ? lift : 0;

        ctx.save();
        ctx.globalAlpha *= alpha;
        ctx.transform(...M);
        const red = isBad >= 0 ? hit : 0;
        const ok = isBad < 0 ? hit : 0;
        const base = isTick ? mix(C.text, C.panel, prog(p, 0.35, 0.95, smooth)) : C.panel;
        const fill = mix(mix(base, C.teal, ok * 0.2), C.red, red * 0.34);
        const edge = mix(mix(C.panelEdge, C.teal, ok), C.red, red);
        if (taken < 1) {
          rect(ctx, 0, 0, ROW.w, ROW.h, 16, { fill, stroke: rgba(edge, 0.5 + 0.5 * hit), lw: 4 + hit * 3 });
          const textA = prog(p, 0.7, 1, smooth) * clamp((s - 0.2) / 0.12);
          if (textA > 0.01) {
            const d = stock[k % stock.length];
            withAlpha(ctx, textA, () => {
              label(ctx, d.sku, 42, 78, 76, C.text);
              label(ctx, col === 1 && isBad >= 0 ? d.other : d.qty, ROW.w - 42, 78, 76, mix(C.text, '#FFFFFF', red), { align: 'right', weight: 600 });
            });
          }
        } else {
          rect(ctx, 4, 4, ROW.w - 8, ROW.h - 8, 16, { stroke: rgba(C.panelEdge, 0.6), lw: 4, dash: [22, 18] });
        }
        ctx.restore();
      }

      // the link that says "these two agree"
      if (isBad < 0 && hit > 0) {
        const a = left;
        const x1 = VX + (COLS[0] + ROW.w) * a.s;
        const x2 = VX + COLS[1] * a.s;
        withAlpha(ctx, fog * hit, () => {
          rect(ctx, lerp((x1 + x2) / 2, x1, hit), a.y - 7 * a.s, (x2 - x1) * hit, 14 * a.s, 7 * a.s, { fill: C.teal });
        });
      }
    }

    // scan line
    const sweepOn = prog(t, S.scanFrom, S.scanFrom + 0.25, smooth) * (1 - prog(t, S.scanTo - 0.35, S.scanTo, smooth));
    withAlpha(ctx, sweepOn, () => {
      const s = Z0 / (Z0 + Math.max(depth, -150));
      const y = horizon + K * s;
      glow(ctx, VX, y, 700 * s + 60, C.teal, 0.2);
      rect(ctx, VX - 910 * s, y - 5 * s, 1820 * s, 10 * s, 5, { fill: C.teal });
    });
    ctx.restore();
  }

  // ---------- review list ----------
  const open = prog(t, S.listAt + 0.05, S.listAt + 1.05);
  const headA = prog(t, S.listAt + 0.75, S.listAt + 1.2, settle) * (1 - prog(t, LIST_LEAVES - 0.35, LIST_LEAVES - 0.05, smooth));
  withAlpha(ctx, headA, () => label(ctx, 'review_list', TABLE.x + 32, TABLE.headY, 40, C.muted));

  // empty places left behind by the resolved rows
  for (let k = 0; k < RESOLVED.length; k++) {
    const slot = tableRow(S.review.rows - RESOLVED.length + k);
    const a = prog(t, S.resolveAt + 1.0 + k * 0.08, S.resolveAt + 1.5 + k * 0.08, smooth) * (1 - prog(t, LIST_LEAVES - 0.4, LIST_LEAVES, smooth));
    withAlpha(ctx, a, () => rect(ctx, slot.x, slot.y, slot.w, slot.h, 12, { stroke: rgba(C.teal, 0.75), lw: 3, dash: [16, 14] }));
  }

  for (let n = 0; n < S.review.rows; n++) {
    const f = flights[n];
    if (t < f.go) continue;
    const slot = stackSlot(n);
    const p = prog(t, f.go, f.land);
    const d = stock[bad[n] % stock.length];
    const cells = prog(t, S.listAt + 0.55, S.listAt + 1.05, smooth);

    if (p < 1) {
      // in flight from the floor: lift off, arc over, drop onto the stack
      const v = bad[n] * ROW.pitch - travel(f.go) - (travel(t) - travel(f.go)) * (1 - p);
      const { m } = rowMatrix(1, v, horizon);
      const M = mixM(m, [slot.w / ROW.w, 0, 0, slot.h / ROW.h, slot.x, slot.y], p);
      const up = Math.sin(Math.PI * Math.min(1, p * 1.02)) * lerp(70, 26, n / 9);
      ctx.save();
      ctx.translate(0, -up);
      ctx.transform(...M);
      rect(ctx, 0, 0, ROW.w, ROW.h, 16, { fill: mix(C.panel, C.red, lerp(0.34, 0.55, p)), stroke: C.red, lw: 6 });
      withAlpha(ctx, (1 - prog(p, 0, 0.4, smooth)) * clamp((m[0] - 0.2) / 0.12), () => {
        label(ctx, d.sku, 42, 78, 76, C.text);
        label(ctx, d.other, ROW.w - 42, 78, 76, C.text, { align: 'right', weight: 600 });
      });
      ctx.restore();
      continue;
    }

    const gone = RESOLVED.indexOf(n);
    const kept = KEPT.indexOf(n);
    let q = lerpRect(slot, tableRow(n), prog(t, S.listAt + 0.05 + n * 0.02, S.listAt + 0.95 + n * 0.02));
    let alpha = 1;
    let fixed = 0;
    if (gone >= 0) {
      const at = S.resolveAt + gone * 0.16;
      fixed = prog(t, at, at + 0.4);
      const away = prog(t, at + 0.55, at + 1.15, leave);
      q.x += away * 260;
      alpha = 1 - prog(t, at + 0.65, at + 1.1, smooth);
    } else {
      q.y = lerp(q.y, tableRow(kept).y, prog(t, S.resolveAt + 0.95 + kept * 0.03, S.resolveAt + 1.65 + kept * 0.03));
    }
    if (alpha <= 0) continue;
    withAlpha(ctx, alpha, () => {
      ctx.translate(q.x, q.y);
      const bodyRed = mix(C.panel, C.red, lerp(0.55, 0.13, open));
      rect(ctx, 0, 0, q.w, q.h, q.r, { fill: mix(bodyRed, mix(C.panel, C.teal, 0.3), fixed), stroke: mix(C.red, C.teal, fixed), lw: 3 });
      withAlpha(ctx, cells, () => {
        const y = q.h / 2 + 14;
        label(ctx, d.sku, 32, y, 40, C.text);
        label(ctx, d.qty, 500, y, 40, C.muted, { align: 'right' });
        withAlpha(ctx, 1 - prog(fixed, 0, 0.45, smooth), () => label(ctx, d.other, 720, y, 40, mix(C.red, '#FFFFFF', 0.4), { align: 'right', weight: 600 }));
        withAlpha(ctx, prog(fixed, 0.55, 1, smooth), () => label(ctx, d.qty, 720, y, 40, C.text, { align: 'right', weight: 600 }));
        check(ctx, q.w - 58, q.h / 2 - 2, 40, fixed, C.teal, 7);
      });
    });
  }
}
