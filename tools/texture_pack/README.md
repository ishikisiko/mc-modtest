# 原版方块贴图

重画的树、工作方块和野外地面，每格 32×32，带法线、高度和材质图（LabPBR 1.3）。图由 Python 逐笔画出，不用原版像素，也不导入外部图片。

这批贴图还没有接进模组，不会随 jar 打包。目录单独放，需要时可以用 `git subtree split --prefix=tools/texture_pack` 带着历史拆成独立仓库。

## 命令

```bash
python3 -m tools.texture_pack draw     # 重画 textures/ 里的成品
python3 -m tools.texture_pack check    # 在临时目录重画一遍，与成品逐像素比较，再检查接缝、亮度、镂空和树形
python3 -m tools.texture_pack zip      # 导出 build/texture_pack/yuanxian-textures.zip 并检查引用
```

需要 numpy 和 Pillow，也可以用 `.venv-preview/bin/python`。`zip` 要读原版客户端 jar 里的模型和方块状态，找不到时用 `--minecraft-jar` 指定。

改图时改脚本再跑 `draw`，不直接改 `textures/` 里的 PNG。

## 文件

| 文件 | 内容 |
|---|---|
| `cherry.py` | 樱 |
| `garden.py` | 柳（原版红树）、杜鹃、金合欢、榕（原版丛林木）、竹 |
| `forest.py` | 橡、深色橡、白桦、云杉、枫。枫叶五种颜色对应古迹的 `yuanxian:dungeon_*` 枫叶方块 |
| `ground.py` | 草皮、泥土、砾石、岩石、苔、菌类和花草 |
| `workblocks.py`、`brush.py` | 熔炉、工作台、箱子等 23 种工作方块，以及它们共用的砖、木、铁、石画法 |
| `leaf.py`、`bark.py`、`ink.py` | 叶片、树皮和色阶画布 |
| `relief.py` | 法线、高度和材质图 |
| `tree_shapes.py` | 与树叶配套的树形，返回整格方块的坐标表 |
| `check_ground.py`、`check_trees.py`、`pack.py` | 检查和打包 |
| `textures/` | 成品：`ground`、`trees`、`blocks` 三组，`_n` 是法线和高度，`_s` 是材质 |

## 画叶子的约定

- 先看原版这张图好在哪里，保留它的明暗对比和疏密，再画自己的叶形。
- 叶片一律圆头，枝头收成一团，不出现星形、梳齿和针尖的轮廓。云杉的针叶画成圆扇。
- 一格里只放几片看得清的大叶，分三层，叶与叶之间留暗缝。绿色用中等亮度，竹子压得比原版暗。
- 两三块树叶里只有一块另插枝叶面，每块都插会让所有树变成一样的毛球。
- 叶子自带颜色，不跟群系变色。三种变体的外圈两像素相同，拼起来才接得上。

## 目前的状态

- 樱、柳、杜鹃、金合欢、榕、竹已经用户看过并认可。橡、深色橡、白桦、云杉、枫，以及工作方块和地面，还在等用户看。
- 岩石、泥土等 `_wall` 图是 4×4 格的整幅画，原版模型不能按坐标取其中一格，所以地面这组不进资源包。
- 资源包只做过文件检查，没有在游戏客户端或光影里打开过。它会替换原木的贴图，用到这些原木的建筑也会跟着变。
