// Writes public/audio.wav: an ambient bed and quiet interface sounds, all synthesised here.
// Every sound takes its time from video.config.mjs, so it follows your edits.
import { writeFileSync } from 'node:fs';
import { scenes as S, sound, video } from '../video.config.mjs';
import { rng } from '../src/lib.mjs';

const SR = 48000;
const N = Math.round(video.seconds * SR);
const dry = [new Float32Array(N), new Float32Array(N)];
const wet = [new Float32Array(N), new Float32Array(N)];
const rand = rng(1234);
const TAU = Math.PI * 2;
const midi = (n) => 440 * 2 ** ((n - 69) / 12);

function add(at, len, pan, send, fn) {
  const s0 = Math.round(at * SR);
  const n = Math.round(len * SR);
  const l = Math.cos(((pan + 1) * Math.PI) / 4);
  const r = Math.sin(((pan + 1) * Math.PI) / 4);
  for (let i = 0; i < n; i++) {
    const k = s0 + i;
    if (k < 0 || k >= N) continue;
    const v = fn(i / SR, i);
    dry[0][k] += v * l;
    dry[1][k] += v * r;
    wet[0][k] += v * l * send;
    wet[1][k] += v * r * send;
  }
}

// ---------- instruments ----------
const pluck = (at, note, vol, pan = 0, decay = 0.5) => {
  const f = midi(note);
  add(at, decay * 5, pan, 0.55, (t) => {
    const e = Math.min(1, t / 0.006) * Math.exp(-t / decay);
    return vol * e * (Math.sin(TAU * f * t) + 0.22 * Math.sin(TAU * 2 * f * t) * Math.exp(-t / (decay * 0.4)));
  });
};
const tick = (at, vol, pan = 0, f = 1900) => {
  add(at, 0.05, pan, 0.25, (t) => vol * Math.min(1, t / 0.0015) * Math.exp(-t / 0.008) * Math.sin(TAU * f * t));
};
const thud = (at, vol, f = 72) => {
  add(at, 0.7, 0, 0.12, (t) => vol * Math.min(1, t / 0.008) * Math.exp(-t / 0.15) * Math.sin(TAU * (f * t + 5 * (1 - Math.exp(-t / 0.03)) * 0.3)));
};
const low = (at, vol, pan = 0) => {
  // a soft falling pair of notes for bad data
  add(at, 0.5, pan, 0.4, (t) => vol * Math.min(1, t / 0.01) * Math.exp(-t / 0.12) * Math.sin(TAU * (233 * t - 60 * t * t)));
};
function air(at, len, vol, from, to, pan0 = -0.4, pan1 = 0.4) {
  // filtered noise that swells and passes by
  let a = 0;
  let b = 0;
  const s0 = Math.round(at * SR);
  const n = Math.round(len * SR);
  for (let i = 0; i < n; i++) {
    const k = s0 + i;
    const p = i / n;
    const fc = from * (to / from) ** p;
    const g = 2 * Math.sin((Math.PI * Math.min(fc, 9000)) / SR);
    const x = rand() * 2 - 1;
    a += g * b;
    b += g * (x - a - 0.9 * b);
    if (k < 0 || k >= N) continue;
    const v = b * vol * Math.sin(Math.PI * p) ** 2;
    const pan = pan0 + (pan1 - pan0) * p;
    const l = v * Math.cos(((pan + 1) * Math.PI) / 4);
    const r = v * Math.sin(((pan + 1) * Math.PI) / 4);
    dry[0][k] += l;
    dry[1][k] += r;
    wet[0][k] += l * 0.4;
    wet[1][k] += r * 0.4;
  }
}

