// The workbench creates one module on demand, shared by the inline and enlarged views.
export class ElementalPlayer {
    constructor(mount, rules, onVariant) {
        this.mount = mount;
        this.rules = rules;
        this.onVariant = onVariant;
        this.root = document.createElement('div');
        this.root.className = 'ef-player';
        this.root.innerHTML = `
          <div class="ef-field">
            <canvas class="ef-battle" width="1" height="1" tabindex="0"
                    aria-label="演武场，可拖动旋转视角，双击复位"></canvas>
            <canvas class="ef-inset" width="1" height="1" aria-label="施法动作近景"></canvas>
            <div class="ef-tools">
              <button type="button" data-action="reset" hidden>复位</button>
              <button type="button" data-action="top" aria-pressed="false">俯视</button>
              <button type="button" data-action="zone" aria-pressed="false" title="显示场上示例的作用范围">范围</button>
              <button type="button" data-action="expand">放大</button>
            </div>
            <select class="ef-phase" aria-label="查看招式分段"></select>
            <div class="ef-variants" role="group" aria-label="施放方式">
              <button type="button" data-mode="combo">左键连招</button>
              <button type="button" data-mode="cast">主动施放</button>
            </div>
          </div>
          <div class="ef-controls">
            <button type="button" data-action="play"></button>
            <button type="button" data-action="replay">重播</button>
            <div class="ef-track">
              <div class="ef-marks" aria-hidden="true"></div>
              <input type="range" value="0" min="0" max="1" step="0.01" aria-label="动画进度">
            </div>
            <span class="ef-time"></span>
            <select aria-label="播放速度">
              <option value="0.25">0.25×</option><option value="0.5">0.5×</option>
              <option value="1" selected>1×</option><option value="1.5">1.5×</option>
            </select>
          </div>`;
        const find = selector => this.root.querySelector(selector);
        this.buttons = Object.fromEntries([...this.root.querySelectorAll('[data-action]')].map(b => [b.dataset.action, b]));
        this.variants = find('.ef-variants');
        this.canvas = find('.ef-battle');
        this.stage = new ElementalStage(this.canvas, find('.ef-inset'));
        this.scrub = find('input');
        this.speed = find('.ef-controls select');
        this.timeLabel = find('.ef-time');
        this.phaseLabel = find('.ef-phase');
        this.marks = find('.ef-marks');
        this.dialog = document.createElement('dialog');
        this.dialog.className = 'ef-dialog';
        this.dialog.innerHTML = `
          <header>
            <h2></h2>
            <div class="ef-gallery" hidden>
              <button type="button">上一招</button>
              <select aria-label="选择招式"></select>
              <button type="button">下一招</button>
            </div>
          </header>`;
        this.gallery = this.dialog.querySelector('.ef-gallery');
        this.choices = this.gallery.querySelector('select');
        this.gallery.firstElementChild.onclick = () => this.stepGallery(-1);
        this.gallery.lastElementChild.onclick = () => this.stepGallery(1);
        this.mount.replaceChildren(this.root, this.dialog);
        this.time = 0;
        this.frame = now => this.tick(now);
        this.buttons.play.onclick = () => this.play(!this.playing);
        this.buttons.replay.onclick = () => { this.time = 0; this.play(true); };
        this.scrub.oninput = () => { this.time = Number(this.scrub.value); this.play(false); };
        this.phaseLabel.onpointerdown = () => this.play(false);
        this.phaseLabel.onchange = () => this.seekPhase(this.phaseLabel.selectedIndex);
        this.variants.onclick = e => {
            const mode = e.target.dataset.mode;
            if (!mode || mode === this.mode) return;
            this.show(this.entry, mode);
            this.onVariant?.(mode);
        };
        this.buttons.expand.onclick = () => this.expand();
        this.dialog.onclose = () => this.restore();
        this.installCamera();
        this.visibility = () => this.syncPlayback();
        document.addEventListener('visibilitychange', this.visibility);
        this.sizing = new ResizeObserver(() => this.paint());
        this.sizing.observe(this.canvas);
        this.observer = new IntersectionObserver(([state]) => {
            this.visible = state.isIntersecting;
            this.syncPlayback();
        });
        this.observer.observe(this.canvas);
    }

    setGallery(rows, onSelect) {
        const entries = rows.filter(row => row.preview);
        this.gallery.hidden = entries.length < 2;
        this.dialog.querySelector('h2').hidden = !this.gallery.hidden;
        this.choices.replaceChildren(...entries.map(entry =>
            new Option([entry.name, entry.elements[0], entry.realm].filter(Boolean).join(' · '), entry.id)));
        this.choices.onchange = () => onSelect(this.choices.value);
    }

    stepGallery(direction) {
        const count = this.choices.length;
        this.choices.selectedIndex = (this.choices.selectedIndex + direction + count) % count;
        this.choices.onchange();
    }

    seekPhase(index) {
        const start = this.phases[index].at;
        const end = this.phases[index + 1]?.at ?? this.clip.length;
        // Stop just inside the chosen phase, once the effect is visible.
        this.time = index ? start + Math.min(.14, (end - start) / 2) : 0;
        this.play(false);
    }

