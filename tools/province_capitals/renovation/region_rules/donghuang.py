"""东荒谷地的水位规则，仅东荒施工读取。"""
import numpy as np


def valley_waterline(ground, wet, level, runout):
    """东荒的溪水从北向南流。同一排水面不能高过两岸的最低处。"""
    shore = np.zeros_like(wet)
    shore[1:] |= wet[:-1]
    shore[:-1] |= wet[1:]
    shore[:,1:] |= wet[:,:-1]
    shore[:,:-1] |= wet[:,1:]
    above = np.iinfo(ground.dtype).max
    bank = np.where(shore & ~wet, ground, above).min(axis=1)
    design = np.where(wet, level, above).min(axis=1)
    # 高处的水还会沿下一级水面向前流。把落差提前到低岸上游，避免更新后漫入门巷。
    downstream = np.minimum(np.arange(len(bank)) + runout, len(bank)-1)
    ceiling = np.minimum.accumulate(bank)[downstream]
    return np.minimum.accumulate(np.minimum(design, ceiling))
