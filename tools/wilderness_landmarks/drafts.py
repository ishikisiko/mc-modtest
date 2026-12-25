"""分组预览。已落地的结构从正式名录读取造型、名称和箱位。"""
import json
from functools import partial
from pathlib import Path
from tempfile import TemporaryDirectory

from tools.tianheng.components import Output

from . import beds, carve, compile as landmarks, crossings, frontier, support
from .compile import AUTHOR, LANGUAGE, RESOURCE, Site

BUILDERS = {
    "oak_treehouse": frontier.oak_treehouse,
    "icebound_ferry": frontier.icebound_ferry,
    "salt_caravan": frontier.salt_caravan,
    "lava_chain_bridge": frontier.lava_chain_bridge,
    "crystal_shrine": frontier.crystal_shrine,
    "border_stele": partial(crossings.border_stele, preview_road=True),
}


def catalogue():
    return json.loads((AUTHOR / "drafts.json").read_text())


def sites(group=None, only=()):
    official = landmarks.catalogue()
    result = []
    for row in catalogue()["forms"]:
        key = row["id"]
        if group not in (None, row["group"]) or only and key not in only:
            continue
        form, treasure = official.get(key, ({}, row.get("treasure")))
        result.append(Site(row | form, treasure, BUILDERS.get(key)))
    return result


def generate(out, group=None, only=()):
    """与正式结构走同一条切片流程，语言文件写到临时副本。"""
    loaded = sites(group, only)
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
    beds.export(out)
    out.put(RESOURCE, json.dumps({"forms": forms}, ensure_ascii=False, separators=(",", ":")).encode())
    print(f"{len(forms)} 座草案，{profiles} 种细构件，{sum(len(f['blocks']) for f in forms)} 格")
    return loaded
