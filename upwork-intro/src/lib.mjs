import { colors, font, video } from '../video.config.mjs';

export const W = video.width;
export const H = video.height;
export const C = colors;

// ---------- numbers ----------
export const clamp = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x));
export const lerp = (a, b, p) => a + (b - a) * p;

export function rng(seed) {
  let s = seed >>> 0;
  return () => {
    s = (s + 0x6d2b79f5) >>> 0;
    let x = Math.imul(s ^ (s >>> 15), 1 | s);
    x = (x + Math.imul(x ^ (x >>> 7), 61 | x)) ^ x;
    return ((x ^ (x >>> 14)) >>> 0) / 4294967296;
  };
}

// Cubic bezier easing, the same curve model CSS uses. None of these overshoot.
function bezier(x1, y1, x2, y2) {
  const f = (a, b, u) => 3 * a * u * (1 - u) ** 2 + 3 * b * u * u * (1 - u) + u ** 3;
  return (x) => {
    if (x <= 0) return 0;
    if (x >= 1) return 1;
    let lo = 0;
    let hi = 1;
    for (let i = 0; i < 24; i++) {
      const mid = (lo + hi) / 2;
      if (f(x1, x2, mid) < x) lo = mid;
      else hi = mid;
    }
    return f(y1, y2, (lo + hi) / 2);
  };
}
export const inOut = bezier(0.62, 0, 0.18, 1);
export const settle = bezier(0.22, 0.12, 0.1, 1); // quick start, long soft landing
export const leave = bezier(0.6, 0, 0.9, 0.5);
export const smooth = bezier(0.45, 0, 0.55, 1);
export const linear = (x) => x;

/** 0 before a, 1 after b, eased between. Times are seconds. */
export const prog = (t, a, b, e = inOut) => e(clamp((t - a) / (b - a)));
/** Up between a and b, down between c and d. */
export const window4 = (t, a, b, c, d) => prog(t, a, b, smooth) * (1 - prog(t, c, d, smooth));

// ---------- colour ----------
const hex = (h) => [1, 3, 5].map((i) => parseInt(h.slice(i, i + 2), 16));
export const rgba = (h, a) => {
  const [r, g, b] = hex(h);
  return `rgba(${r},${g},${b},${a})`;
};
export const mix = (a, b, p) => {
  const A = hex(a);
  const B = hex(b);
  return `#${A.map((v, i) => Math.round(lerp(v, B[i], clamp(p))).toString(16).padStart(2, '0')).join('')}`;
};

// ---------- shapes ----------
export function rect(ctx, x, y, w, h, r, { fill, stroke, lw = 2, dash } = {}) {
  if (w <= 0 || h <= 0) return;
  ctx.beginPath();
  ctx.roundRect(x, y, w, h, Math.min(r, w / 2, h / 2));
  if (fill) {
    ctx.fillStyle = fill;
    ctx.fill();
  }
  if (stroke) {
    ctx.strokeStyle = stroke;
    ctx.lineWidth = lw;
    if (dash) ctx.setLineDash(dash);
    ctx.stroke();
    if (dash) ctx.setLineDash([]);
  }
}

export const lerpRect = (a, b, p) => ({
  x: lerp(a.x, b.x, p),
  y: lerp(a.y, b.y, p),
  w: lerp(a.w, b.w, p),
  h: lerp(a.h, b.h, p),
  r: lerp(a.r ?? 12, b.r ?? 12, p),
});

export function withAlpha(ctx, a, fn) {
  if (a <= 0.002) return;
  ctx.save();
  ctx.globalAlpha *= clamp(a);
  fn();
  ctx.restore();
}

export function glow(ctx, x, y, radius, color, a) {
  if (a <= 0.002) return;
  const g = ctx.createRadialGradient(x, y, 0, x, y, radius);
  g.addColorStop(0, rgba(color, a));
  g.addColorStop(0.5, rgba(color, a * 0.32));
  g.addColorStop(1, rgba(color, 0));
  ctx.fillStyle = g;
  ctx.fillRect(x - radius, y - radius, radius * 2, radius * 2);
}

export function check(ctx, x, y, size, p, color, lw = 7) {
  if (p <= 0) return;
  const a = size * 0.36;
  const b = size * 0.7;
  const total = a + b;
  const d = p * total;
  ctx.beginPath();
  ctx.moveTo(x - size * 0.42, y + size * 0.02);
  const p1 = clamp(d / a);
  ctx.lineTo(x - size * 0.42 + size * 0.28 * p1, y + size * 0.02 + size * 0.28 * p1);
  if (d > a) {
    const p2 = clamp((d - a) / b);
    ctx.lineTo(x - size * 0.14 + size * 0.56 * p2, y + size * 0.3 - size * 0.62 * p2);
  }
  ctx.strokeStyle = color;
  ctx.lineWidth = lw;
  ctx.lineCap = 'round';
  ctx.lineJoin = 'round';
  ctx.stroke();
}

