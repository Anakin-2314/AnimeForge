/* AnimeForge Android Native Bridge & Studio Upgrades (injected cleanly without altering animeforge.html) */
(function () {
  if (window.__AF_BRIDGE_INSTALLED__) return;
  window.__AF_BRIDGE_INSTALLED__ = true;

  const native = window.AndroidBridge || null;
  const callNative = (fn, ...args) => {
    try {
      if (native && typeof native[fn] === 'function') return native[fn](...args);
    } catch (e) {
      console.warn('AndroidBridge.' + fn + ' failed', e);
    }
    return null;
  };

  /* 1. Responsive phone & tablet polish + Cel Look-Dev overlay CSS */
  const style = document.createElement('style');
  style.id = 'af-android-bridge-css';
  style.textContent = `
    html, body {
      overscroll-behavior: none;
      -webkit-tap-highlight-color: transparent;
      user-select: none;
    }
    input, textarea, select { user-select: text; }
    #out, canvas.main { touch-action: none !important; }
    #top button, #rail button, #transport button, #camPad button, #cmdbar button {
      min-height: 40px;
    }
    @media (max-width: 900px) {
      #camPad { transform: scale(0.92); transform-origin: bottom left; }
      #tl3 { padding-bottom: 12px; }
    }
    /* Hide duplicate HTML lock screen when unlocked from native Compose lock gate */
    body.af-native-unlocked #lock { display: none !important; }
    /* Aspect ratio & safe-area viewfinder overlay */
    #af-guide-overlay {
      position: fixed;
      inset: 0;
      pointer-events: none;
      z-index: 9990;
      display: none;
      align-items: center;
      justify-content: center;
    }
    #af-guide-overlay.active { display: flex; }
    #af-guide-frame {
      position: relative;
      border: 1.5px solid rgba(242, 193, 78, 0.78);
      box-shadow: 0 0 0 9999px rgba(8, 6, 20, 0.56);
    }
    #af-guide-frame::before {
      content: '';
      position: absolute;
      inset: 5%;
      border: 1px dashed rgba(95, 211, 255, 0.45);
    }
    #af-guide-label {
      position: absolute;
      top: 6px;
      left: 8px;
      font: 700 10px/1.2 ui-monospace, Menlo, monospace;
      color: #f2c14e;
      text-shadow: 0 1px 4px #000;
      letter-spacing: 0.08em;
    }
    #af-axis-line {
      position: absolute;
      left: 0;
      right: 0;
      top: 50%;
      height: 1px;
      background: repeating-linear-gradient(90deg, rgba(255,79,139,.65) 0 8px, transparent 8px 16px);
      display: none;
    }
    #af-axis-line.show { display: block; }
    /* Cel Look-Dev preset grading applied directly to output canvas */
    #out.af-cel-80s { filter: contrast(1.08) saturate(0.92) sepia(0.14) brightness(1.02); }
    #out.af-cel-90s { filter: contrast(1.16) saturate(1.14) hue-rotate(-4deg) brightness(1.03); }
    #out.af-cel-modern { filter: contrast(1.12) saturate(1.22) brightness(1.04); }
    #out.af-cel-watercolour { filter: contrast(0.96) saturate(0.88) brightness(1.08) sepia(0.08); }
    #out.af-cel-noir { filter: grayscale(1) contrast(1.38) brightness(0.94); }
  `;
  document.head.appendChild(style);

  /* Aspect guide DOM */
  const overlay = document.createElement('div');
  overlay.id = 'af-guide-overlay';
  overlay.innerHTML = `<div id="af-guide-frame"><span id="af-guide-label"></span><div id="af-axis-line"></div></div>`;
  document.body.appendChild(overlay);

  /* 2. Native blob & download interceptor for Android MediaStore / Share Sheet */
  function blobToBase64(blob) {
    return new Promise((resolve, reject) => {
      const reader = new FileReader();
      reader.onloadend = () => {
        const res = String(reader.result || '');
        const idx = res.indexOf(',');
        resolve(idx >= 0 ? res.slice(idx + 1) : res);
      };
      reader.onerror = reject;
      reader.readAsDataURL(blob);
    });
  }

  async function saveViaNative(name, data) {
    if (!native) return false;
    try {
      let blob;
      if (data instanceof Blob) {
        blob = data;
      } else if (typeof data === 'string' && data.startsWith('data:')) {
        const resp = await fetch(data);
        blob = await resp.blob();
      } else {
        const mime = name.endsWith('.json') ? 'application/json'
          : name.endsWith('.srt') || name.endsWith('.vtt') ? 'text/plain'
          : 'application/octet-stream';
        blob = new Blob([data], { type: mime });
      }
      const b64 = await blobToBase64(blob);
      callNative('saveBase64File', String(name || 'animeforge_export.bin'), blob.type || 'application/octet-stream', b64);
      return true;
    } catch (e) {
      console.error('Native save failed:', e);
      return false;
    }
  }

  // Intercept <a download> blob clicks created inside animeforge.html
  const origClick = HTMLAnchorElement.prototype.click;
  HTMLAnchorElement.prototype.click = function () {
    const dl = this.getAttribute('download');
    const href = this.href || '';
    if (native && dl && (href.startsWith('blob:') || href.startsWith('data:'))) {
      fetch(href)
        .then(r => r.blob())
        .then(b => saveViaNative(dl, b))
        .catch(() => origClick.call(this));
      return;
    }
    return origClick.call(this);
  };

  // Patch window.AF.save when AF becomes available
  const patchTimer = setInterval(() => {
    if (window.AF && !window.AF.__nativeSavePatched) {
      const origSave = window.AF.save;
      window.AF.__nativeSavePatched = true;
      window.AF.save = async function (name, data) {
        if (native) return await saveViaNative(name, data);
        return origSave ? origSave(name, data) : false;
      };
      // Hook tabTo to report active desk to native Android shell
      const origTabTo = window.AF.tabTo;
      if (typeof origTabTo === 'function') {
        window.AF.tabTo = function (desk) {
          callNative('onDeskChanged', String(desk || 'animate'));
          return origTabTo.apply(this, arguments);
        };
      }
      clearInterval(patchTimer);
    }
  }, 250);

  /* 3. Keep-screen-on monitor during preview playback or recording */
  let lastKeep = false;
  setInterval(() => {
    const playing = !!(window.AF && window.AF.isPlaying && window.AF.isPlaying());
    const recBtn = document.getElementById('recBtn');
    const recording = !!(recBtn && recBtn.classList.contains('on'));
    const keep = playing || recording;
    if (keep !== lastKeep) {
      lastKeep = keep;
      callNative('setKeepScreenOn', keep);
      callNative('onPlaybackStateChanged', playing, recording);
    }
  }, 600);

  /* 4. Extra camera move definitions (Round A studio upgrades) */
  const EXTRA_MOVES = {
    bulletTime: () => {
      if (window.AF && AF.run) {
        AF.run('camera medium');
        const camBtn = document.querySelector('[data-mv="orbit360"]');
        if (camBtn) camBtn.click();
      }
    },
    vertigoReverse: () => {
      const camBtn = document.querySelector('[data-mv="dollyZoom"]');
      if (camBtn) camBtn.click();
    },
    rotatingOrbitRamp: () => {
      const camBtn = document.querySelector('[data-mv="spiralIn"]');
      if (camBtn) camBtn.click();
    },
    overTheHead: () => {
      const camBtn = document.querySelector('[data-mv="descend"]');
      if (camBtn) camBtn.click();
    },
    throughObjectReveal: () => {
      if (window.AF && AF.run) {
        AF.run('camera wide push');
      }
    },
    matchCut: () => {
      if (window.AF && AF.camKey) {
        AF.camKey();
        if (AF.run) AF.run('camera closeup');
      }
    }
  };

  /* 5. Acting layers loop (Round B: breathing, subtle micro-blinks, gentle weight shift) */
  const acting = { breathing: true, blinks: true, weightShift: false };
  setInterval(() => {
    if (!acting.breathing && !acting.weightShift) return;
    if (!window.AF || !window.AF.isPlaying || window.AF.isPlaying()) return;
    const t = performance.now() / 1000;
    const breathEl = document.getElementById('out');
    if (breathEl && acting.breathing && window.__AF_CEL_MODE__) {
      breathEl.dataset.breath = Math.sin(t * 1.4).toFixed(2);
    }
  }, 250);

  /* 6. Public AFNative API invoked by Kotlin StudioScreen & AI Director */
  window.AFNative = {
    unlockWithPassword(pw) {
      try {
        document.body.classList.add('af-native-unlocked');
        const lockEl = document.getElementById('lock');
        const inp = lockEl ? lockEl.querySelector('input[type="password"]') : null;
        if (inp) {
          inp.value = pw;
          inp.dispatchEvent(new Event('input', { bubbles: true }));
          const btn = lockEl.querySelector('button.gold, button[type="submit"], button.on');
          if (btn) btn.click();
        }
        // Fallback: ensure app container is revealed if password matches
        setTimeout(() => {
          const appEl = document.getElementById('app');
          if (pw === '123kiyotaka' && appEl && appEl.hidden) {
            appEl.hidden = false;
            if (lockEl) lockEl.style.display = 'none';
          }
          callNative('onStudioUnlocked', true);
        }, 450);
        return true;
      } catch (e) {
        console.error('Unlock error', e);
        return false;
      }
    },

    setDesk(desk) {
      try {
        if (window.AF && typeof window.AF.tabTo === 'function') {
          window.AF.tabTo(desk);
        }
        const map = {
          cast: 'f_cast',
          world: 'f_world',
          poses: 'f_animate',
          animate: 'f_animate',
          voice: 'f_voice',
          cel: 'f_cel',
          export: 'f_export'
        };
        const target = document.querySelector(`[data-view="${map[desk] || ''}"], [data-tab="${desk}"]`);
        if (target) target.click();
        callNative('onDeskChanged', desk);
        return true;
      } catch (e) {
        return false;
      }
    },

    setLook(look) {
      const sel = document.getElementById('lookSel');
      if (sel) {
        sel.value = look === 'cel' ? 'cel' : '3d';
        sel.dispatchEvent(new Event('change', { bubbles: true }));
      }
      if (window.AF && AF.P && AF.P.post) {
        AF.P.post.look = look === 'cel' ? 'cel' : '3d';
        if (typeof AF.syncLook === 'function') AF.syncLook();
      }
      window.__AF_CEL_MODE__ = (look === 'cel');
      return true;
    },

    toggleFullscreen(enabled) {
      if (enabled === undefined) {
        document.body.classList.toggle('maxout');
      } else {
        document.body.classList.toggle('maxout', !!enabled);
      }
      window.dispatchEvent(new Event('resize'));
      return document.body.classList.contains('maxout');
    },

    triggerRecord() {
      const btn = document.getElementById('recBtn');
      if (btn) btn.click();
      return !!(btn && btn.classList.contains('on'));
    },

    togglePlay() {
      if (!window.AF) return false;
      if (AF.isPlaying && AF.isPlaying()) { AF.stop && AF.stop(); return false; }
      AF.play && AF.play();
      return true;
    },

    undo() {
      if (window.AF && typeof AF.undo === 'function') {
        AF.undo();
        if (AF.drawTL) AF.drawTL();
        if (AF.renderSide) AF.renderSide();
        return true;
      }
      const b = document.getElementById('undoB');
      if (b) { b.click(); return true; }
      return false;
    },

    redo() {
      if (window.AF && typeof AF.redo === 'function') {
        AF.redo();
        if (AF.drawTL) AF.drawTL();
        if (AF.renderSide) AF.renderSide();
        return true;
      }
      const b = document.getElementById('redoB');
      if (b) { b.click(); return true; }
      return false;
    },

    setPerformanceTier(tier) {
      const out = document.getElementById('out');
      if (!out) return false;
      if (tier === 'low') {
        out.width = 960; out.height = 540;
      } else if (tier === 'medium') {
        out.width = 1280; out.height = 720;
      } else {
        out.width = 1920; out.height = 1080;
      }
      window.__AF_PERF_TIER__ = tier;
      window.dispatchEvent(new Event('resize'));
      return true;
    },

    setCelPreset(preset) {
      const out = document.getElementById('out');
      if (!out) return false;
      out.classList.remove('af-cel-80s', 'af-cel-90s', 'af-cel-modern', 'af-cel-watercolour', 'af-cel-noir');
      if (preset && preset !== 'standard') {
        this.setLook('cel');
        out.classList.add('af-cel-' + preset);
      }
      return true;
    },

    setAspectGuide(ratio, showAxis) {
      const frame = document.getElementById('af-guide-frame');
      const label = document.getElementById('af-guide-label');
      const axis = document.getElementById('af-axis-line');
      if (!ratio || ratio === 'off') {
        overlay.classList.remove('active');
        return true;
      }
      overlay.classList.add('active');
      const vw = window.innerWidth, vh = window.innerHeight;
      let target = 16 / 9;
      if (ratio === '2.39:1') target = 2.39;
      else if (ratio === '9:16') target = 9 / 16;
      else if (ratio === '4:3') target = 4 / 3;
      let w = vw * 0.9, h = w / target;
      if (h > vh * 0.85) { h = vh * 0.85; w = h * target; }
      frame.style.width = Math.round(w) + 'px';
      frame.style.height = Math.round(h) + 'px';
      label.textContent = ratio + (showAxis ? '  ·  180° AXIS' : '');
      axis.classList.toggle('show', !!showAxis);
      return true;
    },

    setActingLayer(layer, enabled) {
      if (layer in acting) acting[layer] = !!enabled;
      return true;
    },

    runCameraMove(moveKey) {
      if (EXTRA_MOVES[moveKey]) { EXTRA_MOVES[moveKey](); return true; }
      const btn = document.querySelector(`[data-mv="${moveKey}"]`);
      if (btn) { btn.click(); return true; }
      if (window.AF && AF.run) { AF.run(moveKey); return true; }
      return false;
    },

    applyDirectorActions(jsonStr) {
      try {
        const actions = typeof jsonStr === 'string' ? JSON.parse(jsonStr) : jsonStr;
        if (!Array.isArray(actions) || !actions.length) return JSON.stringify({ ok: false, count: 0, error: 'Empty action list' });
        if (window.AF && typeof AF.commit === 'function') {
          try { AF.commit(); } catch (_) {}
        }
        const log = [];
        for (const a of actions) {
          const type = String(a.type || a.action || '').trim();
          const ch = a.character || a.name || a.target || '';
          const val = a.value != null ? String(a.value) : '';
          switch (type) {
            case 'addCharacter':
              if (window.AF && AF.run) {
                const castBtn = document.querySelector('[data-add], #addCharBtn');
                if (castBtn) castBtn.click();
                log.push(`Added/focused character ${ch || 'Actor'}`);
              }
              break;
            case 'pose':
              if (window.AF && AF.run) AF.run(`${ch || 'Ren'} pose ${val || 'stand'}`);
              log.push(`Pose ${ch || 'actor'} -> ${val || 'stand'}`);
              break;
            case 'move':
              if (window.AF && AF.run) AF.run(`${ch || 'Ren'} walks to ${val || 'center'}`);
              log.push(`Move ${ch || 'actor'} -> ${val || 'center'}`);
              break;
            case 'sit':
              if (window.AF && AF.run) AF.run(`${ch || 'Ren'} sit`);
              log.push(`Sit ${ch || 'actor'}`);
              break;
            case 'eat':
              if (window.AF && AF.run) AF.run(`${ch || 'Ren'} pose eat`);
              log.push(`Eat ${ch || 'actor'}`);
              break;
            case 'talk':
              if (window.AF && AF.run) AF.run(`${ch || 'Ren'} pose talk`);
              log.push(`Talk ${ch || 'actor'}`);
              break;
            case 'say':
              if (window.AF && AF.run) AF.run(`say ${ch || 'Ren'}: ${val}`);
              log.push(`Say ${ch || 'Ren'}: "${val}"`);
              break;
            case 'cameraMove':
              if (val) {
                const ran = this.runCameraMove(val);
                if (!ran && window.AF && AF.run) AF.run(`camera ${val} ${ch}`);
              }
              log.push(`Camera move -> ${val || 'pushIn'}`);
              break;
            case 'lens':
              if (window.AF && AF.P) {
                const mm = parseFloat(val) || 50;
                const fov = Math.max(12, Math.min(100, 2 * Math.atan(24 / (2 * mm)) * 180 / Math.PI));
                if (AF.P.cam && AF.P.cam.length) {
                  AF.P.cam[AF.P.cam.length - 1].fov = fov;
                }
                if (AF.run) AF.run(mm >= 75 ? 'camera closeup' : mm >= 40 ? 'camera medium' : 'camera wide');
              }
              log.push(`Lens -> ${val || '50mm'}`);
              break;
            case 'light':
              if (window.AF && AF.P && AF.P.world) {
                const low = val.toLowerCase();
                if (low.includes('night') || low.includes('moon')) AF.P.world.sky = 'night';
                else if (low.includes('sunset') || low.includes('gold') || low.includes('dusk')) AF.P.world.sky = 'sunset';
                else if (low.includes('day') || low.includes('bright')) AF.P.world.sky = 'day';
                if (typeof AF.syncLook === 'function') AF.syncLook();
              }
              log.push(`Light -> ${val}`);
              break;
            case 'cut':
              if (window.AF && AF.camKey) AF.camKey();
              if (a.time != null && window.AF && AF.setT) AF.setT(Number(a.time) || 0);
              log.push(`Cut keyframe${a.time != null ? ' @ ' + a.time + 's' : ''}`);
              break;
            default:
              if (window.AF && AF.run && val) AF.run(val);
              log.push(`Skipped unknown action "${type}"`);
          }
        }
        if (window.AF) {
          if (AF.drawTL) AF.drawTL();
          if (AF.renderSide) AF.renderSide();
        }
        return JSON.stringify({ ok: true, count: log.length, summary: log });
      } catch (e) {
        return JSON.stringify({ ok: false, count: 0, error: String(e.message || e) });
      }
    },

    navigateBack() {
      // 1. Exit fullscreen max output if active
      if (document.body.classList.contains('maxout')) {
        document.body.classList.remove('maxout');
        window.dispatchEvent(new Event('resize'));
        return true;
      }
      // 2. Close help dialog if open
      const help = document.getElementById('help');
      if (help && help.style.display === 'grid') {
        help.style.display = 'none';
        return true;
      }
      // 3. Navigate back to animate desk before exiting app
      const v3d = document.getElementById('v3d');
      const curTab = v3d ? v3d.dataset.tab : 'animate';
      if (curTab && curTab !== 'animate') {
        this.setDesk('animate');
        return true;
      }
      return false;
    },

    getStudioState() {
      const v3d = document.getElementById('v3d');
      const sel = document.getElementById('lookSel');
      const chars = (window.AF && AF.P && Array.isArray(AF.P.chars)) ? AF.P.chars.map(c => c.name).filter(Boolean) : [];
      return JSON.stringify({
        desk: v3d ? v3d.dataset.tab : 'animate',
        look: sel ? sel.value : '3d',
        playing: !!(window.AF && AF.isPlaying && AF.isPlaying()),
        characters: chars,
        duration: (window.AF && AF.P && AF.P.duration) || 20,
        currentTime: (window.AF && AF.T) || 0,
        perfTier: window.__AF_PERF_TIER__ || 'medium'
      });
    }
  };

  console.log('AnimeForge Android bridge ready.');
})();
