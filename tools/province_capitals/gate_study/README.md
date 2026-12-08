# 三处城门外形试放

`architecture.py` 以整格搭建门台、木构和瓦顶。运行时只选取东荒南北关、灵岳南关的三组门址。网页可在同一视角对照 0.196.1 的门体和改稿，还可开关两扇门，从城里检查石槽位置。网页的门扇和光照用于外形评审。

```sh
python3 tools/province_capitals/gate_study/build.py <两城改造前的正式设施导出目录> <源仙0.196.1.jar> <原版1.21.1客户端.jar> <网页输出目录>
```

设施导出目录是城镇改造生成器使用的上游输入，包含东荒与灵岳的 city.json、高度场和结构切片。工具在临时目录调用现有城镇生成器，检查城墙闭合、街路和运行时设施，并分别导出发行包和改稿的地形、设施与机关位置。工作台内嵌的 `whole.html` 展示两城完整的高度场和结构切片，门扇使用城内机关坐标。选择南门、北门或街市可在同一个场景内移动镜头，切换游戏现版可保留机位。另有 `index.html` 截取门楼周边供近看。工具写出本次改稿的门楼构件清单和所用 JAR 的 SHA-256。

## 工作台自动发布

发布主机的 `yuanxian-town-preview.timer` 每两分钟检查本机 main、设施模板、对照用发行包和原版资源。输入有变化时，工具取出对应提交，按同一套城镇规则生成两座城，一次发布整城、门楼近景和材质。工作台一直使用 [整城入口](https://assets.ishiki333hhh.win/previews/towns/whole.html)。每一版网页从自己的版本目录载入数据。生成失败时，入口继续提供上一版，定时器在下一轮重试。

主机配置文件 `~/.config/yuanxian-town-preview.json` 保存四个绝对路径。`donors` 指向改造前的两城正式设施目录，`jar` 指向对照用源仙包，`vanilla` 指向原版客户端包，`public` 指向静态站的 `www/previews`。更换上游设施或对照包后，定时器也会重新生成。运行需要 Python 3.11 或以上、NumPy、Pillow 和 Git。服务文件中的工作目录与 Python 路径使用当前发布主机的位置。

将同目录的 service 和 timer 安装到 `~/.config/systemd/user/` 后运行 `systemctl --user daemon-reload`、`systemctl --user enable --now yuanxian-town-preview.timer`。用 `journalctl --user -u yuanxian-town-preview.service` 查看运行记录。`/previews/towns/release.json` 记录当前发布使用的提交和输入摘要。

## 城关材质

东荒南门以重檐正楼统领低翼墙，北门由崖侧露台、横向闸楼和城内石梯守住山口。灵岳用两道折墙围出门院，沿路望向院底山门。门址、门扇行程和通行尺度来自两城的机关配置。城门使用的原版半砖、楼梯、窗扇和吊灯先写入城镇 NBT，导出器再按切片中的状态，从对应版本客户端读取方块模型、朝向和纹理。城门近景与整城均从这一批切片取景。

材质母图在 `art/gate-surfaces.png`。自动发布将其制成 64×64 的暖砂岩、青灰层岩、栗木与筒瓦，石基及两州的瓦色从对应母材派生。整城、门前近景和资源包使用同组像素。墙石的三种切面共享层高，网页按整城局部坐标选取，整城和裁切近景能对上。资源包由 Minecraft 按放置位置选择切面。

[城关材质包](https://assets.ishiki333hhh.win/previews/towns/gate-surfaces.zip)面向装有源仙的 Minecraft 1.21.1。启用后，共用这八种方块的城墙和府邸也会显示新材质。资源包只携带外观资源，城门布局仍以当前网页改稿供评审。
