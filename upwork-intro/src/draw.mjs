// Everything on screen is a pure function of the frame number.
import { scenes, thumbnail, video } from '../video.config.mjs';
import { C, H, W, glow, headlines, lerp, prog, rgba, rng, smooth } from './lib.mjs';
import { drawAutomation } from './scenes/automation.mjs';
import { drawCost } from './scenes/cost.mjs';
import { drawClose, drawStack } from './scenes/ending.mjs';
import { drawPipeline } from './scenes/pipeline.mjs';
import { counterValue, drawReconcile } from './scenes/reconcile.mjs';
import { drawTable, hookScrim } from './scenes/table.mjs';

// Fixed grain. It hides banding in the dark gradient once the video is compressed.
let grain;
function grainPattern(ctx) {
  if (grain) return grain;
  const c = document.createElement('canvas');
  c.width = c.height = 256;
  const g = c.getContext('2d');
  const d = g.createImageData(256, 256);
  const r = rng(5);
  for (let i = 0; i < d.data.length; i += 4) {
    const v = r() * 255;
    d.data[i] = d.data[i + 1] = d.data[i + 2] = v;
    d.data[i + 3] = 6;
  }
  g.putImageData(d, 0, 0);
  grain = ctx.createPattern(c, 'repeat');
  return grain;
}

/** A slow float that eases to a full stop for the last hold. */
function camera(t) {
  const live = 1 - prog(t, scenes.close.rowToLine, scenes.close.stillFrom, smooth);
  return {
    x: Math.sin(t * 0.52) * 6 * live,
    y: Math.sin(t * 0.39 + 1.1) * 6 * live,
    s: 1 + (-0.009 + Math.sin(t * 0.42 - 0.6) * 0.011) * live,
    live,
  };
}

function background(ctx, t, cam) {
  ctx.fillStyle = C.bg;
  ctx.fillRect(0, 0, W, H);
  const lx = W * 0.6 + Math.sin(t * 0.21) * 190 * cam.live;
  const ly = H * 0.46 + Math.cos(t * 0.17) * 90 * cam.live;
  const g = ctx.createRadialGradient(lx, ly, 0, lx, ly, 1250);
  g.addColorStop(0, C.bgLift);
  g.addColorStop(1, rgba(C.bgLift, 0));
  ctx.fillStyle = g;
  ctx.fillRect(0, 0, W, H);

  // a dot grid that sits further back than everything else
  const step = 60;
  const ox = (cam.x * -1.6 + 3000 + 30) % step;
  const oy = (cam.y * -1.6 + 3000 + 30) % step;
  ctx.fillStyle = rgba(C.panelEdge, 0.2);
  for (let x = ox - step; x < W + step; x += step) for (let y = oy - step; y < H + step; y += step) ctx.fillRect(x - 1.5, y - 1.5, 3, 3);
}

export function drawFrame(ctx, frame) {
  const t = frame / video.fps;
  const cam = camera(t);
  ctx.setTransform(1, 0, 0, 1, 0, 0);
  ctx.globalAlpha = 1;
  ctx.filter = 'none';
  background(ctx, t, cam);

  ctx.save();
  ctx.translate(W / 2 + cam.x, H / 2 + cam.y);
  ctx.scale(cam.s, cam.s);
  ctx.translate(-W / 2, -H / 2);
  drawTable(ctx, t);
  hookScrim(ctx, t);
  drawPipeline(ctx, t);
  drawReconcile(ctx, t);
  drawCost(ctx, t);
  drawAutomation(ctx, t);
  drawStack(ctx, t);
  drawClose(ctx, t);
  ctx.restore();

  for (const s of Object.values(scenes)) if (s.text) headlines(ctx, s.text, t, { counterValue: counterValue(t) });

  ctx.fillStyle = grainPattern(ctx);
  ctx.fillRect(0, 0, W, H);
}

/** 1280x720. The moment the mess turns into a table, with the promise next to it. */
export function drawThumbnail(ctx) {
  const k = thumbnail.width / W;
  ctx.setTransform(k, 0, 0, k, 0, 0);
  background(ctx, 0, { x: 0, y: 0, live: 0 });
  ctx.save();
  ctx.translate(24, 0);
  drawTable(ctx, 5.36, { dim: false });
  ctx.restore();
  const g = ctx.createLinearGradient(0, 0, 1180, 0);
  g.addColorStop(0, rgba(C.bg, 0.96));
  g.addColorStop(0.74, rgba(C.bg, 0.86));
  g.addColorStop(1, rgba(C.bg, 0));
  ctx.fillStyle = g;
  ctx.fillRect(0, 0, 1300, H);
  headlines(ctx, thumbnail.text, 0, { still: true });
}
export { glow, lerp };
