# 从发行包预览州城

在仓库根目录运行以下命令，输出目录后列出需要查看的州域。工作台使用同一导出器，发布方式见[七座州城预览与城门改稿](../gate_study/README.md)。

```bash
python3 tools/province_capitals/web_review/export.py yuanxian-0.204.0.jar minecraft_1.21.1_client.jar /tmp/capital-review donghuang lingyue beiyuan donghai ximo nanjiang moyu
```

导出器按 V11 冻结清单核对城镇、地形、每个 NBT 切片和整城资源摘要，重建基础地层后逐格覆盖切片。地标按核心和构件页号核对占格，绘制完整成形后的雕面。街坊按页号和整城的区块内位置查找模型，保留柜台、陈列和跨格招牌的纹理。斜面沿用游戏的 1/192 格顶点、主法向投影和扇形拆面规则，裁切城门时仅平移绘制坐标。

普通方块每种选取一种贴图，无法解析时用地图配色，台阶、栏杆等按占格显示。独立导出页只含静态城体。工作台另提供陆门开合演示；实体、粒子和城界外的种子地形需进游戏查看。
