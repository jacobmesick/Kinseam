// Kinseam wallpaper viewer. Plays one drawing: each outline as it is in silence, up to three movements of its own, and how
// much of each it shows for what is heard (learned from how the real brush danced). What flows or crawls goes the way it
// went, as fast as the music of now makes it, and what changes its outline is a film of it that kicks move on. It holds no brushes and can't edit anything. GPL v3, like Kinseam.
'use strict';
(async function () {
  if (!window.KINSEAM) throw new Error('the drawing is missing: unzip the whole folder first');
  const K = window.KINSEAM, cv = document.getElementById('c'), g = cv.getContext('2d', { alpha: false });
  const BLEND = ['source-over', 'lighter', 'screen', 'multiply', 'lighten', 'darken', 'difference'];
  const set = { sensitivity: 1, movement: 1, brightness: 1, zoom: 1, glow: 1, fps: 30 };

  document.getElementById('title').textContent = K.title || '';

  // ---------------------------------------------------------------- the drawing
  const raw = Uint8Array.from(atob(K.z), (c) => c.charCodeAt(0)); K.z = null;
  const flat = new Int16Array(await new Response(new Blob([raw]).stream().pipeThrough(new DecompressionStream('gzip'))).arrayBuffer());
  const undo = (at, frames, m) => { for (let i = at + m, e = at + frames * m; i < e; i++) flat[i] += flat[i - m]; };
  for (const s of K.shapes) {
    const m = s.n * 2;
    if (s.y) for (const r of s.y) { undo(r.p, r.c, r.n * 2); r.o = K.forms[r.o]; r.q = -1; }
    if (s.c) undo(s.p, s.c, m);
    if (s.w) { undo(s.a, s.w.length, m); s.now = new Float32Array(s.w.length); s.was = new Float32Array(s.w.length).fill(1e9); }
    s.xy = new Float32Array(m);
    s.loose = s.t && s.n < 60;   // a dot on the move: it swells about its own middle
  }

  // ---------------------------------------------------------------- the music
  // what Kinseam would hear: ears.js
  const ears = window.KinseamEars(), feel = ears.feel, mu = { b: 0, m: 0, h: 0, k: 0, s: 0, t: 0, level: 0 };
  let analyser = null, spec = null, calls = 0, heardAt = -1e9;

  // in a browser: the same 64 bands, from the browser's own spectrum
  function bands() {
    analyser.getFloatFrequencyData(spec);
    const hz = analyser.context.sampleRate / analyser.fftSize, out = new Float32Array(128);
    const edge = (b) => 48000 / 2048 * (b < 28 ? b + 1 : 29 * Math.pow(640 / 29, (b - 28) / 36));
    for (let b = 0; b < 64; b++) {
      const lo = Math.ceil(edge(b) / hz), hi = Math.max(lo + 1, Math.ceil(edge(b + 1) / hz));
      for (let i = lo; i < hi && i < spec.length; i++) out[b] += Math.pow(10, spec[i] / 20) * 4;
      out[64 + b] = out[b];
    }
    return out;
  }

  // Wallpaper Engine gives 64 left, 64 right, bass first, some 30 times a second (index.html asks for them while the page loads)
  let song = 0, pull = 0;   // where we are in the song it once danced to, in beats, and how far the last kick says that is off
  function listen(now, dt) {
    let a = null;
    if (analyser) { if (now - heardAt > 15) a = bands(); } else if (KS.a && KS.calls !== calls) { a = KS.a; calls = KS.calls; }
    if (a) {
      const kicks = ears.kicks;
      ears.take(a, now, Math.min(0.2, Math.max(0.005, (now - heardAt) / 1000))); heardAt = now;
      if (ears.kicks > kicks) { pull = Math.round(song) - song; const h = K.hits.find((h) => h > reel + 0.5); reel = h === undefined ? K.hits[0] || 0 : h; }
    } else if (now - heardAt > 1000) ears.silence();
    ears.sense(dt);
    for (const k of ['b', 'm', 'h', 'level']) mu[k] = ears[k];
    mu.k = feel[13]; mu.s = feel[16]; mu.t = feel[19];
    // what crawls and dances does it on the beat; with nothing playing it all but stops
    const awake = Math.min(1, feel[2] * 4), step = pull * (1 - Math.exp(-dt / 0.12));
    pull -= step;
    song += step + dt * (ears.bpm || 110) / 60 * (0.03 + 0.97 * awake);
  }

  // ---------------------------------------------------------------- one frame
  const soft = document.createElement('canvas'), sg = soft.getContext('2d', { alpha: false });
  let W = 0, H = 0, calm = 0, dirty = true, glowed = 0;
  function size() {
    const r = Math.min(2, window.devicePixelRatio || 1);
    W = cv.width = Math.round(innerWidth * r); H = cv.height = Math.round(innerHeight * r); dirty = true;
  }
  addEventListener('resize', size); size();
  const fold = (p, n) => { p %= 2 * n; return p < 0 ? 0 : p > n ? 2 * n - p : p; };   // to the end and back again
  const there = (p) => (1 - Math.cos(p * Math.PI / K.secs)) / 2;   // to the end and gently back, so it never jumps
  const css = (r, gr, b, a) => 'rgba(' + (r | 0) + ',' + (gr | 0) + ',' + (b | 0) + ',' + Math.max(0, Math.min(1, a)).toFixed(3) + ')';

  // a puppet's parts turn about their joints. In silence it only stirs; music wakes its dance, which keeps to the beat,
  // and every kick is one wingbeat more
  let dance = 0, beat = 0, woken = 0;
  const parts = Object.values(K.parts || {});
  for (const P of parts) {
    const all = P.k[1][1].map((r) => r[0]).sort((x, y) => x - y);
    P.reach = (all[Math.floor(all.length * 0.95)] - all[Math.floor(all.length * 0.05)]) / 2;
  }
  const least = Math.min(...parts.map((P) => P.reach)), lead = parts.reduce((m, P) => (!m || P.reach > m.reach ? P : m), null);
  for (const P of parts) {   // which way it beats: with the largest part or against it, as in its own dance
    let c = 0;
    P.k[1][1].forEach((r, i) => { c += r[0] * lead.k[1][1][i][0]; });
    P.beat = (c < 0 ? -1 : 1) * (P.reach - least);   // the body, which carries the others, holds still under them
  }
  function pose(z, ox, oy) {
    const out = {}, much = [0.3 * (1 - woken), 0.6 * woken * set.movement];
    for (const u in K.parts) {
      const P = K.parts[u], v = P.k[0][0].map((x, i) => x + (P.k[1][0][i] - x) * woken);
      P.k.forEach(([, run], k) => {
        const n = run.length, x = (k ? song / K.beats * n : dance * 30) % n, i = Math.min(n - 1, x | 0), f = x - i, a = run[i], b = run[(i + 1) % n];
        for (let j = 0; j < 3; j++) v[j] += much[k] * (a[j] + (b[j] - a[j]) * f);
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

  function trace(o, xy) {
    const line = new Path2D();
    for (let i = 0, j = 0; i < o.length; i++) {
      switch (o.charCodeAt(i)) {
        case 77: line.moveTo(xy[j], xy[j + 1]); j += 2; break;
        case 76: line.lineTo(xy[j], xy[j + 1]); j += 2; break;
        case 81: line.quadraticCurveTo(xy[j], xy[j + 1], xy[j + 2], xy[j + 3]); j += 4; break;
        case 67: line.bezierCurveTo(xy[j], xy[j + 1], xy[j + 2], xy[j + 3], xy[j + 4], xy[j + 5]); j += 6; break;
        default: line.closePath();
      }
    }
    return line;
  }

  function paint(x, full) {
    const hue = (i) => Math.max(0, Math.min(255, x[i]));
    if (x.length < 17) return css(hue(0), hue(1), hue(2), hue(3) / 255);
    const p = g.createLinearGradient(x[5], x[6], x[7], x[8]), gain = full > 0 ? Math.max(0, x[3]) / full : 1;
    p.addColorStop(0, css(hue(9), hue(10), hue(11), hue(12) / 255 * gain));
    p.addColorStop(1, css(hue(13), hue(14), hue(15), hue(16) / 255 * gain));
    return p;
  }

  // what has another outline every moment (glass, glitter, bolts, sparks) is shown as it went in the song; each kick heard
  // now takes it on to the next kick it knew
  let reel = 0;
  const live = () => feel[2] * 4 > 0.15 && set.movement > 0.05;
  function film(s) {
    const r = s.y.find((r) => reel >= r.at && reel < r.at + r.c);
    if (!r) { const was = s.look; s.look = GONE; return was !== GONE; }
    const at = Math.min(r.c - 1, reel - r.at);
    if (s.run === r && Math.abs(at - r.q) < 1e-4 && s.look !== GONE) return false;
    s.run = r; r.q = at; s.line = null;
    const m = r.n * 2, i = Math.min(Math.max(0, r.c - 2), at | 0), t = r.c < 2 ? 0 : at - i, a = r.p + i * m, b = r.c < 2 ? a : a + m, xy = new Float32Array(m);
    for (let k = 0; k < m; k++) xy[k] = (flat[a + k] * (1 - t) + flat[b + k] * t) / K.q;
    const x0 = r.x[Math.min(i, r.x.length - 1)], x1 = r.x[Math.min(i + 1, r.x.length - 1)];
    s.look = x0.map((v, k) => v + (x1[k] - v) * t);
    s.film = trace(r.o, xy); s.even = r.e; s.paint = paint(s.look, x0[3]);
    return true;
  }
  const GONE = [0, 0, 0, 0, 0];

  // a shape's outline and paint for this moment; false: it stands as it stood, and what was made of it last time will do
  function shape(s, rest) {
    if (s.y) {
      if (live()) return film(s);
      if (!s.c) { const was = s.look; s.look = GONE; return !!was && was !== GONE; }
      if (s.look === GONE || s.film) { s.film = s.look = s.line = null; }
    }
    const m = s.n * 2, xy = s.xy, q = 1 / K.q;
    let at = 0;
    const ride = s.t ? K.rides[s.t - 1] : null, idle = s.i || 0, out = ride ? (idle + (1 - idle) * Math.min(1, feel[2] * 4)) * set.movement : 1;   // in silence it goes home
    if (s.c > 1) at = ride ? 1 + ride.at : Math.min(s.c - 1, rest * (s.c - 1));
    let same = s.line && (out < 1e-3 || Math.abs(at - s.at) < 1e-4) && Math.abs(out - s.out) < 1e-3 && !(s.loose && (mu.k > 0.02 || s.grown));
    if (s.w) {
      const now = s.now;
      for (let k = 0; k < s.w.length; k++) {
        const w = s.w[k];
        let v = 0;
        for (let i = 0; i < w.length; i++) v += w[i] * feel[i] * (i < w.length - 1 ? Math.min(1.5, set.sensitivity) : 1);
        now[k] = v * set.movement;
        if (Math.abs(now[k] - s.was[k]) * 1000 > 0.12) same = false;   // (a movement is at most 1000 px for 1)
      }
    }
    if (same) return false;
    s.at = at; s.out = out;
    const f0 = Math.min(Math.max(0, s.c - 2), at | 0), t = s.c < 2 ? 0 : s.j && s.j.includes(f0) ? Math.round(at - f0) : at - f0, a = s.p + f0 * m, b = a + (s.c < 2 ? 0 : m), u = (1 - t) * q, v = t * q;
    if (ride) for (let i = 0, h = s.p; i < m; i++) { const home = flat[h + i]; xy[i] = (home + (flat[a + i] * (1 - t) + flat[b + i] * t - home) * out) * q; }
    else for (let i = 0; i < m; i++) xy[i] = flat[a + i] * u + flat[b + i] * v;
    const x0 = s.x[Math.min(f0, s.x.length - 1)], x1 = s.x[Math.min(f0 + 1, s.x.length - 1)], x = s.look || (s.look = new Float32Array(x0.length));
    const own = s.x[0], far = Math.min(1, out);
    for (let i = 0; i < x.length; i++) { x[i] = x0[i] + (x1[i] - x0[i]) * t; if (ride) x[i] = own[i] + (x[i] - own[i]) * far; }
    if (s.w) for (let k = 0; k < s.w.length; k++) {
      const w = s.was[k] = s.now[k], wq = w * q, d = s.a + k * m;
      if (Math.abs(w) * 1000 < 0.02) continue;
      for (let i = 0; i < m; i++) xy[i] += flat[d + i] * wq;
      if (s.v) for (let i = 0; i < x.length; i++) x[i] += s.v[k][i] * w;
    }
    s.grown = s.loose && mu.k > 0.02;
    if (s.grown) {
      let cx = 0, cy = 0;
      for (let i = 0; i < m; i += 2) { cx += xy[i]; cy += xy[i + 1]; }
      cx /= s.n; cy /= s.n;
      const grow = 1 + 0.5 * mu.k * set.movement;
      for (let i = 0; i < m; i += 2) { xy[i] = cx + (xy[i] - cx) * grow; xy[i + 1] = cy + (xy[i + 1] - cy) * grow; }
    }
    s.line = trace(s.o, xy); s.even = s.e;
    s.paint = paint(x, x0[3]);
    return true;
  }

  function draw() {
    const z = Math.max(W / K.w, H / K.h) * set.zoom * (K.zoom || 1);   // fills the screen, whatever its shape
    const ox = (W - K.w * z) / 2, oy = (H - K.h * z) / 2, at0 = [z, 0, 0, z, ox, oy], poses = pose(z, ox, oy), back = [1 / z, 0, 0, 1 / z, -ox / z, -oy / z];
    const rest = there(calm), bright = mu.k * set.movement * (K.glow || 0) * set.glow;
    let moved = dirty || parts.length > 0 || Math.abs(bright - glowed) > 0.004;
    for (const s of K.shapes) if (shape(s, rest)) moved = true;
    if (!moved) return;   // nothing has changed: the last picture stands, and the computer rests
    dirty = false; glowed = bright;
    g.setTransform(1, 0, 0, 1, 0, 0);
    g.globalCompositeOperation = 'source-over';
    g.fillStyle = K.bg; g.fillRect(0, 0, W, H);
    g.setTransform(...at0);
    g.lineJoin = g.lineCap = 'round';
    let on = at0;
    for (const s of K.shapes) {
      if (s.look[3] < 1) continue;
      const to = (s.r && poses[s.r]) || at0;
      if (to !== on) { g.setTransform(...to); on = to; }
      g.globalCompositeOperation = BLEND[s.b] || 'source-over';
      const put = () => { const line = s.film || s.line; if (s.f & 1) g.fill(line, s.even ? 'evenodd' : 'nonzero'); else g.stroke(line); };
      if (s.f & 1) g.fillStyle = s.paint; else { g.strokeStyle = s.paint; g.lineWidth = Math.max(0.2, s.look[4]); }
      put();
      if (s.m) for (const M of s.m) { g.setTransform(...mul(mul(at0, M), mul(back, to))); put(); on = null; }
    }
    glow();
    if (set.brightness < 1) {
      g.setTransform(1, 0, 0, 1, 0, 0); g.globalCompositeOperation = 'source-over';
      g.fillStyle = 'rgba(0,0,0,' + (1 - set.brightness) + ')'; g.fillRect(0, 0, W, H);
    }
  }

  let last = performance.now(), due = 0, hush = 0;
  function step(now, dt) {
    listen(now, dt);
    woken += (Math.min(1, mu.level * 2.5) - woken) * (1 - Math.exp(-dt / 0.7));
    dance += dt * 0.25;
    beat += (mu.k - beat) * (1 - Math.exp(-dt / (mu.k > beat ? 0.03 : 0.12)));   // down fast, back softly
    calm += dt;
    reel = (reel + dt * 10 * Math.min(1, feel[2] * 4)) % K.film;
    for (const r of K.rides) {   // what flows or crawls: as far in this moment as the music of now would take it
      let v = 0;
      for (let i = 0; i < feel.length; i++) v += r.w[i] * feel[i];
      r.at = ((r.at || 0) + Math.min(4, Math.max(r.s, v - 0.02) / r.d[(r.at || 0) | 0]) * dt * 10 * Math.min(1.5, set.sensitivity)) % r.d.length;
    }
    draw();
  }
  function loop(now) {
    requestAnimationFrame(loop);
    if (set.fps && now < due - 1) return;
    hush = mu.level > 0.01 ? now : hush;
    due = Math.max(now, due + 1000 / (now - hush > 4000 ? Math.min(15, set.fps || 30) : set.fps || 30));   // nothing playing: half the work will do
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
    dirty = true;
    for (const s of K.shapes) s.line = null;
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
          : 'Sound check OK   bass ' + bar(mu.b) + '   mids ' + bar(mu.m) + '   highs ' + bar(mu.h)
            + '\n' + (ears.bpm ? Math.round(ears.bpm) + ' BPM   ' : '') + ['kick ', 'snare ', 'hat '].map((n, i) => n + ([mu.k, mu.s, mu.t][i] > 0.3 ? '\u25CF' : '\u25CB')).join('   ');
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
  window.kinseamTest = { mu, step, set, draw, ears, shapes: K.shapes, at: () => song };   // for the checks
  requestAnimationFrame(loop);
})().catch((e) => {   // never just a black screen
  const d = document.createElement('div');
  d.style.cssText = 'position:fixed;inset:0;display:flex;align-items:center;justify-content:center;font:20px system-ui,sans-serif;color:#f6e3b4;text-align:center;padding:10vw';
  d.textContent = 'Kinseam wallpaper: ' + (e && e.message || e);
  document.body.appendChild(d);
});
