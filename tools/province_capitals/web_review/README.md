# 州城预览

## 在打包前检查单城改稿

七座改造城可直接用 [local.py](local.py) 调用正式施工、步行连通、成品收尾和城门采样。它读取当前工作区（含未提交修改），不执行 Gradle，也不启动游戏。下面三条命令按需要分开使用：

```bash
python3 tools/province_capitals/web_review/local.py donghuang --road 西岸工坊道 --check-only
python3 tools/province_capitals/web_review/local.py donghuang --road 西岸工坊道 --camera 50.5 25.5 324.5 59.5 13 339.5
python3 tools/province_capitals/web_review/local.py donghuang --verify-jar <本次安装包路径>
```

默认生成的预览已包含施工检查。打开 `reports/city-review/donghuang/index.html` 即可离线查看。道路视角覆盖起点、中段、终点；`--camera` 的六个数字依次为相机和目标的城内 XYZ 坐标。页面保留楼梯朝向、栏杆和街市模型。区块施工后补放的路灯、行走碰撞和玩家操作要在游戏中确认。

底图优先使用 `build/generated/capital_donors/resources` 下对应城，其次读取工作台配置 `~/.config/yuanxian-town-preview.json`。可用 `--donors` 指定改造前设施，预览所用的源仙材质包和原版客户端分别取配置的 `jar`、`vanilla`，也可用 `--jar`、`--vanilla` 指定。仅检查时无需这两个包。上游设施本身有改动时，先更新对应底图或用正式分城构建。

`--verify-jar` 只核对上次预览记录与已有成品，检查本城冻结身份、地形和切片字节、道路、入户巷道与官道入口。它不重新施工，也不把旧包里的材质当成本次贴图验收依据。

## 从发行包预览州城

在仓库根目录运行以下命令，输出目录后列出需要查看的州域。工作台使用同一导出器，发布方式见[七座州城预览与城门改稿](../gate_study/README.md)。

```bash
python3 tools/province_capitals/web_review/export.py reports/yx-push/current/bundle minecraft_1.21.1_client.jar /tmp/capital-review donghuang lingyue beiyuan donghai ximo nanjiang moyu
```

导出器按 V11 冻结清单核对城镇、地形、每个 NBT 切片和整城资源摘要，重建基础地层后逐格覆盖切片。地标按核心和构件页号核对占格，绘制完整成形后的雕面。街坊按页号和整城的区块内位置查找模型，保留柜台、陈列和跨格招牌的纹理。斜面沿用游戏的 1/192 格顶点、主法向投影和扇形拆面规则，裁切城门时仅平移绘制坐标。

整块方块每种选取一种贴图，无法解析时用地图配色。独立导出页把台阶、栏杆和雕件按占格显示，工作台和单城预览画出它们的真实模型。独立导出页只含静态城体。工作台另提供陆门开合演示；实体、粒子和城界外的种子地形需进游戏查看。
