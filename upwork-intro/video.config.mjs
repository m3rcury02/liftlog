// Everything you are likely to edit lives here: words, timings, colours.
//
// Text:    *asterisks* paint a word teal. They are never drawn on screen.
//          If a line gets too long for its space it shrinks to fit by itself.
// Timings: seconds from the start of the video. `in` is when a line starts to appear,
//          `out` is when it has fully gone.
// After an edit run:  npm run build

export const video = {
  width: 1920,
  height: 1080,
  fps: 30,
  seconds: 55,
  safeMargin: 100, // px kept clear on every side
};

export const font = {
  family: 'Hanken Grotesk',
  file: 'HankenGrotesk.woff2', // in public/, SIL Open Font License
  headline: 650, // weights
  data: 500,
};

export const colors = {
  bg: '#0A1424',
  bgLift: '#13243F', // the soft light in the middle of the background
  panel: '#172A48', // table rows, chips, databases
  panelEdge: '#4A6488',
  text: '#F4F1EA',
  muted: '#A9B8CE', // secondary data text
  teal: '#2FD9C4', // the only accent
  red: '#FF5D66', // bad data only
  ink: '#14233B', // text on light shapes
};

export const scenes = {
  // 1. Rows stream in: some late, some red, some doubled.
  hook: {
    start: 0,
    end: 5,
    lateRowsAt: 1.15,
    wrongCellsAt: 1.55,
    doubledRowsAt: 2.35,
    text: [
      { text: 'Your numbers', x: 110, y: 372, size: 106, in: 0, out: 4.95 },
      { text: 'are late.', x: 110, y: 494, size: 106, in: 0.35, out: 4.97 },
      { text: 'Or wrong.', x: 110, y: 616, size: 106, in: 1.35, out: 4.99 },
      { text: 'Or counted twice.', x: 110, y: 738, size: 106, in: 2.15, out: 5.01 },
    ],
  },

  // 2. The same rows snap into a clean table.
  intro: {
    start: 5,
    end: 10,
    snapAt: 4.8,
    newRowsAt: [6.9, 7.65, 8.4],
    text: [
      { text: 'I’m Gunal S.', x: 110, y: 400, size: 136, in: 4.96, out: 9.98 },
      { text: 'I build data', x: 110, y: 552, size: 94, in: 5.55, out: 10.0 },
      { text: 'pipelines you', x: 110, y: 658, size: 94, in: 5.65, out: 10.02 },
      { text: 'can *trust.*', x: 110, y: 764, size: 94, in: 5.75, out: 10.04 },
    ],
  },

  // 3. Six databases, one lakehouse, then the clock.
  pipeline: {
    start: 10,
    end: 20,
    flowFrom: 10.85,
    fillFrom: 12.1,
    fillTo: 14.6,
    clockAt: 14.85,
    spinFrom: 15.75,
    spinTo: 17.85,
    text: [
      { text: '6 databases.', x: 110, y: 222, size: 108, in: 10.25, out: 15.0 },
      { text: '1 source of *truth.*', x: 110, y: 222, size: 108, in: 11.3, out: 15.02, after: '6 databases. ' },
      { text: 'Dashboards:', x: 110, y: 440, size: 88, in: 15.35, out: 19.8 },
      { text: 'next day to', x: 110, y: 566, size: 118, in: 15.6, out: 19.82 },
      { text: '*under 10 minutes*', x: 110, y: 692, size: 118, in: 16.3, out: 19.84 },
    ],
  },

  // 4. Two long columns get matched, mismatches drop into a review list.
  reconcile: {
    start: 20,
    end: 28,
    scanFrom: 20.95,
    scanTo: 23.2,
    listAt: 24.0,
    resolveAt: 25.35,
    counterTo: 40, // drawn as ~40M
    text: [
      { text: '~40M', x: 110, y: 256, size: 200, in: 20.15, out: 24.2, counter: true },
      { text: 'stock rows checked daily', x: 110, y: 366, size: 84, in: 20.35, out: 24.22 },
      { text: 'Discrepancy', x: 110, y: 420, size: 122, in: 24.3, out: 27.85 },
      { text: 'tickets down', x: 110, y: 552, size: 122, in: 24.45, out: 27.87 },
      { text: '*30%*', x: 110, y: 760, size: 230, in: 24.7, out: 27.89 },
    ],
    review: { rows: 10, resolved: 3 }, // 3 of 10 rows leave = 30%
  },

  // 5. The cost bar gets 27% shorter, to scale.
  cost: {
    start: 28,
    end: 34,
    shrinkFrom: 29.35,
    shrinkTo: 31.7,
    cutPercent: 27,
    text: [
      { text: 'Snowflake compute', x: 110, y: 272, size: 124, in: 28.2, out: 33.75 },
      { text: 'spend cut *27%*', x: 110, y: 408, size: 124, in: 28.4, out: 33.77 },
    ],
  },

  // 6. Files are read, checked by rules, and become rows. Then 40 blocks become 6.
  automation: {
    start: 34,
    end: 43,
    readFrom: 34.6,
    readEvery: 0.5,
    rulesAfter: 0.5,
    minutesAt: 38.75,
    dropFrom: 40.2,
    dropTo: 41.5,
    minutesBefore: 40,
    minutesAfter: 6,
    text: [
      { text: 'AI reads the files.', x: 110, y: 272, size: 84, in: 34.15, out: 38.85 },
      { text: 'Tested rules *decide.*', x: 890, y: 272, size: 84, in: 34.95, out: 38.87 },
      { text: 'Nightly report:', x: 110, y: 410, size: 88, in: 38.95, out: 42.75 },
      { text: '40 minutes', x: 110, y: 560, size: 138, in: 39.15, out: 42.77 },
      { text: 'to *6*', x: 110, y: 712, size: 138, in: 39.5, out: 42.79 },
    ],
  },

  // 7. Plain-text chips.
  stack: {
    start: 43,
    end: 48,
    settleFrom: 42.75,
    chipSize: 88,
    chips: ['Python', 'SQL', 'PySpark', 'Kafka', 'Airflow', 'dbt', 'Snowflake', 'PostgreSQL', 'AWS', 'Docker', 'n8n'],
  },

  // 8. The one empty slot opens up into the closing card.
  close: {
    start: 48,
    end: 55,
    openAt: 47.65,
    rowIn: 48.95,
    rowFixed: 50.35,
    rowToLine: 51.35,
    stillFrom: 52.9, // nothing moves after this
    text: [
      { text: 'Send me your data problem.', x: 180, y: 330, size: 126, in: 48.35 },
      { text: 'I’ll reply with my approach', x: 180, y: 480, size: 92, in: 49.75 },
      { text: 'and a clear estimate.', x: 180, y: 590, size: 92, in: 49.95 },
      { text: 'Gunal S. *|* Data Engineer', x: 180, y: 862, size: 100, in: 51.7 },
    ],
  },
};

export const thumbnail = {
  width: 1280,
  height: 720,
  text: [
    { text: 'I build data', x: 100, y: 330, size: 132 },
    { text: 'pipelines you', x: 100, y: 478, size: 132 },
    { text: 'can *trust.*', x: 100, y: 626, size: 132 },
    { text: 'Gunal S. *|* Data Engineer', x: 100, y: 850, size: 76 },
  ],
};

export const sound = {
  peakDb: -9, // the loudest sample before encoding; keep it under -3
  fadeIn: 1.5,
  fadeOut: 3.0,
};
