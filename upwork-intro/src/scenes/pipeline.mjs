// Scene 3: rows become six databases, databases feed one lakehouse, the lakehouse becomes a clock.
import { scenes } from '../../video.config.mjs';
import { C, clamp, glow, inOut, lerp, lerpRect, mix, moreOrders, orders, prog, rect, rgba, settle, smooth, tableRow, withAlpha } from '../lib.mjs';
import { HANDOFF, rowCells } from './table.mjs';

const S = scenes.pipeline;
export const TICKS_LEAVE = 19.7; // the reconcile scene picks the clock ticks up here

// ---------- databases ----------
const DB = { w: 132, h: 34, ry: 14, step: 41 };
const dbs = Array.from({ length: 6 }, (_, i) => ({ x: i % 2 ? 420 : 196, y: 388 + i * 103 }));
const GATE = { x: 1010, y: 645 };

function slab(ctx, x, y, w, h, ry, r, { fill, top, stroke }) {
  // ry = 0 is a plain table row, ry > 0 is one disc of a database
  const e = Math.max(ry, 0.01);
  ctx.beginPath();
  if (ry < 0.5) ctx.roundRect(x, y, w, h, r);
  else {
    ctx.ellipse(x + w / 2, y, w / 2, e, 0, Math.PI, 0);
    ctx.lineTo(x + w, y + h);
    ctx.ellipse(x + w / 2, y + h, w / 2, e, 0, 0, Math.PI);
    ctx.closePath();
  }
  ctx.fillStyle = fill;
  ctx.fill();
  ctx.strokeStyle = stroke;
  ctx.lineWidth = 3;
  ctx.stroke();
  if (ry >= 0.5) {
    ctx.beginPath();
    ctx.ellipse(x + w / 2, y, w / 2, e, 0, 0, Math.PI * 2);
    ctx.fillStyle = top;
    ctx.fill();
    ctx.stroke();
  }
}

// ---------- the path a record takes ----------
const lanePoint = (i, u) => {
  // u: 0 at the database, 1 at the gate
  const a = dbs[i];
  const y0 = a.y + 38;
  const y1 = GATE.y + (i - 2.5) * 30;
  const x0 = a.x + 40;
  const x1 = GATE.x;
  const c = (x1 - x0) * 0.52;
  const m = 1 - u;
  return {
    x: m ** 3 * x0 + 3 * m * m * u * (x0 + c) + 3 * m * u * u * (x1 - c) + u ** 3 * x1,
    y: m ** 3 * y0 + 3 * m * m * u * y0 + 3 * m * u * u * y1 + u ** 3 * y1,
    y1,
  };
};
const EVERY = 0.46;
const TO_GATE = 1.25;
const TO_HOUSE = 0.62;

// ---------- lakehouse and clock share one outline ----------
const HOUSE = { x: 1546, base: 912, eaves: 566, apex: 392, half: 222 };
const CLOCK = { x: 1456, y: 566, r: 330 };
const housePts = [];
const clockPts = [];
{
  const poly = [
    [HOUSE.x, HOUSE.apex],
    [HOUSE.x + HOUSE.half, HOUSE.eaves],
    [HOUSE.x + HOUSE.half, HOUSE.base],
    [HOUSE.x - HOUSE.half, HOUSE.base],
    [HOUSE.x - HOUSE.half, HOUSE.eaves],
  ];
  const N = 240;
  const cx = HOUSE.x;
  const cy = 690;
  for (let k = 0; k < N; k++) {
    // cast a ray from the middle, so house point k and clock point k face the same way
    const a = -Math.PI / 2 + (k / N) * Math.PI * 2;
    const dx = Math.cos(a);
    const dy = Math.sin(a);
    let best = 1e9;
    for (let e = 0; e < poly.length; e++) {
      const [x1, y1] = poly[e];
      const [x2, y2] = poly[(e + 1) % poly.length];
      const den = dx * (y2 - y1) - dy * (x2 - x1);
      if (Math.abs(den) < 1e-6) continue;
      const s = ((x1 - cx) * (y2 - y1) - (y1 - cy) * (x2 - x1)) / den;
      const q = ((x1 - cx) * dy - (y1 - cy) * dx) / den;
      if (s > 0 && q >= -1e-6 && q <= 1 + 1e-6) best = Math.min(best, s);
    }
    housePts.push([cx + dx * best, cy + dy * best]);
    clockPts.push([CLOCK.x + dx * CLOCK.r, CLOCK.y + dy * CLOCK.r]);
  }
}
const outline = (ctx, p) => {
  ctx.beginPath();
  housePts.forEach((h, k) => {
    const c = clockPts[k];
    ctx.lineTo(lerp(h[0], c[0], p), lerp(h[1], c[1], p));
  });
  ctx.closePath();
};

