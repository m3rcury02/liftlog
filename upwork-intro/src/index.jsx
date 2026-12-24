import React, { useLayoutEffect, useRef, useState } from 'react';
import { AbsoluteFill, Audio, Composition, Still, cancelRender, continueRender, delayRender, registerRoot, staticFile, useCurrentFrame } from 'remotion';
import { font, thumbnail, video } from '../video.config.mjs';
import { drawFrame, drawThumbnail } from './draw.mjs';

const fontReady = (() => {
  if (typeof document === 'undefined') return Promise.resolve();
  const face = new FontFace(font.family, `url(${staticFile(font.file)}) format("woff2")`, { weight: '100 900' });
  return face.load().then((f) => document.fonts.add(f));
})();

const Canvas = ({ width, height, draw }) => {
  const ref = useRef(null);
  const [ready, setReady] = useState(false);
  const [handle] = useState(() => delayRender('Loading the font'));
  useLayoutEffect(() => {
    fontReady.then(() => setReady(true)).catch(cancelRender);
  }, []);
  useLayoutEffect(() => {
    if (!ready) return;
    draw(ref.current.getContext('2d', { alpha: false }));
    continueRender(handle);
  });
  return (
    <AbsoluteFill>
      <canvas ref={ref} width={width} height={height} style={{ width, height }} />
    </AbsoluteFill>
  );
};

const Film = () => {
  const frame = useCurrentFrame();
  return (
    <>
      <Canvas width={video.width} height={video.height} draw={(ctx) => drawFrame(ctx, frame)} />
      <Audio src={staticFile('audio.wav')} />
    </>
  );
};

const Thumbnail = () => <Canvas width={thumbnail.width} height={thumbnail.height} draw={drawThumbnail} />;

registerRoot(() => (
  <>
    <Composition id="intro" component={Film} width={video.width} height={video.height} fps={video.fps} durationInFrames={Math.round(video.seconds * video.fps)} />
    <Still id="thumbnail" component={Thumbnail} width={thumbnail.width} height={thumbnail.height} />
  </>
));
