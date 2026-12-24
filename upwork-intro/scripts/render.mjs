// Renders out/upwork-intro.mp4 and out/thumbnail.png.
//   node scripts/render.mjs            both
//   node scripts/render.mjs thumbnail  only the thumbnail
import { existsSync, mkdirSync, readdirSync, rmSync } from 'node:fs';
import { cpus } from 'node:os';
import { fileURLToPath } from 'node:url';
import { bundle } from '@remotion/bundler';
import { renderMedia, renderStill, selectComposition } from '@remotion/renderer';

const root = fileURLToPath(new URL('..', import.meta.url));
// Remotion downloads its own browser. Where that is blocked, an installed one does the job:
// set CHROME_PATH, or let this find the Playwright copy. The headless shell is the faster of the two.
const shelf = '/opt/pw-browsers';
const shells = existsSync(shelf) ? readdirSync(shelf).filter((d) => d.startsWith('chromium_headless_shell-')).map((d) => `${shelf}/${d}/chrome-headless-shell-linux64/chrome-headless-shell`) : [];
const own = [process.env.CHROME_PATH, ...shells, `${shelf}/chromium`].find((p) => p && existsSync(p));
const browser = own ? { browserExecutable: own, chromeMode: own.includes('headless-shell') ? 'headless-shell' : 'chrome-for-testing' } : {};

mkdirSync(`${root}out`, { recursive: true });
const serveUrl = await bundle({ entryPoint: `${root}src/index.jsx`, publicDir: `${root}public` });
try {
  const still = await selectComposition({ serveUrl, id: 'thumbnail', ...browser });
  await renderStill({ composition: still, serveUrl, output: `${root}out/thumbnail.png`, imageFormat: 'png', ...browser });
  console.log('out/thumbnail.png');
  if (process.argv[2] !== 'thumbnail') {
    const composition = await selectComposition({ serveUrl, id: 'intro', ...browser });
    let shown = -1;
    await renderMedia({
      composition,
      serveUrl,
      codec: 'h264',
      crf: 18,
      x264Preset: 'slow',
      pixelFormat: 'yuv420p',
      colorSpace: 'bt709',
      imageFormat: 'jpeg',
      jpegQuality: 98,
      audioCodec: 'aac',
      audioBitrate: '192k',
      concurrency: Math.max(1, cpus().length),
      outputLocation: `${root}out/upwork-intro.mp4`,
      onProgress: ({ progress }) => {
        const p = Math.floor(progress * 10) * 10;
        if (p !== shown) console.log(`${(shown = p)}%`);
      },
      ...browser,
    });
    console.log('out/upwork-intro.mp4');
  }
} finally {
  rmSync(serveUrl, { recursive: true, force: true });
}
