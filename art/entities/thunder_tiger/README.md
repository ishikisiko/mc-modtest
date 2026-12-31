# 雷角山君美术源

雷角山君采用灰白底、黑色虎纹、厚重的肩胸与前爪、宽额短吻和额心单角，青蓝色集中在眼睛、角与雷痕上。

- [骨架和动作](../../../tools/beastgen/defs/thunder_tiger.py)保留用于接地和姿态求解的绑定盒。
- [外形与着色](../../../tools/beastgen/wild_forms/thunder_tiger.py)分别绘制近远景表面。虎纹使用静止姿态坐标，第二阶段的雷纹在肋弓和臀侧单独着色。
- `uv_truth.json` 记录骨骼与材质的对应关系，`texture_faces.json` 和 `texture_regions.json` 记录共用图集里的实际占位，`uv_islands_mask.png` 对应基础纹理的透明度。`source_texture.png` 与游戏基础纹理逐像素一致。
- `provenance.json`、`material_tones.png`、`material_faces.json` 和 `material_adoption.json` 留存原盒体材质的制作记录。当前表面由生成器直接着色。

```bash
python3 -m tools.beastgen.defs.thunder_tiger
python3 -m tools.beastgen build thunder_tiger
python3 -m tools.beastgen build thunder_tiger --check
python3 -m unittest tools.tests.test_thunder_tiger_art tools.tests.test_beastgen
.venv-preview/bin/python -m tools.beastgen preview thunder_tiger --only views,sheets
```

骨骼 `horn` 是结构根；`horn_base` 保留断角残根，`horn_tip` 根据服务器持久状态隐藏。`horn_exposed` 的头部降低量从 boss 数据的真实 head PartEntity 中心差计算。四招时间严格读取服务器 move 数据，扑击落地时间从共享运动模型推导，不把实体位移重复写入动画。第二阶段只叠加有限躯干裂纹发光层。

真实模型是约 6 格长、肩高 3 格，另有分节尾巴；原版基础碰撞箱 2.8×3.0 与真实 body/head PartEntity 共用同一运行时数据。四肢、角尖和尾巴有常规视觉外伸，不伪称每个表面都拥有独立碰撞体。

开发侧候选审查已完成；玩家最终外观、手感、音效、FPS 和多人观感仍为 `human_review_pending` / `not_verified`。离线渲染不替代游戏内验证。
