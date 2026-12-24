// Checks the finished out/upwork-intro.mp4. Needs ffmpeg and ffprobe. Run: npm run check
import { spawnSync } from 'node:child_process';
import { readFileSync, statSync } from 'node:fs';
import { scenes, video } from '../video.config.mjs';

const file = new URL('../out/upwork-intro.mp4', import.meta.url).pathname;
const run = (cmd, args, opt = {}) => spawnSync(cmd, args, { maxBuffer: 1 << 30, ...opt });
let bad = 0;
const say = (ok, what) => { if (!ok) bad++; console.log(`${ok ? 'ok  ' : 'FAIL'} ${what}`); };

// 1. the file
const info = JSON.parse(run('ffprobe', ['-v', 'error', '-count_packets', '-show_streams', '-show_format', '-of', 'json', file]).stdout);
const v = info.streams.find((s) => s.codec_type === 'video');
const a = info.streams.find((s) => s.codec_type === 'audio');
const dur = +info.format.duration;
const mb = statSync(file).size / 1e6;
say(v.width === 1920 && v.height === 1080, `${v.width}x${v.height}`);
say(v.r_frame_rate === '30/1' && v.avg_frame_rate === '30/1', `${v.avg_frame_rate} fps, ${v.nb_read_packets} frames`);
say(v.codec_name === 'h264' && v.pix_fmt === 'yuv420p', `${v.codec_name} ${v.profile}, ${v.pix_fmt}, ${v.color_space}`);
say(dur >= 50 && dur <= 58, `${dur.toFixed(2)} s`);
say(mb < 100, `${mb.toFixed(1)} MB`);
const head = readFileSync(file).subarray(0, 4_000_000);
say(head.indexOf('moov') > 0 && head.indexOf('moov') < head.indexOf('mdat'), 'faststart (index before the picture data)');
const loud = run('ffmpeg', ['-hide_banner', '-i', file, '-af', 'ebur128=peak=true+sample', '-f', 'null', '-']).stderr.toString().split('Summary:').pop();
const peaks = [...loud.matchAll(/Peak:\s+(-?[\d.]+)/g)].map((m) => +m[1]);
say(peaks.length > 0 && Math.max(...peaks) < -3, `audio ${a.codec_name}, highest peak ${Math.max(...peaks)} dB, ${loud.match(/I:\s+(-?[\d.]+)/)[1]} LUFS`);

// 2. the words, against the brief
const brief = {
  hook: ['Your numbers are late. Or wrong. Or counted twice.'],
  intro: ["I'm Gunal S. I build data pipelines you can trust."],
  pipeline: ['6 databases. 1 source of truth.', 'Dashboards: next day to under 10 minutes'],
  reconcile: ['~40M stock rows checked daily', 'Discrepancy tickets down 30%'],
  cost: ['Snowflake compute spend cut 27%'],
  automation: ['AI reads the files. Tested rules decide.', 'Nightly report: 40 minutes to 6'],
  close: ['Send me your data problem.', "I'll reply with my approach and a clear estimate.", 'Gunal S. | Data Engineer'],
};
for (const [id, lines] of Object.entries(brief)) {
  const got = scenes[id].text.map((l) => l.text).join(' ').replaceAll('*', '').replaceAll('’', "'");
  say(got === lines.join(' '), `${id}: ${got}`);
}
const chips = 'Python, SQL, PySpark, Kafka, Airflow, dbt, Snowflake, PostgreSQL, AWS, Docker, n8n';
say(scenes.stack.chips.join(', ') === chips, `stack: ${scenes.stack.chips.join(', ')}`);

// 3. time on screen: twice through at 4 words a second, counted from when a line starts to appear
const groups = [['hook', 0, 4], ['intro', 0, 4], ['pipeline', 0, 2], ['pipeline', 2, 5], ['reconcile', 0, 2], ['reconcile', 2, 5], ['cost', 0, 2], ['automation', 0, 2], ['automation', 2, 5], ['close', 0, 1], ['close', 1, 3], ['close', 3, 4]];
for (const [id, from, to] of groups) {
  const g = scenes[id].text.slice(from, to);
  const words = g.map((l) => l.text.replace('*|*', '')).join(' ').split(/\s+/).filter(Boolean).length;
  const shown = Math.min(...g.map((l) => l.out ?? video.seconds)) - Math.min(...g.map((l) => l.in));
  say(shown >= (words * 2) / 4, `${id}: ${words} words, up for ${shown.toFixed(1)} s, twice through needs ${(words / 2).toFixed(1)} s`);
}

// 4. every frame, small and grey: jumps, blanks, and the still at the end
const w = 320;
const h = 180;
const raw = run('ffmpeg', ['-v', 'error', '-i', file, '-vf', `scale=${w}:${h}:flags=area,format=gray`, '-f', 'rawvideo', '-']).stdout;
const n = raw.length / (w * h);
const diff = [];
let blank = [];
for (let f = 0; f < n; f++) {
  const o = f * w * h;
  let lit = 0;
  let d = 0;
  for (let i = 0; i < w * h; i++) {
    if (raw[o + i] > 60) lit++;
    if (f) d += Math.abs(raw[o + i] - raw[o + i - w * h]);
  }
  if (lit < 150) blank.push(f);
  diff.push(d / (w * h));
}
say(n === Math.round(video.seconds * video.fps), `${n} frames decoded`);
say(blank.length === 0, blank.length ? `near-empty frames: ${blank.join(' ')}` : 'no blank or near-empty frames');
// a jump is one frame that changes far more than the frames on both sides of it
const jumps = diff.map((d, f) => ({ f, d, near: Math.max(...[f - 2, f - 1, f + 1, f + 2].map((k) => diff[k] ?? 0)) })).filter((x) => x.f > 0 && x.d > 0.8 && x.d > x.near * 1.8);
say(jumps.length === 0, jumps.length ? `jumps at ${jumps.map((x) => `${(x.f / 30).toFixed(2)}s (${x.d.toFixed(1)} vs ${x.near.toFixed(1)})`).join(', ')}` : 'no sudden jumps between frames');
const tail = Math.max(...diff.slice(-60));
say(tail < 0.05, `last 2 seconds are still (largest change ${tail.toFixed(3)} of 255)`);
console.log('busiest frames:', diff.map((d, f) => [d, f]).sort((x, y) => y[0] - x[0]).slice(0, 6).map(([d, f]) => `${(f / 30).toFixed(2)}s ${d.toFixed(1)}`).join('  '));
console.log(bad ? `\n${bad} check(s) failed` : '\nall checks passed');
process.exitCode = bad ? 1 : 0;
