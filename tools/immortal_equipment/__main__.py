"""python3 -m tools.immortal_equipment build|check"""
import argparse
import importlib.util
import os
from pathlib import Path
import sys

from .exporter import ROOT, write_or_check


def interpreter():
    """外观由 numpy 和 Pillow 绘制；当前解释器缺少时改用预览环境。"""
    if all(importlib.util.find_spec(name) for name in ("numpy", "PIL")):
        return
    target = os.environ.get("MC_PREVIEW_PYTHON", str(ROOT / ".venv-preview/bin/python"))
    if os.environ.get("MC_EQUIPMENT_REEXEC") or not Path(target).is_file():
        raise SystemExit("需要 numpy/Pillow；使用 .venv-preview 或设置 MC_PREVIEW_PYTHON")
    os.execve(target, [target, "-m", "tools.immortal_equipment", *sys.argv[1:]], dict(os.environ, MC_EQUIPMENT_REEXEC="1"))


def main():
    parser = argparse.ArgumentParser(description="从 tools/worn_armor 的外观和 equipment/immortal 的数值生成五境护甲资源")
    parser.add_argument("command", choices=("build", "check"))
    parser.add_argument("--rename-namespace-from", help="显式重命名命名空间时，仍逐项核对原物品路径均被保留")
    args = parser.parse_args()
    interpreter()
    try:
        changed = write_or_check(ROOT, check=args.command == "check", rename_namespace_from=args.rename_namespace_from)
    except (ValueError, RuntimeError) as error:
        parser.exit(1, str(error) + "\n")
    if args.command == "check" and changed:
        print("生成资源存在漂移：\n" + "\n".join(changed), file=sys.stderr)
        return 1
    print(f"五境十五套：75 个物品 ID；{'检查通过' if args.command == 'check' else f'更新 {len(changed)} 个文件'}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
