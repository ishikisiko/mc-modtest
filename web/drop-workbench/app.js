'use strict';
const $=id=>document.getElementById(id), esc=v=>String(v??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const clone=v=>JSON.parse(JSON.stringify(v));
const NAMES={
    aptitude_trial:'资质试炼', sect_trial:'宗门考核', quest_realm:'委托秘境',
    donghuang_habitat:'东荒主世界群落', beast_habitat_materials:'野外兽群聚落',
    beast_body_materials:'妖兽皮与妖兽骨', beast_cores:'妖丹',
    beast_boss_body:'首领妖兽皮与妖兽骨', beast_boss_core:'首领妖丹',
    beast_fire:'烈焰人兽火',
    humanoid_spirit_stones:'人形怪物灵石',
};
const SCENES={normal:'普通场景',habitat:'主世界群落',quest_realm:'委托秘境',sect_trial:'宗门考核',aptitude_trial:'资质试炼',battle_ruin:'战斗遗迹'};
const RULE_TYPES={entities:'生物掉落规则',overrides:'场景覆盖规则',additions:'额外追加规则',defaults:'默认掉落规则'};
const MODES={inherit:['继承','保留原有掉落','保留生物本来的物品掉落，并执行匹配的额外追加规则。'],append:['追加','原有基础上添加','保留原有物品，再独立抽取下方配置的物品。'],replace:['替换','使用配置物品','清除原有物品，抽取下方配置；匹配的额外追加规则仍会执行。'],disabled:['禁用','关闭物品掉落','清空物品掉落，也跳过额外追加规则；经验继续按原规则处理。']};
const REALM_MODES = {
    inherit: ['沿用', '使用现有规则', '这个境界使用现有的生物、场景和额外追加规则。'],
    append: ['追加', '加到现有掉落', '保留这个境界的现有掉落，再独立抽取下方的物品。'],
    replace: ['替换', '仅抽取下方物品', '这个境界只抽取下方配置的物品。原生掉落、场景配置物品和共享追加都跳过。'],
    disabled: ['禁用', '关闭物品掉落', '这个境界关闭物品掉落。经验继续按原规则结算。'],
};
const SPIRIT_STONES = new Set(['low', 'medium', 'high'].map(grade => `yuanxian:${grade}_grade_spirit_stone`));
const STONE_FORMULA = '从炼气到化神，最少数量和最多数量分别按固定倍率逐境增长。凡人与未分配境界的生物使用基础数量。';

function quantityLimit(drop) {
    return SPIRIT_STONES.has(drop.item) && !drop.scale_by_realm ? S.catalog.spirit_stone_curve.count_limit : 64;
}

function spiritStoneQuantity(min, max, realm) {
    if (realm && realm.order >= 0) {
        const curve = S.catalog.spirit_stone_curve;
        const target = S.catalog.realms.find(row => row.id === curve.target_realm);
        const progress = Math.min(1, realm.order / target.order);
        const scale = (base, bound) => {
            const first = curve.at_qi_refining[bound], last = curve.at_target[bound];
            return Math.min(curve.count_limit, Math.round(base / curve.reference[bound] * first * (last / first) ** progress));
        };
        min = scale(min, 'min');
        max = scale(max, 'max');
    }
    const least = min.toLocaleString('zh-CN');
    return min === max ? least : `${least}–${max.toLocaleString('zh-CN')}`;
}
const KEY='yuanxian-drops:'+location.pathname;
const S={catalog:null,config:null,saved:null,revision:'',tab:'entities',key:'yuanxian:redplate_lizard',realm:'',ns:'all',category:'all',inspectEntity:'yuanxian:redplate_lizard',angle:'quarter',page:0,api:'',dirty:false,saving:false,version:0,conflict:false,newRule:null,token:sessionStorage.getItem(KEY+':token')||'',authenticated:false,invalid:new Set()};
let saveTimer,toastTimer,booting=false;
let pendingDraft;
function workbenchSection() {
    const section = location.hash.slice(1).split('?')[0];
    return ['techniques', 'previews', 'fates', 'equipment', 'towns', 'quests'].includes(section) ? section : 'drops';
}
const dropViewActive=()=>workbenchSection()==='drops';
let sceneFilter='';
let shownCreature;
const sceneOptions=new Map();
const item=id=>S.itemMap.get(id)||{id,name:id,namespace:id.split(':')[0]};
const entity=id=>S.entityMap.get(id)||{id,name:id,namespace:id.split(':')[0]};
const ruleName=id=>Object.hasOwn(NAMES,id)?NAMES[id]:id;
const icon=v=>v.icon?`<img class="item-icon" loading="lazy" src="${esc(v.icon)}" alt="">`:`<span class="item-fallback">${esc(v.name[0])}</span>`;
function toast(text){$('toast').textContent=text;$('toast').hidden=false;clearTimeout(toastTimer);toastTimer=setTimeout(()=>$('toast').hidden=true,2600)}
function status(text,kind=''){$('save-state').className='status '+kind;$('save-state').innerHTML='<i></i>'+esc(text)}
function selected() {
    if (S.tab === 'defaults') return S.config.defaults;
    if (S.tab === 'entities') {
        return S.realm ? S.config.realm_entities?.[S.key]?.[S.realm] : S.config.entities[S.key];
    }
    return S.config[S.tab].find(v => v.id === S.key);
}

function editPolicy(mode) {
    const current = selected();
    if (current || S.tab !== 'entities' || !S.key) return current;
    if (!S.realm) return S.config.entities[S.key] = {mode, drops: []};
    const entities = S.config.realm_entities ??= {};
    const realms = entities[S.key] ??= {};
    return realms[S.realm] = {mode, drops: []};
}

function removeRealmPolicy() {
    const entities = S.config.realm_entities;
    const realms = entities[S.key];
    delete realms[S.realm];
    if (!Object.keys(realms).length) delete entities[S.key];
    if (!Object.keys(entities).length) delete S.config.realm_entities;
}
function title(){return S.tab==='defaults'?'所有未单独配置的生物':S.tab==='entities'?entity(S.key).name:ruleName(S.key)}
function error(text='',conflict=false){$('editor-error').hidden=!text;$('editor-error').innerHTML=esc(text)+(conflict?' <button id="conflict-refresh">载入最新规则</button> <button id="draft-download">下载当前草稿</button>':'');$('conflict-refresh')?.addEventListener('click',()=>refresh(true));$('draft-download')?.addEventListener('click',downloadDraft)}
function modal(title,html){$('modal-title').textContent=title;$('modal-body').innerHTML=html;if(!$('modal').open)$('modal').showModal()}
function guard(){if(S.authenticated)return true;login();return false}
async function connection(){const r=await fetch(new URL('connection.json',location.href),{cache:'no-store'});if(!r.ok)throw Error('无法读取接口连接信息');const c=await r.json();if(c.status!=='ready'||!/^https:\/\/[a-z0-9-]+\.trycloudflare\.com$/.test(c.api_url||''))throw Error('保存服务正在连接，请稍后重试');S.api=c.api_url}
async function api(path,options={}){if(!S.api)await connection();const headers={...(options.body?{'Content-Type':'application/json'}:{}),...(S.token?{Authorization:'Bearer '+S.token}:{}),...options.headers};let r;try{r=await fetch(S.api+path,{...options,headers})}catch(e){await connection();r=await fetch(S.api+path,{...options,headers})}const data=await r.json();if(!r.ok){const e=Error(data.error||'请求未完成');e.status=r.status;throw e}return data}
function cacheDraft(){try{localStorage.setItem(KEY+':draft',JSON.stringify({revision:S.revision,config:S.config}))}catch(_){}}
function dirty(){S.dirty=true;S.version++;cacheDraft();if(shownCreature)renderRuleOverview(shownCreature);if(S.conflict){status('版本冲突，草稿已保留','error');return}error();status('修改待同步','pending');clearTimeout(saveTimer);saveTimer=setTimeout(save,850)}
function valid() {
    if (S.invalid.size) return false;
    const realmPolicies = Object.values(S.config.realm_entities || {}).flatMap(realms => Object.values(realms));
    const policies = [S.config.defaults, ...Object.values(S.config.entities), ...realmPolicies, ...S.config.overrides, ...S.config.additions];
    return policies.every(policy => policy.drops.every(drop =>
        Number.isInteger(drop.min) && Number.isInteger(drop.max) && drop.min >= 0 && drop.max <= quantityLimit(drop) && drop.min <= drop.max
        && Number.isFinite(drop.chance) && drop.chance >= 0 && drop.chance <= 1
        && !('quality' in drop && 'rarity' in drop)
        && (!('quality' in drop) || item(drop.item).qualities?.includes(drop.quality))
        && (!('rarity' in drop) || item(drop.item).rarities?.includes(drop.rarity))));
}
async function save(){if(!S.dirty||S.saving||S.conflict||S.newRule)return;if(!S.authenticated){status('草稿尚未保存，请解锁编辑','pending');return}if(!valid()){status('输入未完成，尚未保存','error');error('请检查数量和概率。数量须为输入框范围内的整数，最少数量不能超过最多数量。');return}S.saving=true;const version=S.version,payload=clone(S.config);status('正在写回统一表','pending');try{let data;try{data=await api('/api/save',{method:'POST',headers:{'If-Match':S.revision},body:JSON.stringify(payload)})}catch(e){if(e.status===409){const current=await api('/api/state');if(JSON.stringify(current.config)===JSON.stringify(payload))data=current;else throw e}else throw e}S.revision=data.revision;S.saved=clone(data.config);$('revision').textContent='版本 '+S.revision.slice(0,8);if(version===S.version){S.dirty=false;try{localStorage.removeItem(KEY+':draft')}catch(_){}status('已同步 · '+new Date(data.saved_at*1000).toLocaleTimeString('zh-CN',{hour12:false}));error()}else{status('正在同步后续修改','pending');cacheDraft()}}catch(e){if(e.status===401){S.authenticated=false;renderUnlock();status('请重新解锁，草稿已保留','error');if(dropViewActive())login()}else if(e.status===409){S.conflict=true;status('版本冲突，草稿已保留','error');error(e.message,true)}else{status('尚未同步，草稿已保留','error');error(e.message)}}finally{S.saving=false;if(S.dirty&&!S.conflict&&S.authenticated&&version!==S.version)saveTimer=setTimeout(save,180)}}
function renderUnlock(){$('unlock').textContent=S.authenticated?'已解锁 ✓':'解锁编辑';$('unlock').classList.toggle('quiet',S.authenticated)}
function login(){modal('解锁编辑',`<p class="modal-copy">输入你设置的工作台访问密码。解锁后，修改会自动写回统一掉落表。</p><form id="login-form"><label class="field"><span>访问密码</span><input id="login-password" type="password" required autocomplete="current-password" placeholder="输入访问密码" autofocus></label><p id="login-error" class="error-box" hidden></p><div class="modal-actions"><button type="button" class="quiet" id="login-cancel">暂时浏览</button><button class="primary" type="submit">解锁并继续</button></div></form>`);$('login-password').focus();$('login-cancel').onclick=()=>$('modal').close();$('login-form').onsubmit=async e=>{e.preventDefault();const p=$('login-password').value;$('login-password').value='';try{const r=await api('/api/session',{method:'POST',body:JSON.stringify({password:p})});S.token=r.token;sessionStorage.setItem(KEY+':token',r.token);S.authenticated=true;renderUnlock();$('modal').close();toast('已解锁，修改将自动同步');if(S.dirty)save();else status('已连接，修改自动同步')}catch(e){$('login-error').hidden=false;$('login-error').textContent=e.message}}}
function setupSceneFilter() {
    const groups = S.catalog.scene_groups || [];
    const option = (id, name) => `<option value="${esc(id)}">${esc(name)}</option>`;
    $('scene-filter').innerHTML = option('', '全部场景') + Object.entries(SCENES).map(([scene, name]) => {
        sceneOptions.set(scene, {scene, name});
        const children = groups.filter(group => group.scene === scene);
        if (!children.length) return option(scene, name);
        for (const group of children) sceneOptions.set(group.id, group);
        return `<optgroup label="${esc(name)}">${option(scene, '全部' + name)}${children.map(group => option(group.id, group.name)).join('')}</optgroup>`;
    }).join('');
}

function matchesScene(when) {
    const option = sceneOptions.get(sceneFilter);
    if (!option) return true;
    if (when.scenes && !when.scenes.includes(option.scene)) return false;
    if (option.scene === 'quest_realm' && when.regions) return false;
    return !option.entities || !when.entities || when.entities.some(id => option.entities.includes(id));
}

function isSceneTab(tab) {
    return tab === 'overrides' || tab === 'additions';
}

function defaultRuleKey(tab) {
    if (tab === 'defaults') return 'defaults';
    if (tab === 'entities') return S.entityMap.has(S.inspectEntity) ? S.inspectEntity : S.catalog.entities[0]?.id;
    return S.config[tab].find(rule => matchesScene(rule.when))?.id;
}

function restoreSelection() {
    if (S.tab === 'entities') {
        if (!S.entityMap.has(S.key)) S.key = defaultRuleKey(S.tab);
        return;
    }
    const rule = selected();
    if (!rule || (isSceneTab(S.tab) && !matchesScene(rule.when))) S.key = defaultRuleKey(S.tab);
}

function renderList() {
    document.querySelectorAll('#tabs button').forEach(b => b.classList.toggle('active', b.dataset.tab === S.tab));
    $('default-rule').classList.toggle('active', S.tab === 'defaults');

    const sceneTab = isSceneTab(S.tab);
    $('scene-filter-field').hidden = false;
    $('scene-filter').value = sceneFilter;
    const group = sceneTab ? sceneOptions.get(sceneFilter) : null;
    const note = $('scene-filter-note');
    note.hidden = !group?.entities;
    if (group?.entities) {
        note.textContent = group.scene === 'quest_realm'
            ? '按本关出场生物筛选。修改委托秘境的共用规则会影响它匹配的所有关卡。'
            : '按群落成员筛选。修改共用规则也会影响它匹配的其他场景。';
    }

    const q = $('rule-search').value.trim().toLowerCase();
    let entries = [];
    if (S.tab === 'entities') {
        entries = S.catalog.entities.map(({id: key, name: label}) => ({key, label, rule: S.config.entities[key]}));
    } else if (sceneTab) {
        entries = S.config[S.tab].filter(rule => matchesScene(rule.when))
            .map(rule => ({key:rule.id, label:ruleName(rule.id), rule}));
    }
    $('rule-list').innerHTML = entries.filter(v => (v.label + ' ' + v.key).toLowerCase().includes(q))
        .map(({key, label, rule}) => {
            const portrait = S.tab === 'entities' && entity(key).portrait;
            const mark = portrait ? `<img src="${esc(portrait.views[0].url)}" loading="lazy" alt="">` : esc(label[0]);
            const realmCount = S.tab === 'entities' ? Object.keys(S.config.realm_entities?.[key] || {}).length : 0;
            let badge = rule?.drops.length || S.tab === 'additions' ? rule.drops.length + '项' : MODES[rule?.mode]?.[0] || '默认';
            if (realmCount) badge = realmCount + '个境界已配置';
            const active = key === S.key ? 'active' : '';
            const custom = realmCount || (rule?.mode && rule.mode !== 'inherit') ? 'custom' : '';
            return `<button class="rule-button ${active}" data-rule="${esc(key)}"><span class="entity-mark">${mark}</span><span class="rule-name">${esc(label)}</span><span class="rule-badge ${custom}">${badge}</span></button>`;
        }).join('') || (S.tab === 'defaults' ? '' : '<p class="help">没有匹配的规则</p>');
    $('rule-list').querySelectorAll('[data-rule]').forEach(b => b.onclick = () => navigate(S.tab, b.dataset.rule));
}

function navigate(tab, key, realm = tab === 'entities' && S.tab === tab ? S.realm : '') {
    if (S.config && !valid()) {
        toast('请先修正当前规则的数量或概率');
        return;
    }
    S.tab = tab;
    S.key = key || defaultRuleKey(tab);
    S.realm = realm;
    if (tab === 'entities' && S.key) S.inspectEntity = S.key;
    renderList();
    renderEditor();
}

function renderRealmScope() {
    const section = $('realm-scope');
    section.hidden = S.tab !== 'entities' || !S.key;
    if (section.hidden) return;
    const rules = S.config.realm_entities?.[S.key];
    const choices = [{id: '', name: '通用规则'}, ...S.catalog.realms];
    $('realm-choices').innerHTML = choices.map(({id, name}) => {
        const label = id ? REALM_MODES[rules?.[id]?.mode || 'inherit'][0] : '各境界共用';
        return `<button type="button" class="mode realm-choice ${id && rules?.[id] ? 'configured' : ''}"
            data-realm="${esc(id)}" aria-pressed="${id === S.realm}"><strong>${esc(name)}</strong><small>${label}</small></button>`;
    }).join('');
    $('realm-scope-help').textContent = S.realm
        ? '配置只应用于这种生物的当前大境界，包含该境界的所有阶段。'
        : '点选境界可单独设置掉落。未单独设置的境界沿用已有规则。';
}

function renderEditor() {
    const configured = selected();
    const rule = configured || (S.tab === 'entities' && S.key ? {mode: 'inherit', drops: []} : null);
    const realm = S.catalog.realms.find(row => row.id === S.realm);
    const modes = realm ? REALM_MODES : MODES;
    document.querySelector('.editor').classList.toggle('no-rule', !rule);
    $('rule-type').textContent = realm ? '生物境界掉落规则' : RULE_TYPES[S.tab];
    $('rule-title').textContent = rule ? title() : '没有匹配的规则';
    $('rule-id').textContent = S.tab === 'defaults' ? '适用于未单独配置的生物' : rule ? S.key : '';
    $('revision').textContent = '版本 ' + S.revision.slice(0, 8);
    renderRealmScope();
    const fields = $('rule-edit-fields');
    const next = realm ? $('creature-preview') : document.querySelector('.editor-footer');
    if (fields.nextElementSibling !== next) next.before(fields);
    renderCreature();
    if (!rule) return;

    $('delete-rule').hidden = S.tab === 'defaults' || !configured;
    $('mode-title').textContent = realm ? realm.name + '的掉落方式' : '掉落方式';
    $('drop-count').textContent = rule.drops.length + ' 项配置';
    $('modes').innerHTML = S.tab === 'additions'
        ? '<span class="chip">额外追加</span>'
        : Object.entries(modes).map(([id, v]) => `<button class="mode ${rule.mode === id ? 'active' : ''}" data-mode="${id}" aria-pressed="${rule.mode === id}"><strong>${v[0]}</strong><small>${v[1]}</small></button>`).join('');
    $('mode-help').textContent = S.tab === 'additions'
        ? '各物品独立判定概率。禁用物品掉落的场景会跳过追加规则。'
        : S.tab === 'entities' && !realm && !configured ? '该生物沿用默认规则。选一种掉落方式即可设置通用规则。' : modes[rule.mode][2];
    $('modes').querySelectorAll('[data-mode]').forEach(b => b.onclick = () => setMode(b.dataset.mode));
    renderConditions();
    renderDrops();
}
function setMode(mode) {
    if (!guard()) return;
    const rule = selected();
    if (rule?.mode === mode || (S.realm && !rule && mode === 'inherit')) return;
    const clearsDrops = mode === 'inherit' || mode === 'disabled';
    const apply = () => {
        if (S.realm && mode === 'inherit') {
            removeRealmPolicy();
        } else {
            const next = editPolicy(mode);
            next.mode = mode;
            if (clearsDrops) next.drops = [];
        }
        if (clearsDrops) S.invalid.clear();
        $('modal').close();
        dirty();
        renderList();
        renderEditor();
    };
    if (clearsDrops && rule?.drops.length) {
        const label = (S.realm ? REALM_MODES : MODES)[mode][0];
        modal('切换掉落方式', '<p class="modal-copy">将移除此规则的 ' + rule.drops.length
            + ' 项物品配置。已保存的版本可以从历史版本恢复。</p>'
            + '<div class="modal-actions"><button class="quiet" id="cancel-mode">取消</button>'
            + '<button class="primary" id="confirm-mode">切换为' + label + '</button></div>');
        $('cancel-mode').onclick = () => $('modal').close();
        $('confirm-mode').onclick = apply;
    } else {
        apply();
    }
}

function renderConditions(){if(S.realm){$('conditions').innerHTML='<p class="help">使用生物在游戏中的实际境界。关闭掉落的场景及通用规则仍然优先。</p>';return}if(['entities','defaults'].includes(S.tab)){$('conditions').innerHTML=S.tab==='entities'?'<p class="help">生物规则用于未命中场景覆盖的情况。群落与试炼掉落可在“场景”中调整。</p>':'';return}const w=selected().when;const chips=[...(w.scenes||[]).map(s=>SCENES[s]),...(w.regions||[]).map(r=>S.catalog.regions.find(v=>v.id===r)?.name||r),...(w.entities||[]).map(id=>entity(id).name),...(w.min_realm?['有最低境界']:[]),...(w.max_realm?['有最高境界']:[]),...('player_kill'in w?[w.player_kill?'玩家击杀':'非玩家击杀']:[]),...('fire_captured'in w?[w.fire_captured?'已捕火':'未捕火']:[])];$('conditions').innerHTML=`<div class="section-title"><h2>匹配条件</h2>${S.tab==='overrides'?'<span class="muted">从上向下，第一条匹配生效</span>':''}</div><div class="condition-line">${chips.length?chips.map(s=>`<span class="chip">${esc(s)}</span>`).join(''):'<span class="muted">匹配所有场景</span>'}<button id="edit-conditions" class="text-button">编辑条件</button></div>${S.tab==='overrides'?'<div class="modal-actions" style="margin-top:8px"><button class="quiet" id="move-up">↑ 上移</button><button class="quiet" id="move-down">↓ 下移</button></div>':''}`;$('edit-conditions').onclick=conditionsModal;for(const [id,dir]of[['move-up',-1],['move-down',1]])if($(id))$(id).onclick=()=>{if(!guard())return;const a=S.config.overrides,i=a.findIndex(v=>v.id===S.key),j=i+dir;if(j<0||j>=a.length)return;[a[i],a[j]]=[a[j],a[i]];dirty();renderList();renderConditions()}}
function spiritStoneScaleControl(drop, index) {
    if (!SPIRIT_STONES.has(drop.item)) return '';
    return `<div class="drop-extra">
        <label class="check"><input type="checkbox" class="stone-realm-scale" data-index="${index}"
            ${drop.scale_by_realm ? 'checked' : ''}>按境界计算灵石数量</label>
        ${drop.scale_by_realm ? `<p class="native-footnote">${STONE_FORMULA}</p>` : ''}
    </div>`;
}

function renderDrops(){const r=selected() || {mode:'inherit',drops:[]};$('drops').innerHTML=r.drops.length?r.drops.map((d,i)=>{const v=item(d.item);return `<article class="drop-card" data-index="${i}"><div class="drop-header">${icon(v)}<div class="drop-label"><strong>${esc(v.name)}${variantBadge(d)}</strong><div class="mono">${esc(d.item)}</div></div><button class="icon-button remove-drop" data-index="${i}" aria-label="移除${esc(v.name)}">×</button></div>${variantControl(d,i)}${materialControl(d,i)}${spiritStoneScaleControl(d,i)}<div class="drop-inputs"><label class="field"><span>${d.scale_by_realm?'基础':''}最少数量</span><input type="number" min="0" max="${quantityLimit(d)}" step="1" data-index="${i}" data-field="min" value="${d.min}" ${d.factory==='beast_core'?'disabled':''} aria-label="${esc(v.name)}最少数量"></label><label class="field"><span>${d.scale_by_realm?'基础':''}最多数量</span><input type="number" min="0" max="${quantityLimit(d)}" step="1" data-index="${i}" data-field="max" value="${d.max}" ${d.factory==='beast_core'?'disabled':''} aria-label="${esc(v.name)}最多数量"></label><label class="field"><span>掉落概率</span><div class="number-with-unit"><input type="number" min="0" max="100" step="any" data-index="${i}" data-field="chance" value="${+(d.chance*100).toFixed(8)}" aria-label="${esc(v.name)}掉落概率"><b>%</b></div></label></div><details class="drop-extra"><summary>抢夺附魔与物品设置${d.looting?' · 已启用抢夺':''}</summary>${d.factory==='beast_core'?'<p class="native-footnote">一头妖兽只有一颗妖丹，抢夺只提高掉落概率。</p>':`<label class="check"><input type="checkbox" class="toggle-looting" data-index="${i}" ${d.looting?'checked':''}>应用抢夺附魔增量</label>`}${d.looting?`<div class="drop-inputs looting-fields">${[['min_per_level','每级最少'],['max_per_level','每级最多'],['limit','总数上限（可留空）']].map(([f,l])=>`<label class="field"><span>${l}</span><input type="number" min="${f==='limit'?1:0}" max="64" step="${f==='limit'?1:'any'}" data-index="${i}" data-field="looting.${f}" value="${d.looting[f]??''}" ${f==='limit'?'placeholder="不限"':''}></label>`).join('')}</div>`:''}${d.item==='yuanxian:beast_fire_seed'?`<label class="field"><span>兽火来源信息</span><select class="factory" data-index="${i}"><option value="beast_fire" ${d.factory==='beast_fire'?'selected':''}>生成带种类、成熟度和来源的兽火</option><option value="plain" ${d.factory!=='beast_fire'?'selected':''}>普通物品堆叠</option></select></label>`:''}</details></article>`}).join(''):`<div class="empty-drops"><div class="empty-symbol">◇</div><h3>${r.mode==='disabled'?'当前已关闭物品掉落':r.mode==='inherit'?(S.realm?'当前境界沿用已有规则':'当前沿用基础掉落'):'还没有配置物品'}</h3><p>${r.mode==='inherit'?'从右侧物品库选择物品，工作台会切换为追加模式。':'从物品库点击添加，再设置数量与概率。'}</p></div>`;
    $('drops').querySelectorAll('.stone-realm-scale').forEach(control => control.onchange = () => {
        const drop = selected().drops[Number(control.dataset.index)];
        if (!guard() || S.invalid.size) {
            control.checked = Boolean(drop.scale_by_realm);
            if (S.invalid.size) toast('请先补齐当前数量');
            return;
        }
        if (control.checked && drop.max > 64) {
            control.checked = false;
            toast('启用境界倍率时，基础数量最多 64');
            return;
        }
        if (control.checked) drop.scale_by_realm = true;
        else delete drop.scale_by_realm;
        dirty();
        renderDrops();
    });
$('drops').querySelectorAll('.drop-variant').forEach(input=>input.onchange=()=>{if(!guard()){renderDrops();return}const d=selected().drops[+input.dataset.index];delete d.quality;delete d.rarity;Object.assign(d,decodeVariant(input.value));dirty();renderDrops()});$('drops').querySelectorAll('[data-field]').forEach(input=>input.oninput=()=>{if(!guard()){renderDrops();return}const d=selected().drops[+input.dataset.index],f=input.dataset.field,key=[S.tab,S.key,S.realm,input.dataset.index,f].join('|'),n=Number(input.value);if(f==='looting.limit'&&input.value===''&&!input.validity.badInput){S.invalid.delete(key);delete d.looting.limit;dirty();return}if(input.value.trim()===''||!Number.isFinite(n)){S.invalid.add(key);status('输入未完成，尚未保存','error');return}S.invalid.delete(key);if(f.startsWith('looting.'))d.looting[f.split('.')[1]]=n;else if(f.startsWith('chance_looting.'))d.chance_looting[f.split('.')[1]]=f.endsWith('per_level')?n/100:n;else if(f.startsWith('rarity_weights.'))d.rarity_weights[+f.split('.')[1]]=n;else d[f]=f==='chance'||f==='chance_per_rarity'?n/100:n;dirty()});$('drops').querySelectorAll('.remove-drop').forEach(b=>b.onclick=()=>{if(!guard())return;selected().drops.splice(+b.dataset.index,1);S.invalid.clear();dirty();renderList();renderEditor()});$('drops').querySelectorAll('.toggle-looting').forEach(b=>b.onchange=()=>{if(!guard()){renderDrops();return}const d=selected().drops[+b.dataset.index];if(b.checked)d.looting={min_per_level:0,max_per_level:1};else delete d.looting;dirty();renderDrops()});$('drops').querySelectorAll('.material-factory').forEach(b=>b.onchange=()=>{if(!guard()){renderDrops();return}const d=selected().drops[+b.dataset.index];d.factory=b.value;if(b.value==='beast_material'){d.rarity_weights=[...S.catalog.variants.material_weights_default];delete d.quality;delete d.rarity}else delete d.rarity_weights;if(b.value==='beast_core'){d.min=d.max=1;d.chance_per_rarity=.2;d.chance_looting={per_level:.1,max_level:3};delete d.looting;delete d.quality;delete d.rarity}else delete d.chance_per_rarity;dirty();renderDrops()});$('drops').querySelectorAll('.factory').forEach(b=>b.onchange=()=>{if(!guard())return;selected().drops[+b.dataset.index].factory=b.value;dirty()})}
function addItem(id, variant = null) {
    if (!guard() || (!selected() && (S.tab !== 'entities' || !S.key))) return;
    if (variant === null && variantOptions(item(id)).length) {
        pickVariant(id);
        return;
    }
    const rule = editPolicy('append');
    if (rule.drops.length >= 64) {
        toast('每条规则最多配置64项物品');
        return;
    }
    if (rule.mode === 'inherit' || rule.mode === 'disabled') rule.mode = 'append';
    const drop = {item: id, min: 1, max: 1, chance: 1, ...variant};
    if (id === 'yuanxian:beast_fire_seed') drop.factory = 'beast_fire';
    rule.drops.push(drop);
    dirty();
    renderList();
    renderEditor();
    toast('已添加 ' + item(id).name);
}

function renderItems(){const q=$('item-search').value.trim().toLowerCase();const matches=S.catalog.items.filter(v=>(S.ns==='all'||v.namespace===S.ns)&&(S.category==='all'||v.category===S.category)&&(v.name+' '+v.id).toLowerCase().includes(q));const limit=(S.page+1)*72;let last='';const names=new Map(S.catalog.categories.map(v=>[v.id,v.name]));$('item-result-count').textContent=matches.length+' 个物品';$('items').innerHTML=matches.slice(0,limit).map(v=>{const heading=v.category!==last?`<div class="item-group">${esc(names.get(v.category))}</div>`:'';last=v.category;return heading+`<button class="item-tile" data-item="${esc(v.id)}" data-category="${esc(v.category)}" title="${esc(v.name+' · '+v.id)}" aria-label="添加${esc(v.name)}">${icon(v)}<span>${esc(v.name)}</span></button>`}).join('')||'<p class="help">没有匹配的物品</p>';$('more-items').hidden=matches.length<=limit;$('items').querySelectorAll('[data-item]').forEach(b=>b.onclick=()=>addItem(b.dataset.item));$('item-category').value=S.category;document.querySelectorAll('#category-shortcuts button').forEach(b=>b.classList.toggle('active',b.dataset.category===S.category))}
function chooseCategory(id){S.category=id;S.page=0;renderItems();$('items').scrollTop=0}
function previewEntities() {
    const limited = selected()?.when?.entities;
    const roster = sceneOptions.get(sceneFilter)?.entities;
    return S.catalog.entities.filter(e => (!limited || limited.includes(e.id)) && (!roster || roster.includes(e.id)));
}
function renderCreature(){
    const choices = S.tab === 'entities' ? [] : previewEntities();
    const v = S.tab === 'entities' && S.key
        ? entity(S.key)
        : choices.find(e => e.id === S.inspectEntity) || choices[0] || entity(S.inspectEntity);
    const views = v.portrait?.views || [];
    const view = views.find(x => x.id === S.angle) || views[0];
    $('creature-preview').innerHTML=`${S.tab!=='entities'?`<label class="inspect-select"><span>选择要查看掉落的生物</span><select id="inspect-entity">${choices.map(e=>`<option value="${esc(e.id)}" ${e.id===v.id?'selected':''}>${esc(e.name)}</option>`).join('')}</select></label>`:''}<div class="portrait-layout"><button id="enlarge-creature" class="portrait-image" aria-label="放大${esc(v.name)}模型预览">${view?`<img src="${esc(view.url)}" alt="${esc(v.name+' '+view.name+'3D预览')}">`:'<span>暂无模型预览</span>'}<span class="enlarge-label">点击放大 ↗</span></button><div class="portrait-description"><span class="eyebrow">生物模型 · 3D</span><strong>${esc(v.name)}</strong><div class="view-buttons">${views.map(x=>`<button class="${x.id===view.id?'active':''}" data-view="${x.id}">${x.name}</button>`).join('')}</div><p>${esc(v.portrait?.note || '使用当前模型和贴图生成的离线预览。')}</p><button id="open-bestiary" class="text-button bestiary-link">查看全部生物图鉴 ↗</button></div></div>`;$('inspect-entity')?.addEventListener('change',e=>{S.inspectEntity=e.target.value;S.angle='quarter';renderCreature()});document.querySelectorAll('[data-view]').forEach(b=>b.onclick=()=>{S.angle=b.dataset.view;renderCreature()});$('enlarge-creature').onclick=()=>{if(!view)return;modal(v.name+' · '+view.name,`<img class="large-portrait" src="${esc(view.url)}" alt="${esc(v.name)}"><p class="modal-copy">${esc(v.portrait.note)}</p><div class="modal-actions">${views.map(x=>`<a class="quiet" target="_blank" rel="noopener" href="${esc(x.url)}">${x.name}原图 ↗</a>`).join('')}</div>`)};$('open-bestiary').onclick=openBestiary;renderNativeLoot(v);
    shownCreature = v;
    renderRuleOverview(v);
}
function formatChance(chance) {
    return (chance * 100).toLocaleString('zh-CN', {maximumFractionDigits: 3}) + '%';
}

function evilCultivatorLoot(drops) {
    if (!drops) return '';
    const grades = ['黄阶', '玄阶', '地阶', '天阶'];
    const realm = S.catalog.realms.find(row => row.id === S.realm);
    const tierRows = drops.tiers.map(tier => {
        const [min, max] = tier.spirit_stones;
        const stones = spiritStoneQuantity(min, max, realm);
        const allowed = grades.filter((_, i) => tier.grade_weights[i] > 0).join('、');
        return `<li><strong>${esc(tier.name)}邪修</strong>${realm ? '掉落' : '的基础掉落为'} ${esc(stones)} 块下品灵石。秘籍掉落率为 ` +
            `${formatChance(tier.manual_chance)}，候选品阶为${esc(allowed)}。</li>`;
    }).join('');
    return `<div class="native-policy">
        <p>邪修出生时有 ${formatChance(drops.prodigy_chance)} 概率成为天骄。</p>
        <ul>${tierRows}</ul>
        <p>${STONE_FORMULA}</p>
        <p>掉落秘籍时，根据致死一击判定流派。以剑击为例，${formatChance(drops.manual_preference)} 从剑法和通用心法中抽取，剩余概率从其他可流通功法中抽取。</p>
    </div>`;
}

function renderNativeLoot(creature) {
    const loot = creature.native_loot;
    const rows = loot?.rows || [];
    const runtimeDrops = evilCultivatorLoot(loot?.evil_cultivator_drops);
    $('native-loot').innerHTML = `
        <div class="section-title"><h3>原生战利品</h3><span id="overview-native-status" class="muted"></span></div>
        ${loot?.variant_note ? `<p class="native-footnote">${esc(loot.variant_note)}</p>` : ''}
        ${rows.length ? `<div class="native-rows">${rows.map(row => {
            const iconHtml = row.item ? icon(item(row.item)) : '<span class="loot-tag">#</span>';
            const chance = row.chance === null ? '概率随满足条件的条目变化' : '每次抽取获得概率 ' + formatChance(row.chance);
            return `<div class="native-row">${iconHtml}<div class="native-detail">
                <div class="native-item-title"><strong>${esc(row.name)}</strong><span>${esc(row.quantity)} 个</span></div>
                ${row.item ? `<div class="mono native-id">${esc(row.item)}</div>` : ''}
                <div class="native-probability">${chance}<span> · 池 ${row.pool} 抽取 ${esc(row.rolls)} 次</span></div>
                ${row.selection ? `<div class="native-note">${esc(row.selection)}</div>` : ''}
                ${row.conditions.length ? `<div class="native-condition">${row.conditions.map(esc).join('；')}</div>` : ''}
                ${row.notes.length ? `<div class="native-note">${row.notes.map(esc).join('；')}</div>` : ''}
                ${row.reference ? `<div class="mono">引用 ${esc(row.reference)}</div>` : ''}
            </div></div>`;
        }).join('')}</div>` : runtimeDrops ? '' : `<p class="native-empty">${loot?.status === 'missing' ? '资源中没有此生物的战利品表。' : '原生战利品表没有物品条目。'}</p>`}
        ${runtimeDrops}
        ${rows.length ? '<p class="native-footnote">概率按无抢夺和单次抽取显示。游戏中的数据包可修改原生表。</p>' : ''}
        <details class="native-raw"><summary>查看原始战利品表</summary><div class="mono">${esc(loot?.table || creature.id)}</div><pre>${esc(JSON.stringify(loot?.raw ?? {}, null, 2))}</pre></details>`;
}

function overviewConditions(when) {
    if (!when) return [];
    const realmLabel = (limit, upper) => {
        const realm = S.catalog.realms.find(v => v.id === limit.realm);
        const edgeStage = upper ? realm?.stages - 1 : 0;
        return (realm?.name || limit.realm) + (limit.stage === edgeStage ? '' : '第' + (limit.stage + 1) + '阶段')
            + (upper ? '及以下' : '及以上');
    };
    return [
        ...(when.scenes ? [when.scenes.map(scene => SCENES[scene]).join(' / ')] : []),
        ...(when.regions ? [when.regions.map(id => S.catalog.regions.find(region => region.id === id)?.name || id).join(' / ')] : []),
        ...(when.min_realm ? [realmLabel(when.min_realm, false)] : []),
        ...(when.max_realm ? [realmLabel(when.max_realm, true)] : []),
        ...('player_kill' in when ? [when.player_kill ? '玩家击杀' : '非玩家击杀'] : []),
        ...('fire_captured' in when ? [when.fire_captured ? '已捕火' : '未捕火'] : []),
    ];
}

function overviewDrop(drop) {
    const info = item(drop.item);
    const familyNames = {beast_hide: '妖兽皮', beast_bone: '妖兽骨', beast_core: '妖丹'};
    const material = drop.factory === 'beast_material' && familyNames[info.beast_material?.family];
    const core = drop.factory === 'beast_core';
    const name = core ? '妖丹（按妖兽五行、境界和稀有度）' : material ? material + '（按妖兽境界）' : info.name;
    const realm = S.catalog.realms.find(row => row.id === S.realm);
    const count = spiritStoneQuantity(drop.min, drop.max, drop.scale_by_realm ? realm : null);
    const notes = [];
    if (drop.scale_by_realm) notes.push(realm ? '已按' + realm.name + '境界计算' : '基础数量，按实际境界计算');
    if (drop.chance_looting?.per_level) {
        const points = (drop.chance_looting.per_level * 100).toLocaleString('zh-CN', {maximumFractionDigits: 3});
        notes.push('抢夺每级增加 ' + points + ' 个百分点，最多计 ' + drop.chance_looting.max_level + ' 级');
    }
    if (drop.chance_per_rarity) {
        const points = (drop.chance_per_rarity * 100).toLocaleString('zh-CN', {maximumFractionDigits: 3});
        notes.push('稀有度每高一级增加 ' + points + ' 个百分点');
    }
    if (drop.looting?.max_per_level) notes.push('抢夺影响数量');
    if (drop.looting?.limit) notes.push('总数上限 ' + drop.looting.limit + ' 个');
    return `<li class="overview-drop">
        ${icon(info)}<span>${esc(name)}${variantBadge(drop)}${notes.length ? `<small>${esc(notes.join('，'))}</small>` : ''}</span>
        <span class="overview-quantity">${esc(count)} 个 · ${formatChance(drop.chance)}</span>
    </li>`;
}

function overviewRule(rule, label, tab, key, state = '', realm = '') {
    const conditions = overviewConditions(rule.when);
    const mode = rule.mode ? MODES[rule.mode][0] : '';
    return `<article class="overview-rule">
        <div class="overview-rule-head">
            <strong>${esc(label)}</strong>
            ${mode ? `<span class="chip">${mode}</span>` : ''}
            ${state ? `<span class="muted">${state}</span>` : ''}
            <button class="text-button overview-open" data-overview-tab="${tab}" data-overview-rule="${esc(key)}" data-overview-realm="${esc(realm)}" aria-label="查看${esc(label)}的配置">查看配置</button>
        </div>
        ${conditions.length ? `<p class="overview-conditions">${conditions.map(esc).join(' · ')}</p>` : ''}
        ${rule.drops.length ? `<ul class="overview-drops">${rule.drops.map(overviewDrop).join('')}</ul>` : ''}
    </article>`;
}

function realmRelation(when, realm) {
    if (!when.min_realm && !when.max_realm) return 'all';
    if (!realm) return 'some';
    const rank = limit => S.catalog.realms.find(row => row.id === limit.realm).order * 16 + limit.stage;
    const min = when.min_realm ? rank(when.min_realm) : -Infinity;
    const max = when.max_realm ? rank(when.max_realm) : Infinity;
    const first = realm.order * 16;
    const last = first + realm.stages - 1;
    if (min > last || max < first) return 'none';
    return min <= first && max >= last ? 'all' : 'some';
}

function renderRuleOverview(creature) {
    const scene = sceneOptions.get(sceneFilter);
    const realm = S.catalog.realms.find(row => row.id === S.realm);
    const inRoster = !scene?.entities || scene.entities.includes(creature.id);
    const related = rules => inRoster ? rules.filter(rule => matchesScene(rule.when)
        && (!rule.when.entities || rule.when.entities.includes(creature.id))
        && realmRelation(rule.when, realm) !== 'none') : [];
    const creatureRule = S.config.entities[creature.id];
    const base = creatureRule || S.config.defaults;
    const realmRules = S.config.realm_entities?.[creature.id] || {};
    const realmMode = realm && realmRules[realm.id]?.mode;
    const realmCards = (realm ? [realm] : S.catalog.realms).filter(row => realmRules[row.id]);
    const overrides = related(S.config.overrides);
    const additions = related(S.config.additions);

    // Only assert a winner when the preview settles every condition needed by the first candidate.
    const first = overrides[0];
    const needsContext = first && (realmRelation(first.when, realm) === 'some'
        || ['regions', 'player_kill', 'fire_captured'].some(field => field in first.when));
    const effective = scene && inRoster && !needsContext ? first || base : null;
    const disabled = effective?.mode === 'disabled' || realmMode === 'disabled';
    const nativeMode = disabled ? 'disabled' : realmMode === 'replace' ? 'replace' : effective?.mode;
    const nativeState = nativeMode && {
        inherit: '当前场景保留原生掉落', append: '当前场景保留原生掉落',
        replace: '所选规则替换原生掉落', disabled: '所选规则关闭物品掉落',
    }[nativeMode];

    $('rule-overview-title').textContent = creature.name + '的掉落规则';
    $('rule-overview-scene').textContent = [scene?.name || '全部场景', realm?.name].filter(Boolean).join(' · ');
    $('overview-native-status').textContent = nativeState || '';
    $('overview-config').innerHTML = `
        <section class="overview-group">
            <div class="section-title"><h3>基础规则与继承</h3></div>
            ${overviewRule(base, creatureRule ? '生物规则' : '默认规则',
                creatureRule ? 'entities' : 'defaults', creatureRule ? creature.id : 'defaults',
                first && effective === first ? '当前场景由覆盖规则结算' : '无场景覆盖匹配时使用')}
        </section>
        <section class="overview-group">
            <div class="section-title"><h3>生物境界配置</h3></div>
            ${realmCards.length ? realmCards.map(row =>
                overviewRule(realmRules[row.id], row.name, 'entities', creature.id,
                    effective?.mode === 'disabled' ? '当前场景关闭掉落' : '', row.id)).join('')
                : '<p class="help">' + (realm ? '这个境界沿用已有规则。' : '该生物尚未单独设置境界掉落。') + '</p>'}
        </section>
        <section class="overview-group">
            <div class="section-title"><h3>场景覆盖</h3></div>
            ${inRoster ? '' : '<p class="help">所选场景的出场名单中没有该生物。</p>'}
            ${overrides.length ? '<p class="help">游戏按顺序使用第一条满足全部条件的覆盖规则。</p>' : '<p class="help">没有适用的场景覆盖。</p>'}
            ${overrides.map((rule, index) => overviewRule(rule, ruleName(rule.id), 'overrides', rule.id,
                first === effective ? (index === 0 ? '当前场景优先匹配' : '当前场景由前面的规则结算') : '')).join('')}
        </section>
        <section class="overview-group">
            <div class="section-title"><h3>额外追加</h3></div>
            ${disabled ? '<p class="help">物品掉落已关闭，满足条件的追加规则也会跳过。</p>'
                : realmMode === 'replace' ? '<p class="help">该境界设为替换，下面的共享追加规则会跳过。</p>'
                : '<p class="help">允许掉落时，所有满足条件的追加规则都会参与结算。</p>'}
            ${additions.length ? additions.map(rule => overviewRule(rule, ruleName(rule.id), 'additions', rule.id)).join('')
                : '<p class="help">没有适用的额外追加。</p>'}
        </section>`;
}

function conditionsModal(){if(!guard())return;const r=selected(),w=clone(r.when);const names=(w.entities||[]).join('\n');const realmOptions=selected=>'<option value="">不限制</option>'+S.catalog.realms.map(v=>`<option value="${v.id}" ${v.id===selected?'selected':''}>${esc(v.name)}</option>`).join('');modal('编辑匹配条件',`<form id="conditions-form"><label class="field form-row"><span>规则ID</span><input id="condition-id" value="${esc(r.id)}" pattern="[a-z0-9_]{1,64}" required></label><span class="field-label">来源场景（不勾选表示不限）</span><div class="option-list">${Object.entries(SCENES).map(([id,name])=>`<label><input type="checkbox" name="scene" value="${id}" ${(w.scenes||[]).includes(id)?'checked':''}>${name}</label>`).join('')}</div><span class="field-label">地区（不勾选表示不限）</span><div class="option-list">${S.catalog.regions.map(v=>`<label><input type="checkbox" name="region" value="${v.id}" ${(w.regions||[]).includes(v.id)?'checked':''}>${v.name}</label>`).join('')}</div><div class="modal-grid"><label class="field"><span>最低境界</span><select id="min-realm">${realmOptions(w.min_realm?.realm)}</select></label><label class="field"><span>最低阶段（第1至9层）</span><input id="min-stage" type="number" min="1" max="9" value="${(w.min_realm?.stage??0)+1}"></label><label class="field"><span>最高境界</span><select id="max-realm">${realmOptions(w.max_realm?.realm)}</select></label><label class="field"><span>最高阶段（第1至9层）</span><input id="max-stage" type="number" min="1" max="9" value="${(w.max_realm?.stage??8)+1}"></label><label class="field"><span>击杀者</span><select id="player-kill"><option value="">不限</option><option value="true" ${w.player_kill===true?'selected':''}>玩家击杀</option><option value="false" ${w.player_kill===false?'selected':''}>非玩家击杀</option></select></label><label class="field"><span>捕火状态</span><select id="fire-captured"><option value="">不限</option><option value="false" ${w.fire_captured===false?'selected':''}>尚未捕火</option><option value="true" ${w.fire_captured===true?'selected':''}>已经捕火</option></select></label></div><div class="modal-section"><label class="field"><span>限定生物（可多选，不选表示不限）</span><input id="condition-entity-search" placeholder="搜索生物"></label><div class="entity-options option-list" id="condition-entities">${S.catalog.entities.map(v=>`<label data-entity-label="${esc((v.name+' '+v.id).toLowerCase())}"><input type="checkbox" name="entity" value="${v.id}" ${(w.entities||[]).includes(v.id)?'checked':''}>${esc(v.name)}</label>`).join('')}</div></div><p id="condition-error" class="error-box" hidden></p><div class="modal-actions"><button class="primary" type="submit">应用条件</button></div></form>`);for(const prefix of ['min','max']){const update=()=>{const realm=S.catalog.realms.find(v=>v.id===$(prefix+'-realm').value),limit=realm?.stages||9;$(prefix+'-stage').max=limit;$(prefix+'-stage').closest('label').querySelector('span').textContent=(prefix==='min'?'最低':'最高')+'阶段（1至'+limit+'层）';if(Number($(prefix+'-stage').value)>limit)$(prefix+'-stage').value=limit};$(prefix+'-realm').onchange=update;update()}$('condition-entity-search').oninput=e=>{const q=e.target.value.toLowerCase();document.querySelectorAll('[data-entity-label]').forEach(v=>v.hidden=!v.dataset.entityLabel.includes(q))};$('conditions-form').onsubmit=e=>{e.preventDefault();const id=$('condition-id').value;if([...S.config.overrides,...S.config.additions].some(v=>v!==r&&v.id===id)){toast('规则ID已存在');return}const n={};for(const [name,key]of[['scene','scenes'],['region','regions'],['entity','entities']]){const a=[...document.querySelectorAll(`#conditions-form input[name=${name}]:checked`)].map(v=>v.value);if(a.length)n[key]=a}for(const [prefix,key]of[['min','min_realm'],['max','max_realm']])if($(prefix+'-realm').value)n[key]={realm:$(prefix+'-realm').value,stage:Number($(prefix+'-stage').value)-1};for(const [id,key]of[['player-kill','player_kill'],['fire-captured','fire_captured']])if($(id).value!=='')n[key]=$(id).value==='true';if(n.min_realm&&n.max_realm){const rank=r=>S.catalog.realms.find(v=>v.id===r.realm).order*16+r.stage;if(rank(n.min_realm)>rank(n.max_realm)){toast('最低境界不能高于最高境界');return}}r.id=id;S.key=id;r.when=n;if(!matchesScene(n))sceneFilter='';S.newRule=null;dirty();renderList();renderEditor();$('modal').close()}}
async function addRule(){if(!guard())return;if(S.invalid.size){toast('请先补齐当前输入');return}if(S.dirty||S.saving){await save();if(S.dirty||S.saving){toast('请等待当前修改同步后再新增规则');return}}if(S.tab==='entities'||S.tab==='defaults'){modal('添加生物规则','<label class="search"><span>⌕</span><input id="new-entity-search" placeholder="搜索中文名或实体 ID"></label><div id="entity-choices" class="entity-options"></div>');function choices(){const q=$('new-entity-search').value.trim().toLowerCase();$('entity-choices').innerHTML=S.catalog.entities.filter(v=>!(v.id in S.config.entities)&&(v.id+' '+v.name).toLowerCase().includes(q)).map(v=>`<button class="entity-choice" data-new-entity="${v.id}"><span>${esc(v.name)}</span><span class="mono">${v.id}</span></button>`).join('');document.querySelectorAll('[data-new-entity]').forEach(b=>b.onclick=()=>{const id=b.dataset.newEntity;S.config.entities[id]={mode:'inherit',drops:[]};$('modal').close();dirty();navigate('entities',id)})}choices();$('new-entity-search').oninput=choices}else {
        const used = new Set([...S.config.overrides, ...S.config.additions].map(rule => rule.id));
        let number = 1;
        while (used.has('custom_rule_' + number)) number++;
        const id = 'custom_rule_' + number;
        const scene = sceneOptions.get(sceneFilter);
        const when = scene ? {scenes:[scene.scene]} : {};
        if (scene?.entities?.length) when.entities = [...scene.entities];
        const rule = {id, when, ...(S.tab === 'overrides' ? {mode:'append'} : {}), drops:[]};
        S.newRule = {tab:S.tab, rule};
        S.config[S.tab].push(rule);
        navigate(S.tab, id);
        status('设置新规则条件后应用', 'pending');
        conditionsModal();
    }
}

function deleteRule() {
    if (!guard() || S.tab === 'defaults' || !selected()) return;
    const realm = S.catalog.realms.find(row => row.id === S.realm);
    const label = esc(title() + (realm ? ' · ' + realm.name : ''));
    modal('删除规则', '<p class="modal-copy">删除“' + label + '”后将沿用其余匹配规则。已保存的版本可从历史版本恢复。</p>'
        + '<div class="modal-actions"><button class="quiet" id="cancel-delete">取消</button>'
        + '<button class="primary" id="confirm-delete">删除此规则</button></div>');
    $('cancel-delete').onclick = () => $('modal').close();
    $('confirm-delete').onclick = () => {
        if (realm) removeRealmPolicy();
        else if (S.tab === 'entities') delete S.config.entities[S.key];
        else S.config[S.tab] = S.config[S.tab].filter(rule => rule.id !== S.key);
        $('modal').close();
        S.invalid.clear();
        dirty();
        navigate(S.tab, S.tab === 'entities' ? S.key : undefined);
    };
}

async function showDropHistory(){if(!guard())return;try{const data=await api('/api/history');modal('历史版本','<p class="modal-copy">每次写回前自动备份。恢复前仍会检查统一表是否被其他地方修改。</p>'+data.records.map(v=>`<div class="history-row"><div>${new Date(v.saved_at*1000).toLocaleString('zh-CN')}<div class="mono">${v.id.split('-')[1]}</div></div><button class="quiet" data-restore="${v.id}">恢复此版本</button></div>`).join('')+(data.records.length?'':'<p class="help">还没有历史版本</p>'));document.querySelectorAll('[data-restore]').forEach(b=>b.onclick=async()=>{if(!confirm('恢复此版本的全部掉落规则？当前统一表会先备份。'))return;try{const r=await api('/api/restore',{method:'POST',headers:{'If-Match':S.revision},body:JSON.stringify({id:b.dataset.restore})});adopt(r);$('modal').close();toast('已恢复历史版本')}catch(e){toast(e.message)}})}catch(e){toast(e.message)}}
function downloadDraft(){const a=document.createElement('a');a.href=URL.createObjectURL(new Blob([JSON.stringify(S.config,null,2)+'\n'],{type:'application/json'}));a.download='monster_drops.json';a.click();setTimeout(()=>URL.revokeObjectURL(a.href),1000)}
function adopt(data,clearDraft=true){S.config=data.config;S.saved=clone(data.config);S.revision=data.revision;S.dirty=false;S.conflict=false;S.invalid.clear();error();if(clearDraft)try{localStorage.removeItem(KEY+':draft')}catch(_){}restoreSelection();renderList();renderEditor();status('已同步 · '+new Date(data.saved_at*1000).toLocaleTimeString('zh-CN',{hour12:false}))}
async function refresh(force=false){if(S.saving){toast('正在保存，请稍后刷新');return}if(S.dirty&&!force&&!confirm('载入最新统一表？当前草稿可先通过“复制 JSON”保存。'))return;try{adopt(await api('/api/state'))}catch(e){error(e.message);status('读取未完成','error')}}
// 自动更新失败时网页停在上一版，在页头说明，免得误以为已经是新内容。
async function showUpdateFailure() {
    const response = await fetch(new URL('status.json', location.href), {cache: 'no-store'});
    const {failed} = response.ok ? await response.json() : {};
    if (!failed) return;
    $('update-failed').textContent = `源仙 ${failed.version} 的内容更新失败，网页仍是上一版`;
    $('update-failed').hidden = false;
}
async function boot(){if(booting)return;booting=true;try{$('retry-load').hidden=true;const response=await fetch(new URL('catalogue.json',location.href),{cache:'no-store'});if(!response.ok)throw Error('物品库尚未就绪');S.catalog=await response.json();$('item-category').innerHTML='<option value="all">全部分类</option>'+S.catalog.categories.map(v=>`<option value="${v.id}">${esc(v.name)}（${v.count}）</option>`).join('');S.itemMap=new Map(S.catalog.items.map(v=>[v.id,v]));S.entityMap=new Map(S.catalog.entities.map(v=>[v.id,v]));setupSceneFilter();await connection();const [state,health]=await Promise.all([api('/api/state'),api('/api/health')]);S.authenticated=health.authenticated;renderUnlock();$('all-count').textContent=S.catalog.items.length;$('vanilla-count').textContent=S.catalog.items.filter(v=>v.namespace==='minecraft').length;$('mod-count').textContent=S.catalog.items.filter(v=>v.namespace==='yuanxian').length;let draft;try{draft=JSON.parse(localStorage.getItem(KEY+':draft')||'null')}catch(_){}adopt(state,false);renderItems();$('loading-overlay').hidden=true;status(S.authenticated?'已连接，修改自动同步':'浏览中 · 解锁后可自动保存');if(draft?.config&&draft.revision){pendingDraft=[draft,state.revision];showPendingDraft();}}catch(e){$('loading-text').textContent=e.message;$('retry-load').hidden=false;status('连接未完成','error')}finally{booting=false}}
$('overview-config').onclick = event => {
    const button = event.target.closest('[data-overview-tab]');
    if (!button) return;
    const {overviewTab: tab, overviewRule: key, overviewRealm: realm} = button.dataset;
    navigate(tab, key, realm);
    if (S.tab === tab && S.key === key && S.realm === realm) $('rule-config').scrollIntoView({block: 'start'});
};
$('realm-choices').onclick = event => {
    const choice = event.target.closest('[data-realm]');
    if (choice) navigate('entities', S.key, choice.dataset.realm);
};
$('scene-filter').onchange = event => {
    if (!valid()) {
        event.target.value = sceneFilter;
        toast('请先修正当前规则的数量或概率');
        return;
    }
    sceneFilter = event.target.value;
    restoreSelection();
    renderList();
    renderEditor();
};
$('modal-close').onclick=()=>$('modal').close();$('unlock').onclick=()=>{if(S.authenticated){S.authenticated=false;S.token='';sessionStorage.removeItem(KEY+':token');renderUnlock();status('已锁定编辑')}else login()};$('refresh').onclick=()=>refresh();$('history').onclick=showDropHistory;$('add-rule').onclick=addRule;$('delete-rule').onclick=deleteRule;$('default-rule').onclick=()=>navigate('defaults','defaults');$('rule-search').oninput=renderList;document.querySelectorAll('#tabs [data-tab]').forEach(b=>b.onclick=()=>navigate(b.dataset.tab));$('item-search').oninput=()=>{S.page=0;renderItems()};document.querySelectorAll('[data-ns]').forEach(b=>b.onclick=()=>{S.ns=b.dataset.ns;S.page=0;document.querySelectorAll('[data-ns]').forEach(v=>v.classList.toggle('active',v===b));renderItems()});$('more-items').onclick=()=>{S.page++;renderItems()};$('add-item-focus').onclick=()=>{$('item-search').focus();$('item-search').scrollIntoView({behavior:'smooth',block:'center'})};$('copy-rule').onclick=()=>{modal('当前规则 JSON',`<p class="modal-copy">此处显示当前规则。需要导出完整统一表时可使用下方按钮。</p><textarea class="form-input mono" readonly rows="14">${esc(JSON.stringify(selected(),null,2))}</textarea><div class="modal-actions"><button class="primary" id="download-json">下载完整统一表</button></div>`);$('download-json').onclick=downloadDraft};$('retry-load').onclick=boot;window.addEventListener('beforeunload',e=>{if(S.dirty||S.newRule){e.preventDefault();e.returnValue=''}});
function showPendingDraft(){
    if(!dropViewActive()||!pendingDraft)return;
    const [draft,revision]=pendingDraft;
    pendingDraft=null;
    restoreDraft(draft,revision);
}
function openDropView(){
    if(!dropViewActive())return;
    if(!S.catalog&&$('retry-load').hidden)boot();
    showPendingDraft();
}
window.addEventListener('hashchange',openDropView);
openDropView();
showUpdateFailure().catch(()=>{});

function restoreDraft(draft,current){modal('发现尚未同步的草稿',`<p class="modal-copy">${draft.revision===current?'可以恢复上次尚未保存的修改。':'统一表已有其他修改。恢复后会保留草稿，待你处理版本冲突。'}</p><div class="modal-actions"><button id="discard-draft" class="quiet">使用最新统一表</button><button id="restore-draft" class="primary">恢复草稿</button></div>`);$('discard-draft').onclick=()=>{localStorage.removeItem(KEY+':draft');$('modal').close()};$('restore-draft').onclick=()=>{S.config=draft.config;S.revision=draft.revision;S.dirty=true;S.version++;S.conflict=draft.revision!==current;restoreSelection();renderList();renderEditor();$('modal').close();if(S.conflict){status('版本冲突，草稿已保留','error');error('统一表已有其他修改。请下载草稿后，载入最新规则重新应用。',true)}else{status('草稿已恢复，等待同步','pending');if(S.authenticated)save()}}}

$('modal').addEventListener('close',()=>{if(!S.newRule)return;const {tab,rule}=S.newRule;S.config[tab]=S.config[tab].filter(v=>v!==rule);S.newRule=null;navigate(tab);status('已取消新增规则')});

$('item-category').onchange=e=>chooseCategory(e.target.value);document.querySelectorAll('#category-shortcuts [data-category]').forEach(b=>b.onclick=()=>chooseCategory(S.category===b.dataset.category?'all':b.dataset.category));

function openBestiary(){modal('生物图鉴 · '+S.catalog.entities.length+' 种',`<p class="modal-copy">点击生物查看三个角度的模型图。<a class="text-button" href="https://assets.ishiki333hhh.win/drop-workbench/creature-views.zip" download>下载全部三视图 ↗</a></p><label class="search"><span>⌕</span><input id="bestiary-search" placeholder="搜索生物名称或 ID" aria-label="搜索生物图鉴"></label><div class="bestiary-grid">${S.catalog.entities.map(v=>`<button class="bestiary-tile" data-bestiary="${esc(v.id)}" data-bestiary-name="${esc((v.name+' '+v.id).toLowerCase())}">${v.portrait?`<img src="${esc(v.portrait.views[0].url)}" loading="lazy" alt="${esc(v.name)}">`:''}<strong>${esc(v.name)}</strong><small>${v.namespace==='minecraft'?'原版':'源仙'}</small></button>`).join('')}</div>`);$('bestiary-search').oninput=e=>{const q=e.target.value.trim().toLowerCase();document.querySelectorAll('[data-bestiary-name]').forEach(b=>b.hidden=!b.dataset.bestiaryName.includes(q))};document.querySelectorAll('[data-bestiary]').forEach(b=>b.onclick=()=>{const v=entity(b.dataset.bestiary);modal(v.name+' · 三视图',`<div class="bestiary-views">${v.portrait.views.map(x=>`<figure><img src="${esc(x.url)}" alt="${esc(v.name+' '+x.name)}"><figcaption>${x.name}</figcaption></figure>`).join('')}</div><p class="modal-copy">${esc(v.portrait.note)}</p><button id="back-bestiary" class="quiet">← 返回全部生物</button>`);$('back-bestiary').onclick=openBestiary})}

function variantOptions(v){if(v.qualities?.length)return S.catalog.variants.qualities.filter(o=>v.qualities.includes(o.id)).map(o=>({...o,value:'quality:'+o.id}));if(v.rarities?.length&&['pills','armor','weapons','tools','artifacts'].includes(v.category))return S.catalog.variants.rarities.filter(o=>v.rarities.includes(o.id)).map(o=>({...o,value:'rarity:'+o.id}));return []}
function decodeVariant(value){if(!value)return {};const [kind,id]=value.split(':');return kind==='quality'?{quality:Number(id)}:{rarity:id}}
function variantValue(d){return 'quality'in d?'quality:'+d.quality:'rarity'in d?'rarity:'+d.rarity:''}
function variantBadge(d){const value=variantValue(d);if(!value)return '';const v=variantOptions(item(d.item)).find(x=>x.value===value);return v?`<span class="variant-badge" style="color:${esc(v.color)}">${esc(v.name)}</span>`:''}
function variantControl(d,i){const v=item(d.item),options=variantOptions(v);if(!options.length)return '';return `<label class="field variant-field"><span>${v.qualities.length?'品质':'稀有度'}</span><select class="drop-variant" data-index="${i}" aria-label="${esc(v.name)}${v.qualities.length?'品质':'稀有度'}"><option value="">保留默认${v.qualities.length?'品质':'稀有度'}</option>${options.map(o=>`<option value="${o.value}" ${variantValue(d)===o.value?'selected':''}>${esc(o.name)}</option>`).join('')}</select></label>`}
function pickVariant(id){const v=item(id),options=variantOptions(v),quality=v.qualities.length>0;modal('选择'+v.name+'的'+(quality?'品质':'稀有度'),`<div class="variant-preview">${icon(v)}<div><strong id="variant-preview-name">${esc(v.name)}</strong><div class="mono">${esc(v.id)}</div></div></div><form id="variant-pick-form"><label class="field"><span>${quality?'掉落品质':'掉落稀有度'}</span><select id="pick-variant" aria-label="选择${quality?'品质':'稀有度'}"><option value="">保留默认${quality?'品质':'稀有度'}</option>${options.map(o=>`<option value="${o.value}">${esc(o.name)}</option>`).join('')}</select></label><p class="modal-copy">${quality?(v.quality_kind==='pill'?'按现有丹药品质规则生成物品。默认使用下品。':'品质写入现有成器记录，不附加炼灵专长。默认使用凡品。'):'稀有度使用游戏自带的名称颜色，基础属性保持物品原值。'}加入后仍可在配置物品中修改。</p><div class="modal-actions"><button type="button" id="cancel-variant" class="quiet">取消</button><button type="submit" class="primary">加入当前掉落表</button></div></form>`);$('cancel-variant').onclick=()=>$('modal').close();$('pick-variant').onchange=e=>{const o=options.find(x=>x.value===e.target.value);$('variant-preview-name').style.color=o?.color||'';$('variant-preview-name').textContent=(o?o.name+' · ':'')+v.name};$('variant-pick-form').onsubmit=e=>{e.preventDefault();const chosen=decodeVariant($('pick-variant').value);$('modal').close();addItem(id,chosen)}}

function materialControl(d,i){const v=item(d.item);if(!v.beast_material)return '';const weighted=d.factory==='beast_material',core=d.factory==='beast_core',options=S.catalog.variants.material_rarities;return `<div class="drop-extra"><label class="field"><span>妖兽材料生成方式</span><select class="material-factory" data-index="${i}"><option value="plain" ${!weighted&&!core?'selected':''}>固定掉落所选境界与稀有度</option><option value="beast_material" ${weighted?'selected':''}>随目标境界生成，按权重抽取稀有度</option>${v.beast_material.family==='beast_core'?`<option value="beast_core" ${core?'selected':''}>掉出妖兽体内那一颗</option>`:''}</select></label>${core?`<div class="drop-inputs"><label class="field"><span>稀有度每高一级增加概率（%）</span><input type="number" min="0" max="100" step="any" data-index="${i}" data-field="chance_per_rarity" value="${(d.chance_per_rarity||0)*100}"></label></div><p class="native-footnote">稀有度在妖兽出生时已定，上方概率对应普通妖丹；数量固定为 1。</p>`:''}${weighted?`<div class="drop-inputs">${options.map((r,k)=>`<label class="field"><span>${esc(r.name)}权重</span><input type="number" min="0" max="1000000" step="1" data-index="${i}" data-field="rarity_weights.${k}" value="${d.rarity_weights[k]}"></label>`).join('')}</div><p class="native-footnote">每份材料分别抽取，概率为本档权重除以总权重；妖丹需在条件中限制为筑基及以上。</p>`:''}${d.chance_looting?`<div class="drop-inputs"><label class="field"><span>每级抢夺增加概率（%）</span><input type="number" min="0" max="100" step="any" data-index="${i}" data-field="chance_looting.per_level" value="${d.chance_looting.per_level*100}"></label><label class="field"><span>计入抢夺的最高等级</span><input type="number" min="1" max="255" step="1" data-index="${i}" data-field="chance_looting.max_level" value="${d.chance_looting.max_level}"></label></div>`:''}</div>`}