// ---------- the bed: slow open chords, one per idea ----------
const bed = [
  [S.hook.start - 1.5, [35, 47, 54, 57, 61, 66]], // B minor, unsettled
  [S.intro.start - 0.2, [38, 50, 57, 61, 64, 69]], // D major, arrives with the clean table
  [S.pipeline.start, [43, 50, 59, 62, 66, 69]], // G
  [S.pipeline.clockAt, [45, 52, 59, 61, 66, 69]], // A
  [S.reconcile.start, [35, 47, 54, 62, 64, 69]], // B minor
  [S.reconcile.listAt, [40, 47, 55, 59, 62, 66]], // E minor
  [S.cost.start, [43, 50, 57, 59, 62, 66]], // G
  [S.automation.start, [38, 50, 57, 61, 64, 69]], // D
  [S.automation.minutesAt, [45, 52, 57, 61, 64, 71]], // A
  [S.stack.start, [43, 50, 59, 62, 66, 71]], // G
  [S.close.start, [38, 50, 57, 62, 66, 69]], // D, home
];
bed.forEach(([at, notes], c) => {
  const until = c + 1 < bed.length ? bed[c + 1][0] : video.seconds + 1;
  const len = until - at + 2.6;
  notes.forEach((n, v) => {
    for (const det of [-1, 1]) {
      const f = midi(n) * 2 ** ((det * (3 + v)) / 1200);
      const phase = rand() * TAU;
      const vol = (v === 0 ? 0.075 : 0.034) * (n > 64 ? 0.72 : 1);
      const lfo = 0.09 + rand() * 0.08;
      const soft = n < 45 ? 0.5 : 0.16; // a little harmonic so the bass is heard on phones
      add(at, len, det * (0.25 + v * 0.1), 0.5, (t) => {
        const env = Math.sin((Math.PI / 2) * Math.min(1, t / 2.0)) ** 2 * Math.sin((Math.PI / 2) * Math.min(1, Math.max(0, (len - t) / 2.6))) ** 2;
        if (env === 0) return 0;
        const w = TAU * f * t + phase;
        return vol * env * (0.82 + 0.18 * Math.sin(TAU * lfo * t + phase)) * (Math.sin(w) + soft * Math.sin(2 * w) + 0.05 * Math.sin(3 * w));
      });
    }
  });
});
// sparse high notes that keep it moving
const chordAt = (t) => bed.filter(([at]) => at <= t).at(-1)[1];
for (let t = 5.6, k = 0; t < S.close.rowToLine; t += 0.75, k++) {
  if (rand() < 0.3) continue;
  const c = chordAt(t);
  pluck(t, c[2 + Math.floor(rand() * 4)] + 12, 0.02 + rand() * 0.012, rand() * 1.4 - 0.7, 0.55);
}

// ---------- interface sounds ----------
for (let i = 0; i < 9; i++) tick(0.12 + i * 0.1 + rand() * 0.05, 0.035, 0.2 + rand() * 0.6, 1500 + rand() * 900);
[0, 0.3].forEach((d) => low(S.hook.lateRowsAt + 0.35 + d, 0.05, 0.4));
[0.05, 0.25, 0.4].forEach((d) => low(S.hook.wrongCellsAt + d, 0.06, 0.5));
[0, 0.13, 0.26].forEach((d) => { tick(S.hook.doubledRowsAt + d, 0.045, 0.3, 1300); tick(S.hook.doubledRowsAt + d + 0.09, 0.045, 0.6, 1300); });
air(S.intro.snapAt - 0.15, 1.5, 0.16, 500, 3200, 0, 0.5);
for (let i = 0; i < 10; i++) tick(S.intro.snapAt + 0.5 + i * 0.055, 0.045, 0.35, 1500 + i * 90);
thud(S.intro.snapAt + 1.12, 0.17);
[62, 69, 74].forEach((n, i) => pluck(S.intro.snapAt + 1.15 + i * 0.05, n, 0.045, i * 0.3 - 0.3, 0.9));
S.intro.newRowsAt.forEach((t, i) => pluck(t + 0.35, 78 + i * 3 - (i === 2 ? 1 : 0), 0.022, 0.4, 0.3));

