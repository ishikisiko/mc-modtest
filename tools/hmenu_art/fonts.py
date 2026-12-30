#!/usr/bin/env python3
"""裁出菜单用的两份字体，只留国标汉字和游戏文本里出现的字。需要 fonttools。

python3 tools/hmenu_art/fonts.py NotoSansSC[wght].ttf ZhuqueFangsong-Regular.ttf
"""
import sys
from pathlib import Path
from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / 'src/main/resources/assets/yuanxian/font'


def characters():
    text = set(map(chr, range(0x20, 0x7f))) | set('·—…《》「」『』【】〔〕、。，；：？！“”‘’（）％＋－×÷±≥≤→←↑↓○●◎△▲▽▼□■☆★°℃　')
    for high in range(0xb0, 0xf8):
        for low in range(0xa1, 0xff):
            try: text.add(bytes((high, low)).decode('gb2312'))
            except UnicodeDecodeError: pass
    for pattern in ('src/main/resources/assets/*/lang/zh_cn.json', 'guidebook/**/*.md', 'src/main/resources/data/yuanxian/**/*.json'):
        for file in ROOT.glob(pattern): text.update(file.read_text('utf-8', 'ignore'))
    return {c for c in text if ord(c) >= 32}


def lining(font):
    """游戏里没有开关字形特性的入口，把等高数字直接写进字符表。"""
    if 'GSUB' not in font: return font
    table = font['GSUB'].table; wanted = {i for r in table.FeatureList.FeatureRecord if r.FeatureTag == 'lnum' for i in r.Feature.LookupListIndex}
    swap = {}
    for i in wanted:
        for sub in table.LookupList.Lookup[i].SubTable: swap.update(getattr(getattr(sub, 'ExtSubTable', sub), 'mapping', {}))
    print('lining', len(swap))
    for t in font['cmap'].tables:
        for code, glyph in list(t.cmap.items()):
            if 0x30 <= code <= 0x39 and glyph in swap: t.cmap[code] = swap[glyph]
    return font


def write(font, name, keep):
    lining(font)
    options = subset.Options(); options.layout_features = ['lnum', 'tnum', 'kern']; options.hinting = False
    options.name_IDs = [0, 1, 2, 3, 4, 5, 6, 13, 14]; options.notdef_outline = True; options.drop_tables += ['DSIG', 'STAT']
    tool = subset.Subsetter(options); tool.populate(unicodes=[ord(c) for c in keep]); tool.subset(font)
    title = 'Yuanxian ' + name.replace('_', ' ').title()
    for record in font['name'].names:
        if record.nameID in (1, 3, 4): record.string = title
        elif record.nameID == 6: record.string = title.replace(' ', '')
    font.save(OUT / (name + '.ttf')); print(name, len(font.getBestCmap()), (OUT / (name + '.ttf')).stat().st_size)


keep = characters()
write(instancer.instantiateVariableFont(TTFont(sys.argv[1]), {'wght': 400}), 'menu_text', keep)
write(TTFont(sys.argv[2]), 'menu_title', keep)
