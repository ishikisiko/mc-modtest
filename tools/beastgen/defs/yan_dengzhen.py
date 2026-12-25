"""晏登真的石阶按服务器确定的路径离开石环。"""
from ..sky_battle import YAN, clips, extra_outputs, finalize, paint, rig

glow = paint


def build_model():
    return rig(YAN)
