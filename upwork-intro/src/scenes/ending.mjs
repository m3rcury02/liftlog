// Scenes 7 and 8: blocks become chips, and the one empty slot opens into the closing card.
import { font, scenes } from '../../video.config.mjs';
import { C, clamp, glow, label, lerp, lerpRect, mix, orders, prog, rect, rgba, settle, smooth, withAlpha } from '../lib.mjs';
import { BLOCKS_LEAVE, finalBlock } from './automation.mjs';
import { drawRow } from './table.mjs';

const S = scenes.stack;
const E = scenes.close;
const G = { x: 110, y: 122, w: 1700, h: 836, cols: 3, rows: 4, gap: 24 };
const cw = (G.w - G.gap * (G.cols - 1)) / G.cols;
const ch = (G.h - G.gap * (G.rows - 1)) / G.rows;
const cell = (i) => ({ x: G.x + (i % G.cols) * (cw + G.gap), y: G.y + Math.floor(i / G.cols) * (ch + G.gap), w: cw, h: ch, r: 22 });
const SLOTS = G.cols * G.rows;
const FREE = SLOTS - 1;
const CARD = { x: G.x, y: G.y, w: G.w, h: G.h, r: 30 };
// the six teal blocks go to the first six chips, the rest grow out of the empty outlines
const source = (i) => (i < 6 ? i : [16, 19, 22, 33, 36, 39][i - 6]);

export function drawStack(ctx, t) {
  if (t < BLOCKS_LEAVE || t > E.openAt + 0.8) return;
  const leaveP = prog(t, E.openAt, E.openAt + 0.7);

  // outlines nobody needs any more
  const oldA = 1 - prog(t, BLOCKS_LEAVE, BLOCKS_LEAVE + 0.45, smooth);
  if (oldA > 0)
    for (let k = 6; k < 40; k++) {
      const q = finalBlock(k);
      withAlpha(ctx, oldA, () => rect(ctx, q.x + 2, q.y + 2, q.w - 4, q.h - 4, q.r, { stroke: rgba(C.panelEdge, 0.85), lw: 3 }));
    }

  for (let i = SLOTS - 1; i >= 0; i--) {
    if (i === FREE && t >= E.openAt) continue;
    const go = BLOCKS_LEAVE + (i % G.cols) * 0.05 + Math.floor(i / G.cols) * 0.09;
    const p = prog(t, go, go + 1.0);
    const a = finalBlock(source(i));
    const q = lerpRect(a, cell(i), p);
    q.y -= Math.sin(Math.PI * p) * 36;
    const teal = i < 6;
    const bodyA = teal ? 1 : prog(p, 0.05, 0.5, smooth);
    // on the way out the chips fall back into the distance
    const c = { x: 960, y: 540 };
    const s = 1 - leaveP * 0.16;
    ctx.save();
    ctx.translate(c.x, c.y);
    ctx.scale(s, s);
    ctx.translate(-c.x, -c.y);
    ctx.globalAlpha *= bodyA * (1 - prog(t, E.openAt + 0.02, E.openAt + 0.55, smooth));
    if (i === FREE) {
      rect(ctx, q.x, q.y, q.w, q.h, q.r, { fill: rgba(C.teal, 0.07 * p), stroke: C.teal, lw: 5 });
    } else {
      const lit = sheen(t, i);
      rect(ctx, q.x, q.y, q.w, q.h, q.r, {
        fill: mix(teal ? C.teal : C.panel, C.panel, prog(p, 0.25, 0.95, smooth)),
        stroke: mix(C.panelEdge, C.teal, lit),
        lw: 3 + lit * 2,
      });
      withAlpha(ctx, prog(p, 0.6, 1, smooth), () =>
        label(ctx, S.chips[i], q.x + q.w / 2, q.y + q.h / 2 + S.chipSize * (q.w / cw) * 0.34, S.chipSize * (q.w / cw), C.text, { align: 'center', weight: font.headline, tracking: -1 }),
      );
    }
    ctx.restore();
  }
}

/** One slow pass of light that ends on the empty slot. */
const sheen = (t, i) => {
  const c = i % G.cols;
  const r = Math.floor(i / G.cols);
  const at = 44.9 + (c + r) * 0.28;
  return Math.sin(Math.PI * clamp((t - at) / 1.0)) ** 2 * 0.9;
};

export function drawClose(ctx, t) {
  if (t < E.openAt) return;
  const p = prog(t, E.openAt, E.openAt + 1.0);
  const q = lerpRect(cell(FREE), CARD, p);
  rect(ctx, q.x, q.y, q.w, q.h, q.r, { fill: mix(C.bgLift, C.panel, 0.25 * (1 - p)), stroke: mix(C.teal, C.panelEdge, prog(t, E.openAt + 0.7, E.openAt + 1.7, smooth)), lw: lerp(5, 3, p) });

  // "your data problem": one bad row arrives, is put right, and becomes the line above the name
  const inP = prog(t, E.rowIn, E.rowIn + 1.1, settle);
  if (inP <= 0) return;
  const fix = prog(t, E.rowFixed, E.rowFixed + 0.7);
  const thin = prog(t, E.rowToLine, E.rowToLine + 0.75);
  const row = orders[4];
  const w = lerp(880, CARD.w - 140, thin);
  const h = lerp(88, 6, thin);
  const x = lerp(2100, 180, inP) + (1 - fix) * 46;
  const y = lerp(672, 716, thin) + (1 - fix) * 8;
  ctx.save();
  ctx.translate(x + w / 2, y + h / 2);
  ctx.rotate((1 - fix) * 0.022);
  ctx.translate(-w / 2, -h / 2);
  const text = 1 - prog(t, E.rowToLine - 0.05, E.rowToLine + 0.3, smooth);
  const swap = 1 - Math.sin(Math.PI * fix) * 0.85;
  const tone = mix(C.red, C.teal, fix);
  drawRow(ctx, row, w, h, {
    a: text * swap,
    qtyText: fix < 0.5 ? 'NULL' : row.qty,
    qtyBad: 1 - fix,
    timeText: fix < 0.5 ? '09:52:31' : row.time,
    timeBad: 1 - fix,
    edge: tone,
    edgeA: 1,
    fill: mix(mix(C.panel, tone, 0.14), C.teal, thin),
    r: lerp(14, 3, thin),
  });
  ctx.restore();
  withAlpha(ctx, Math.sin(Math.PI * fix) * 0.8, () => glow(ctx, x + w / 2, y + h / 2, 420, C.teal, 0.14));
}