air(9.7, 1.4, 0.15, 2600, 500, 0.6, -0.6);
for (let i = 0; i < 6; i++) { thud(10.6 + i * 0.05, 0.035, 110); tick(10.65 + i * 0.05, 0.035, -0.6, 1100 + i * 120); }
for (let t = S.pipeline.fillFrom; t < S.pipeline.clockAt; t += 0.155) tick(t, 0.018 + rand() * 0.01, 0.5, 2200 + rand() * 600);
for (let t = S.pipeline.fillFrom + 0.2; t < S.pipeline.clockAt; t += 0.46) low(t, 0.022, 0);
air(S.pipeline.clockAt, 1.2, 0.12, 700, 2400, 0.4, 0.2);
for (let k = 1, turns = 20; k <= turns; k++) {
  // one tick per quarter turn of the hand, so the ticking slows down with it
  let lo = 0;
  let hi = 1;
  for (let j = 0; j < 20; j++) { const m = (lo + hi) / 2; if (m * m * (3 - 2 * m) < k / turns) lo = m; else hi = m; }
  tick(S.pipeline.spinFrom + lo * (S.pipeline.spinTo - S.pipeline.spinFrom), 0.055, 0.4, 1700);
}
[66, 73].forEach((n, i) => pluck(S.pipeline.spinTo + i * 0.09, n, 0.055, 0.4, 0.9));

air(19.65, 1.6, 0.16, 400, 2200, 0.5, -0.2);
for (let t = S.reconcile.scanFrom, k = 0; t < S.reconcile.scanTo; t += 0.075, k++) tick(t, 0.02, (k % 2) * 0.6 - 0.3, 1700 + k * 22);
for (let n = 0; n < S.reconcile.review.rows; n++) { const t = S.reconcile.scanFrom + 0.5 + n * 0.165 + 0.92; thud(t, 0.05, 130); low(t, 0.024, 0.6); }
air(S.reconcile.listAt, 1.2, 0.12, 1800, 600, -0.2, 0.5);
for (let n = 0; n < S.reconcile.review.resolved; n++) pluck(S.reconcile.resolveAt + 0.2 + n * 0.16, [71, 74, 78][n % 3], 0.055, 0.5, 0.6);

air(27.6, 1.4, 0.14, 600, 1800, 0.5, -0.4);
thud(28.95, 0.12, 80);
{
  const { shrinkFrom: a, shrinkTo: b, cutPercent } = S.cost;
  for (let k = 0; k < cutPercent; k++) tick(a + 0.15 + (b - a - 0.3) * (Math.acos(1 - (2 * (k + 0.5)) / cutPercent) / Math.PI), 0.03, 0.75 - k * 0.015, 2300 - k * 32);
  [67, 74].forEach((n, i) => pluck(b + i * 0.09, n, 0.055, 0.3, 0.9));
}

air(33.5, 1.3, 0.14, 1600, 700, 0.3, -0.5);
for (let j = 0; j < 6; j++) {
  const t = S.automation.readFrom + j * S.automation.readEvery + 0.4;
  air(t - 0.1, 0.34, 0.09, 2400, 5200, -0.1, 0.2);
  if (j === 3) low(t + S.automation.rulesAfter + 0.2, 0.07, 0.6);
  else pluck(t + S.automation.rulesAfter + 0.2, [74, 76, 78, 0, 81, 83][j], 0.04, 0.5, 0.35);
}
air(S.automation.minutesAt - 0.1, 1.1, 0.12, 600, 2000, 0.6, 0.2);
for (let k = 0; k < 34; k++) tick(S.automation.dropFrom + 0.1 + (k / 33) * (S.automation.dropTo - S.automation.dropFrom - 0.55), 0.028, 0.75 - k * 0.012, 2500 - k * 34);
[69, 76].forEach((n, i) => pluck(S.automation.dropTo + i * 0.09, n, 0.055, 0.3, 0.9));

