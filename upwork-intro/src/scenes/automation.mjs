// Scene 6: the bar splits into files, a reader turns each into a row, rules tick or reject it.
// Then the five good rows split into 40 one-minute blocks and 34 of them go.
import { scenes } from '../../video.config.mjs';
import { C, check, clamp, files, glow, label, leave, lerp, lerpRect, mix, prog, rect, rgba, settle, smooth, withAlpha } from '../lib.mjs';
import { BAR, BAR_FACE, BAR_LEAVES, block, keptWidth } from './cost.mjs';

const S = scenes.automation;
export const BLOCKS_LEAVE = scenes.stack.settleFrom;

const N = files.length;
const REJECT = 3;
const DOC = { w: 300, h: 392, x: 236, y: 474 }; // front of the pile
const BEAM = { x: 800, y0: 404, y1: 936 };
const ROWS = { x: 890, w: 920, h: 74, pitch: 91, top: 400 };
const slot = (i) => ({ x: ROWS.x, y: ROWS.top + i * ROWS.pitch, w: ROWS.w, h: ROWS.h, r: 12 });
const readAt = (j) => S.readFrom + j * S.readEvery;
const ROW_TIME = 0.95;


function page(ctx, f, w, h, a) {
  // drawn at 0,0; a fades the contents in after the slab has become a page
  if (a <= 0) return;
  withAlpha(ctx, a, () => {
    ctx.scale(w / DOC.w, h / DOC.h);
    rect(ctx, 28, 30, 116, 20, 6, { fill: rgba(C.ink, 0.75) });
    rect(ctx, 28, 62, 180, 12, 5, { fill: rgba(C.ink, 0.25) });
    label(ctx, f.id, 28, 136, 40, C.ink, { weight: 650 });
    label(ctx, f.date, 28, 190, 40, C.ink);
    for (const [y, lw] of [[222, 244], [246, 210], [270, 232]]) rect(ctx, 28, y, lw, 11, 5, { fill: rgba(C.ink, 0.22) });
    rect(ctx, 28, 306, 244, 3, 1, { fill: rgba(C.ink, 0.4) });
    label(ctx, f.amount, 272, 358, 40, C.ink, { align: 'right', weight: 650 });
  });
}

/** 40 blocks: 8 across, 5 down, cut straight out of the five rows. */
const GRID = { cols: 8, rows: 5 };
const blockRect = (k, open) => {
  const c = k % GRID.cols;
  const row = Math.floor(k / GRID.cols);
  const s = slot(row);
  const cut = { x: s.x + (c * s.w) / GRID.cols, y: s.y, w: s.w / GRID.cols, h: s.h, r: 2 };
  const pitch = 116;
  const spread = { x: ROWS.x + c * (ROWS.w / GRID.cols) + 6, y: 250 + row * pitch, w: ROWS.w / GRID.cols - 12, h: pitch - 12, r: 14 };
  return lerpRect(cut, spread, open);
};
export const finalBlock = (k) => blockRect(k, 1);

