// Scenes 1 and 2: a messy stream of rows, then the same rows snapped into a table.
import { scenes } from '../../video.config.mjs';
import { C, TABLE, clamp, glow, inOut, label, leave, lerp, mix, moreOrders, orders, prog, rect, rgba, rng, settle, smooth, tableRow, withAlpha } from '../lib.mjs';

const { hook, intro } = scenes;
const LATE = { 3: '09:52:31', 7: '11:08:46' };
const WRONG = { 1: 'NULL', 5: '-380', 8: '99,999' };
const DOUBLED = [2, 6, 9];
export const HANDOFF = 9.8; // the pipeline scene picks the rows up here

const r = rng(77);
const messy = orders.map((_, i) => ({
  dx: 34 + r() * 150 + (LATE[i] ? 20 : 0),
  dy: (r() - 0.5) * 62,
  rot: (0.035 + r() * 0.075) * (r() > 0.5 ? 1 : -1),
  s: 0.86 + r() * 0.24,
  from: 900 + r() * 700,
  at: LATE[i] ? hook.lateRowsAt + (i === 7 ? 0.3 : 0) : -1.0 + i * 0.09 + r() * 0.25,
  dur: LATE[i] ? 1.35 : 1.15,
  wob: r() * 6.28,
}));

// Rows further away and nearer than the table, for depth. They never stop streaming.
const drift = Array.from({ length: 26 }, (_, i) => {
  const near = i % 9 === 4;
  return {
    near,
    s: near ? 1.5 + r() * 0.3 : 0.4 + r() * 0.3,
    y: near ? [40, 1010, 560][Math.floor(i / 9)] : 60 + r() * 960,
    x0: r() * 2900,
    v: near ? 520 : 130 + r() * 120,
    row: orders[Math.floor(r() * 10)],
    rot: (r() - 0.5) * 0.14,
    blur: near ? 9 : 2 + r() * 2.5,
  };
});

// Blur is slow, so each soft row is drawn once and reused on every frame.
const soft = new Map();
function softRow(d) {
  if (soft.has(d)) return soft.get(d);
  const pad = 40;
  const make = () => Object.assign(document.createElement('canvas'), { width: TABLE.w * d.s + pad * 2, height: TABLE.h * d.s + pad * 2 });
  const sharp = make();
  const a = sharp.getContext('2d');
  a.translate(pad, pad);
  a.scale(d.s, d.s);
  drawRow(a, d.row, TABLE.w, TABLE.h);
  const out = make();
  const b = out.getContext('2d');
  b.filter = `blur(${d.blur}px)`;
  b.drawImage(sharp, 0, 0);
  const res = { img: out, pad };
  soft.set(d, res);
  return res;
}

/** Draws one row with its top-left corner at 0,0. */
export function drawRow(ctx, row, w, h, { a = 1, timeText, timeBad = 0, qtyText, qtyBad = 0, edge = C.panelEdge, edgeA = 0.55, fill = C.panel, r: rad = 12 } = {}) {
  rect(ctx, 0, 0, w, h, rad, { fill, stroke: rgba(edge, edgeA), lw: 2 });
  rowCells(ctx, row, w, h, a, { timeText, timeBad, qtyText, qtyBad });
}

export function rowCells(ctx, row, w, h, a, { timeText, timeBad = 0, qtyText, qtyBad = 0 } = {}) {
  withAlpha(ctx, a, () => {
    const y = h / 2 + 14;
    label(ctx, row.id, 32, y, 40, C.text);
    label(ctx, timeText ?? row.time, 270, y, 40, mix(C.muted, C.red, timeBad));
    label(ctx, row.sku, 482, y, 40, C.muted);
    if (qtyBad > 0) rect(ctx, w - 190, 8, 178, h - 16, 8, { fill: mix(C.panel, C.red, 0.8 * qtyBad) });
    label(ctx, qtyText ?? row.qty, w - 30, y, 40, mix(C.text, '#FFFFFF', qtyBad), { align: 'right', weight: 600 });
  });
}

