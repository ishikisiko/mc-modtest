'use strict';

async function showSign(shot) {
  const map = document.createElement('canvas');
  map.width = 160;
  map.height = 80;
  const ink = map.getContext('2d');
  const wood = await new THREE.ImageLoader().loadAsync('sign-wood.png');
  ink.imageSmoothingEnabled = false;
  ink.drawImage(wood, 0, 0, map.width, map.height);
  ink.fillStyle = '#ecd7ac';
  ink.font = '600 26px "Noto Sans CJK SC", sans-serif';
  ink.textAlign = 'center';
  ink.textBaseline = 'middle';
  ink.fillText(shot.signText, 80, 40);
  const tex = new THREE.CanvasTexture(map);
  tex.magFilter = THREE.NearestFilter;
  const board = new THREE.Mesh(new THREE.BoxGeometry(.96, .48, .084), new THREE.MeshBasicMaterial({map:tex}));
  const [x,y,z] = shot.sign;
  board.position.set(x+.5, y+.52, z+.05);
  scene.add(board);
}

async function startReview() {
  initializeViewer();
  scene.background.setHex(0xbfd4dd);
  const [{samples}] = await Promise.all([get('review.json').then(r=>r.json()), prepareDoors()]);
  const shot = samples.current;
  const door = createDoor(shot, false);
  await showSign(shot);
  const viewButtons = [...document.querySelectorAll('[data-view]')];
  const sampleButtons = [...document.querySelectorAll('[data-sample]')];
  const shutter = document.querySelector('#door');
  function aim(id) {
    const plan = shot.views[id];
    viewpoint(shot, {point:plan.target, offset:plan.eye.map((p,i)=>p-plan.target[i]), fov:plan.fov});
  }
  async function show(id) {
    if (document.documentElement.dataset.sample === id && !statusText.textContent) return;
    if (!await loadSurface(id, samples[id])) return;
    for (const button of sampleButtons) button.setAttribute('aria-pressed', String(button.dataset.sample === id));
    document.documentElement.dataset.sample = id;
    statusText.textContent = '';
    drawScene();
  }
  await show(sampleButtons.find(button => button.getAttribute('aria-pressed') === 'true').dataset.sample);
  aim(Object.hasOwn(shot.views, location.hash.slice(1)) ? location.hash.slice(1) : 'oblique');
  for (const button of sampleButtons) {
    button.disabled = false;
    button.onclick = () => show(button.dataset.sample).catch(failed);
  }
  for (const button of viewButtons) {
    button.disabled = false;
    button.onclick = () => aim(button.dataset.view);
  }
  shutter.disabled = false;
  shutter.onclick = () => {
    door.toggle();
    shutter.textContent = door.closed ? '开门' : '关门';
  };
}
startReview().catch(failed);
