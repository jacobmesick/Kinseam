// What a wallpaper hears in the training song (AlcWallpaperSong), ten times a second, as its ears.js feels it. Run again
// when either of them changes:
//   java -cp dist/Kinseam.jar org.alchemy.core.AlcWallpaperSong song.raw && node tools/wallpaper/heard.js song.raw > src/org/alchemy/data/wallpaper/heard.json
'use strict';
const fs = require('fs'), path = require('path'), root = path.join(__dirname, '../..');
global.window = {};
require(path.join(root, 'src/org/alchemy/data/wallpaper/ears.js'));

const RATE = 44100, N = 2048, FPS = 10, raw = fs.readFileSync(process.argv[2]), x = new Float32Array(raw.length / 4);
for (let i = 0; i < x.length; i++) x[i] = raw.readFloatBE(i * 4);

function fft(re, im) {
  for (let i = 1, j = 0; i < N; i++) { let b = N >> 1; for (; j & b; b >>= 1) j ^= b; j ^= b; if (i < j) { [re[i], re[j]] = [re[j], re[i]]; [im[i], im[j]] = [im[j], im[i]]; } }
  for (let n = 2; n <= N; n <<= 1) for (let i = 0; i < N; i += n) for (let k = 0; k < n / 2; k++) {
    const t = -2 * Math.PI * k / n, c = Math.cos(t), s = Math.sin(t), a = i + k, b = a + n / 2, u = re[b] * c - im[b] * s, v = re[b] * s + im[b] * c;
    re[b] = re[a] - u; im[b] = im[a] - v; re[a] += u; im[a] += v;
  }
}
// the 64 bands Wallpaper Engine sends: the sound of the last moment, each band all that is in it
const edge = (b) => 48000 / 2048 * (b < 28 ? b + 1 : 29 * Math.pow(640 / 29, (b - 28) / 36));
function bands(y, end) {
  const re = new Float64Array(N), im = new Float64Array(N), out = new Float32Array(128);
  for (let i = 0; i < N; i++) re[i] = (y[end - N + i] || 0) * (0.5 - 0.5 * Math.cos(2 * Math.PI * i / (N - 1)));
  fft(re, im);
  for (let b = 0; b < 64; b++) {
    const lo = Math.ceil(edge(b) * N / RATE), hi = Math.max(lo + 1, Math.ceil(edge(b + 1) * N / RATE));
    for (let i = lo; i < hi; i++) out[b] += Math.hypot(re[i], im[i]) * 4 / N;
    out[64 + b] = out[b];
  }
  return out;
}
const ears = window.KinseamEars(), rows = [];
for (let f = 0; f < x.length / RATE * 60; f++) {   // the picture 60 times a second, the sound 30
  if (f % 2 === 0) ears.take(bands(x, Math.round(f / 60 * RATE)), f * 1000 / 60, 1 / 30);
  ears.sense(1 / 60);
  if (f % (60 / FPS) === 0) rows.push(Array.from(ears.feel, (v) => +v.toFixed(3)));
}
process.stdout.write('[' + rows.map((r) => JSON.stringify(r)).join(',\n') + ']\n');
process.stderr.write(rows.length + ' moments; ' + ears.kicks + ' kicks, ' + ears.snares + ' snares, ' + ears.hats + ' hats\n');
