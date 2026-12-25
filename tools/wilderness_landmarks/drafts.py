"""还在看样子的野外小结构。名录在 drafts.json，不进游戏资源，只供网页预览。"""
import json
from pathlib import Path
from tempfile import TemporaryDirectory

from tools.tianheng.components import Output

from . import carve, frontier, support
from .compile import AUTHOR, LANGUAGE, RESOURCE, Site

BUILDERS = {
    "oak_treehouse": frontier.oak_treehouse,
    "icebound_ferry": frontier.icebound_ferry,
    "salt_caravan": frontier.salt_caravan,
    "lava_chain_bridge": frontier.lava_chain_bridge,
    "crystal_shrine": frontier.crystal_shrine,
}


def catalogue():
    return json.loads((AUTHOR / "drafts.json").read_text())


def sites(only=()):
    return [Site(form, form["treasure"], BUILDERS[form["id"]]) for form in catalogue()["forms"] if not only or form["id"] in only]


def generate(out, only=()):
    """与正式结构走同一条切片流程，语言文件写到临时副本。"""
    loaded = sites(only)
    for site in loaded:
        loose = support.floating(site)
        if loose:
            raise ValueError(f"{site.form['name']}有悬空的构件 {loose[:5]}")
    bank = carve.Bank()
    for site in loaded:
        for pos, (profile, _) in site.carved.items():
            bank.add(profile, site.wet(pos))
    bank.freeze()
    forms = [site.pack(bank) for site in loaded]
    names = json.loads((AUTHOR / "materials.json").read_text())
    out = Output(out)
    with TemporaryDirectory() as scratch:
        language = Path(scratch) / LANGUAGE.name
        language.write_text(LANGUAGE.read_text())
        _, profiles = carve.export(out, bank, {r for s in loaded for r in s.solid.values()}, language, names, True)
    out.put(RESOURCE, json.dumps({"forms": forms}, ensure_ascii=False, separators=(",", ":")).encode())
    print(f"{len(forms)} 座草案，{profiles} 种细构件，{sum(len(f['blocks']) for f in forms)} 格")
    return loaded
