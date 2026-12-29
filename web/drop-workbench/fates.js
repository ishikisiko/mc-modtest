'use strict';

const openFates = (() => {
    const view = document.getElementById('fate-view');
    const get = name => document.getElementById('fate-' + name);
    const filters = {q: get('search'), tier: get('tier'), kind: get('kind'), pool: get('pool')};
    const detail = get('detail');
    const list = get('list');
    const status = get('status');
    let catalogue;
    let loading = false;

    function facts(rows) {
        if (!rows?.length) return '';
        return `<dl class="technique-facts">${rows.map(([label, value]) =>
            `<div><dt>${esc(label)}</dt><dd>${esc(value)}</dd></div>`).join('')}</dl>`;
    }

    function section({title, text, facts: values, columns, rows, technique}) {
        const table = columns ? `<table>
            <thead><tr>${columns.map(name => `<th scope="col">${esc(name)}</th>`).join('')}</tr></thead>
            <tbody>${rows.map(([realm, ...numbers]) => `<tr><th scope="row">${esc(realm)}</th>
                ${numbers.map(value => `<td>${esc(value)}</td>`).join('')}</tr>`).join('')}</tbody>
        </table>` : '';
        const link = technique ? `<a href="#techniques?id=${encodeURIComponent(technique)}">查看心法 →</a>` : '';
        return `<section><h3>${esc(title)}${link}</h3>${text ? `<p>${esc(text)}</p>` : ''}
            ${facts(values)}${table}</section>`;
    }

    function showDetail(entry) {
        const tier = catalogue.tiers[entry.tier];
        detail.style.setProperty('--fate-color', tier.color);
        detail.innerHTML = `
            <header>
                <h2>${esc(entry.name)}</h2>
                <strong>${esc(tier.name)} · ${entry.cost} 点</strong>
                <span>${esc(entry.kind)}</span>
                <span>${entry.npc_eligible ? '玩家和 NPC 均可抽取' : '仅玩家抽取'}</span>
            </header>
            <div class="mono">${esc(entry.id)}</div>
            <p>${esc(entry.description)}</p>
            ${facts(entry.facts)}
            ${entry.sections.map(section).join('')}`;
    }

    function matches(entry) {
        const {q, tier, kind, pool} = filters;
        if (tier.value && entry.tier !== Number(tier.value)) return false;
        if (kind.value && entry.kind !== kind.value) return false;
        if (pool.value && entry.npc_eligible !== (pool.value === 'npc')) return false;
        const query = q.value.trim().toLowerCase();
        if (!query) return true;
        const text = [entry.name, entry.id, entry.description, entry.kind, catalogue.tiers[entry.tier].name, ...entry.keywords,
            ...entry.facts.flat(), ...entry.sections.flatMap(s => [s.title, s.text, s.facts, s.columns, s.rows])];
        return text.join(' ').toLowerCase().includes(query);
    }

    function render(preferred) {
        const params = new URLSearchParams();
        for (const [key, field] of Object.entries(filters)) {
            if (field.value) params.set(key, field.value);
        }
        get('reset').disabled = !params.size;
        const entries = catalogue.fates.filter(matches);
        const selected = entries.find(entry => entry.id === preferred) || entries[0];
        const visible = new Set(entries.map(entry => entry.id));
        const query = params.size ? params + '&' : '';
        for (const link of list.querySelectorAll('[data-fate-id]')) {
            const id = link.dataset.fateId;
            link.hidden = !visible.has(id);
            link.setAttribute('aria-current', String(id === selected?.id));
            if (!link.hidden) link.href = '#fates?' + query + 'id=' + encodeURIComponent(id);
        }
        for (const group of list.children) group.hidden = !group.querySelector('a:not([hidden])');
        const count = params.size ? `${entries.length} / ${catalogue.fates.length}` : entries.length;
        status.textContent = `源仙 ${catalogue.version} · ${count} 项`;
        get('empty').hidden = !!selected;
        get('body').hidden = !selected;
        if (selected) showDetail(selected);
        else detail.replaceChildren();
        if (preferred && selected?.id === preferred) params.set('id', preferred);
        const hash = params.size ? '#fates?' + params : '#fates';
        if (location.hash !== hash) history.replaceState(null, '', hash);
    }

    function prepare(data) {
        for (const [index, tier] of data.tiers.entries()) {
            const entries = data.fates.filter(row => row.tier === index);
            if (!entries.length) continue;
            const grade = `${tier.name} · ${entries[0].cost} 点`;
            filters.tier.add(new Option(grade, index));
            const group = document.createElement('section');
            group.style.setProperty('--fate-color', tier.color);
            group.innerHTML = `<h2>${esc(tier.name)}<small>${entries[0].cost} 点</small></h2>
                <div>${entries.map(row => `<a data-fate-id="${esc(row.id)}" title="${esc(row.description)}">
                    ${esc(row.name)}</a>`).join('')}</div>`;
            list.prepend(group);
        }
        for (const kind of new Set(data.fates.map(row => row.kind))) {
            filters.kind.add(new Option(kind, kind));
        }
        get('player-rule').textContent = `玩家可以从全部 ${data.fates.length} 项天命中自由搭配，只要总花费不超过可用点数。默认有 ${data.player_budget} 点，服主可调整。五行天命能从 0 点起增加对应灵根，同系加点可以叠加。确认后不能改选。`;
        get('npc-rule').textContent = `NPC 出生时抽取 3 项。普通 NPC 的总花费低于 ${data.npc_budget} 点，天骄用满 ${data.npc_budget} 点。`;
        get('filters').hidden = false;
    }

    function filter() {
        render(new URLSearchParams(location.hash.split('?')[1]).get('id'));
    }

    for (const field of Object.values(filters)) {
        field.addEventListener(field === filters.q ? 'input' : 'change', filter);
    }
    get('reset').addEventListener('click', () => { location.hash = '#fates'; });
    get('retry').addEventListener('click', () => openFates());

    return async function open() {
        if (loading) return;
        if (!catalogue) {
            loading = true;
            get('retry').hidden = true;
            status.textContent = '正在读取天命词条';
            try {
                const response = await fetch(view.dataset.index);
                if (!response.ok) throw new Error('无法读取天命目录');
                const data = await response.json();
                prepare(data);
                catalogue = data;
            } catch (error) {
                status.textContent = '天命词条加载失败，请重试。';
                get('retry').hidden = false;
                return;
            } finally {
                loading = false;
            }
        }
        if (workbenchSection() !== 'fates') return;
        const params = new URLSearchParams(location.hash.split('?')[1]);
        for (const [key, field] of Object.entries(filters)) {
            field.value = (params.get(key) || '').slice(0, 80);
            if (field.selectedIndex === -1) field.selectedIndex = 0;
        }
        render(params.get('id'));
    };
})();
