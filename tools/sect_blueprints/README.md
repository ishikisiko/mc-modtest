# 宗门蓝图与景观

`blueprints/sects/catalog.json` 管理六类、三级共十八套正式布局。目录为世界规划提供等级、地块尺寸、山门和外部支路出口。每套形制在 `blueprints/sects/forms/<id>/form.json` 声明原预览身份、材质、操作站位及压缩输入的摘要。

`terrain.bin.gz` 逐列记录高度、施工权重、地表索引和建筑保护位。`form.bin.gz` 依次记录局部 x、z、起始高度、跨度和材质索引，五项均为小端无符号 16 位整数。大体积山石由高度场施工，压缩分段记录局部挖填、水体和建筑。树木由生物群系生成。

`grounding.py` 把已确认的形制接到外部地面，参数在 `blueprints/sects/grounding.json`。它从 `base_revision` 记录的提交读取原始形制，结果写回 `blueprints/sects/forms/`，重跑得到相同文件，需要 NumPy。各项参数的含义：

- `level` 是地块外的地面高度（局部坐标）。山门比它高的六套布局用 `route` 列出石阶的折向和格数，用 `pad` 给石阶加长地块。其余布局的山门与外面齐平。
- 原始形制外圈的收边坡全部丢弃，改由外部地面平滑接入。建筑脚下、保留的水面和作者的山形不动，离边缘越近越跟随外部地面。
- 山体降低后留下的悬空碎块和单薄石片会自动清除，生成时打印的 `cleared` 是清理的列数。原作本来就有的孤石和石柱保留，嵌在崖里的栈道和房舍顶上至少留四格。
- `form.json` 的 `approach` 逐格记录山门到地块边的引道。导出器核对三格宽的踏面、净空和台阶朝向，外路连接口须与引道末端一致。
- `apron` 是地块外继续放坡的宽度，由世界规划按当地自然地面计算，不能超出地块的预留范围。`dry_gate_margin` 是山门外地面高出海平面的最小值，空地才不会积水。

经架和琳琅柜的位置分别由各套 `form.json` 的 `shelves`、`linlang` 指定，含建筑名、房间边界、朝向和操作位。没有独立阁楼的布局使用读经楼、客堂或殿内相应区域。`interiors.py` 在导出时移除原始体素中的山门占位，检查室内地板、屋盖与操作净空，再将设施写入施工列。独立的低灯下加木座，悬灯接链至上方梁板，嵌入柱墙的灯保留。

`form.json` 的 `arena` 记录比试院、山门至院门的路线和升降台两端坐标。导出器回读高度场与分段，核对出入口、楼梯朝向、三格宽的接院踏面、井道净空和原有设施。比试院的瓦面、石栏和木席使用 `court_components.json.gz` 中的逐格雕构，同一组盒体生成模型和碰撞。

作者索引在导出时按用途重新分组，方块名与模型、碰撞使用同一张映射表。两套照月形制的整格漆木使用各自原来的漆色。宫灯用独立铜框，灯纸面按 `lighting.json` 发光，其余锭块嵌件保持原样。运行 `python3 -m tools.sect_blueprints.court_materials` 生成贴图，`python3 tools/sect_blueprints/runtime.py --language` 同步中文名。

## 宗门内饰

`blueprints/sects/furnishings/` 保存已确认的家具和摆位。每种家具在 `pieces/` 下有一份定义，按 `families` 选择形制。一格分为 32 份，木作盒体写作 `[x0,y0,z0,x1,y1,z1,材质,颜色]`。颜色引用 `palettes.json` 中的形制配色，或直接写 `#RRGGBB`。同一位置后画的细部覆盖底色。

`layouts/<布局>.json` 按房间记录入口与家具。`pieces` 中的 `[款式,x,y,z,转数,倍率]` 以旋转后所占格子的最小坐标定位，横向居中，底部贴地。正面初始朝 +Z，每转一次把 (x,z) 变为 (z,-x)。`runners` 记录起格的脚部坐标、宽、长、转数和纹样，沿旋转后的局部坐标铺设。织毯只替换指定整格地板的上表面，保留底面、侧面、原地坪高度和通路。藏经阁的 `deck` 同样从脚部坐标起算，板面用上半砖，两侧低栏取自 `landing_rail.json`。

`interiors.py` 先装原有设施和灯具，再合入陈设。家具使用宗门雕构方块的形状状态，随施工列落地，不另设物品或交易入口。`furniture_mesh.py` 先从整件提取可见面，再按方块切开。服务端使用同源碰撞盒和光照，客户端按区块展开每格的切面。调整家具后运行下方导出和路线命令；只有构件组名称变化时才加 `--language`。

`lighting.py` 将连排的宫灯隔开，在室内地板上方查找有吊点的空段。单独计算经架和琳琅柜房间，避免把外廊的光算进室内。水下礼殿的穹顶过高，改用与地板齐平的嵌灯。井道、门和设施站位保持净空。

云阙分宗有 2×2 升降台，云阙主宗有 3×3 升降台。右键操纵座可呼叫平台，登台后再次右键开动。移动的台面承托脚下与它接触的生物，玩家可以在上面走动或跳离。空手右键台面坐下，按潜行键可以随时起身。护门在停靠端开启。平台和目标停靠端随区块存档，井道受阻时会在碰到障碍前停住。

`routines.py` 按成品方块从山门寻路，输出弟子走动的去处、逐格路线和山门以内的范围，写入 `src/main/resources/data/yuanxian/sect_routes/`。改了布局、室内设施或站位后要重新运行，`--check` 核对现有文件是否仍与布局一致。

```bash
PYTHONPATH=tools python3 -m sect_blueprints.grounding
python3 tools/sect_blueprints/runtime.py
python3 -m tools.sect_blueprints.routines
PYTHONPATH=tools python3 -m unittest sect_blueprints.test_generate sect_blueprints.test_runtime
python3 tools/validate_sect_generation.py
```

局部地貌在生物群系装饰前施工，桥、廊、玻璃、照明和设施在当前区块装饰阶段放置。生成器保护建筑列，外侧自然坡面按施工权重接入地形。对于照月湖心主宗，玻璃斜廊和大殿以同一形制保存，水线以上和以下的构件使用同一局部高度零点。

`import_forms.py` 将已确认的体素研究导入作者输入，需要 NumPy、体素网格及路线记录。既有参数式蓝图工具仍可用于单独设计与测试，当前世界预设按正式目录导出。
