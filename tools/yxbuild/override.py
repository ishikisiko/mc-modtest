"""从完整 JAR 或配套包提取一份可编辑的原件，包括共享组中的方块模型与装备 OBJ。"""
import argparse
from pathlib import Path
import zipfile

from tools.runtime_resources.model import valid_path
from tools.runtime_resources.read import DirectoryResources
from .content import DATA, part_for


def destination(name):
    if not valid_path(name) or name.count('/') < 2:
        raise ValueError('请使用完整逻辑路径，例如 data/yuanxian/recipe/alchemy_array_casing.json')
    if name.startswith('assets/'):
        return 'appearance'
    if name.startswith('data/') and (part_for(name, set()) == 'rules' or name.startswith(DATA + 'loot_table/blocks/')):
        return 'tuning'
    raise ValueError('该路径不属于可导出的玩法或外观目录：' + name)


def extract(archive, name, root):
    folder = root / 'config/yuanxian' / destination(name)
    output = folder / name
    if not output.resolve().is_relative_to(root.resolve()):
        raise ValueError('目标文件位于指定目录之外')
    with zipfile.ZipFile(archive) as source:
        book = DirectoryResources(zipfile.Path(source))
        value = book.read(name)
    output.parent.mkdir(parents=True, exist_ok=True)
    with output.open('xb') as target:
        try:
            target.write(value)
            target.flush()
        except OSError:
            target.close()
            output.unlink(missing_ok=True)
            raise
    return output


if __name__ == '__main__':
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('archive', type=Path, help='例如 build/bundle/config/yuanxian/content/blocks.zip')
    cli.add_argument('path', help='完整文件名，或配合 --list 提供路径前缀')
    cli.add_argument('--list', action='store_true', help='仅列出匹配的原始逻辑路径，不写文件')
    cli.add_argument('--out', type=Path, default=Path('build/overrides'), help='游戏或整合包覆盖目录，默认 build/overrides')
    args = cli.parse_args()
    if args.list:
        with zipfile.ZipFile(args.archive) as source:
            reader = DirectoryResources(zipfile.Path(source))
            names = {entry.filename for entry in source.infolist() if not entry.is_dir()} | reader.entries.keys()
            for name in sorted(names):
                if name.startswith(args.path) and name.startswith(('assets/', 'data/')):
                    print(name)
    else:
        try:
            print(extract(args.archive, args.path, args.out))
        except FileExistsError as error:
            cli.error('已保留已有调整文件：' + error.filename)
        except (ValueError, OSError, KeyError, zipfile.BadZipFile) as error:
            cli.error(str(error))