const HROW = { n: 7, h: 38, pitch: 47, w: 384 };
const houseRow = (i) => ({ x: HOUSE.x - HROW.w / 2, y: HOUSE.base - 28 - HROW.h - i * HROW.pitch, w: HROW.w, h: HROW.h });

/** Where clock tick k sits, as a matrix that maps a w x h box onto it. */
export function tickMatrix(k, w, h, t) {
  const a = -Math.PI / 2 + (k / 60) * Math.PI * 2;
  const major = k % 5 === 0;
  const len = major ? 40 : 22;
  const thick = major ? 9 : 6;
  const rad = CLOCK.r - 26 - len / 2;
  const cx = CLOCK.x + Math.cos(a) * rad;
  const cy = CLOCK.y + Math.sin(a) * rad;
  const c = Math.cos(a);
  const s = Math.sin(a);
  const sx = len / w;
  const sy = thick / h;
  return [c * sx, s * sx, -s * sy, c * sy, cx - (c * len) / 2 + (s * thick) / 2, cy - (s * len) / 2 - (c * thick) / 2];
}

export function drawPipeline(ctx, t) {
  if (t < HANDOFF || t > TICKS_LEAVE + 1) return;
  const pan = prog(t, S.clockAt, S.clockAt + 1.05);
  const flowIn = prog(t, S.flowFrom - 0.15, S.flowFrom + 0.9);

  // ---------- left: databases, lanes, gate. They slide off as the camera moves to the clock ----------
  if (pan < 1) {
    ctx.save();
    ctx.translate(-760 * pan, 0);
    ctx.globalAlpha *= 1 - prog(t, S.clockAt + 0.1, S.clockAt + 0.85, smooth);

    // lanes
    ctx.lineCap = 'round';
    for (let i = 0; i < 6; i++) {
      const upto = clamp(flowIn * 1.25 - i * 0.04);
      if (upto <= 0) continue;
      ctx.beginPath();
      for (let k = 0; k <= 40; k++) {
        const q = lanePoint(i, (k / 40) * upto);
        ctx.lineTo(q.x, q.y);
      }
      ctx.strokeStyle = rgba(C.panelEdge, 0.55);
      ctx.lineWidth = 3;
      ctx.stroke();
    }
    const single = prog(t, S.flowFrom + 0.6, S.flowFrom + 1.5);
    if (single > 0) {
      ctx.beginPath();
      ctx.moveTo(GATE.x, GATE.y);
      ctx.lineTo(lerp(GATE.x, HOUSE.x - HOUSE.half, single), GATE.y);
      ctx.strokeStyle = rgba(C.teal, 0.3);
      ctx.lineWidth = 34;
      ctx.stroke();
    }

    // gate, back half
    const gateIn = prog(t, S.flowFrom + 0.1, S.flowFrom + 0.9, settle);
    const gh = 270 * gateIn;
    withAlpha(ctx, gateIn, () => {
      glow(ctx, GATE.x, GATE.y, 230, C.teal, 0.2);
      rect(ctx, GATE.x - 30, GATE.y - gh / 2, 60, gh, 30, { fill: rgba(C.bg, 0.9), stroke: C.teal, lw: 6 });
    });

    // records
    const last = S.clockAt + 0.35;
    for (let i = 0; i < 6; i++) {
      for (let k = 0; k < 14; k++) {
        const born = S.flowFrom + k * EVERY + (i * EVERY) / 6;
        if (born > last) continue;
        const twin = (k * 5 + i * 2) % 6 === 1;
        for (const copy of twin ? [1, 0] : [0]) {
          const age = t - born - copy * 0.085;
          if (age <= 0) continue;
          const u = age / TO_GATE;
          let x;
          let y;
          let a = clamp(age / 0.25);
          let s = 1;
          let color = C.text;
          let turn = 0;
          if (u <= 1) {
            const e = smooth(u) * 0.45 + u * 0.55;
            const q = lanePoint(i, e);
            const n = lanePoint(i, Math.min(1, e + 0.02));
            x = q.x;
            y = q.y;
            turn = Math.atan2(n.y - q.y, n.x - q.x) * (e < 0.98 ? 1 : 0);
            if (copy) color = C.red;
          } else if (copy) {
            // caught: the second copy drops out below the gate
            const d = clamp((age - TO_GATE) / 0.85);
            const y1 = lanePoint(i, 1).y1;
            x = GATE.x + 26 * d;
            y = lerp(y1, 960, d * d * 0.75 + d * 0.25);
            a = 1 - prog(d, 0.5, 1, smooth);
            s = 1 - 0.35 * d;
            turn = d * 0.9;
            color = C.red;
          } else {
            const d = (age - TO_GATE) / TO_HOUSE;
            if (d >= 1) continue;
            x = lerp(GATE.x, HOUSE.x - HOUSE.half + 14, d);
            y = lerp(lanePoint(i, 1).y1, GATE.y, prog(d, 0, 0.42));
            color = mix(C.text, C.teal, prog(d, 0, 0.2, smooth));
            a = 1 - prog(d, 0.9, 1, smooth);
          }
          withAlpha(ctx, a, () => {
            ctx.translate(x, y);
            ctx.rotate(turn);
            ctx.scale(s, s);
            rect(ctx, -21, -10, 42, 20, 6, { fill: color, stroke: rgba(C.bg, 0.8), lw: 3 });
          });
        }
      }
    }

    // databases, built from the rows of the clean table
    for (let k = 17; k >= 0; k--) {
      const from = Math.floor((k * 10) / 18);
      const src = tableRow(from);
      const d = dbs[Math.floor(k / 3)];
      const layer = k % 3;
      const go = HANDOFF + (Math.floor(k / 3) * 0.05 + layer * 0.03);
      const p = prog(t, go, go + 0.95);
      const q = lerpRect(src, { x: d.x - DB.w / 2, y: d.y + layer * DB.step, w: DB.w, h: DB.h, r: 12 }, p);
      const arc = Math.sin(Math.PI * p) * -46;
      const e = prog(p, 0.55, 1, smooth);
      slabs.push([q.x, q.y + arc, q.w, q.h, DB.ry * e, 12, layer, prog(p, 0.12, 0.85, smooth), p, shown[from]]);
    }
    // bottom disc first so each one sits on the disc below it
    slabs.sort((a, b) => b[6] - a[6]);
    for (const [x, y, w, h, ry, rad, , e, p, data] of slabs) {
      slab(ctx, x, y, w, h, ry, rad, { fill: mix(C.panel, '#22406B', e), top: mix(C.panel, '#35598C', e), stroke: mix(rgbaFlat(C.panelEdge, 0.55), '#B9C9E0', e) });
      const a = 1 - prog(p, 0.04, 0.42, smooth);
      if (a > 0) {
        ctx.save();
        ctx.translate(x, y);
        ctx.scale(w / src0.w, h / src0.h);
        rowCells(ctx, data, src0.w, src0.h, a);
        ctx.restore();
      }
    }
    slabs.length = 0;
    ctx.restore();
  }

  // ---------- right: the lakehouse ----------
  const born = prog(t, S.flowFrom - 0.1, S.flowFrom + 1.0);
  const morph = prog(t, S.clockAt, S.clockAt + 1.05);
  const gone = prog(t, TICKS_LEAVE - 0.05, TICKS_LEAVE + 0.55, smooth);
  if (born <= 0 || gone >= 1) return;

  const spin = prog(t, S.spinFrom, S.spinTo, smooth);
  const END = 57 / 360; // a hair under the 10-minute mark
  const hand = END + (5 - END) * (1 - spin); // unwinds from five full turns and ends on END
  const sweepA = Math.min(1, hand); // more than an hour left is a full dial, then it follows the hand

  withAlpha(ctx, 1 - gone, () => {
    const cx = CLOCK.x;
    const cy = CLOCK.y;
    ctx.translate(cx, cy);
    ctx.scale(1 - gone * 0.12, 1 - gone * 0.12);
    ctx.translate(-cx, -cy);

    withAlpha(ctx, born, () => {
      outline(ctx, morph);
      ctx.fillStyle = mix(C.panel, C.bg, 0.35);
      ctx.fill();
    });

    // rows filling the house
    if (morph < 1) {
      ctx.save();
      outline(ctx, morph);
      ctx.clip();
      ctx.globalAlpha *= 1 - prog(t, S.clockAt + 0.35, S.clockAt + 0.95, smooth);
      const fill = prog(t, S.fillFrom, S.fillTo, (x) => x) * HROW.n;
      for (let i = 0; i < HROW.n; i++) {
        const f = clamp(fill - i);
        if (f <= 0) continue;
        const q = houseRow(i);
        const grow = morph * 26;
        const w = q.w * smooth(f) + grow * 4 * (f >= 1 ? 1 : 0);
        const x = q.x - grow * 2 + (CLOCK.x - HOUSE.x) * morph;
        const y = q.y - grow / 2 + (CLOCK.y - 690) * morph;
        rect(ctx, x, y, w, q.h + grow, 9, { fill: C.teal });
        // cell gaps, so it reads as rows of data and not a solid block
        for (const cut of [0.3, 0.56, 0.8]) if (w > q.w * cut) rect(ctx, x + q.w * cut, y, 5, q.h + grow, 0, { fill: mix(C.panel, C.bg, 0.35) });
      }
      ctx.restore();
    }

    // clock wedge: how long the dashboards take
    const face = prog(t, S.clockAt + 0.45, S.clockAt + 1.05, smooth);
    if (face > 0) {
      withAlpha(ctx, face, () => {
        const a0 = -Math.PI / 2;
        const a1 = a0 + Math.PI * 2 * Math.min(sweepA, 0.9999);
        ctx.beginPath();
        ctx.moveTo(cx, cy);
        ctx.arc(cx, cy, CLOCK.r - 4, a0, a1);
        ctx.closePath();
        ctx.fillStyle = mix(C.bg, C.teal, lerp(0.42, 0.62, spin));
        ctx.fill();
      });
    }

    // ticks, until the next scene takes them
    if (t < TICKS_LEAVE) {
      for (let k = 0; k < 60; k++) {
        const a = prog(t, S.clockAt + 0.55 + k * 0.006, S.clockAt + 0.95 + k * 0.006, smooth);
        withAlpha(ctx, a, () => {
          ctx.transform(...tickMatrix(k, 100, 20, t));
          rect(ctx, 0, 0, 100, 20, 0, { fill: C.text });
        });
      }
    }

    // hand, with a soft trail while it moves fast
    if (face > 0) {
      const speed = Math.max(0, (prog(t + 1 / 30, S.spinFrom, S.spinTo, smooth) - spin) * (5 - END));
      const N = 12;
      for (let k = N; k >= 0; k--) {
        const a = -Math.PI / 2 + (hand + speed * 1.5 * (k / N)) * Math.PI * 2;
        const alpha = k === 0 ? 1 : 0.13 * (1 - k / N) * clamp(speed * 60);
        withAlpha(ctx, face * alpha, () => {
          ctx.beginPath();
          ctx.moveTo(cx, cy);
          ctx.lineTo(cx + Math.cos(a) * (CLOCK.r - 92) * face, cy + Math.sin(a) * (CLOCK.r - 92) * face);
          ctx.strokeStyle = C.text;
          ctx.lineCap = 'round';
          ctx.lineWidth = 16;
          ctx.stroke();
        });
      }
      withAlpha(ctx, face, () => {
        ctx.beginPath();
        ctx.arc(cx, cy, 22, 0, Math.PI * 2);
        ctx.fillStyle = C.text;
        ctx.fill();
      });
    }

    withAlpha(ctx, born, () => {
      // the outline draws itself on
      outline(ctx, morph);
      ctx.strokeStyle = C.text;
      ctx.lineWidth = 9;
      ctx.lineJoin = 'round';
      if (born < 1) ctx.setLineDash([2400 * born, 2400]);
      ctx.stroke();
      ctx.setLineDash([]);
    });
  });
}

const slabs = [];
const src0 = tableRow(0);
const shown = [...orders, ...moreOrders].slice(-10); // the ten rows on screen when the table leaves
const rgbaFlat = (h, a) => mix(C.panel, h, a);
export { inOut };
