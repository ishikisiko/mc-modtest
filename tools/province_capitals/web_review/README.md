# 从发行包预览州城

在仓库根目录运行以下命令。最后两个参数选择州域，输出目录可放到现有静态资源服务。

```bash
python3 tools/province_capitals/web_review/export.py yuanxian-0.196.0.jar minecraft_1.21.1_client.jar /tmp/capital-review donghuang lingyue
```

导出器按 V11 冻结清单核对城镇、地形和每个 NBT 切片的摘要，重建游戏基础地层，再逐格覆盖切片。浏览器绘制外露的体素表面，每种方块选取一种贴图，无法解析时用地图配色。台阶、栏杆等按占格显示。活动门扇、实体、粒子与城界外的种子地形需要游戏运行时渲染。重新生成城镇后，用新 JAR 重跑即可。
