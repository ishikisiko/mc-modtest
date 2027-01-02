'use strict';
// 八台设备的规矩：去哪收、几时动、给兵器什么。改数值只改这里。
window.RULES = (() => {
  const FRAMES = {
    fire: { where: '矿洞底下的岩浆湖', when: '整天都烧', gives: '把坯子烧透、压出形状。每件东西都从这里开始。', storm: '地火喷涌', beast: '赭背獠猪', hours: [[0, 24]], need: 2 },
    ice: { where: '风脊冻原，入夜刮大风的山脊', when: '夜里刮风', gives: '硬，冷。砍中的人动作变慢。', storm: '连夜暴雪', beast: '风脊霜狼', hours: [[18, 30]], need: 3,
      pre: '凝霜', suf: '飞霜剑', base: '被它砍中的人，动作会变慢。', mid: '打中的地方结一层冰，踩上去会滑。', end: '甩出一排冰锥。', sword: 'jindan_taiyin' },
    tide: { where: '三汊潮滩，涨潮的沟口', when: '早晚各涨一次', gives: '力道一层叠一层。', storm: '天文大潮', beast: '潮沟锤虾', hours: [[5, 8], [17, 20]], need: 2,
      pre: '叠浪', suf: '推潮剑', base: '连着砍，一剑比一剑重。', mid: '分三波打出去。', end: '推出一道浪，把面前的人冲开。', sword: 'qi_tingyu' },
    storm: { where: '赤砾风槽，雷暴天的台地顶', when: '午后打雷', gives: '存雷，攒满了放出来。', storm: '大雷暴', beast: '断风鹫', hours: [[13, 17]], need: 2,
      pre: '藏雷', suf: '落雷剑', base: '每一剑带一点雷，会跳到旁边一个敌人身上。', mid: '打中以后再炸一次雷。', end: '劈下一道落雷。', sword: 'jindan_zixiao' },
    wood: { where: '板根雨林，最老那棵树的根下', when: '有日头就长', gives: '活的，坏了自己长好。', storm: '老树开花', beast: '板根螳', hours: [[6, 18]], need: 6,
      pre: '长生', suf: '牵藤剑', base: '剑砍钝了会自己长好，不用修。', mid: '打完留下一片藤，缠住走进去的人。', end: '放出藤条，把远处的人拽到面前。', sword: 'yuanying_qingdi' },
    fall: { where: '层瀑石海，落差最大的瀑布下', when: '整天都流', gives: '磨薄、变轻。', storm: '山洪', beast: '伏瀑甲鲵', hours: [[0, 24]], need: 4,
      pre: '轻羽', suf: '水幕剑', base: '剑身变轻，出剑更快。', mid: '跳在半空也能使出来。', end: '化成一道水幕，挡住飞来的东西。', sword: 'zhuji_yuheng_yizhuang' },
    crystal: { where: '紫晶沉沟，晶谷最深处', when: '后半夜才响', gives: '把挨的力道震回去。', storm: '满谷齐鸣', beast: '晶棘啸兽', hours: [[22, 26]], need: 2,
      pre: '回响', suf: '震鸣剑', base: '架住攻击时，把一部分力道震回去。', mid: '隔一息，在原地再响一次。', end: '震出一圈声波，打断周围人的招式。', sword: 'yuanying_jiuse' },
    sun: { where: '云松台原，正午的山顶', when: '正午一道光', gives: '把两件炼完的兵器合成一件，本事都留着。', storm: '十日凌空', beast: '松烟双尾狐', hours: [[11, 13]], need: 1 },
  };
  const BILLETS = [['铁坯', 3], ['玄铁坯', 4], ['陨星铁坯', 5]], PICKS = ['ice', 'tide', 'storm', 'wood', 'fall', 'crystal'], MINUTES = 20 / 24; // 一天二十分钟
  // 从 start 点放进去，每台只在自己有天象的时候干活
  function run(route, start) {
    let t = start; const out = [];
    for (const k of ['fire', ...route]) {
      const f = FRAMES[k], bars = []; let left = f.need; const came = t;
      for (let day = Math.floor(t / 24) - 1; left > 1e-6 && day < 12; day++) for (const [a, b] of f.hours) { const from = Math.max(t, a + day * 24), to = b + day * 24; if (left <= 1e-6 || to <= from) continue; const end = Math.min(to, from + left); bars.push([from, end]); left -= end - from; t = end; }
      out.push({ k, came, bars, done: t });
    }
    return out;
  }
  // 一台设备一天能过几块；前一台放过来多少，后一台就收多少，多出来的排队
  const RACK = 8, rate = k => FRAMES[k].hours.reduce((n, [a, b]) => n + b - a, 0) / FRAMES[k].need;
  function day(route, feed, count) {
    let come = feed; const rows = ['fire', ...route].map(k => { const can = rate(k) * (count[k] ?? 1), pass = Math.min(come, can), row = { k, come, can, pass, pile: come - pass }; come = pass; return row; });
    return { rows, out: come, slow: rows.reduce((a, b) => b.can < a.can ? b : a) };
  }
  function sword(route) {
    if (!route.length) return { name: '一把素剑', lines: [['还没有本事', '点左边的设备，让它过一道。']], model: 'quenched' };
    const a = FRAMES[route[0]], z = FRAMES[route.at(-1)];
    if (route.length === 1) return { name: a.pre + '剑', lines: [['底子', a.base], ['招式', '再过一台才有。']], model: a.sword };
    return { name: a.pre + z.suf, lines: [['底子', a.base], ['招式', '攒满五剑，下一剑' + z.end], ...route.slice(1, -1).map(k => ['变化', FRAMES[k].mid])], model: z.sword };
  }
  return { FRAMES, BILLETS, PICKS, MINUTES, RACK, run, rate, day, sword };
})();
