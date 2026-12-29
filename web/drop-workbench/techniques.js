'use strict';

(() => {
    const get = id => document.getElementById(id);
    const view = get('technique-view');
    const categoryButtons = get('technique-categories');
    const routeButtons = get('technique-routes');
    const reset = get('technique-reset');
    const search = get('technique-search');
    const grade = get('technique-grade');
    const realm = get('technique-realm');
    const slot = get('technique-slot');
    const kind = get('technique-kind');
    const filters = {q: search, grade, realm, slot, kind};
    const list = get('technique-list');
    const detail = get('technique-detail');
    const status = get('technique-status');
    const retry = get('technique-retry');
    const galleryRoot = get('preview-content');
    const viewerUrl = new URL(view.dataset.elementalViewer, location.href);
    const escape = value => String(value).replace(/[&<>"']/g, char => ({
        '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;',
    })[char]);

    let catalogue;
    let loading = false;
    let category;
    let activeTag = '';
    let activeRoute = '';
    let selectedId;
    let entries = [];
    let player;
    let gallery;

    function options(select, entries) {
        select.replaceChildren(new Option('全部', ''));
        for (const [value, label] of entries) select.add(new Option(label, value));
    }

    function categoryEntries() {
        const all = catalogue.techniques;
        const rows = activeTag
            ? all.filter(row => row.traits.some(trait => trait.id === activeTag))
            : all.filter(row => row.group === category.id);
        if (!activeTag && category.id !== 'elemental') return rows;

        const realms = catalogue.realms.map(([id]) => id);
        const kinds = Object.keys(catalogue.elemental_kinds);
        const elements = Object.keys(category.routes);
        return rows.sort((a, b) => {
            const byRealm = realms.indexOf(a.realm_id) - realms.indexOf(b.realm_id);
            if (activeTag) return byRealm || a.grade - b.grade || a.name.localeCompare(b.name, 'zh-CN');
            return byRealm || kinds.indexOf(a.kind) - kinds.indexOf(b.kind)
                || a.grade - b.grade || elements.indexOf(a.route) - elements.indexOf(b.route);
        });
    }

    function renderCategories() {
        categoryButtons.innerHTML = catalogue.categories.map(({id, name}) => {
            const count = catalogue.techniques.filter(row => row.group === id).length;
            return `<button type="button" data-technique-category="${escape(id)}" aria-pressed="${!activeTag && id === category.id}">
                <span>${escape(name)}</span><span class="technique-count">${count}</span>
            </button>`;
        }).join('');

        const routes = Object.entries(category.routes);
        routeButtons.hidden = !!activeTag || routes.length === 0;
        routeButtons.replaceChildren();
        if (routeButtons.hidden) return;
        const elemental = category.id === 'elemental';
        routeButtons.setAttribute('aria-label', elemental ? '五行系别' : '流派');
        routeButtons.innerHTML = [['', '全部'], ...routes].map(([id, name]) => {
            const count = id ? entries.filter(row => row.route === id).length : entries.length;
            const color = elemental && id ? `data-element="${escape(id)}"` : '';
            return `<button type="button" data-technique-route="${escape(id)}" ${color}>
                <span>${escape(name)}</span><span class="technique-count">${count}</span>
            </button>`;
        }).join('');
    }

    function facts(rows) {
        return `<dl class="technique-facts">${rows.map(([label, value]) => `
            <div><dt>${escape(label)}</dt><dd>${escape(value)}</dd></div>`).join('')}</dl>`;
    }

    function link(params = {}) {
        const query = new URLSearchParams(params).toString();
        return query ? '#techniques?' + query : '#techniques';
    }

    function artLink(entry, mode, section = 'previews') {
        const params = new URLSearchParams({category: entry.group, id: entry.id});
        if (entry.route) params.set(entry.group === 'elemental' ? 'element' : 'route', entry.route);
        if (entry.combo && mode === 'cast') params.set('mode', 'cast');
        return '#' + section + '?' + params;
    }

    function currentParams(route = activeRoute) {
        const params = {category: category.id};
        if (activeTag) params.tag = activeTag;
        if (route) params[category.id === 'elemental' ? 'element' : 'route'] = route;
        for (const [key, field] of Object.entries(filters)) {
            if (field.value) params[key] = field.value;
        }
        return params;
    }

    function renderTraits(entry, section) {
        if (!entry.traits.length) return '';
        const rows = entry.traits.map(trait => `
            <li>
                <a class="technique-tag" href="${escape(link({tag: trait.id, id: entry.id, category: entry.group}))}">
                    ${escape(trait.label)}
                </a>
                <span class="technique-trait-role">${escape(trait.role)}</span>
                <span>${escape(trait.description)}</span>
            </li>`).join('');
        return section('特性', `<ul class="technique-traits">${rows}</ul>`);
    }

    function renderProgressions(entry, section) {
        return entry.progressions.map(progression => {
            const chapters = progression.chapters.map(chapter => chapter.id === entry.id
                ? `<strong aria-current="step">${escape(chapter.name)}</strong>`
                : `<a href="${escape(link({id: chapter.id}))}">${escape(chapter.name)}</a>`).join(' → ');
            return section(progression.name + ' · ' + progression.tag, `<p class="technique-chapters">${chapters}</p>`);
        }).join('');
    }

    function elementMark(entry) {
        if (entry.group !== 'elemental') return '';
        return `<span class="technique-element" data-element="${escape(entry.route)}">${escape(entry.elements[0])}</span>`;
    }

    function closePreview() {
        player?.destroy();
        player = undefined;
    }

    async function loadViewer() {
        try {
            return await import(viewerUrl.href);
        } catch (error) {
            // 浏览器会记住导入失败的模块地址，重试时保留内容版本并换一个请求地址。
            viewerUrl.searchParams.set('retry', Date.now());
            throw error;
        }
    }

    async function openPreview(entry, mount, results) {
        try {
            if (player) {
                mount.replaceWith(player.mount);
            } else {
                const {ElementalPlayer} = await loadViewer();
                if (!mount.isConnected || workbenchSection() !== 'techniques') return;
                player = new ElementalPlayer(mount, catalogue.preview_rules, variant => {
                    const query = {...currentParams(), id: selectedId};
                    if (variant === 'cast') query.mode = variant;
                    history.replaceState(null, '', link(query));
                    get('technique-open-preview').href = artLink(player.entry, variant);
                });
                // Keep the enlarged view open while the selected technique's details change.
                view.append(player.dialog);
            }
            const params = new URLSearchParams(location.hash.split('?')[1]);
            const mode = params.get('mode') === 'cast' ? 'cast' : 'combo';
            player.setGallery(results, id => {
                location.hash = link({...currentParams(), id});
            });
            player.show(entry, mode);
            get('technique-open-preview').href = artLink(entry, player.mode);
            if (!player.dialog.open && entry.id === params.get('id') && detail.getBoundingClientRect().top < 0) {
                detail.scrollIntoView({block: 'start'});
            }
        } catch (error) {
            if (entry.id !== selectedId || workbenchSection() !== 'techniques') return;
            mount = detail.querySelector('.elemental-mount');
            closePreview();
            console.error('招式预览载入失败', error);
            const button = document.createElement('button');
            button.type = 'button';
            button.textContent = '重新载入招式预览';
            button.addEventListener('click', () => openPreview(entry, mount, results), {once: true});
            mount.replaceChildren(button);
        }
    }

    function renderDetail(entry, results) {
        if (!entry?.preview) closePreview();
        view.classList.toggle('with-elemental-player', !!entry?.preview || category.id === 'elemental' && !activeTag);
        if (!entry) {
            detail.innerHTML = '<p class="technique-empty">没有符合条件的功法。</p>';
            return;
        }
        const metadata = [['最低境界', entry.realm]];
        if (entry.group !== 'elemental') metadata.push(['五行', entry.elements.join('、') || '无']);
        if (entry.heart) metadata.push(['栏位', entry.heart.slot], ['方向', entry.heart.direction]);
        if (entry.school) metadata.push(['流派', entry.school]);
        if (entry.heritages.length) metadata.push(['传承', entry.heritages.join('、')]);
        if (entry.source) metadata.push(['秘籍来源', entry.source]);

        const {effect, growth} = entry;
        const note = effect.note ? `<p>${escape(effect.note)}</p>` : '';
        const section = (title, body) => `<section><h3>${escape(title)}</h3>${body}</section>`;
        const base = effect.base?.length ? section('基础加值', facts(effect.base)) : '';
        const extra = effect.extra?.length ? section('额外结算', facts(effect.extra)) : '';
        const combo = entry.combo ? section('左键普攻', `
            <p>${escape(entry.combo.description)}</p>
            ${facts([['空手射程', entry.combo.range], ['各段倍率', entry.combo.steps.join(' → ')],
                ['消耗与积势', '不耗灵力，收尾命中积一层势。']])}`) : '';
        const other = effect.stats.length || note
            ? section(entry.combo ? '主动施放' : effect.name, note + facts(effect.stats)) : '';
        const effects = combo + base + extra + other || section('效果', '<p>当前效果待配置。</p>');
        const phases = effect.phases ? `<section><h3>招式分段</h3>${facts(effect.phases)}</section>` : '';
        const practice = growth ? `
            <section>
                <h3>修习与参悟</h3>
                ${facts(growth.stages)}
                ${facts(growth.choices)}
            </section>` : '';

        detail.innerHTML = `
            <div class="technique-detail-heading">
                ${elementMark(entry)}
                <h2>${escape(entry.name)}</h2>
                <span class="technique-grade" data-grade="${entry.grade}">${escape(catalogue.grades[entry.grade])}</span>
                ${entry.preview ? `<span class="technique-id mono">${escape(entry.id)}</span>` : ''}
                ${entry.preview ? `<a id="technique-open-preview" href="${escape(artLink(entry))}">招式预览 →</a>` : ''}
            </div>
            ${entry.preview ? '<div class="elemental-mount">正在载入招式预览…</div>'
                : `<p class="technique-id mono">${escape(entry.id)}</p>`}
            ${facts(metadata)}
            ${effects}
            ${phases}
            ${renderTraits(entry, section)}
            ${renderProgressions(entry, section)}
            <section><h3>学习条件</h3>${facts(entry.learning)}</section>
            ${practice}`;
        if (entry.preview) openPreview(entry, detail.querySelector('.elemental-mount'), results);
    }

    function renderResults() {
        const query = search.value.trim().toLowerCase();
        const pool = activeRoute ? entries.filter(row => row.route === activeRoute) : entries;
        const filtered = pool.filter(row => {
            const keywords = [row.name, row.id, row.school, row.heart?.direction, row.source,
                catalogue.elemental_kinds[row.kind], ...row.elements, ...row.heritages,
                ...row.traits.map(trait => trait.label)].join(' ').toLowerCase();
            return (!grade.value || row.grade === Number(grade.value))
                && (!realm.value || row.realm_id === realm.value)
                && (!slot.value || row.heart?.slot === slot.value)
                && (!kind.value || row.kind === kind.value)
                && keywords.includes(query);
        });

        for (const button of routeButtons.children) {
            button.setAttribute('aria-pressed', String(button.dataset.techniqueRoute === activeRoute));
        }
        reset.hidden = !activeTag && !activeRoute && !Object.values(filters).some(field => field.value);
        get('technique-results').textContent = `显示 ${filtered.length} / ${pool.length} 门`;
        const selected = filtered.find(row => row.id === selectedId) ?? filtered[0];
        selectedId = selected?.id;
        list.innerHTML = filtered.map(row => {
            const kindLabel = catalogue.elemental_kinds[row.kind] || row.heart?.slot || row.school;
            const label = activeTag
                ? row.traits.filter(trait => trait.id === activeTag).map(trait => trait.role).join('、')
                : kindLabel;
            return `<button type="button" class="technique-row" data-technique-id="${escape(row.id)}"
                    aria-pressed="${row.id === selectedId}">
                <span class="technique-row-name">${elementMark(row)}${escape(row.name)}</span>
                <span class="technique-row-kind">${escape(label || '')}</span>
                <span class="technique-row-realm">${escape(row.realm)}</span>
                <span class="technique-grade" data-grade="${row.grade}">${escape(catalogue.grades[row.grade])}</span>
            </button>`;
        }).join('');
        renderDetail(selected, filtered);
    }

    function configureFilters() {
        entries = categoryEntries();
        renderCategories();
        get('technique-category-description').textContent = activeTag
            ? '同标签功法 · ' + catalogue.trait_tags[activeTag]
            : category.description;
        const grades = [...new Set(entries.map(row => row.grade))].sort((a, b) => a - b);
        const realms = new Set(entries.map(row => row.realm_id));
        const slots = [...new Set(entries.filter(row => row.heart).map(row => row.heart.slot))];
        options(grade, grades.map(number => [number, catalogue.grades[number]]));
        options(realm, catalogue.realms.filter(([id]) => realms.has(id)));
        get('technique-slot-field').hidden = slots.length === 0;
        options(slot, slots.map(name => [name, name]));
        const hasKinds = !activeTag && category.id === 'elemental';
        get('technique-kind-field').hidden = !hasKinds;
        options(kind, hasKinds ? Object.entries(catalogue.elemental_kinds) : []);
    }

    function selectRoute() {
        const hadListFocus = list.contains(document.activeElement);
        const params = new URLSearchParams(location.hash.slice('#techniques'.length + 1));
        const entry = catalogue.techniques.find(row => row.id === params.get('id'));
        const requestedTag = params.get('tag');
        const tag = Object.hasOwn(catalogue.trait_tags, requestedTag) ? requestedTag : '';
        // 旧的“绝技”详情链接仍按具体招式进入新的分类。
        const groupId = entry?.group ?? params.get('category');
        const group = catalogue.categories.find(row => row.id === groupId) ?? catalogue.categories[0];
        const changed = category !== group || activeTag !== tag;
        if (changed) {
            category = group;
            activeTag = tag;
            configureFilters();
        }
        const route = params.get(category.id === 'elemental' ? 'element' : 'route');
        const nextRoute = !tag && Object.hasOwn(category.routes, route) ? route : '';
        if (changed || activeRoute !== nextRoute || !entry) list.scrollTop = 0;
        activeRoute = nextRoute;
        for (const [key, field] of Object.entries(filters)) {
            field.value = params.get(key) ?? '';
            if (field.selectedIndex === -1) field.selectedIndex = 0;
        }
        selectedId = entry?.id;
        renderResults();
        const selected = list.querySelector('[aria-pressed="true"]');
        if (entry && selected) {
            if (hadListFocus) selected.focus({preventScroll: true});
            const box = selected.getBoundingClientRect();
            const viewport = list.getBoundingClientRect();
            if (box.top < viewport.top || box.bottom > viewport.bottom)
                list.scrollTop += box.top - viewport.top - (viewport.height - box.height) / 2;
        }
    }

    function filterResults() {
        list.scrollTop = 0;
        selectedId = undefined;
        history.replaceState(null, '', link(currentParams()));
        renderResults();
    }

    async function loadCatalogue() {
        if (catalogue || loading) return;
        loading = true;
        retry.hidden = true;
        status.textContent = '正在载入功法目录';
        try {
            const response = await fetch(new URL('techniques.json', location.href), {cache: 'no-store'});
            if (!response.ok) throw new Error('无法读取功法目录');
            catalogue = await response.json();
        } catch (error) {
            catalogue = undefined;
            get('technique-content').hidden = true;
            status.textContent = '功法目录载入失败，请重试。';
            retry.hidden = false;
        } finally {
            loading = false;
        }
        if (catalogue) updateView();
    }

    async function showGallery() {
        if (!catalogue.preview_groups?.length) {
            status.textContent = '暂无可播放的招式。';
            return;
        }
        try {
            if (!gallery) {
                status.textContent = '正在载入招式预览';
                const {PreviewGallery} = await loadViewer();
                if (workbenchSection() !== 'previews' || gallery) return;
                gallery = new PreviewGallery(galleryRoot, catalogue, artLink);
            }
            view.querySelector('.technique-heading').hidden = true;
            galleryRoot.hidden = false;
            gallery.open(new URLSearchParams(location.hash.split('?')[1]));
        } catch (error) {
            if (workbenchSection() !== 'previews') return;
            gallery?.destroy();
            gallery = undefined;
            galleryRoot.hidden = true;
            view.querySelector('.technique-heading').hidden = false;
            status.textContent = '招式预览载入失败，请重试。';
            retry.hidden = false;
            console.error('招式预览载入失败', error);
        }
    }

    const townFrame = get('town-frame');
    const townSource = get('town-source');
    const townGate = get('town-gate');
    const townPage = townSource.href;

    function reflectTown(target) {
        townSource.href = target.href;
        if (workbenchSection() !== 'towns' || !target.hash) return;
        const params = new URLSearchParams({region: target.hash.slice(1)});
        for (const key of ['site', 'version']) {
            if (target.searchParams.has(key)) params.set(key, target.searchParams.get(key));
        }
        history.replaceState(null, '', '#towns?' + params);
    }

    function openTown() {
        const params = new URLSearchParams(location.hash.slice('#towns?'.length));
        if (!params.size && townFrame.hasAttribute('src')) {
            reflectTown(new URL(townSource.href));
            return;
        }
        const target = new URL(townPage);
        target.hash = params.get('region') || '';
        for (const key of ['site', 'version']) {
            if (params.get(key)) target.searchParams.set(key, params.get(key));
        }
        if (!townFrame.hasAttribute('src')) townFrame.src = target.href;
        else if (townSource.href !== target.href) townFrame.contentWindow.location.replace(target.href);
        townSource.href = target.href;
    }

    // 只接收同域整城画面完成选景的通知。分享工作台链接或打开大图时仍然看同一处。
    window.addEventListener('message', event => {
        if (event.origin !== location.origin || event.source !== townFrame.contentWindow ||
                event.data?.type !== 'yuanxian:town-view') return;
        const target = new URL(townFrame.contentWindow.location.href);
        townGate.hidden = !event.data.gate;
        townGate.search = target.searchParams.get('version') === 'study' ? '?version=study' : '';
        townGate.hash = event.data.gate || '';
        reflectTown(target);
    });

    const questFrame = get('quest-frame');
    const questSource = get('quest-source');
    const questTabs = {q: get('quest-book'), g: get('quest-guide')};
    const questPage = questSource.href;

    function reflectQuests(view) {
        const hash = '#quests?view=' + encodeURI(view);
        questSource.href = questPage + '#' + encodeURI(view);
        for (const [kind, tab] of Object.entries(questTabs)) {
            const current = view.startsWith(kind + '/');
            if (current) tab.href = hash;
            if (current) tab.setAttribute('aria-current', 'page');
            else tab.removeAttribute('aria-current');
        }
        if (workbenchSection() === 'quests' && location.hash !== hash) history.replaceState(null, '', hash);
    }

    function openQuests() {
        const view = decodeURIComponent(location.hash.split('?view=')[1] || '');
        const target = questPage + (view ? '#' + encodeURI(view) : '');
        if (!questFrame.hasAttribute('src')) questFrame.src = target;
        else if (!view) reflectQuests(decodeURIComponent(new URL(questSource.href).hash.slice(1)));
        else if (questSource.href !== target) questFrame.contentWindow.location.replace(target);
    }

    // 任务书页面每次换任务或换指南页都会通知，工作台网址随之指向同一处。
    window.addEventListener('message', event => {
        if (event.origin !== location.origin || event.source !== questFrame.contentWindow ||
                event.data?.type !== 'yuanxian:quest-view') return;
        reflectQuests(event.data.view);
    });

    function updateView() {
        const section = workbenchSection();
        const previewing = section === 'previews';
        if (section !== 'techniques') closePreview();
        if (!previewing && gallery) {
            gallery.destroy();
            gallery = undefined;
        }
        view.hidden = section !== 'techniques' && !previewing;
        get('drop-view').hidden = section !== 'drops';
        get('drop-actions').hidden = section !== 'drops';
        get('town-view').hidden = section !== 'towns';
        get('quest-view').hidden = section !== 'quests';
        get('equipment-view').hidden = section !== 'equipment';
        get('fate-view').hidden = section !== 'fates';
        for (const link of document.querySelectorAll('.workbench-nav a')) {
            if (link.hash === '#' + section) link.setAttribute('aria-current', 'page');
            else link.removeAttribute('aria-current');
        }
        if (section === 'towns') openTown();
        if (section === 'quests') openQuests();
        if (section === 'equipment') openEquipment();
        if (section === 'fates') openFates();
        if (view.hidden) return;
        view.classList.toggle('preview-workspace', previewing);
        if (previewing) view.classList.remove('with-elemental-player');
        view.querySelector('.technique-heading').hidden = false;
        get('technique-title').textContent = previewing ? '招式预览' : '功法';
        get('technique-content').hidden = previewing || !catalogue;
        galleryRoot.hidden = !previewing || !gallery;
        retry.hidden = true;
        if (!catalogue) return loadCatalogue();
        if (previewing) return showGallery();
        status.textContent = `源仙 ${catalogue.version} · ${catalogue.techniques.length} 门`;
        selectRoute();
    }

    categoryButtons.addEventListener('click', event => {
        const button = event.target.closest('[data-technique-category]');
        if (button && (activeTag || button.dataset.techniqueCategory !== category.id))
            location.hash = link({category: button.dataset.techniqueCategory});
    });
    routeButtons.addEventListener('click', event => {
        const button = event.target.closest('[data-technique-route]');
        if (!button || activeRoute === button.dataset.techniqueRoute) return;
        location.hash = link(currentParams(button.dataset.techniqueRoute));
    });
    reset.addEventListener('click', () => { location.hash = link({category: category.id}); });
    list.addEventListener('click', event => {
        const button = event.target.closest('[data-technique-id]');
        if (!button) return;
        location.hash = link({...currentParams(), id: button.dataset.techniqueId});
        if (!view.classList.contains('with-elemental-player') && window.matchMedia('(max-width: 760px)').matches) {
            detail.focus({preventScroll: true});
            detail.scrollIntoView({block: 'start'});
        }
    });
    detail.addEventListener('click', event => {
        const anchor = event.target.closest('a[href^="#techniques?"]');
        if (anchor && selectedId) {
            history.replaceState(null, '', link({...currentParams(), id: selectedId}));
        }
    });
    search.addEventListener('input', filterResults);
    for (const filter of [grade, realm, slot, kind]) filter.addEventListener('change', filterResults);
    retry.addEventListener('click', updateView);
    window.addEventListener('hashchange', updateView);
    updateView();
})();