air(S.stack.settleFrom - 0.1, 1.3, 0.14, 500, 2200, 0.4, -0.3);
S.stack.chips.forEach((_, i) => {
  const t = S.stack.settleFrom + (i % 3) * 0.05 + Math.floor(i / 3) * 0.09 + 0.8;
  tick(t, 0.03, (i % 3) * 0.5 - 0.5, 1500);
  pluck(t, [62, 66, 69, 74][Math.floor(i / 3)] + (i % 3) * 0, 0.022, (i % 3) * 0.5 - 0.5, 0.3);
});
air(S.close.openAt - 0.05, 1.4, 0.15, 500, 2400, 0.5, -0.1);
air(S.close.rowIn, 0.9, 0.09, 2400, 900, 0.8, -0.2);
low(S.close.rowIn + 0.75, 0.06, -0.1);
[66, 69, 74].forEach((n, i) => pluck(S.close.rowFixed + 0.35 + i * 0.07, n, 0.05, -0.2 + i * 0.2, 0.9));
[50, 62, 69, 74, 78].forEach((n, i) => pluck(S.close.text.at(-1).in + 0.15 + i * 0.06, n, 0.05, i * 0.25 - 0.5, 1.5));

// ---------- a small room: four crossed delay lines ----------
{
  const lens = [1687, 2053, 2389, 2797].map((x) => Math.round(x * 1.35));
  const lines = lens.map((n) => new Float32Array(n));
  const lp = [0, 0, 0, 0];
  for (let i = 0; i < N; i++) {
    const o = lines.map((b, k) => b[i % lens[k]]);
    const sum = (o[0] + o[1] + o[2] + o[3]) / 2;
    for (let k = 0; k < 4; k++) {
      const fb = (o[k] - sum) * -0.8;
      lp[k] += 0.42 * (fb - lp[k]);
      lines[k][i % lens[k]] = lp[k] + (k % 2 ? wet[1][i] : wet[0][i]) * 0.5;
    }
    dry[0][i] += (o[0] + o[2]) * 0.55;
    dry[1][i] += (o[1] + o[3]) * 0.55;
  }
}

// ---------- fades, level, file ----------
let peak = 0;
const ease = (x) => { const c = Math.min(1, Math.max(0, x)); return c * c * (3 - 2 * c); };
for (let i = 0; i < N; i++) {
  const t = i / SR;
  const g = ease(t / sound.fadeIn) * ease((video.seconds - t) / sound.fadeOut);
  for (const ch of dry) { ch[i] *= g; peak = Math.max(peak, Math.abs(ch[i])); }
}
const gain = 10 ** (sound.peakDb / 20) / peak;
const buf = Buffer.alloc(44 + N * 4);
buf.write('RIFF', 0); buf.writeUInt32LE(36 + N * 4, 4); buf.write('WAVEfmt ', 8);
buf.writeUInt32LE(16, 16); buf.writeUInt16LE(1, 20); buf.writeUInt16LE(2, 22); buf.writeUInt32LE(SR, 24);
buf.writeUInt32LE(SR * 4, 28); buf.writeUInt16LE(4, 32); buf.writeUInt16LE(16, 34);
buf.write('data', 36); buf.writeUInt32LE(N * 4, 40);
for (let i = 0; i < N; i++) for (let c = 0; c < 2; c++) {
  const v = dry[c][i] * gain + (Math.random() - Math.random()) / 65536; // dither
  buf.writeInt16LE(Math.max(-32768, Math.min(32767, Math.round(v * 32767))), 44 + i * 4 + c * 2);
}
writeFileSync(new URL('../public/audio.wav', import.meta.url), buf);
console.log(`audio.wav: ${video.seconds}s, peak ${sound.peakDb} dB (gain ${gain.toFixed(2)})`);