export function drawTable(ctx, t, { dim = true } = {}) {
  if (t > HANDOFF) return;

  // --- depth layers
  const calm = prog(t, intro.snapAt, intro.snapAt + 1.1);
  for (const d of drift) {
    const travel = d.v * (t + 1) - calm * 40;
    const x = 2300 - ((d.x0 + travel) % 2900);
    if (calm >= 1) break;
    const alpha = (d.near ? 0.55 : 0.8) * (1 - calm) * (d.near ? prog(t, 0.2, 1) : 1);
    withAlpha(ctx, alpha, () => {
      ctx.translate(x, d.y);
      ctx.rotate(d.rot * (1 - calm));
      const q = softRow(d);
      ctx.drawImage(q.img, -q.pad, -q.pad);
    });
  }

  // --- the ten rows that matter
  const sweep = prog(t, intro.snapAt + 0.1, intro.snapAt + 1.2, smooth);
  const sweepY = lerp(TABLE.top - 90, TABLE.top + 10 * TABLE.pitch + 10, sweep);
  const place = (i, landed) => {
    const m = messy[i];
    const inP = landed ? 1 : prog(t, m.at, m.at + m.dur, settle);
    const snap = prog(t, intro.snapAt + i * 0.055, intro.snapAt + 0.75 + i * 0.055);
    const slot = tableRow(i);
    const live = (1 - snap) * 1;
    const x = slot.x + (m.dx + (1 - inP) * m.from - t * 13 + Math.sin(t * 1.1 + m.wob) * 7) * live;
    const y = slot.y + (m.dy + Math.sin(t * 0.9 + m.wob * 2) * 6) * live;
    return { x, y, rot: m.rot * live, s: lerp(m.s, 1, snap), snap, inP };
  };
  const at = (p, dx, dy, fn) => {
    ctx.save();
    ctx.translate(p.x + dx + TABLE.w / 2, p.y + dy + TABLE.h / 2);
    ctx.rotate(p.rot);
    ctx.scale(p.s, p.s);
    ctx.translate(-TABLE.w / 2, -TABLE.h / 2);
    fn();
    ctx.restore();
  };

  // column names, once the table is a table
  const headA = prog(t, intro.snapAt + 0.55, intro.snapAt + 1.15, settle) * (1 - prog(t, HANDOFF - 0.3, HANDOFF - 0.02, smooth));
  withAlpha(ctx, headA, () => {
    const y = TABLE.headY + (1 - headA) * 14;
    label(ctx, 'order_id', TABLE.x + 32, y, 40, C.muted);
    label(ctx, 'loaded_at', TABLE.x + 270, y, 40, C.muted);
    label(ctx, 'sku', TABLE.x + 482, y, 40, C.muted);
    label(ctx, 'qty', TABLE.x + TABLE.w - 30, y, 40, C.muted, { align: 'right' });
  });

  // once it is clean, new rows keep arriving, one at a time and on time
  const scroll = intro.newRowsAt.reduce((n, a) => n + prog(t, a, a + 0.6), 0);
  if (scroll > 0) {
    const all = [...orders, ...moreOrders];
    for (let i = 0; i < 10 + Math.ceil(scroll); i++) {
      const at0 = i - scroll;
      if (at0 <= -1) continue;
      const fresh = i >= 10 ? prog(t, intro.newRowsAt[i - 10], intro.newRowsAt[i - 10] + 0.55, smooth) : 1;
      const glowUp = i >= 10 ? fresh * (1 - prog(t, intro.newRowsAt[i - 10] + 0.55, intro.newRowsAt[i - 10] + 1.3, smooth)) : 0;
      withAlpha(ctx, clamp(1 + at0 * 1.7) ** 2 * fresh, () => {
        ctx.translate(TABLE.x, TABLE.top + at0 * TABLE.pitch);
        drawRow(ctx, all[i], TABLE.w, TABLE.h, { edge: mix(C.panelEdge, C.teal, glowUp), edgeA: 0.55 + glowUp * 0.45 });
      });
    }
    return;
  }

  // the holes that late rows leave while everyone waits for them
  for (const i of Object.keys(LATE).map(Number)) {
    const wait = prog(t, 0.25, 0.7, smooth) * (1 - prog(t, messy[i].at + 0.45, messy[i].at + 1.0, smooth));
    withAlpha(ctx, wait, () =>
      at(place(i, true), 0, 0, () => rect(ctx, 2, 2, TABLE.w - 4, TABLE.h - 4, 12, { fill: rgba(C.red, 0.08), stroke: C.red, lw: 4, dash: [20, 15] })),
    );
  }

  orders.forEach((row, i) => {
    const p = place(i);
    if (p.inP <= 0) return;
    const wrong = WRONG[i] ? prog(t, hook.wrongCellsAt + i * 0.05, hook.wrongCellsAt + i * 0.05 + 0.4) : 0;
    const fix = prog(t, intro.snapAt + 0.35 + i * 0.055, intro.snapAt + 0.75 + i * 0.055, smooth);
    // the text swaps while it is faded down, so a wrong value never pops
    const swap = dim && (WRONG[i] || LATE[i]) ? 1 - Math.sin(Math.PI * clamp(fix)) * 0.85 : 1;
    const lit = Math.max(0, 1 - Math.abs(p.y + 33 - sweepY) / 90) * Math.sin(Math.PI * sweep);

    if (DOUBLED.includes(i)) {
      const k = prog(t, hook.doubledRowsAt + DOUBLED.indexOf(i) * 0.13, hook.doubledRowsAt + 0.65 + DOUBLED.indexOf(i) * 0.13);
      const back = prog(t, intro.snapAt, intro.snapAt + 0.55);
      withAlpha(ctx, k * (1 - prog(t, intro.snapAt + 0.3, intro.snapAt + 0.6, smooth)), () =>
        at(p, 84 * k * (1 - back), 50 * k * (1 - back), () => drawRow(ctx, row, TABLE.w, TABLE.h, { edge: C.red, edgeA: 0.95, fill: mix(C.panel, C.red, 0.16) })),
      );
    }

    at(p, 0, 0, () => {
      ctx.shadowColor = 'rgba(3,8,18,.55)';
      ctx.shadowBlur = 26 * (1 - p.snap);
      ctx.shadowOffsetY = 12 * (1 - p.snap);
      rect(ctx, 0, 0, TABLE.w, TABLE.h, 12, { fill: C.panel });
      ctx.shadowColor = 'transparent';
      drawRow(ctx, row, TABLE.w, TABLE.h, {
        a: swap,
        timeText: LATE[i] && fix < 0.5 ? LATE[i] : row.time,
        timeBad: LATE[i] ? 1 - fix : 0,
        qtyText: WRONG[i] && wrong > 0.5 && fix < 0.5 ? WRONG[i] : row.qty,
        qtyBad: wrong * (1 - fix),
        edge: mix(C.panelEdge, C.teal, lit),
        edgeA: 0.55 + lit * 0.45,
      });
    });
  });

  // the teal line that puts everything in order
  withAlpha(ctx, Math.sin(Math.PI * sweep), () => {
    glow(ctx, TABLE.x + TABLE.w / 2, sweepY, 420, C.teal, 0.16);
    rect(ctx, TABLE.x - 24, sweepY - 3, TABLE.w + 48, 6, 3, { fill: C.teal });
  });
}

/** Darkens the left side so the hook text always has contrast. */
export function hookScrim(ctx, t) {
  const a = 1 - prog(t, intro.snapAt, intro.snapAt + 0.9, leave);
  if (a <= 0) return;
  const g = ctx.createLinearGradient(0, 0, 1240, 0);
  g.addColorStop(0, rgba(C.bg, 0.94 * a));
  g.addColorStop(0.58, rgba(C.bg, 0.86 * a));
  g.addColorStop(1, rgba(C.bg, 0));
  ctx.fillStyle = g;
  ctx.fillRect(-60, -60, 1300, 1200);
}
export { inOut };
