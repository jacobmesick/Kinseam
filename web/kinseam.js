// Kinseam web demo: a small taste of Kinseam in the browser. Three music-reactive brushes,
// two colours, Motion, Freeze. No build step, no libraries. GPL v3, like Kinseam.
'use strict';

const $ = (id) => document.getElementById(id);
const canvas = $('canvas');
const g = canvas.getContext('2d');
let W = 0, H = 0, DPR = 1;

function resize() {
  DPR = Math.min(2, window.devicePixelRatio || 1);
  const r = canvas.getBoundingClientRect();
  W = r.width; H = r.height;
  canvas.width = Math.round(W * DPR); canvas.height = Math.round(H * DPR);
  g.setTransform(DPR, 0, 0, DPR, 0, 0);
}
window.addEventListener('resize', resize);

// ------------------------------------------------------------------ music
// Five bands like Kinseam's Audio panel, a kick detector, and a gentle idle pulse without music.
const BANDS = [['Bass', 20, 140], ['Kick', 40, 140], ['Snare', 1500, 6000], ['Hat', 7000, 16000], ['Highs', 2500, 20000]];
const music = { on: false, level: 0, bands: [0, 0, 0, 0, 0], kick: 0, kicks: 0, avgKick: 0, lastKick: 0 };
let ctx = null, analyser = null, spectrum = null, source = null;

function audioContext() {
  if (!ctx) {
    ctx = new (window.AudioContext || window.webkitAudioContext)();
    analyser = ctx.createAnalyser();
    analyser.fftSize = 2048;
    analyser.smoothingTimeConstant = 0.6;
    spectrum = new Uint8Array(analyser.frequencyBinCount);
  }
  if (ctx.state === 'suspended') ctx.resume();
  return ctx;
}

function connect(node, toSpeakers) {
  if (source) { try { source.disconnect(); } catch (e) { /* already gone */ } }
  source = node;
  node.connect(analyser);
  if (toSpeakers) node.connect(ctx.destination);
  music.on = true;
}

$('mic').addEventListener('click', async () => {
  try {
    audioContext();
    const stream = await navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: false, noiseSuppression: false, autoGainControl: false } });
    connect(ctx.createMediaStreamSource(stream), false);
    status('Listening to the microphone.');
  } catch (e) {
    status('The microphone isn\'t available here (' + e.name + '). Try "Play a file..." instead.');
  }
});

const audioEl = new Audio();
audioEl.loop = true;
let fileNode = null;
function playFile(f) {
  audioContext();
  audioEl.src = URL.createObjectURL(f);
  if (!fileNode) fileNode = ctx.createMediaElementSource(audioEl);
  connect(fileNode, true);
  audioEl.play().then(() => status('Playing ' + f.name + ' (loops).'),
    () => status('That file wouldn\'t play. Try an MP3, WAV or M4A.'));
}
$('file').addEventListener('click', () => $('fileInput').click());
$('fileInput').addEventListener('change', (e) => { if (e.target.files[0]) playFile(e.target.files[0]); });
window.addEventListener('dragover', (e) => e.preventDefault());
window.addEventListener('drop', (e) => {
  e.preventDefault();
  const f = [...e.dataTransfer.files].find((x) => x.type.startsWith('audio/'));
  if (f) playFile(f); else status('Drop an audio file (MP3, WAV, M4A...).');
});

function listen(now) {
  if (!music.on) {
    // no music: a soft 120 BPM breath so the brushes still show what they do
    const beat = (now / 500) % 1;
    const k = Math.exp(-beat * 6);
    music.level = 0.15; music.bands = [0.2 + 0.2 * k, 0.3 * k, 0.05, 0.08 + 0.05 * Math.random(), 0.1];
    if (beat < music.prevBeat) { music.kicks++; music.kick = 0.6; }
    music.prevBeat = beat;
  } else {
    analyser.getByteFrequencyData(spectrum);
    const hz = ctx.sampleRate / analyser.fftSize;
    let total = 0;
    BANDS.forEach(([, lo, hi], i) => {
      const a = Math.max(1, Math.floor(lo / hz)), b = Math.min(spectrum.length - 1, Math.ceil(hi / hz));
      let s = 0;
      for (let k = a; k <= b; k++) s += spectrum[k];
      const v = s / ((b - a + 1) * 255);
      music.bands[i] = music.bands[i] * 0.5 + v * 0.5;
      total += v;
    });
    music.level = total / BANDS.length;
    // kick: the kick band jumps well above its recent average, at most every 180 ms
    const k = music.bands[1];
    music.avgKick = music.avgKick * 0.95 + k * 0.05;
    if (k > 0.25 && k > music.avgKick * 1.35 && now - music.lastKick > 180) {
      music.kicks++; music.kick = 1; music.lastKick = now;
    }
  }
  music.kick *= 0.88;
  document.querySelectorAll('#meter span').forEach((el, i) => { el.style.height = (2 + 22 * Math.min(1, music.bands[i] * 1.6)) + 'px'; });
}

