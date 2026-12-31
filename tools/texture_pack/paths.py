"""贴图写到哪里。校对时把 ROOT 换成临时目录，不碰已提交的成品。"""
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE / "textures"


def file(group, name):
    path = ROOT / group / (name + ".png")
    path.parent.mkdir(parents=True, exist_ok=True)
    return path


def colors(group):
    """这一组的颜色图，不含法线图和材质图。"""
    return [p for p in sorted((ROOT / group).rglob("*.png")) if not p.stem.endswith(("_n", "_s"))]
