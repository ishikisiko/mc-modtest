"""运行时读取和打包共用的路径、模型还原及摘要。"""
import hashlib


def digest(blob):
    return hashlib.sha256(blob).hexdigest()


def valid_path(value):
    return (isinstance(value, str) and value and not value.startswith('/')
            and all(c in 'abcdefghijklmnopqrstuvwxyz0123456789_./-' for c in value)
            and all(p not in ('', '.', '..') for p in value.split('/')))


def restore_model(constants, parameters):
    if len(constants) != len(parameters) + 1:
        raise ValueError('几何模板参数数量不符')
    return (''.join(a + b for a, b in zip(constants, parameters)) + constants[-1]).encode()
