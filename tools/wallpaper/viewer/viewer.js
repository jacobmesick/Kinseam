// Kinseam wallpaper viewer (a test). Plays one drawing from data.js: outlines at rest, and how each bends with
// bass, mids, highs and kicks. It holds no brushes and can't edit anything. GPL v3, like Kinseam.
'use strict';
(async function () {
  if (!window.KINSEAM) throw new Error('the drawing is missing: unzip the whole folder first');
  const K = window.KINSEAM, cv = document.getElementById('c'), g = cv.getContext('2d', { alpha: false });
  const BLEND = ['source-over', 'lighter', 'screen', 'multiply', 'lighten', 'darken', 'difference'];
  const set = { sensitivity: 1, movement: 1, brightness: 1, zoom: 1, glow: 1, fps: 60 };

  document.getElementById('title').textContent = K.title || '';

  // ---------------------------------------------------------------- the drawing
  const raw = Uint8Array.from(atob(K.z), (c) => c.charCodeAt(0)); K.z = null;
  const flat = new Int16Array(await new Response(new Blob([raw]).stream().pipeThrough(new DecompressionStream('gzip'))).arrayBuffer());
  const undo = (at, frames, m) => { for (let i = at + m, e = at + frames * m; i < e; i++) flat[i] += flat[i - m]; };
  for (const s of K.shapes) {
    const m = s.n * 2;
    undo(s.p, K.base, m);
    s.d.forEach((d) => { if (d) undo(d - 1, K.keys, m); });
    s.xy = new Float32Array(m);
    s.loose = s.t && s.n < 60;   // a dot on the move: it swells about its own middle
  }

  // ---------------------------------------------------------------- the music
  // low, mid, high: 0..1 against how loud this music gets, as Kinseam's auto gain does
  const mu = { b: 0, m: 0, h: 0, k: 0, level: 0 }, peak = [0.008, 0.008, 0.008];
  let avg = 0, lastKick = 0, analyser = null, spec = null;
  const mean = (a, lo, hi) => { let s = 0; for (let i = lo; i < hi; i++) s += a[i]; return s / (hi - lo); };

  function take(b, m, h, now, dt) {
    const v = [b, m, h].map((x, i) => {
      x = Math.min(4, Math.max(0, x || 0));
      peak[i] = Math.max(x, peak[i] * Math.pow(0.97, dt), 0.008);   // forgets a loud song in about half a minute
      return Math.min(1, x / peak[i]) * Math.min(1, x / 0.004);
    });
    const ease = (was, to) => was + (to - was) * (1 - Math.exp(-dt / (to > was ? 0.035 : 0.16)));
    if (v[0] > 0.35 && v[0] > avg * 1.3 && now - lastKick > 190) { lastKick = now; mu.k = Math.min(1, 0.55 + v[0] * 0.45); }
    avg += (v[0] - avg) * (1 - Math.exp(-dt / 0.35));
    mu.b = ease(mu.b, v[0]); mu.m = ease(mu.m, v[1]); mu.h = ease(mu.h, v[2]);
    mu.k *= Math.exp(-dt / 0.15);
    mu.level = ease(mu.level, Math.max(v[0], v[1] * 0.9, v[2] * 0.7));
  }

  // Wallpaper Engine gives 64 left, 64 right, bass first (index.html asks for them while the page loads)
  function listen(now, dt) {
    if (analyser) {
      analyser.getFloatFrequencyData(spec);
      for (let i = 0; i < spec.length; i++) spec[i] = Math.pow(10, spec[i] / 20) * 4;   // from decibels to plain loudness
      const hz = analyser.context.sampleRate / analyser.fftSize, at = (f) => Math.max(1, Math.round(f / hz));
      take(mean(spec, at(35), at(140)), mean(spec, at(300), at(2200)), mean(spec, at(4500), at(14000)) * 2, now, dt);
    } else if (KS.a && now - KS.at < 1000) {
      const heard = KS.a, half = heard.length >> 1, two = (lo, hi) => (mean(heard, lo, hi) + mean(heard, half + lo, half + hi)) / 2;
      take(two(0, 6), two(8, 30), two(36, 62), now, dt);
    } else {
      take(0, 0, 0, now, dt);
    }
  }

  // ---------------------------------------------------------------- one frame
  const soft = document.createElement('canvas'), sg = soft.getContext('2d', { alpha: false });
  let W = 0, H = 0, calm = 0, travel = 0;
  function size() {
    const r = Math.min(2, window.devicePixelRatio || 1);
    W = cv.width = Math.round(innerWidth * r); H = cv.height = Math.round(innerHeight * r);
  }
  addEventListener('resize', size); size();
  const there = (p) => (1 - Math.cos(p * Math.PI / K.secs)) / 2;   // to the end and gently back, so it never jumps
  const css = (r, gr, b, a) => 'rgba(' + (r | 0) + ',' + (gr | 0) + ',' + (b | 0) + ',' + Math.max(0, Math.min(1, a)).toFixed(3) + ')';

  // a puppet's parts turn about their joints. In silence it only stirs; music wakes its dance (each sound's own, faded
  // into the next), and every kick is one wingbeat, so what you see is the beat and not a puppet busy by itself
  const slow = [0, 0, 0, 0]; let dance = 0, hits = 0, beat = 0;
  const parts = Object.values(K.parts || {});
  for (const P of parts) {
    const all = P.k.slice(1).flatMap(([, run]) => run.map((r) => r[0])).sort((x, y) => x - y);
    P.reach = all.length ? (all[Math.floor(all.length * 0.95)] - all[Math.floor(all.length * 0.05)]) / 2 : 0;
  }
  const least = Math.min(...parts.map((P) => P.reach)), lead = parts.reduce((m, P) => (!m || P.reach > m.reach ? P : m), null);
  for (const P of parts) {   // which way it beats: with the largest part or against it, as in its own dance
    let c = 0;
    P.k[4][1].forEach((r, i) => { c += r[0] * lead.k[4][1][i][0]; });
    P.beat = (c < 0 ? -1 : 1) * (P.reach - least);   // the body, which carries the others, holds still under them
  }
  function pose(z, ox, oy, amt) {
    const rest = Math.max(0, 1 - slow[0] - slow[1] - slow[2] - slow[3]), out = {}, free = [0.3, 0.45, 0.45, 0.45, 0.45];
    for (const u in K.parts) {
      const P = K.parts[u], w = [rest, ...slow], v = P.k[0][0].slice();
      P.k.forEach(([mid, run], k) => {
        const n = run.length, x = (dance * 30) % n, i = x | 0, f = x - i, a = run[i], b = run[(i + 1) % n];
        for (let j = 0; j < 3; j++) v[j] += w[k] * free[k] * (a[j] + (b[j] - a[j]) * f) * set.movement + (k ? amt[k - 1] * (mid[j] - P.k[0][0][j]) : 0);
      });
      v[0] += P.beat * beat * set.movement;
      const t = v[0] * Math.PI / 180, c = Math.cos(t) * P.s, s = Math.sin(t) * P.s, g2 = P.f ? -1 : 1;
      out[u] = [z * c, z * s, -z * s * g2, z * c * g2, ox + z * (v[1] - c * P.c[0] + s * g2 * P.c[1]), oy + z * (v[2] - s * P.c[0] - c * g2 * P.c[1])];
    }
    return out;
  }

  const mul = (a, b) => [a[0] * b[0] + a[2] * b[1], a[1] * b[0] + a[3] * b[1], a[0] * b[2] + a[2] * b[3], a[1] * b[2] + a[3] * b[3],
    a[0] * b[4] + a[2] * b[5] + a[4], a[1] * b[4] + a[3] * b[5] + a[5]];

  // the light round bright colours: the picture small and blurred, laid over itself, and stronger on the beat
  function glow() {
    const amount = (K.glow || 0) * set.glow * (0.75 + 0.5 * mu.k * set.movement);
    if (amount < 0.01) return;
    const w = Math.max(1, W >> 2), h = Math.max(1, H >> 2);
    if (soft.width !== w || soft.height !== h) { soft.width = w; soft.height = h; }
    sg.filter = 'blur(' + (h / 60).toFixed(1) + 'px)';
    sg.drawImage(cv, 0, 0, w, h);
    g.setTransform(1, 0, 0, 1, 0, 0); g.globalCompositeOperation = 'lighter'; g.globalAlpha = Math.min(1, amount);
    g.drawImage(soft, 0, 0, W, H);
    g.globalAlpha = 1;
  }

  function draw() {
    const z = Math.max(W / K.w, H / K.h) * set.zoom * (K.zoom || 1), q = 1 / K.q;   // fills the screen, whatever its shape
    g.setTransform(1, 0, 0, 1, 0, 0);
    g.globalCompositeOperation = 'source-over';
    g.fillStyle = K.bg; g.fillRect(0, 0, W, H);
    g.setTransform(z, 0, 0, z, (W - K.w * z) / 2, (H - K.h * z) / 2);
    g.lineJoin = g.lineCap = 'round';
    // each sound was recorded alone; together they share the room instead of adding up
    const sum = mu.b + mu.m + mu.h, share = sum > 0 ? Math.min(1, 1.25 * Math.max(mu.b, mu.m, mu.h) / sum) : 0;
    const amt = [mu.b * share, mu.m * share, mu.h * share, mu.k * 0.7].map((v) => v * set.movement);
    const ox = (W - K.w * z) / 2, oy = (H - K.h * z) / 2, at0 = [z, 0, 0, z, ox, oy], poses = pose(z, ox, oy, amt), back = [1 / z, 0, 0, 1 / z, -ox / z, -oy / z];
    let on = null;
    for (const s of K.shapes) {
      const to = (s.r && poses[s.r]) || at0;
      if (to !== on) { g.setTransform(...to); on = to; }
      const p = there(s.t ? travel : calm), m = s.n * 2, xy = s.xy;
      const at = p * (K.base - 1), f0 = Math.min(K.base - 2, at | 0), t = s.j && s.j.includes(f0) ? Math.round(at - f0) : at - f0, a = s.p + f0 * m, b = a + m;
      for (let i = 0; i < m; i++) xy[i] = (flat[a + i] * (1 - t) + flat[b + i] * t) * q;
      const x0 = s.x[Math.min(f0, s.x.length - 1)], x1 = s.x[Math.min(f0 + 1, s.x.length - 1)];
      let r = x0[0] + (x1[0] - x0[0]) * t, gr = x0[1] + (x1[1] - x0[1]) * t, bl = x0[2] + (x1[2] - x0[2]) * t,
        al = x0[3] + (x1[3] - x0[3]) * t, lw = x0[4] + (x1[4] - x0[4]) * t;
      const baseA = al;
      for (let k = 0; k < 4; k++) {
        const w = amt[k];
        if (w < 0.004) continue;
        if (s.d[k]) {
          const kt = p * (K.keys - 1), k0 = Math.min(K.keys - 2, kt | 0), u = kt - k0, d = s.d[k] - 1 + k0 * m, e = d + m, wq = w * q;
          for (let i = 0; i < m; i++) xy[i] += (flat[d + i] * (1 - u) + flat[e + i] * u) * wq;
        }
        const c = s.c[k];
        if (c) { r += c[0] * w; gr += c[1] * w; bl += c[2] * w; al += c[3] * w; lw += c[4] * w; }
      }
      if (al < 1) continue;
      if (s.loose && mu.k > 0.02) {
        let cx = 0, cy = 0;
        for (let i = 0; i < m; i += 2) { cx += xy[i]; cy += xy[i + 1]; }
        cx /= s.n; cy /= s.n;
        const grow = 1 + 0.5 * mu.k * set.movement;
        for (let i = 0; i < m; i += 2) { xy[i] = cx + (xy[i] - cx) * grow; xy[i + 1] = cy + (xy[i + 1] - cy) * grow; }
      }
      const line = new Path2D();
      for (let i = 0, j = 0; i < s.o.length; i++) {
        switch (s.o.charCodeAt(i)) {
          case 77: line.moveTo(xy[j], xy[j + 1]); j += 2; break;
          case 76: line.lineTo(xy[j], xy[j + 1]); j += 2; break;
          case 81: line.quadraticCurveTo(xy[j], xy[j + 1], xy[j + 2], xy[j + 3]); j += 4; break;
          case 67: line.bezierCurveTo(xy[j], xy[j + 1], xy[j + 2], xy[j + 3], xy[j + 4], xy[j + 5]); j += 6; break;
          default: line.closePath();
        }
      }
      let paint;
      if (s.g) {
        const G = s.g, gain = baseA > 0 ? al / baseA : 1;
        paint = g.createLinearGradient(G[0], G[1], G[2], G[3]);
        paint.addColorStop(0, css(G[4], G[5], G[6], G[7] / 255 * gain));
        paint.addColorStop(1, css(G[8], G[9], G[10], G[11] / 255 * gain));
      } else paint = css(r, gr, bl, al / 255);
      g.globalCompositeOperation = BLEND[s.b] || 'source-over';
      const put = () => { if (s.f & 1) g.fill(line, s.e ? 'evenodd' : 'nonzero'); else g.stroke(line); };
      if (s.f & 1) g.fillStyle = paint; else { g.strokeStyle = paint; g.lineWidth = Math.max(0.2, lw); }
      put();
      if (s.m) for (const M of s.m) { g.setTransform(...mul(mul(at0, M), mul(back, to))); put(); on = null; }
    }
    glow();
    if (set.brightness < 1) {
      g.setTransform(1, 0, 0, 1, 0, 0); g.globalCompositeOperation = 'source-over';
      g.fillStyle = 'rgba(0,0,0,' + (1 - set.brightness) + ')'; g.fillRect(0, 0, W, H);
    }
  }

  let last = performance.now(), due = 0;
  function step(now, dt) {
    listen(now, dt);
    const s = set.sensitivity;
    if (s !== 1) for (const k of ['b', 'm', 'h']) mu[k] = Math.min(1.5, mu[k] * Math.pow(s, Math.min(1, dt / 0.16)));
    const sum = mu.b + mu.m + mu.h, room = Math.min(1, mu.level) / Math.max(sum, 0.001), e = 1 - Math.exp(-dt / 0.7);
    if (mu.k > hits) slow[3] += 0.22 * (1 - slow[3]);        // every kick keeps the fast dance going
    hits = mu.k; slow[3] *= Math.exp(-dt / 1.1);
    [mu.b, mu.m, mu.h].forEach((v, i) => { slow[i] += (v * room * (1 - slow[3]) - slow[i]) * e; });
    dance += dt * (0.22 + 0.55 * mu.level);
    beat += (mu.k - beat) * (1 - Math.exp(-dt / (mu.k > beat ? 0.03 : 0.12)));   // down fast, back softly
    calm += dt * (0.55 + 0.6 * mu.level);        // a slow breath in silence
    travel += dt * (0.08 + 1.3 * mu.level);      // dots and petals walk on with the music
    draw();
  }
  function loop(now) {
    requestAnimationFrame(loop);
    if (set.fps && now < due - 1) return;
    due = Math.max(now, due + 1000 / (set.fps || 60));
    const dt = Math.min(0.1, (now - last) / 1000); last = now;
    const r = Math.min(2, window.devicePixelRatio || 1);   // some hosts give the size late, and without telling
    if (cv.width !== Math.round(innerWidth * r) || cv.height !== Math.round(innerHeight * r)) size();
    if (!W || !H) return;
    step(now, dt);
  }

  // ---------------------------------------------------------------- Wallpaper Engine's settings
  KS.applyUser = (p) => {
    for (const k of ['sensitivity', 'movement', 'brightness', 'zoom', 'glow']) if (p[k]) set[k] = Number(p[k].value);
    const by = document.getElementById('signed');
    if (p.signed) by.style.display = p.signed.value ? 'flex' : 'none';
    if (p.showtitle) document.getElementById('title').style.display = p.showtitle.value ? 'block' : 'none';
    if (p.soundcheck) check.on = !!p.soundcheck.value;
    by.style.opacity = 0.8 * set.brightness;
  };
  KS.applyGeneral = (p) => { if (p.fps) set.fps = p.fps; };

  // Sound check: what this wallpaper hears, in words, for finding out why one stands still
  const check = { on: false, top: 0 };
  setInterval(() => {
    const el = document.getElementById('check');
    el.style.display = check.on ? 'block' : 'none';
    if (!check.on) return;
    let top = 0;
    if (KS.a) for (const v of KS.a) if (v > top) top = v;
    check.top = Math.max(top, check.top * 0.9);
    const bar = (v) => '\u25AE'.repeat(Math.round(Math.min(1, v) * 10)).padEnd(10, '\u25AF');
    el.textContent = !KS.engine ? 'Sound check: this is not a wallpaper app'
      : !KS.calls ? 'Sound check 1: no sound feed from Wallpaper Engine'
        : check.top < 0.0005 ? 'Sound check 2: connected, but it hears silence (try another Audio recording device)'
          : 'Sound check OK   bass ' + bar(mu.b) + '   mids ' + bar(mu.m) + '   highs ' + bar(mu.h);
  }, 100);
  KS.applyUser(KS.user); KS.applyGeneral(KS.general);

  // ---------------------------------------------------------------- in an ordinary browser: something to dance to
  const bar = document.getElementById('try'), $ = (id) => document.getElementById(id);
  let ac = null, node = null;
  function hear() {
    ac = ac || new AudioContext(); ac.resume();
    if (!analyser) { analyser = ac.createAnalyser(); analyser.fftSize = 2048; analyser.smoothingTimeConstant = 0; spec = new Float32Array(1024); analyser.connect(ac.destination); }
    if (node) { try { node.stop ? node.stop() : node.pause(); } catch (e) { /* already stopped */ } node = null; }
  }
  // a made-up 122 BPM loop: kick, hat, clap and a bass line
  function loopBuffer() {
    const sr = ac.sampleRate, beat = 60 / 122, n = Math.round(sr * beat * 16), b = ac.createBuffer(1, n, sr), d = b.getChannelData(0);
    const notes = [43, 43, 46, 41], chord = [[55, 62, 67], [55, 62, 70], [58, 65, 70], [53, 60, 69]];
    for (let i = 0; i < n; i++) {
      const t = i / sr, k = t % beat, bar4 = Math.floor(t / (beat * 4)) % 4, brk = t > beat * 14;
      let v = brk ? 0 : 0.85 * Math.exp(-k * 11) * Math.sin(2 * Math.PI * (50 * k + 2.4 * (1 - Math.exp(-k * 35))));
      const h = (t + beat / 2) % beat; v += 0.22 * Math.exp(-h * 45) * (Math.random() * 2 - 1);
      const c = (t + beat) % (beat * 2); v += 0.25 * Math.exp(-c * 22) * (Math.random() * 2 - 1);
      const s16 = t % (beat / 2), f = 440 * Math.pow(2, (notes[bar4] - 69) / 12);
      v += 0.28 * Math.exp(-s16 * 5) * Math.sin(2 * Math.PI * f * t) * Math.min(1, k * 9);
      for (const m of chord[bar4]) v += 0.05 * Math.sin(2 * Math.PI * 440 * Math.pow(2, (m + 5 - 69) / 12) * t) * (0.6 + 0.4 * Math.sin(t * 1.7 + m));
      d[i] = Math.tanh(v);
    }
    return b;
  }
  if (!KS.engine) {
    bar.style.display = 'flex';
    $('beat').onclick = () => {
      if (node) { hear(); $('beat').textContent = 'Play a test beat'; return; }
      hear(); node = ac.createBufferSource(); node.buffer = loopBuffer(); node.loop = true; node.connect(analyser); node.start();
      $('beat').textContent = 'Stop';
    };
    $('song').onclick = () => $('file').click();
    $('file').onchange = (e) => {
      if (!e.target.files[0]) return;
      hear();
      const el = new Audio(URL.createObjectURL(e.target.files[0])); el.loop = true;
      ac.createMediaElementSource(el).connect(analyser); el.play(); node = el; $('beat').textContent = 'Stop';
    };
    let quiet = 0;
    const show = () => { if (KS.engine) { bar.style.display = 'none'; return; } bar.style.opacity = 1; clearTimeout(quiet); quiet = setTimeout(() => { if (node) bar.style.opacity = 0; }, 3000); };
    addEventListener('pointermove', show); show();
  }
  window.kinseamTest = { mu, step, set, draw };   // for the checks
  requestAnimationFrame(loop);
})().catch((e) => {   // never just a black screen
  const d = document.createElement('div');
  d.style.cssText = 'position:fixed;inset:0;display:flex;align-items:center;justify-content:center;font:20px system-ui,sans-serif;color:#f6e3b4;text-align:center;padding:10vw';
  d.textContent = 'Kinseam wallpaper: ' + (e && e.message || e);
  document.body.appendChild(d);
});
