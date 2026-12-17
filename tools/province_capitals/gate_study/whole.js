'use strict';

const edition = document.querySelector('#version');
const shut = document.querySelector('#shut');
const retry = document.querySelector('#retry');
const info = document.querySelector('#info');
const doors = new Map();
let cities, release, shown, selectedSite;

function updateShutter() {
  const door = doors.get(selectedSite?.gate);
  shut.hidden = !door;
  if (door) shut.textContent = door.closed ? '开门' : '关门';
}

function recordView() {
  const url = new URL(location.href);
  url.hash = shown.region;
  if (selectedSite) url.searchParams.set('site', selectedSite.key);
  else url.searchParams.delete('site');
  if (shown.version === 'study') url.searchParams.set('version', 'study');
  else url.searchParams.delete('version');
  history.replaceState(null, '', url);
  if (parent !== window) {
    const gate = selectedSite?.key.startsWith('water-') ? null : selectedSite?.gate || shown.city.gates[0]?.id;
    parent.postMessage({type: 'yuanxian:town-view', gate}, location.origin);
  }
}

function focusSite(site, keepCamera = false) {
  selectedSite = site;
  for (const button of nav.children) {
    button.setAttribute('aria-pressed', String(button.dataset.key === (site?.key || '')));
  }
  updateShutter();
  resize(keepCamera);
  if (!keepCamera) viewpoint(shown.city, site);
  recordView();
}

async function displayCity(key) {
  const region = select.value;
  const options = cities[region];
  edition.hidden = !options.study;
  if (!options.study) edition.value = 'current';
  const version = edition.value;
  const city = options[version];
  retry.hidden = true;
  shut.hidden = true;
  for (const button of nav.children) button.disabled = true;
  if (!await loadSurface(version + '/' + region, city)) return;

  for (const door of doors.values()) door.dispose();
  doors.clear();
  for (const gate of city.gates) {
    const [x, y, z] = gate.door;
    doors.set(gate.id, createDoor({...gate, door: [x + .5, y, z + .5]}, version === 'study'));
  }
  // 切换改稿保留手动取景；跨城时优先定位同类视角，没有对应地点才回到整城。
  let site = city.sights.find(s => s.key === key);
  if (!site && key && selectedSite?.gate === key) {
    const previous = shown.city.gates.find(g => g.id === key);
    const gate = city.gates.find(g => g.facing === previous.facing) || city.gates[0];
    site = city.sights.find(s => s.gate && s.gate === gate?.id);
  }
  const keepCamera = shown?.region === region && selectedSite?.key === site?.key;
  shown = {region, version, city};
  nav.replaceChildren();
  for (const sight of [null, ...city.sights]) {
    const button = document.createElement('button');
    button.textContent = sight ? sight.name : '整城';
    button.dataset.key = sight?.key || '';
    button.onclick = () => focusSite(sight);
    nav.append(button);
  }
  document.title = city.name + ' · 整城预览';
  info.textContent = (edition.hidden ? release + ' · ' : '') + city.size[0] + ' × ' + city.size[2] + ' 格';
  focusSite(site, keepCamera);
  statusText.textContent = '';
}

function openView(key) {
  displayCity(key).catch(error => {
    failed(error);
    retry.hidden = false;
    retry.onclick = () => openView(key);
  });
}

function openLinkedView() {
  const region = location.hash.slice(1);
  const query = new URLSearchParams(location.search);
  select.value = Object.hasOwn(cities, region) ? region : select.options[0].value;
  edition.value = query.get('version') === 'study' ? 'study' : 'current';
  openView(query.get('site'));
}

async function startWholeCity() {
  initializeViewer();
  const [catalog, meta] = await Promise.all([
    get('cities.json').then(r => r.json()),
    get('study.json').then(r => r.json()),
    prepareDoors()
  ]);
  cities = catalog;
  release = meta.jar.replace(/^yuanxian-|\.jar$/g, '');
  edition.options[0].textContent = '游戏 ' + release;
  for (const [region, options] of Object.entries(cities)) {
    select.add(new Option(options.current.name, region));
  }
  select.onchange = edition.onchange = () => openView(selectedSite?.key);
  shut.onclick = () => {
    doors.get(selectedSite.gate).toggle();
    updateShutter();
  };
  window.addEventListener('hashchange', openLinkedView);
  openLinkedView();
}

startWholeCity().catch(error => {
  failed(error);
  retry.hidden = false;
  retry.onclick = () => location.reload();
});