    show(entry, mode = 'combo', poster = false) {
        this.entry = entry;
        this.mode = entry.combo && mode === 'combo' ? 'combo' : 'cast';
        const clip = entry.preview.spell
            ? spellClip(entry, this.mode === 'combo', this.rules)
            : realmClip(entry.preview, this.rules);
        this.stage.setClip(clip);
        this.clip = clip;
        this.root.dataset.element = entry.route;
        this.choices.value = entry.id;
        this.dialog.querySelector('h2').textContent = entry.name;
        this.dialog.setAttribute('aria-label', entry.name + ' · 动作与特效');
        this.canvas.setAttribute('aria-label', entry.name + '，拖动旋转视角，双击复位');
        this.variants.hidden = !entry.combo;
        for (const button of this.variants.children) {
            button.setAttribute('aria-pressed', String(button.dataset.mode === this.mode));
        }
        this.buttons.reset.hidden = true;
        this.buttons.top.setAttribute('aria-pressed', 'false');
        this.scrub.max = clip.length.toFixed(2);
        this.phases = [{at: 0, label: '起手'}, ...clip.markers];
        this.phaseIndex = -1;
        this.phaseLabel.replaceChildren(...this.phases.map(mark => new Option(mark.label, mark.at)));
        this.marks.replaceChildren(...clip.markers.map(mark => {
            const tick = document.createElement('i');
            tick.style.left = 100 * mark.at / clip.length + '%';
            return tick;
        }));
        const reduced = matchMedia('(prefers-reduced-motion: reduce)').matches;
        this.time = reduced || poster ? clip.poster : 0;
        this.play(!reduced);
    }

    play(value) {
        if (value && this.time >= this.clip.length) this.time = 0;
        this.playing = value;
        this.buttons.play.textContent = value ? '暂停' : '播放';
        this.syncPlayback();
    }

    syncPlayback() {
        cancelAnimationFrame(this.raf);
        this.previous = null;
        this.paint();
        if (this.visible && this.playing && !document.hidden) this.raf = requestAnimationFrame(this.frame);
    }

    tick(now) {
        if (this.previous !== null) {
            const elapsed = Math.min(.1, (now - this.previous) / 1000);
            this.time = (this.time + elapsed * Number(this.speed.value)) % this.clip.length;
        }
        this.previous = now;
        this.paint();
        this.raf = requestAnimationFrame(this.frame);
    }

    paint() {
        if (!this.clip || !this.canvas.clientWidth) return;
        this.stage.draw(this.time);
        const index = this.phases.findLastIndex(m => m.at <= this.time + 1e-6);
        if (this.phaseIndex !== index) {
            this.phaseIndex = index;
            this.phaseLabel.selectedIndex = index;
            this.onPhaseChange?.(index);
        }
        this.scrub.value = this.time.toFixed(2);
        this.scrub.style.setProperty('--played', 100 * this.time / this.clip.length + '%');
        this.timeLabel.textContent = `${this.time.toFixed(2)} / ${this.clip.length.toFixed(2)} 秒`;
    }

    installCamera() {
        const stage = this.stage;
        const canvas = this.canvas;
        const view = changed => {
            this.buttons.reset.hidden = !changed;
            this.buttons.top.setAttribute('aria-pressed', String(stage.pitch > 1.5));
            stage.dirty = true;
            this.paint();
        };
        this.buttons.zone.onclick = () => {
            stage.coverage = !stage.coverage;
            this.buttons.zone.setAttribute('aria-pressed', String(stage.coverage));
            this.paint();
        };
        this.buttons.top.onclick = () => {
            if (stage.pitch > 1.5) {
                stage.resetView();
                view(false);
            } else {
                stage.pitch = 1.54;
                stage.yaw = 0;
                stage.zoom = 1;
                view(true);
            }
        };
        this.buttons.reset.onclick = canvas.ondblclick = () => { stage.resetView(); view(false); };
        canvas.onpointerdown = event => {
            if (!event.isPrimary) return;
            canvas.setPointerCapture(event.pointerId);
            this.drag = {x: event.clientX, y: event.clientY, yaw: stage.yaw, pitch: stage.pitch};
        };
        canvas.onpointermove = event => {
            if (!this.drag || !canvas.hasPointerCapture(event.pointerId)) return;
            stage.yaw = this.drag.yaw + (event.clientX - this.drag.x) * .011;
            stage.pitch = clamp(this.drag.pitch + (event.clientY - this.drag.y) * .009, .16, 1.54);
            view(true);
        };
        canvas.onlostpointercapture = () => { this.drag = null; };
        canvas.onwheel = event => {
            if (!this.dialog.open && document.activeElement !== canvas) return;
            if (event.ctrlKey) return;
            event.preventDefault();
            stage.zoom = clamp(stage.zoom * Math.exp(-event.deltaY * .0012), .64, 2.9);
            view(true);
        };
        canvas.onkeydown = event => {
            if (event.code === 'Space') {
                this.play(!this.playing);
            } else if (event.key === 'ArrowLeft' || event.key === 'ArrowRight') {
                this.time = clamp(this.time + (event.key === 'ArrowLeft' ? -TICK : TICK), 0, this.clip.length);
                this.play(false);
            } else return;
            event.preventDefault();
        };
    }

    expand() {
        if (this.dialog.open) {
            this.dialog.close();
            return;
        }
        this.mount.style.minHeight = this.root.offsetHeight + 'px';
        this.buttons.expand.textContent = '收起';
        this.dialog.append(this.root);
        this.dialog.showModal();
        this.buttons.expand.focus({preventScroll: true});
        this.paint();
    }

    restore() {
        this.mount.prepend(this.root);
        this.mount.style.minHeight = '';
        this.buttons.expand.textContent = '放大';
        this.buttons.expand.focus({preventScroll: true});
        this.paint();
    }

    destroy() {
        this.playing = false;
        this.clip = null;
        cancelAnimationFrame(this.raf);
        this.sizing.disconnect();
        this.observer.disconnect();
        document.removeEventListener('visibilitychange', this.visibility);
        this.dialog.onclose = null;
        if (this.dialog.open) this.dialog.close();
        this.dialog.remove();
        this.mount.replaceChildren();
    }
}
