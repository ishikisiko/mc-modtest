"""晏登真的石阶按服务器确定的路径离开石环。"""
from ..sky_battle import YAN, clips, finalize, paint, rig
from ..undead import extra_outputs

glow = paint


def build_model():
    return rig(YAN)