export function drawAutomation(ctx, t) {
  if (t < BAR_LEAVES || t > BLOCKS_LEAVE) return;

  // ---------- reader ----------
  const beamA = prog(t, S.readFrom - 0.45, S.readFrom + 0.1) * (1 - prog(t, readAt(N) + 0.3, readAt(N) + 0.8, smooth));
  withAlpha(ctx, beamA, () => {
    const mid = (BEAM.y0 + BEAM.y1) / 2;
    const half = ((BEAM.y1 - BEAM.y0) / 2) * beamA;
    glow(ctx, BEAM.x, mid, 330, C.teal, 0.22);
    rect(ctx, BEAM.x - 5, mid - half, 10, half * 2, 5, { fill: C.teal });
  });

  // ---------- files ----------
  for (let j = N - 1; j >= 0; j--) {
    const born = BAR_LEAVES + Math.min(j, 4) * 0.05;
    const p = prog(t, born, born + 0.95);
    // how many files have already left the pile decides how far back this one sits
    let back = 0;
    for (let q = 0; q < j; q++) back += 1 - prog(t, readAt(q) - 0.05, readAt(q) + 0.5);
    const depth = Math.min(back, 5);
    const sc = 1 - depth * 0.07;
    const pile = {
      x: DOC.x + (DOC.w * (1 - sc)) / 2 - depth * 25,
      y: DOC.y - depth * 27,
      w: DOC.w * sc,
      h: DOC.h * sc,
      r: 14,
    };
    const seg = keptWidth / 5;
    const from = j < 5 ? { x: BAR.x + j * seg, y: BAR.y, w: seg + 0.6, h: BAR.h, r: 0 } : { x: -420, y: 420, w: DOC.w, h: DOC.h, r: 14 };
    const q = lerpRect(from, pile, p);
    q.y -= Math.sin(Math.PI * p) * (30 + j * 14);
    const go = prog(t, readAt(j), readAt(j) + ROW_TIME, (x) => smooth(x));
    q.x += go * (BEAM.x + 30 - DOC.x);
    if (go > 0 && q.x > BEAM.x) continue;
    ctx.save();
    if (go > 0) {
      ctx.beginPath();
      ctx.rect(-400, -100, BEAM.x + 400, 1300);
      ctx.clip();
    }
    ctx.translate(q.x, q.y);
    ctx.shadowColor = 'rgba(3,8,18,.5)';
    ctx.shadowBlur = 24 * p;
    ctx.shadowOffsetY = 10 * p;
    const shade = clamp(depth * 0.16);
    if (p < 0.6) {
      ctx.shadowColor = 'transparent';
      block(ctx, 0, 0, q.w, q.h, BAR_FACE, 1 - prog(p, 0, 0.6, smooth), j < 4 ? prog(p, 0.02, 0.4, smooth) : 1);
    }
    rect(ctx, 0, 0, q.w, q.h, q.r, { fill: mix(mix(BAR_FACE, C.text, p), C.panel, shade * p) });
    ctx.shadowColor = 'transparent';
    if (j < 5 && p < 0.4) {
      // the bar's percent marks fade as it comes apart
      for (let k = 1; k < 100; k++) {
        const x = (k * BAR.w) / 100 - j * seg;
        if (x <= 0 || x >= seg - 2) continue;
        const tall = k % 10 === 0;
        ctx.fillStyle = rgba(C.ink, (tall ? 0.5 : 0.13) * (1 - prog(p, 0, 0.4, smooth)));
        ctx.fillRect((x * q.w) / seg - (tall ? 2 : 1), 0, tall ? 4 : 2, q.h);
      }
    }
    page(ctx, files[j], q.w, q.h, prog(p, 0.55, 1, smooth) * (1 - shade * 0.6));
    ctx.restore();
  }

  // ---------- rows ----------
  const cutP = prog(t, S.minutesAt, S.minutesAt + 0.75);
  // places waiting to be filled, so the right half has a job from the first second
  if (cutP <= 0)
    for (let j = 0; j < N - 1; j++) {
      const s = slot(j);
      const a = prog(t, S.readFrom - 0.5 + j * 0.07, S.readFrom + 0.1 + j * 0.07) * (1 - prog(t, readAt(j < REJECT ? j : j + 1) + 0.9, readAt(j < REJECT ? j : j + 1) + 1.25, smooth));
      withAlpha(ctx, a, () => rect(ctx, s.x + 2, s.y + 2, s.w - 4, s.h - 4, 12, { stroke: rgba(C.muted, 0.5), lw: 3, dash: [16, 14] }));
    }

  for (let j = 0; j < N; j++) {
    const at = readAt(j) + 0.42;
    const out = prog(t, at, at + 0.85, settle);
    if (out <= 0 || cutP > 0) continue;
    const bad = j === REJECT;
    const rule = prog(t, at + S.rulesAfter, at + S.rulesAfter + 0.4);
    const home = slot(j);
    const closeUp = prog(t, readAt(REJECT) + 0.42 + S.rulesAfter + 0.75, readAt(REJECT) + 0.42 + S.rulesAfter + 1.35);
    let x = lerp(BEAM.x - ROWS.w, home.x, out);
    let y = lerp(lerp(DOC.y + 150, home.y, 0.55), home.y, out);
    let a = 1;
    if (j > REJECT) y = lerp(y, slot(j - 1).y, closeUp);
    if (bad) {
      const drop = prog(t, at + S.rulesAfter + 0.45, at + S.rulesAfter + 1.05, leave);
      x += drop * 240;
      a = 1 - prog(t, at + S.rulesAfter + 0.5, at + S.rulesAfter + 0.98, smooth);
    }
    withAlpha(ctx, a, () => {
      ctx.beginPath();
      ctx.rect(BEAM.x + 5, 0, 1400, 1080);
      if (out < 1) ctx.clip();
      ctx.translate(x, y);
      const tone = bad ? C.red : C.teal;
      rect(ctx, 0, 0, home.w, home.h, 12, { fill: mix(C.panel, tone, rule * (bad ? 0.26 : 0.1)), stroke: mix(rowEdge, tone, rule * (bad ? 1 : 0.55)), lw: 3 });
      {
        const f = files[j];
        const ty = home.h / 2 + 14;
        label(ctx, f.id, 32, ty, 42, C.text);
        label(ctx, f.date, 360, ty, 42, C.muted);
        label(ctx, bad ? '0.00' : f.amount, 740, ty, 42, bad ? mix(C.text, C.red, rule) : C.text, { align: 'right', weight: 600 });
        if (bad) cross(ctx, home.w - 66, home.h / 2, 28, rule, C.red);
        else check(ctx, home.w - 66, home.h / 2 - 2, 44, rule, C.teal, 8);
      }
    });
  }

  // ---------- 40 minutes, then 6 ----------
  if (cutP > 0) {
    const total = S.minutesBefore;
    for (let k = total - 1; k >= 0; k--) {
      const c = k % GRID.cols;
      const open = prog(t, S.minutesAt + c * 0.02, S.minutesAt + 0.85 + c * 0.02);
      const q = blockRect(k, open);
      const stays = k < S.minutesAfter;
      const order = (total - 1 - k) / (total - S.minutesAfter - 1);
      const at = lerp(S.dropFrom, S.dropTo - 0.55, clamp(order));
      const drop = stays ? 0 : prog(t, at, at + 0.6);
      const win = stays ? prog(t, S.dropTo - 0.35, S.dropTo + 0.35) : 0;
      const fill = mix(mix(mix(C.panel, C.teal, 0.1), BAR_FACE, open), C.teal, win);
      withAlpha(ctx, drop, () => rect(ctx, q.x + 2, q.y + 2, q.w - 4, q.h - 4, q.r, { stroke: rgba(C.panelEdge, 0.85), lw: 3 }));
      if (drop < 1) {
        withAlpha(ctx, 1 - prog(drop, 0.3, 1, smooth), () => {
          const s = 1 - drop * 0.75;
          rect(ctx, q.x + (q.w * (1 - s)) / 2, q.y + (q.h * (1 - s)) / 2 - drop * 26, q.w * s, q.h * s, q.r * s, { fill });
        });
      }
    }
    // the rows' data and outline let go while the cuts appear
    const hold = 1 - prog(t, S.minutesAt, S.minutesAt + 0.42, smooth);
    if (hold > 0)
      files.filter((_, j) => j !== REJECT).forEach((f, row) => {
        const s = slot(row);
        const drift = blockRect(row * GRID.cols, prog(t, S.minutesAt, S.minutesAt + 0.85));
        withAlpha(ctx, hold, () => {
          ctx.translate(s.x, drift.y + drift.h / 2 - s.h / 2);
          rect(ctx, 0, 0, s.w, s.h, 12, { stroke: mix(rowEdge, C.teal, 0.55), lw: 3 });
          const ty = s.h / 2 + 14;
          label(ctx, f.id, 32, ty, 42, C.text);
          label(ctx, f.date, 360, ty, 42, C.muted);
          label(ctx, f.amount, 740, ty, 42, C.text, { align: 'right', weight: 600 });
          check(ctx, s.w - 66, s.h / 2 - 2, 44, 1, C.teal, 8);
        });
      });
  }
}

const rowEdge = mix(C.panel, C.panelEdge, 0.55);

function cross(ctx, x, y, size, p, color) {
  if (p <= 0) return;
  const d = (size / 2) * p;
  ctx.beginPath();
  ctx.moveTo(x - d, y - d);
  ctx.lineTo(x + d, y + d);
  ctx.moveTo(x + d, y - d);
  ctx.lineTo(x - d, y + d);
  ctx.strokeStyle = color;
  ctx.lineWidth = 8;
  ctx.lineCap = 'round';
  ctx.stroke();
}
