"""烛九阴的四种鳞段、角灯和尾钟由运行时沿脊线布置。"""
from ..sky_battle import ZHU, clips, extra_outputs, finalize, paint, rig

glow = paint


def build_model():
    return rig(ZHU)
