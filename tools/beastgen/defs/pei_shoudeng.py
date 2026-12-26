"""裴守灯和离体元婴使用同一套动作骨骼。"""
from ..nascent import PEI, clips, extra_outputs, finalize, rig
from ..sky_battle import paint

glow = paint


def build_model():
    return rig(PEI)
