"""yxTreePack：三组可独立开关的贴图放在核心里，树形由服务端分包读取。"""
import gzip
import json
from pathlib import Path

from .pack import ground_pack, tree_pack, work_pack
from .planting import CONFIG, FORMS, MAPLE, template


def forest():
    palette = {}
    forms = {}
    features = {}
    for kind, profile in FORMS.items():
        for feature in profile["features"]:
            if feature in features:
                raise ValueError(f"树种重复：{feature}")
            features[feature] = kind
        shapes = []
        for index in range(len(profile["heights"])):
            # 野外优先原尺寸，窄处只试同株的小号。更小的盆栽比例留给院内施工。
            sizes = []
            for scale in (1, CONFIG["courtyard_scale"][0]):
                cells = template(kind, index, scale)
                sizes.append([[x, y, z, palette.setdefault(state, len(palette))]
                              for (x, y, z), state in cells.items()])
            shapes.append(sizes)
        forms[kind] = shapes
    return dict(palette=list(palette), features=features, forms=forms,
                donghuang_maple_share=CONFIG["donghuang_maple_share"],
                cliff_drop=CONFIG["cliff_drop"], bamboo=CONFIG["bamboo"])


def generate(out):
    for folder, pack in (("trees", tree_pack), ("ground", ground_pack), ("workblocks", work_pack)):
        for name, data in pack().items():
            path = out / "resourcepacks" / folder / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)
    path = out / "data/yuanxian/worldgen/trees.json.gz"
    path.parent.mkdir(parents=True, exist_ok=True)
    data = json.dumps(forest(), separators=(",", ":")).encode()
    path.write_bytes(gzip.compress(data, mtime=0))


def leaf_tags(root):
    # yxbuild 在隔离的生成目录中收集共享标签，随后与果树等来源合并。
    for kind in ("block", "item"):
        path = root / f"data/minecraft/tags/{kind}/leaves.json"
        tag = json.loads(path.read_bytes()) if path.exists() else {"replace": False, "values": []}
        for color in MAPLE:
            name = "yuanxian:dungeon_" + color
            if name not in tag["values"]:
                tag["values"].append(name)
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(tag, indent=2) + "\n")


if __name__ == "__main__":
    generate(Path("build/generated/tree_pack/resources"))
    leaf_tags(Path("src/main/resources"))
