"""python3 -m tools.texture_pack draw | check | zip"""
import argparse
import sys
import tempfile
from pathlib import Path

import numpy as np
from PIL import Image

from . import check_ground, check_trees, cherry, forest, garden, ground, pack, paths, relief, workblocks


def draw():
    for part in (ground, cherry, garden, forest, workblocks): part.build()
    relief.ground(); relief.trees()


def stale():
    """在临时目录重画一遍，和已提交的成品逐像素比较。"""
    kept = paths.ROOT; same = lambda a, b: np.array_equal(np.array(Image.open(a)), np.array(Image.open(b))) if a.suffix == ".png" else a.read_bytes() == b.read_bytes()
    listing = lambda root: {p.relative_to(root) for p in root.rglob("*") if p.is_file()}
    with tempfile.TemporaryDirectory() as tmp:
        try: paths.ROOT = Path(tmp); draw(); old, new = listing(kept), listing(paths.ROOT); bad = [f"{p}：成品里没有" for p in sorted(new - old)] + [f"{p}：脚本不再生成" for p in sorted(old - new)] + [f"{p}：和脚本画的不同" for p in sorted(old & new) if not same(kept / p, paths.ROOT / p)]
        finally: paths.ROOT = kept
    print("成品", len(old), "个文件，与脚本对照", "有出入" if bad else "一致")
    return bad


def main():
    ask = argparse.ArgumentParser(prog="python3 -m tools.texture_pack", description="源仙的原版方块贴图")
    ask.add_argument("job", choices=("draw", "check", "zip"), help="draw 重画成品；check 对照脚本并检查；zip 导出资源包")
    ask.add_argument("--minecraft-jar", type=Path, help="1.21.1 原版客户端 jar，默认自动找"); ask.add_argument("--out", type=Path, default=pack.OUT, help="资源包写到哪里")
    a = ask.parse_args()
    if a.job == "draw": draw(); return 0
    bad = pack.build(a.minecraft_jar, a.out) if a.job == "zip" else [*stale(), *check_ground.check(), *check_trees.check()]
    print("\n".join(bad) if bad else "问题：无"); return bool(bad)


if __name__ == "__main__": sys.exit(main())
