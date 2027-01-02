// What Kinseam hears, worked out from the 64 bands a wallpaper app sends: level, bass, mids and highs against how loud
// this music gets, kicks, snares and hats one by one, how bright the sound is, and the tempo. After AlcAudio and
// AlcAudioSpectrum, whose numbers these are. GPL v3, like Kinseam.
'use strict';
window.KinseamEars = function () {
  const N = 64, STEP = 48000 / 2048, EVEN = 28;
  // Wallpaper Engine's bands are 23.4 Hz each up to about 680 Hz, then widen evenly to 15 kHz
  const edge = (b) => STEP * (b < EVEN ? b + 1 : 29 * Math.pow(640 / 29, (b - EVEN) / (N - EVEN)));
  // and a wide band adds up all that is in it, so its treble looks loud: what each reads for noise that is even to the ear
  const EVENLY = [1.18, .852, .688, .638, .545, .507, .468, .442, .42, .415, .413, .406, .399, .382, .383, .375, .366, .376, .398, .394, .379, .394, .385, .391,
    .381, .402, .402, .4, .398, .511, .662, .663, .742, .746, .848, .857, .964, .998, 1.06, 1.11, 1.18, 1.26, 1.32, 1.37, 1.5, 1.53, 1.62, 1.71,
    1.77, 1.85, 1.92, 2.01, 2.08, 2.16, 2.22, 2.27, 2.32, 2.36, 2.4, 2.4, 2.43, 2.39, 2.4, 2.36];
  const wide = [], mid = [];
  for (let b = 0; b < N; b++) { wide[b] = Math.sqrt(Math.log(edge(b + 1) / edge(b))); mid[b] = Math.sqrt(edge(b) * edge(b + 1)); }
  const range = (lo, hi) => { const r = []; for (let b = 0; b < N; b++) if (mid[b] >= lo && mid[b] < hi) r.push(b); return r; };
  const ALL = range(0, 2e4), BASS = range(20, 140), MIDS = range(250, 2500), HIGHS = range(2500, 2e4), LOW = range(20, 150), BODY = range(180, 1500), NOISE = range(1500, 6000), TOP = range(7000, 16000);
  const now = new Float32Array(N), was = new Float32Array(N);
  const me = { level: 0, b: 0, m: 0, h: 0, k: 0, s: 0, t: 0, kicks: 0, snares: 0, hats: 0, bright: 0.5, bpm: 0, strong: 0 };
  const peak = { level: 0, b: 0, m: 0, h: 0 }, flux = { k: [0, 0, -1e9], s: [0, 0, -1e9], t: [0, 0, -1e9] }, beats = [];

  const power = (r) => { let p = 0; for (const b of r) p += now[b] * now[b] * wide[b] * wide[b]; return Math.sqrt(p); };
  const rise = (r, scale) => { let f = 0; for (const b of r) { const d = Math.log1p(100 * now[b] * scale) - Math.log1p(100 * was[b] * scale); if (d > 0) f += d; } return f / r.length; };
  // against the loudest of late, which is forgotten slowly, so quiet and loud songs both fill 0..1
  function level(name, v, dt, least) {
    peak[name] = Math.max(v, peak[name] * Math.pow(0.957, dt), least);
    return Math.min(1, v / peak[name]);
  }
  // a hit: a rise well above the usual rises, and a fair share of the biggest
  function hit(name, f, at, dt, ratio, share, gap) {
    const x = flux[name], usual = x[0];
    x[0] += (f - usual) * (1 - Math.exp(-dt / 0.14));
    x[1] = Math.max(f, x[1] * Math.pow(0.917, dt));
    if (!(f > 0.03 && f > usual * ratio && f > x[1] * share && at - x[2] > gap)) return 0;
    x[2] = at;
    return Math.min(1, f / x[1]);
  }

  // heard: the newest 128 numbers, left and right; at: ms. Once for every time the app sends
  me.take = function (heard, at, dt) {
    const half = heard.length >> 1;
    was.set(now);
    for (let b = 0; b < N; b++) now[b] = Math.min(8, Math.max(0, (heard[b] || 0), (heard[half + b] || 0))) / EVENLY[b];
    const all = power(ALL), gate = Math.min(1, all / 0.004), on = {};
    on.level = level('level', all, dt, 0.008) * gate;
    on.b = level('b', power(BASS), dt, 0.005) * gate;
    on.m = level('m', power(MIDS), dt, 0.005) * gate;
    on.h = level('h', power(HIGHS), dt, 0.002) * gate;
    me.to = on;
    const scale = 0.1 / Math.max(peak.level, 0.008), low = rise(LOW, scale), body = rise(BODY, scale), noise = rise(NOISE, scale), top = rise(TOP, scale);
    const kick = hit('k', on.b > 0.3 ? low : 0, at, dt, 2.1, 0.35, 180);
    let sn = noise * 0.75 + body * 0.25;
    if (low > 0 && noise < low * 0.6) sn *= 0.25;      // mostly bass: a kick
    if (top > 0 && body < top * 0.35) sn *= 0.25;      // mostly top: a hat
    const snare = hit('s', sn, at, dt, 2.2, 0.36, 180), hat = hit('t', top, at, dt, 2.2, 0.16, 55);
    me.struck = { k: kick, s: snare, t: hat };
    if (kick) {
      me.kicks++; me.strong = kick;
      beats.push(at); if (beats.length > 9) beats.shift();
      if (beats.length > 3) {
        const gaps = beats.slice(1).map((v, i) => v - beats[i]).sort((a, b) => a - b);
        let bpm = 60000 / gaps[gaps.length >> 1];
        while (bpm < 70) bpm *= 2; while (bpm > 190) bpm /= 2;
        me.bpm = bpm;
      }
    }
    if (snare) me.snares++;
    if (hat) me.hats++;
    if (gate > 0.5) {
      let n = 0, d = 0;
      for (const b of ALL) { n += mid[b] * now[b] * EVENLY[b]; d += now[b] * EVENLY[b]; }
      const br = Math.min(1, Math.max(0, Math.log(n / d / 250) / Math.log(20)));
      me.bright += (br - me.bright) * (1 - Math.exp(-dt / 0.18));
    }
  };
  me.silence = function () { now.fill(0); was.fill(0); me.to = { level: 0, b: 0, m: 0, h: 0 }; me.struck = null; };
  me.silence();
  // between two times the app sends: glide there, so that quick pictures don't step
  me.glide = function (dt, up, down) {
    for (const k of ['level', 'b', 'm', 'h']) me[k] += (me.to[k] - me[k]) * (1 - Math.exp(-dt / (me.to[k] > me[k] ? up : down)));
  };

  // What a shape can answer to: each of these from 0 to 1. How loud, bass, mids and highs, at once, soon after and slowly
  // after; kicks, snares and hats dying away fast, soon and slowly; how bright it is; and always 1
  const at = me.feel = new Float32Array(23), SOON = [0.1, 0.4], FADE = [0.06, 0.17, 0.5];
  at[22] = 1;
  me.sense = function (dt) {
    me.glide(dt, 0.012, 0.03);
    ['level', 'b', 'm', 'h'].forEach((k, i) => {
      at[i * 3] = me[k];
      SOON.forEach((t, j) => { at[i * 3 + 1 + j] += (me[k] - at[i * 3 + 1 + j]) * (1 - Math.exp(-dt / t)); });
    });
    ['k', 's', 't'].forEach((k, i) => FADE.forEach((t, j) => {
      const n = 12 + i * 3 + j;
      at[n] = Math.max(at[n] * Math.exp(-dt / t), me.struck ? me.struck[k] : 0);
    }));
    me.struck = null;   // felt once
    at[21] += ((me.level > 0.02 ? me.bright : 0) - at[21]) * (1 - Math.exp(-dt / 0.1));
  };
  return me;
};
