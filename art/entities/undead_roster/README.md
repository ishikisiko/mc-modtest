# 行尸与骸弓素材

通用款和八洲各有一款行尸与一款骸弓。每个实体只保留确认的造型。选款代号、造型名、近远景面数预算与切换距离由 [appearance.json](../../../tools/undead_roster/appearance.json) 管理；实体名、尺寸、属性和战斗时点归 [catalogue.json](../../../tools/undead_roster/catalogue.json)。

## 修改造型

- `looks/<id>.json` 和同名 PNG 是选款预览转出的作者源。更新时一并核对该款的两档网格。它们共用一套骨架和一张原像素图集，生成和打包不读取网页或临时报告。
- `bones` 保存父骨骼、局部枢轴和静止角，`strike` 保存行尸攻击姿态。坐标以每格 32 单位计，Y 向上、Z 向前；欧拉角以度记录，按 Rz·Ry·Rx 变换。导出后使用 ModelPart 坐标，渲染比例为 0.5。
- `near` 和 `far` 各自列出有厚度的构件。`center` 是上下底中心的中点，`rotation` 是相对骨骼的旋转，`size` 为底宽、高、底深。可选的 `top` 依次为顶宽、顶深以及顶面中心相对底面的 X、Z 偏移。构件保留硬边，衣领、冠饰、甲片和弓臂可以收窄或倾斜。
- `uv` 按 −X、+X、−Y、+Y、−Z、+Z 列出各面的像素矩形 `[x, y, 宽, 高]`，`null` 表示不提交该面。图集 alpha 为 0 的位置留空，255 表示普通像素，1–254 表示叠加发光的强度。生成器按原 RGB 输出不透明底图，并将有亮纹的面单独编入发光层。
- [undead.py](../../../tools/beastgen/undead.py) 导出骨架、两档表面、底图与发光贴图。[undead_motion.py](../../../tools/beastgen/undead_motion.py) 在生成时计算步态、拉弓、连射和近战的关键帧。模型中的腰部和脚底测量盒不参与绘制。

## 生成与检查

运行 `python3 -m tools.beastgen build <id>` 更新指定款；`python3 -m tools.check_undead_roster` 核对全部款式。几何和动作检查使用 `python3 -m unittest tools.tests.test_undead_geometry tools.tests.test_undead_roster`。离线查看各角度和动作可运行 `python3 -m tools.undead_roster.preview`。

通用款的 `corpse/` 和 `archer/` 下，`uv_truth.json`、`model_uv_islands_mask.png` 由生成器同步输出，不能手改。原有的 `material_tones.png`、`uv_islands_mask.png` 和 `provenance.json` 记录早期的素材取样，当前生成器不再读取这些文件。