// ------------------------------------------------------------------ strokes
const strokes = [];
let live = null;
let frozenAt = null;

function hexRGB(h) { const n = parseInt(h.slice(1), 16); return [n >> 16 & 255, n >> 8 & 255, n & 255]; }
function mix(a, b, t) { return 'rgb(' + a.map((v, i) => Math.round(v + (b[i] - v) * t)).join(',') + ')'; }
function rand(seed) { let s = seed; return () => { s = (s * 1664525 + 1013904223) >>> 0; return s / 4294967296; }; }

canvas.addEventListener('pointerdown', (e) => {
  canvas.setPointerCapture(e.pointerId);
  $('hint').style.display = 'none';
  if (ctx) ctx.resume();
  live = { brush: $('brush').value, pts: [], c1: hexRGB($('c1').value), c2: hexRGB($('c2').value),
    born: performance.now(), seed: (Math.random() * 1e9) | 0, frozen: false };
  strokes.push(live);
  addPoint(e);
});
canvas.addEventListener('pointermove', (e) => { if (live) addPoint(e); });
const end = () => { live = null; };
canvas.addEventListener('pointerup', end);
canvas.addEventListener('pointercancel', end);

function addPoint(e) {
  const r = canvas.getBoundingClientRect();
  const p = { x: e.clientX - r.left, y: e.clientY - r.top, w: e.pressure > 0 && e.pointerType === 'pen' ? e.pressure : 0.6 };
  const last = live.pts[live.pts.length - 1];
  if (!last || Math.hypot(p.x - last.x, p.y - last.y) > 3) live.pts.push(p);
}

// ------------------------------------------------------------------ brushes
function normals(pts) {
  return pts.map((p, i) => {
    const a = pts[Math.max(0, i - 1)], b = pts[Math.min(pts.length - 1, i + 1)];
    const dx = b.x - a.x, dy = b.y - a.y, d = Math.hypot(dx, dy) || 1;
    return [-dy / d, dx / d];
  });
}

const BRUSHES = {
  // fine strands that sway with the bass; colour runs from the first colour to the second across them
  silk(s, t, m) {
    const n = normals(s.pts), strands = 14;
    g.lineWidth = 1;
    for (let k = 0; k < strands; k++) {
      const u = k / (strands - 1), off = (u - 0.5) * 22;
      g.strokeStyle = mix(s.c1, s.c2, u);
      g.globalAlpha = 0.55;
      g.beginPath();
      s.pts.forEach((p, i) => {
        const sway = Math.sin(t * 0.0021 + i * 0.25 + k * 0.6) * (2 + m.bands[0] * 16) * p.w;
        const x = p.x + n[i][0] * (off + sway), y = p.y + n[i][1] * (off + sway);
        i ? g.lineTo(x, y) : g.moveTo(x, y);
      });
      g.stroke();
    }
    g.globalAlpha = 1;
  },
  // four-point stars and specks along the stroke that flash with the hats
  glitter(s, t, m) {
    const r = rand(s.seed);
    s.pts.forEach((p, i) => {
      if (i % 2) return;
      const jx = (r() - 0.5) * 16, jy = (r() - 0.5) * 16, phase = r() * 6.28, star = r() < 0.3;
      const tw = 0.5 + 0.5 * Math.sin(t * 0.006 + phase);
      const flash = Math.min(1, tw * 0.6 + m.bands[3] * 2.2 * r());
      g.fillStyle = mix(s.c1, [255, 255, 255], flash * 0.7);
      g.globalAlpha = 0.25 + 0.75 * flash;
      const size = (star ? 3 + 7 * flash : 1 + 1.5 * flash) * (0.6 + p.w);
      if (star) {
        g.beginPath();
        for (let a = 0; a < 8; a++) {
          const rr = a % 2 ? size * 0.22 : size, ang = a * Math.PI / 4;
          g.lineTo(p.x + jx + Math.cos(ang) * rr, p.y + jy + Math.sin(ang) * rr);
        }
        g.fill();
      } else {
        g.fillRect(p.x + jx, p.y + jy, size, size);
      }
    });
    g.globalAlpha = 1;
  },
  // dots that march along the stroke, swell with the bass and jump on the kick
  dots(s, t, m) {
    const gap = 12, n = normals(s.pts);
    let acc = (t * 0.03) % gap;
    for (let i = 1; i < s.pts.length; i++) {
      const a = s.pts[i - 1], b = s.pts[i], d = Math.hypot(b.x - a.x, b.y - a.y);
      while (acc < d) {
        const f = acc / d, x = a.x + (b.x - a.x) * f, y = a.y + (b.y - a.y) * f;
        const jump = m.kick * 10 * Math.sin(i * 0.9);
        const rad = (2 + m.bands[0] * 7) * (0.6 + b.w);
        g.fillStyle = mix(s.c1, s.c2, (i / s.pts.length));
        g.beginPath();
        g.arc(x + n[i][0] * jump, y + n[i][1] * jump, rad, 0, Math.PI * 2);
        g.fill();
        acc += gap;
      }
      acc -= d;
    }
  },
};

