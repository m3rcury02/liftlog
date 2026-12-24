# Upwork intro video

A 55-second motion graphics video, drawn frame by frame in code. It has nothing to do with the
Android app in this repository and the app's build never touches this folder.

| File | What it is |
| --- | --- |
| `out/upwork-intro.mp4` | The video: 1920x1080, 30 fps, H.264, with sound |
| `out/thumbnail.png` | YouTube thumbnail, 1280x720 |
| `out/youtube.md` | Title and description to paste |
| `video.config.mjs` | **Edit this.** Every word, timing and colour |

## Render it again

Needs Node 20 or newer. `npm run check` also needs ffmpeg.

```
cd upwork-intro
npm install
npm run build       # sound, video and thumbnail, a few minutes
npm run check       # file facts, wording, reading time, jumps, blank frames, sound peak
```

`npm run studio` opens a live preview you can scrub. `npm run thumbnail` redraws only the thumbnail.

If you change a line on purpose, `npm run check` will say it no longer matches the original brief.
Change the same line in `scripts/check.mjs`.

If the browser download is blocked, point to an installed one: `CHROME_PATH=/path/to/chrome npm run build`.

## How it is built

- `src/draw.mjs` draws one frame from nothing but the frame number, so it renders the same every time.
- `src/scenes/` holds the scenes. Each one starts from the exact shapes the last one left behind.
- `scripts/audio.mjs` synthesises the music and the interface sounds. There are no samples.

## Rights

- Font: Hanken Grotesk, SIL Open Font License (`public/HankenGrotesk-OFL.txt`).
- Every row, ID, time and amount in the tables is invented.
- Remotion is free for individuals and for companies of up to three people. A larger company needs a licence.
