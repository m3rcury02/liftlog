// Scene 5: the remaining review rows line up into one cost bar, which gets 27% shorter, to scale.
import { scenes } from '../../video.config.mjs';
import { C, clamp, label, lerp, lerpRect, mix, prog, rect, rgba, rng, smooth, withAlpha } from '../lib.mjs';
import { LIST_LEAVES, REVIEW_ROWS } from './reconcile.mjs';

const S = scenes.cost;
export const BAR_LEAVES = 33.55; // the automation scene picks the bar up here
export const BAR = { x: 110, y: 610, w: 1666, h: 270 }; // the lit side adds 34 px on the right
const DEPTH = { x: 34, y: -34 };
export const keptWidth = BAR.w * (1 - S.cutPercent / 100);

const r = rng(9);
const chip = Array.from({ length: 100 }, () => ({ a: r(), b: r(), c: r() }));

/** A solid block with a lit top and a dark end. */
export function block(ctx, x, y, w, h, face, k = 1, sideA = 1) {
  if (w <= 0.5) return;
  const dx = DEPTH.x * k;
  const dy = DEPTH.y * k;
  if (k > 0.01) {
    ctx.beginPath();
    ctx.moveTo(x, y);
    ctx.lineTo(x + dx, y + dy);
    ctx.lineTo(x + w + dx, y + dy);
    ctx.lineTo(x + w, y);
    ctx.closePath();
    ctx.fillStyle = mix(face, '#FFFFFF', 0.45);
    ctx.fill();
    ctx.save();
    ctx.globalAlpha *= sideA;
    ctx.beginPath();
    ctx.moveTo(x + w, y);
    ctx.lineTo(x + w + dx, y + dy);
    ctx.lineTo(x + w + dx, y + h + dy);
    ctx.lineTo(x + w, y + h);
    ctx.closePath();
    ctx.fillStyle = mix(face, C.bg, 0.55);
    ctx.fill();
    ctx.restore();
  }
  ctx.fillStyle = face;
  ctx.fillRect(x, y, w, h);
}
export const BAR_FACE = '#C9D4E3';

export function drawCost(ctx, t) {
  if (t < LIST_LEAVES || t > BAR_LEAVES + 0.7) return;
  const n = REVIEW_ROWS.length;
  const landed = LIST_LEAVES + (n - 1) * 0.045 + 0.95;
  const solid = prog(t, landed, landed + 0.6);
  const away = prog(t, BAR_LEAVES - 0.1, BAR_LEAVES + 0.6, smooth);
  const shrink = prog(t, S.shrinkFrom, S.shrinkTo, smooth);
  const w = lerp(BAR.w, keptWidth, shrink);

  // the part that is no longer paid for
  withAlpha(ctx, prog(t, S.shrinkFrom, S.shrinkFrom + 0.5, smooth) * (1 - away), () => {
    const x = BAR.x + w + 14;
    const gw = BAR.x + BAR.w - x;
    if (gw <= 4) return;
    rect(ctx, x, BAR.y, gw, BAR.h, 10, { fill: rgba(C.teal, 0.1), stroke: C.teal, lw: 4, dash: [18, 14] });
  });

  // slices coming off the end, one per percent
  for (let k = 0; k < S.cutPercent; k++) {
    const edge = 1 - (k + 1) / S.cutPercent;
    // find when the bar's end passes this slice
    const at = S.shrinkFrom + (S.shrinkTo - S.shrinkFrom) * inverseSmooth(1 - edge);
    const age = clamp((t - at) / 1.0);
    if (age <= 0 || age >= 1) continue;
    const c = chip[k];
    const sw = BAR.w / 100;
    const x = BAR.x + BAR.w - (k + 1) * sw;
    const e = smooth(age);
    withAlpha(ctx, (1 - prog(age, 0.35, 1, smooth)) * 0.95, () => {
      ctx.translate(x + sw / 2 + e * (40 + c.a * 90), BAR.y + BAR.h / 2 - e * (70 + c.b * 150));
      ctx.rotate(e * (c.c - 0.35) * 0.8);
      ctx.scale(1 - e * 0.35, 1 - e * 0.35);
      rect(ctx, -sw / 2 + 1, -BAR.h / 2, sw - 2, BAR.h, 3, { fill: mix(BAR_FACE, C.teal, prog(age, 0, 0.5, smooth)) });
    });
  }

  if (t >= BAR_LEAVES) return;

  if (t < landed) {
    REVIEW_ROWS.forEach((row, i) => {
      const go = LIST_LEAVES + i * 0.045;
      const p = prog(t, go, go + 0.95);
      const seg = BAR.w / n;
      const q = lerpRect(row, { x: BAR.x + i * seg, y: BAR.y, w: seg + 0.6, h: BAR.h, r: lerp(12, 0, p) }, p);
      const face = mix(mix(C.panel, C.red, 0.13), BAR_FACE, prog(p, 0.15, 0.85, smooth));
      ctx.save();
      ctx.translate(q.x, q.y - Math.sin(Math.PI * p) * 40);
      rect(ctx, 0, 0, q.w, q.h, q.r, { fill: face, stroke: rgba(C.red, 1 - prog(p, 0.1, 0.6, smooth)), lw: 3 });
      withAlpha(ctx, 1 - prog(p, 0.04, 0.36, smooth), () => {
        ctx.scale(q.w / row.w, 1);
        const y = q.h / 2 + 14;
        label(ctx, row.data.sku, 32, y, 40, C.text);
        label(ctx, row.data.qty, 500, y, 40, C.muted, { align: 'right' });
        label(ctx, row.data.other, 720, y, 40, mix(C.red, '#FFFFFF', 0.4), { align: 'right', weight: 600 });
      });
      ctx.restore();
    });
    return;
  }
  {
    block(ctx, BAR.x, BAR.y, w, BAR.h, BAR_FACE, solid);
    // one slice per percent, so the cut can be counted
    for (let k = 1; k < 100; k++) {
      const x = BAR.x + (k * BAR.w) / 100;
      if (x > BAR.x + w - 3) break;
      const tall = k % 10 === 0;
      ctx.fillStyle = rgba(C.ink, (tall ? 0.5 : 0.13) * solid);
      ctx.fillRect(x - (tall ? 2 : 1), BAR.y, tall ? 4 : 2, BAR.h);
    }
  }
}

function inverseSmooth(v) {
  let lo = 0;
  let hi = 1;
  for (let i = 0; i < 18; i++) {
    const m = (lo + hi) / 2;
    if (smooth(m) < v) lo = m;
    else hi = m;
  }
  return (lo + hi) / 2;
}