// ------------------------------------------------------------------ motion
// Like Kinseam's Motion: moves what is drawn a little every frame, around the middle.
function move(dt, m) {
  const style = $('motion').value;
  if (style === 'off') return;
  const cx = W / 2, cy = H / 2, boost = 1 + m.level * 2 + m.kick * 2;
  const ang = 0.12 * dt * boost, zoom = Math.pow(1.06, dt * boost), r0 = Math.hypot(W, H) / 2;
  for (const s of strokes) {
    if (s === live || (frozenAt !== null && s.frozen)) continue;
    let mx = 0, my = 0;
    for (const p of s.pts) { mx += p.x; my += p.y; }
    mx /= s.pts.length; my /= s.pts.length;
    const d = Math.hypot(mx - cx, my - cy);
    const a = style === 'whirlpool' ? ang * 3 * r0 / (d + r0 * 0.25) : ang;
    const cos = Math.cos(a), sin = Math.sin(a);
    for (const p of s.pts) {
      let x = p.x - cx, y = p.y - cy;
      if (style === 'scatter') { x += (mx - cx) * (zoom - 1); y += (my - cy) * (zoom - 1); }
      else if (style === 'together') { x *= zoom; y *= zoom; }
      p.x = cx + x * cos - y * sin; p.y = cy + x * sin + y * cos;
    }
  }
  // strokes that leave far behind are dropped
  for (let i = strokes.length - 1; i >= 0; i--) {
    const p = strokes[i].pts[0];
    if (strokes[i] !== live && p && (Math.abs(p.x - cx) > W * 3 || Math.abs(p.y - cy) > H * 3)) strokes.splice(i, 1);
  }
}

// ------------------------------------------------------------------ controls
function status(t) { $('status').textContent = t; }
function swap() { const a = $('c1').value; $('c1').value = $('c2').value; $('c2').value = a; }
function freeze() {
  // Kinseam's Freeze bakes live strokes: they keep the look they have now and stop reacting
  frozenAt = performance.now();
  strokes.forEach((s) => { if (!s.frozen) { s.frozen = true; s.frozenT = frozenAt; s.frozenM = JSON.parse(JSON.stringify(music)); } });
  status('Frozen: ' + strokes.length + ' strokes baked.');
}
$('swap').addEventListener('click', swap);
$('freeze').addEventListener('click', freeze);
$('undo').addEventListener('click', () => { strokes.pop(); });
$('clear').addEventListener('click', () => { strokes.length = 0; frozenAt = null; });
window.addEventListener('keydown', (e) => {
  if (e.target.tagName === 'SELECT' || e.target.tagName === 'INPUT') return;
  if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'z') { strokes.pop(); e.preventDefault(); }
  else if (e.key === 'w' || e.key === 'W') swap();
  else if (e.key === 'Enter') freeze();
  else if (e.key === 'Backspace') { strokes.length = 0; frozenAt = null; }
});

// ------------------------------------------------------------------ frame
let last = performance.now();
function frame(now) {
  const dt = Math.min(0.1, (now - last) / 1000);
  last = now;
  listen(now);
  move(dt, music);
  g.fillStyle = '#0d1213';
  g.fillRect(0, 0, W, H);
  for (const s of strokes) {
    if (s.pts.length < 2) continue;
    if (s.frozen) BRUSHES[s.brush](s, s.frozenT, s.frozenM);
    else BRUSHES[s.brush](s, now, music);
  }
  requestAnimationFrame(frame);
}
resize();
requestAnimationFrame(frame);
window.kinseamDemo = { strokes, music };   // for the automated check (tools/tests/web_demo.js)
