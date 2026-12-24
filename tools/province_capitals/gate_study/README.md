# 工作台七座州城预览与三处城门改稿

[工作台城镇预览](https://assets.ishiki333hhh.win/drop-workbench/#towns)默认展示配置中发行包的正式城镇，范围取自[七城改造目录](../../../blueprints/province_capitals/renovation/cities.json)。中州暂不接入。每城都能查看整城、地标、街市、陆门、[城墙](https://assets.ishiki333hhh.win/drop-workbench/#towns?region=beiyuan&site=wall)和城主府。七城九处陆门使用各自的机关坐标，可开合门扇；东海和南疆的三座水门可查看船道。门扇动画和光照用于外形评审。

```sh
python3 tools/province_capitals/gate_study/build.py <两城改造前的正式设施导出目录> <发行 JAR 或整包目录> <原版1.21.1客户端.jar> <网页输出目录>
```

正式画面由[发行包导出器](../web_review/README.md)读取高度场、结构切片、地标雕面和街坊模型。工作台按切片中的方块状态画出所有非整块方块的真实模型，包括街坊和府邸的逐格雕件、门窗、灯串、栏杆、台阶、柜台和花草。同一模型只写一份，网页按格摆放，并省去被邻格挡住的面。整城和近景共用 64×64 方块贴图与街坊页表，保留城门的匾额、挑灯和斜面。内嵌的 `whole.html` 按当前城市加载，切换地点时复用场景。工作台网址可定位到[南疆护城灵木](https://assets.ishiki333hhh.win/drop-workbench/#towns?region=nanjiang&site=landmark)等具体地点。

“城门近景”提供[九处陆门](https://assets.ishiki333hhh.win/previews/towns/index.html)的正式切片，跟随工作台选中的城门和版本。选择“贴近看石面”等视角后，可直接切换城门比较各州用材。设施导出目录包含东荒与灵岳改造前的 city.json、高度场和结构切片。生成器在临时目录重建两城，`architecture.py` 替换东荒南北关、灵岳南关的门楼。整城和近景都可以在同一机位切换到这三处改稿。

## 工作台自动发布

发布主机的 `yuanxian-town-preview.timer` 每两分钟检查本机 main、设施模板、发行包和原版资源。输入有变化时，工具取出对应提交，一次发布七城正式预览、两城改稿、门楼近景和材质。工作台一直使用[整城入口](https://assets.ishiki333hhh.win/previews/towns/whole.html)。每一版网页从自己的版本目录载入数据。生成失败时，入口继续提供上一版。输入有改动后立即重试，同一份输入每小时重试一次。生成器读取新的配置或蓝图时，把文件加进 `publish.py` 的 `CITY_INPUTS`，发布只打包清单里的文件。

主机配置文件 `~/.config/yuanxian-town-preview.json` 保存四个绝对路径。`donors` 指向改造前的两城正式设施目录，`jar` 指向正式画面使用的源仙发行包，可以是单个 JAR，也可以是带 `mods`、`config` 的整包目录。发布主机填 `reports/yx-push/current/bundle`，每次推送新版后城镇预览随之更新。`vanilla` 指向原版客户端包，`public` 指向静态站的 `www/previews`。更换上游设施或发行包后，定时器也会重新生成。运行需要 Python 3.11 或以上、NumPy、Pillow 和 Git。服务文件中的工作目录与 Python 路径使用当前发布主机的位置。

将同目录的 service 和 timer 安装到 `~/.config/systemd/user/` 后运行 `systemctl --user daemon-reload`、`systemctl --user enable --now yuanxian-town-preview.timer`。用 `journalctl --user -u yuanxian-town-preview.service` 查看运行记录。`/previews/towns/release.json` 记录本次发布使用的提交、输入摘要、发行包名称和 SHA-256，以及实际导出的州域。

## 城关材质

东荒南门以重檐正楼统领低翼墙，北门由崖侧露台、横向闸楼和城内石梯守住山口。灵岳用两道折墙围出门院，沿路望向院底山门。门址、门扇行程和通行尺度来自两城的机关配置。城门使用的原版半砖、楼梯、窗扇和吊灯先写入城镇 NBT，导出器再按切片中的状态，从对应版本客户端读取方块模型、朝向和纹理。城门近景与整城均从这一批切片取景。

材质母图在 `art/gate-surfaces.png`。自动发布将其制成 64×64 的暖砂岩、青灰层岩、栗木与筒瓦，石基及两州的瓦色从对应母材派生。整城、门前近景和资源包使用同组像素。墙石的三种切面共享层高，网页按整城局部坐标选取，整城和裁切近景能对上。资源包由 Minecraft 按放置位置选择切面。

[城关材质包](https://assets.ishiki333hhh.win/previews/towns/gate-surfaces.zip)面向装有源仙的 Minecraft 1.21.1。启用后，共用这八种方块的城墙和府邸也会显示新材质。资源包只携带外观资源，城门布局仍以当前网页改稿供评审。
