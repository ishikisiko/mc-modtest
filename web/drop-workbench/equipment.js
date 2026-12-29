'use strict';

// 只在第一次打开图鉴时载入模型查看器。切换品质和筛选时沿用当前视角。
const openEquipment = (() => {
    const view = document.getElementById('equipment-view');
    const get = name => document.getElementById('gear-' + name);
    const source = file => new URL(file, view.dataset.index).href;
    const labels = {weapon: '攻击', armor: '肉身防御', tool: '采掘速度'};
    const realms = ['入门', '炼气', '筑基', '金丹', '元婴', '化神', '其他'];
    const ranks = ['', 'Ⅰ', 'Ⅱ', 'Ⅲ'];
    const types = ['剑', '枪', '拳套', '尺', '头盔', '胸甲', '护腿', '战靴', '镐', '斧', '锹', '锄'];
    const list = get('list');
    const detail = get('detail');
    const search = get('search');
    const realm = get('realm');
    const set = get('set');
    const canvas = get('canvas');
    const status = get('status');
    const hint = get('hint');
    let data, selected, reading, scene, library, request, activeFile;
    let category = '', quality = 0, mode = 'set';

    function three() {
        if (!library) library = new Promise((resolve, reject) => {
            const script = document.createElement('script');
            script.src = view.dataset.three;
            script.onload = () => resolve(window.THREE);
            script.onerror = () => { library = null; reject(new Error('模型查看器加载失败')); };
            document.head.append(script);
        });
        return library;
    }

    function viewer(T) {
        const renderer = new T.WebGLRenderer({canvas, alpha: true, antialias: true});
        const world = new T.Scene();
        const camera = new T.OrthographicCamera(-1, 1, 1, -1, .01, 500);
        camera.position.z = 120;
        const pivot = new T.Group();
        const light = new T.DirectionalLight(0xfff6e3, .84);
        light.position.set(-3, 5, 4);
        const edge = new T.DirectionalLight(0xb5dafa, .45);
        edge.position.set(3, 2, -4);
        world.add(new T.HemisphereLight(0xffffff, 0xcecad4, .82), light, edge, pivot);
        let size = 1, zoom = 1, dragging, initial;
        renderer.setPixelRatio(Math.min(2, window.devicePixelRatio));
        const draw = () => {
            const width = canvas.clientWidth, height = canvas.clientHeight;
            if (!width || !height) return;
            const scale = size / Math.min(width, height) / zoom;
            camera.left = -width * scale / 2;
            camera.right = -camera.left;
            camera.top = height * scale / 2;
            camera.bottom = -camera.top;
            camera.updateProjectionMatrix();
            renderer.render(world, camera);
        };
        function reset() {
            if (!initial) return;
            pivot.rotation.copy(initial);
            zoom = 1;
            draw();
        }
        function rotate(dx, dy) {
            pivot.rotation.y += dx;
            pivot.rotation.x = Math.max(-1.5, Math.min(1.5, pivot.rotation.x + dy));
            draw();
        }
        function magnify(factor) {
            zoom = Math.max(.55, Math.min(3, factor * zoom));
            draw();
        }
        canvas.addEventListener('pointerdown', event => {
            dragging = [event.clientX, event.clientY];
            canvas.setPointerCapture(event.pointerId);
        });
        canvas.addEventListener('lostpointercapture', () => { dragging = null; });
        canvas.addEventListener('pointermove', event => {
            if (!dragging) return;
            rotate((event.clientX - dragging[0]) * .012, (event.clientY - dragging[1]) * .01);
            dragging = [event.clientX, event.clientY];
        });
        canvas.addEventListener('wheel', event => {
            event.preventDefault();
            magnify(Math.exp(-event.deltaY * .001));
        }, {passive: false});
        canvas.addEventListener('keydown', event => {
            const keys = {ArrowLeft: [-.2, 0], ArrowRight: [.2, 0], ArrowDown: [0, .2], ArrowUp: [0, -.2]};
            if (keys[event.key]) rotate(...keys[event.key]);
            else if (event.key === '+' || event.key === '=') magnify(1.2);
            else if (event.key === '-') magnify(1/1.2);
            else if (event.key === 'Home') reset();
            else return;
            event.preventDefault();
        });
        get('center').onclick = reset;
        new ResizeObserver(() => {
            if (!canvas.clientWidth || !canvas.clientHeight) return;
            renderer.setSize(canvas.clientWidth, canvas.clientHeight, false);
            draw();
        }).observe(canvas);

        return async (batches, item, suit, signal) => {
            const pieces = new T.Group();
            const images = await Promise.all(batches.map(async batch => {
                if (!batch.texture) return null;
                const image = new Image();
                image.src = 'data:image/png;base64,' + batch.texture;
                await image.decode();
                return image;
            }));
            if (signal.aborted) return;
            batches.forEach(({points, uv, color}, index) => {
                const geometry = new T.BufferGeometry();
                geometry.setAttribute('position', new T.Float32BufferAttribute(points, 3));
                geometry.computeVertexNormals();
                const material = new T.MeshLambertMaterial({side: T.DoubleSide, alphaTest: .15});
                if (images[index]) {
                    geometry.setAttribute('uv', new T.Float32BufferAttribute(uv, 2));
                    const texture = new T.Texture(images[index]);
                    texture.flipY = false;
                    texture.magFilter = T.NearestFilter;
                    texture.minFilter = T.NearestMipmapLinearFilter;
                    texture.needsUpdate = true;
                    material.map = texture;
                } else material.color.setRGB(...color);
                pieces.add(new T.Mesh(geometry, material));
            });
            pivot.traverse(child => {
                if (!child.isMesh) return;
                child.geometry.dispose();
                child.material.map?.dispose();
                child.material.dispose();
            });
            pivot.clear();
            const box = new T.Box3().setFromObject(pieces);
            pieces.position.sub(box.getCenter(new T.Vector3()));
            pivot.add(pieces);
            const upright = item.category === 'armor' || item.kind === '拳套';
            initial = upright ? new T.Euler(.13, Math.PI - .4, 0, 'ZXY') : new T.Euler(.12, -1.25, -.58, 'ZXY');
            size = Math.max(...box.getSize(new T.Vector3()).toArray()) * (suit ? 1.23 : 1.29);
            reset();
        };
    }

    async function showModel() {
        const suit = selected.category === 'armor' && mode === 'set';
        const file = suit ? data.sets[selected.group].model : selected.model;
        const title = suit ? data.sets[selected.group].name + '整套穿戴' : selected.name;
        get('mode').hidden = selected.category !== 'armor';
        for (const button of get('mode').children)
            button.setAttribute('aria-pressed', button.dataset.mode === mode);
        if (activeFile === file) return;
        request?.abort();
        request = new AbortController();
        const {signal} = request;
        activeFile = file;
        get('fallback').hidden = true;
        canvas.style.visibility = 'hidden';
        get('center').hidden = true;
        hint.textContent = '正在载入' + title;
        try {
            const [T, response] = await Promise.all([three(), fetch(source(file), {signal})]);
            if (!response.ok) throw new Error('装备模型加载失败：' + response.status);
            const stream = response.body.pipeThrough(new DecompressionStream('gzip'));
            const batches = await new Response(stream).json();
            if (signal.aborted) return;
            scene ??= viewer(T);
            await scene(batches, selected, suit, signal);
            if (signal.aborted) return;
            canvas.style.visibility = 'visible';
            get('center').hidden = false;
            hint.textContent = '拖动旋转 · 滚轮缩放';
        } catch (error) {
            if (signal.aborted) return;
            activeFile = null;
            const fallback = get('fallback');
            fallback.src = source(selected.icon);
            fallback.alt = selected.name;
            fallback.hidden = false;
            hint.textContent = '三维模型未能载入，当前显示物品图标';
            console.error(error);
        }
    }

    function link() {
        const params = new URLSearchParams();
        if (selected) params.set('item', selected.id);
        if (quality) params.set('quality', String(quality + 1));
        if (category) params.set('type', category);
        if (realm.value) params.set('realm', realm.value);
        if (set.value) params.set('set', set.value);
        if (search.value.trim()) params.set('q', search.value.trim());
        if (mode === 'item') params.set('view', mode);
        history.replaceState(null, '', '#equipment' + (params.size ? '?' + params : ''));
    }

    function icon(item) {
        return `<img src="${source(item.icon)}" alt="" loading="lazy">`;
    }
    const value = item => item.values[quality] ?? item.values[0];
    const section = (label, contents) => `<section><h3>${label}</h3>${contents}</section>`;
    function showDetails() {
        const item = selected;
        const group = data.sets[item.group];
        const stats = item.stats;
        const meta = [item.realm, item.category !== 'armor' && group?.name, item.rank && '材阶 ' + item.rank].filter(Boolean);
        const fixed = item.values.length === 1;
        const numbers = [[labels[item.category], value(item)]];
        if (stats.speed != null) numbers.push(['攻速', stats.speed]);
        if (stats.armor != null) numbers.push(['护甲', stats.armor], ['韧性', stats.toughness]);
        if (stats.pick) numbers.push(['采掘等级', stats.pick]);
        numbers.push(['耐久', stats.durability ?? '不损耗']);
        const tags = item.traits.map(t => `<span>${esc(t)}</span>`).join('');
        const comparison = item.values.map((v, i) => `
          <button data-quality="${i}" aria-pressed="${quality === i}"><span>${data.qualities[i]}</span>
            <b>${v}</b>${item.category === 'armor' ? `<small>${group.defense[i]}</small>` : ''}</button>`).join('');
        const family = get('family');
        family.hidden = !group;
        if (group) {
            const related = data.items.filter(other => other.group === item.group);
            family.innerHTML = `<div><strong>${esc(group.name)}</strong> 同套器物</div><div class="gear-pieces">` +
                related.map(other => `<button title="${esc(other.name)}" data-item="${other.id}" aria-pressed="${other === item}">
                    ${icon(other)}<span>${other.kind}</span></button>`).join('') + '</div>';
        }
        detail.innerHTML = `<div class="gear-identity">${icon(item)}<div>
           <p>${esc(meta.join(' · '))}</p><h2>${esc(item.name)}</h2></div></div>
           <dl class="gear-numbers">${numbers.map(([k,v]) => `<div><dt>${k}</dt><dd>${v}</dd></div>`).join('')}</dl>` +
            (fixed ? '<p class="gear-note">这件器物的基础数值不随品质变化。</p>' :
             `<div class="gear-compare"><div><span>品质</span><b>${labels[item.category]}</b>
                ${item.category === 'armor' ? '<small>四件合计</small>' : ''}</div>${comparison}</div>`) +
            (item.category === 'armor' ? section('整套属性 · ' + data.qualities[quality],
                `<p>护甲 ${group.armor}　韧性 ${group.toughness}　肉身防御 ${group.defense[quality]}</p>` +
                (group.two ? `<p><strong>两件</strong>${esc(group.two)}</p><p><strong>四件</strong>${esc(group.four)}</p>` : '')) : '') +
            (item.innate.length ? section('固有特性', item.innate.map(t =>
                `<p><strong>${esc(t.name)}</strong>${esc(t.text)}</p>`).join('')) : '') +
            (tags ? section('可炼灵专长', `<div class="gear-traits">${tags}</div>`) : '');
        showModel();
    }

    function update(preferred, scroll = false) {
        const term = search.value.trim().toLowerCase();
        const matches = data.items.filter(item =>
            (!category || category === item.category) && (!realm.value || realm.value === item.realm) &&
            (!set.value || (item.group || 'other') === set.value) && item.keywords.includes(term));
        const previous = selected;
        selected = matches.find(i => i.id === preferred) || matches[0];
        for (const button of get('categories').children)
            button.setAttribute('aria-pressed', button.dataset.category === category);
        for (const button of get('quality').children)
            button.setAttribute('aria-pressed', Number(button.dataset.quality) === quality);
        get('count').textContent = matches.length + ' 件';
        get('reset').hidden = !(category || realm.value || set.value || search.value);
        get('empty').hidden = !!selected;
        view.querySelector('.gear-preview').hidden = detail.hidden = !selected;
        const top = list.scrollTop;
        list.innerHTML = matches.map(item => `<button data-item="${item.id}" aria-pressed="${item === selected}">
            ${icon(item)}<span>${esc(item.name)}<small>${item.realm} · ${item.kind}${item.rank ? ' · ' + item.rank : ''}</small></span>
            <span class="gear-row-value">${value(item)}<small>${labels[item.category]}</small></span></button>`).join('');
        list.scrollTop = top;
        if (selected) {
            if (scroll) {
                const row = list.querySelector('[aria-pressed=true]');
                list.scrollTop = row.offsetTop - (list.clientHeight - row.offsetHeight) / 2;
            }
            if (previous !== selected) detail.scrollTop = 0;
            showDetails();
        } else {
            request?.abort();
            activeFile = null;
        }
        link();
    }

    function options(select, rows) {
        select.replaceChildren(...rows.map(([value, label]) => new Option(label, value)));
    }
    function setOptions() {
        const current = set.value;
        const keys = new Set(data.items.filter(i => !realm.value || i.realm === realm.value).map(i => i.group || 'other'));
        options(set, [['', '全部套装'], ...Array.from(keys, key => [key, data.sets[key]?.name ?? '单品'])]);
        if (keys.has(current)) set.value = current;
    }
    function reset() {
        category = realm.value = set.value = search.value = '';
        setOptions();
        update(selected?.id, true);
    }
    get('reset').onclick = get('empty').querySelector('button').onclick = reset;
    search.oninput = () => update(selected?.id, true);
    realm.onchange = () => { setOptions(); update(selected?.id, true); };
    set.onchange = () => update(selected?.id, true);
    view.addEventListener('click', event => {
        const button = event.target.closest('button');
        if (!button || !data) return;
        const action = button.dataset;
        if (action.item) {
            const family = get('family').contains(button);
            if (family) category = search.value = '';
            update(action.item, family);
        } else if ('category' in action) {
            category = action.category;
            update(selected?.id, true);
        } else if (action.quality) {
            quality = Number(action.quality);
            update(selected?.id);
        } else if (action.mode) {
            mode = action.mode;
            showModel();
            link();
        }
    });

    function prepare(book) {
        for (const item of book.items) {
            item.keywords = [item.id, item.name, item.kind, item.realm, book.sets[item.group]?.name,
                             ...item.traits, ...item.innate.map(t => t.name)].join(' ').toLowerCase();
        }
        book.items.sort((a,b) => realms.indexOf(a.realm) - realms.indexOf(b.realm) ||
            ranks.indexOf(a.rank) - ranks.indexOf(b.rank) || types.indexOf(a.kind) - types.indexOf(b.kind));
        options(realm, [['', '全部境界'], ...realms.map(name => [name, name])]);
        get('quality').innerHTML = book.qualities.map((label,i) =>
            `<button data-quality="${i}">${esc(label)}</button>`).join('');
        status.textContent = '源仙 ' + book.version + ' · ' + book.items.length + ' 件';
        data = book;
    }

    return async function open() {
        if (!data) {
            if (reading) return;
            get('retry').hidden = true;
            reading = true;
            try {
                const response = await fetch(view.dataset.index, {cache:'no-store'});
                if (!response.ok) throw new Error('装备目录加载失败');
                prepare(await response.json());
            } catch (error) {
                status.textContent = '暂时无法读取装备目录';
                get('retry').hidden = false;
                get('retry').onclick = open;
                console.error(error);
                return;
            } finally {
                reading = false;
            }
        }
        if (workbenchSection() !== 'equipment') return;
        get('body').hidden = false;
        const params = new URLSearchParams(location.hash.split('?')[1]);
        category = ['weapon','armor','tool'].includes(params.get('type')) ? params.get('type') : '';
        quality = [1,2,3,4].includes(Number(params.get('quality'))) ? Number(params.get('quality')) - 1 : 0;
        mode = params.get('view') === 'item' ? 'item' : 'set';
        realm.value = params.get('realm') || '';
        setOptions();
        set.value = params.get('set') || '';
        search.value = (params.get('q') || '').slice(0,80);
        update(params.get('item') || 'jindan_jinwu_chestplate', true);
    };
})();
