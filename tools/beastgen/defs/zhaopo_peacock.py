"""收拢的长尾、开屏的三层眼羽和飞出的金翎各自挂骨。"""
from ..nascent import BIRD, clips, extra_outputs, finalize, rig
from ..sky_battle import paint

glow = paint


def build_model():
    return rig(BIRD)
