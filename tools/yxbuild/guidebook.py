"""指南独立装配，图片沿用正式资源的无损 PNG 编码。"""
from pathlib import Path
import sys

from tools.runtime_resources.pack import CONFIG, png_recompress
from .files import files, load, publishing


def entries(source):
    config = load(CONFIG)
    for path in files(source):
        blob = path.read_bytes()
        if path.suffix == '.png' and config['png_recompress']:
            blob = png_recompress(blob, config['compression_level'])
        yield path.relative_to(source).as_posix(), blob


def assemble(source, destination):
    with publishing(destination) as out:
        for name, data in entries(source):
            path = out / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)


if __name__ == '__main__':
    assemble(Path('guidebook'), Path(sys.argv[1]))
