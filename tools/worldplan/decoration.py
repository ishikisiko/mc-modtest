"""区块装饰保留区使用按 z、x 排列的位图，每字节低位在前。"""
from base64 import b64encode
import gzip

import numpy as np


def encode_columns(mask):
    return b64encode(gzip.compress(np.packbits(mask, bitorder='little').tobytes(), mtime=0)).decode('ascii')