// ---------- text ----------
export function setFont(ctx, size, weight = font.data, tracking = 0) {
  ctx.font = `${weight} ${size}px "${font.family}"`;
  ctx.letterSpacing = `${tracking}px`;
  ctx.textRendering = 'geometricPrecision';
  ctx.textBaseline = 'alphabetic';
}

export function label(ctx, str, x, y, size, color, { align = 'left', weight = font.data, tracking = 0 } = {}) {
  setFont(ctx, size, weight, tracking);
  ctx.textAlign = align;
  ctx.fillStyle = color;
  ctx.fillText(str, x, y);
}

/** Splits "can *trust.*" into words, each marked teal or not. */
function words(str) {
  const out = [];
  let teal = false;
  for (const part of str.split(/(\*)/)) {
    if (part === '*') teal = !teal;
    else for (const w of part.split(/( )/)) if (w) out.push({ w, teal });
  }
  return out;
}

const TRACK = -0.022;

/** One headline line. Words rise into place one after another and leave together. */
export function headline(ctx, line, t, { still = false, counterValue } = {}) {
  const start = line.in ?? 0;
  const outP = still || line.out === undefined ? 0 : prog(t, line.out - 0.32, line.out, leave);
  if (!still && (t < start || outP >= 1)) return;

  let size = line.size;
  const plain = line.text.replaceAll('*', '');
  setFont(ctx, size, font.headline, size * TRACK);
  ctx.textAlign = 'left';
  let x = line.x;
  if (line.after) x += ctx.measureText(line.after).width;
  const room = W - video.safeMargin - x;
  const full = ctx.measureText(plain).width;
  if (full > room) {
    size *= room / full;
    setFont(ctx, size, font.headline, size * TRACK);
  }

  if (line.counter && counterValue !== undefined) {
    // The finished text sets the width, so the M never moves while the number climbs.
    const p = still ? 1 : prog(t, start, start + 0.6, settle);
    const suffix = 'M';
    const right = x + ctx.measureText(plain).width;
    ctx.save();
    ctx.globalAlpha *= p * (1 - outP);
    ctx.textAlign = 'right';
    ctx.fillStyle = C.text;
    ctx.fillText(`~${counterValue}${suffix}`, right, line.y + (1 - p) * size * 0.2 - outP * 26);
    ctx.restore();
    return;
  }

  let i = 0;
  for (const { w, teal } of words(line.text)) {
    const width = ctx.measureText(w).width;
    if (w !== ' ') {
      const a = start + i * 0.07;
      const p = still ? 1 : prog(t, a, a + 0.62, settle);
      if (p > 0) {
        ctx.save();
        ctx.globalAlpha *= clamp(p * 1.15) * (1 - outP);
        ctx.fillStyle = teal ? C.teal : C.text;
        ctx.fillText(w, x, line.y + (1 - p) * size * 0.36 - outP * 26);
        ctx.restore();
      }
      i++;
    }
    x += width;
  }
}

export const headlines = (ctx, lines, t, opts) => lines.forEach((l) => headline(ctx, l, t, opts));

// ---------- invented, generic table data ----------
const r = rng(4821);
const num = (n) => Math.round(n).toLocaleString('en-US');
const allOrders = Array.from({ length: 13 }, (_, i) => {
  const sec = 7 + i * 11 + Math.floor(r() * 6);
  return {
    id: `TX-${48213 + i * 17 + Math.floor(r() * 9)}`,
    time: `02:${String(14 + Math.floor(sec / 60)).padStart(2, '0')}:${String(sec % 60).padStart(2, '0')}`,
    sku: `SKU-${1000 + Math.floor(r() * 8999)}`,
    qty: num(80 + r() * 4200),
  };
});
export const orders = allOrders.slice(0, 10);
export const moreOrders = allOrders.slice(10);
export const stock = Array.from({ length: 200 }, () => {
  const q = Math.floor(20 + r() * 3900);
  return { sku: `SKU-${1000 + Math.floor(r() * 8999)}`, qty: num(q), other: num(Math.max(3, q + (r() > 0.5 ? 1 : -1) * Math.ceil(3 + r() * 60))) };
});
export const files = Array.from({ length: 6 }, (_, i) => ({
  id: `INV-${20931 + i * 13}`,
  date: `03-${String(4 + i * 3).padStart(2, '0')}`,
  amount: (120 + r() * 4800).toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 }),
}));

/** The clean table on the right-hand side. Shared by scenes 2, 3, 4 and 5. */
export const TABLE = { x: 940, w: 880, h: 66, pitch: 78, top: 186, headY: 160 };
export const tableRow = (i) => ({ x: TABLE.x, y: TABLE.top + i * TABLE.pitch, w: TABLE.w, h: TABLE.h, r: 12 });
