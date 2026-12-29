# 御剑飞行

飞剑分四档，由 `SwordTier` 枚举，共用一个御剑实体。服务器同步档次供客户端选择对应的三维模型。0.96.0 的固定源 Colab 编译、定向测试与真实键鼠范围见[交付记录](../testing/2026-10-27-cultivation-demos.md)，四档、祭炼和半空唤剑是 0.256.0 加的，尚未实机检查。

| 档 | 物品 ID | 状态里的 `tier` | 境界 | 新增本事 |
|---|---|---|---|---|
| 玄铁 | `yuanxian:rideable_flying_sword` | `xuantie` | 筑基 | 灵力见底时减耗缓降，落地给护盾 |
| 青霄 | `yuanxian:azure_cloud_flying_sword` | `qingxiao` | 金丹 | 水面起落，巡航积浮光 |
| 星河 | `yuanxian:xinghe_flying_sword` | `xinghe` | 元婴 | 半空唤剑，收剑转入御空 |
| 太虚 | `yuanxian:taixu_flying_sword` | `taixu` | 化神 | 御空余量耗尽时自己飞来 |

后一档含前面各档的本事。

## 玩家入口

玄铁飞剑经炼器获得。药铺商人出售器谱，研读后可在普通鼎选择自动制作或用玄铁锭起坯。手工路线使用窑、锻器台及淬火水槽处理剑坯，最后在组装台装普通木柄。成器沿用炼器成败与品质判定。操作和耗材见[游戏内御剑指南](../../guidebook/getting_started/flying_swords.md)。

后面三档在多方块炼器鼎的「装备改造」里炼成：放入前一把，付 4 枚同境金属锭。青霄用任意金丹套装锭，星河用凝星夜河锭，太虚用无相凝虚锭。所需炉档取同境金属锭配方的炉档，境界取这把剑自己的境界。升档只换物品类型，品质、附魔和祭炼随组件保留。

祭炼也在「装备改造」里做，普通鼎就行。三条线各最多 5 格，四档的总格数为 2、4、6、8，品质每高一品加 1。每格收 1 颗同境妖丹、3 份该线特产和灵石；剑鳞可用 1 份回潮鳞或石莲甲片代替特产。祭炼材料的标签由 `tools/gen_body_refining.py` 生成。

洗炼在魔域地火玄鼎，收 24 枚下品灵石，退回全部格数，不退材料。

管理员准备：

```mcfunction
/give @s yuanxian:rideable_flying_sword
/give @s yuanxian:azure_cloud_flying_sword
/give @s yuanxian:xinghe_flying_sword
/give @s yuanxian:taixu_flying_sword
/yuanxian cultivation qi fill @s
/yuanxian flying_sword status
/yuanxian flying_sword status <玩家名>
```

生存模式要达到这把剑的境界，头顶及周围空间充足时手持右键唤剑。玄铁要站在干燥地面，青霄可以浮在水面，星河和太虚可以在半空。创造模式跳过修为和灵力门槛，仍拒绝渡劫、已有骑乘、潜在水下等状态。境界门槛由 registry 定义的排序比较，不推算 ID 前缀。管理员境界准备复用现有 cultivation 命令，本模块不添加跳级或自动飞行命令。

WASD 平移，Space 升、Shift 降，疾跑键催剑。起飞短暂托升；无输入减速悬停。收剑先切空手并确保副手也为空，再右键；也可用另一把飞剑右键请求收剑。高空收剑强制缓降，触地才移除；星河和太虚的骑手会凌虚步或御空诀时，收剑直接转入御空。手持丹药等物品的右键仍走原用途，不被空手召回键拦截。

剑身在[道路](intercity-roads.md#道路加速)正上方 16 格内时，`RoadTravel` 让飞剑和骑手同时获得道路加速。`FlyingSwordFlight.step` 只在巡航与催剑时按每级 20% 放大水平目标速度。默认速度 II 是 1.4 倍，受 `speedCap` 限制，最高每秒 36 格。飞剑独立记录到期时间；药水、升降、起降、失灵下坠和耗灵单价均不参与倍率。沿用原有扫掠碰撞和未加载区块保护。

物品起飞后从背包移入玩家持久 escrow，落地或生命周期清理后返回原完整物品；背包满则落物。飞行载具不保存、不出第二把物品。创造模式也暂存其源物品。来源物品飞行期间不能被丢弃、转让或重复唤出。

## 数据与权威

飞剑自身的参数来源：`data/yuanxian/flying_sword/rules.json`。每次唤剑读取并冻结一份，因此资源重载从下一次飞行生效。`swords` 逐档写境界、速度、响应、起飞与每秒花费、低灵阈值、祭炼格数和升档用料，`refining` 写每格增幅，其余是四档共用的阻尼、限速、计费间隔与应急操控时限；巡航花费可以是小数，不足一点的先记账；不在此文复制数值作为第二配置。

七位 C2S 仅表示前后左右升降与催剑，最高位仍非法；另有空召回意图。服务器由发送者当前 vehicle 推导实体，网络入口和实体均复查 owner、passenger、存活与维度，不接受客户端坐标或速度。输入过期中立，斜向归一化。载具碰撞体覆盖剑面至玩家头部，`Entity.move` 处理地面、墙面与头顶；未知区块和世界边界前禁止继续进入并转缓降，不主动加载飞行前方区块。接触岩浆转缓降；水只让玄铁缓降，青霄起泡进水里会上浮，贴着水面不再下沉。

起飞收费，悬停/巡航持续预付计费；进入催剑立刻付较高费用，之后按间隔收费。反复切换催剑不会延长免费时间。低灵禁催剑并提示；归零或无法支付下期费用即不可逆地进入应急缓降，只保留短时、低速水平修正，之后零水平速度，不能悬停、爬升或远距滑翔。应急阶段吃丹药仍按原规则回灵，但本次飞行继续落地后才能再次起飞。自然回灵在骑剑期间暂停，丹药恢复接口不改。

飞行阶段：`TAKEOFF / HOVER / CRUISE / BOOST / LANDING / EMPTY_DESCENT`。仅乘骑与乘骑触地重置坠落距离，离开载具后的普通跌落继续原版伤害规则，不给永久免摔属性。

## 死亡、离线与恢复

死亡在掉落结算前取回 escrow，按原版 keepInventory/掉落规则处理；离线、跨维度与实体移除走同一个幂等归还入口。回执在授予背包/掉落前先移除，重复死亡/退出/登录/实体删除回调不重复归还。旧实体只有仍持有当前 UUID 绑定时才有权归还，不能清理新实体的物品。

起飞时另存同维度待落地标记。高空断线或服务器重启后，登录先归还残留 escrow，再消耗标记，恢复只向下、不允许水平操控的应急载具；落地清标记。再次断线只会继续恢复这种缓降，不能通过重登恢复巡航。死亡及跨维度清标记，普通落地后不会残留免摔。

若离线时地形改变导致应急载具碰撞体无空间，则只在已加载同一柱寻找可站立地面；找不到才给一次有时限的缓降药效。该兜底不加载远处区块、不保存无敌开关，也不保证虚空或任意恶意改造环境存活。交付检查覆盖空中停服重启后缓降、原剑仅归还一次及无落地伤害；死亡掉落和地形改变兜底仍为 `not_verified`。

## 诊断格式

permission 2，只读，可指定目标玩家，服务器输出固定前缀后接单行 JSON：

```text
FLYING_SWORD_STATUS {"owner":"玩家UUID","active":true,"phase":"CRUISE","tier":"qingxiao","qi":120,"position":[1.0,80.0,2.0],"velocity":[0.0,0.0,0.52],"landing":false,"escrow":true}
```

`owner` 为目标 UUID；`active` 表示目标正在骑飞剑；`phase` 无载具为 `NONE`；`tier` 为 `xuantie / qingxiao / xinghe / taixu / NONE`；`qi` 为当前服务器灵力整数；`position` 为有载具时载具的位置，否则玩家位置；`velocity` 同样取对应实体的服务器速度，单位格/tick；`landing` 包括已请求缓降和耗尽缓降；`escrow` 为尚有源物品回执。此命令只读，不可作为玩家输入证据。

## 模型、预览与最小检查

专属生成器：`tools/gen_flying_swords.py`，拥有四把剑的 OBJ 模型、共用色板、手持与飞行姿态和物品图标；旧占位 PNG 保留作旧版参考。四把剑的剪影各不相同：玄铁宽厚朴素，青霄有薄玉承足小翼和细金纹，星河双刃夹剑心、挂七颗星，太虚由分离的刃片环着剑心。样子以[预览页](previews/body-tempering-flying-swords-20261230.html)为准。表现参数仅由 `tools/flying_sword/visuals.json` 维护，经同一生成器打包，客户端读取 bundled 配置；这些表现参数不改变服务器飞行规则。站姿通过载具 `shouldRiderSit=false` 与独立足底定位，不改 PAL 持剑动作；只施加小幅前倾/转弯倾斜、短云尾、低音量风声与缓变小幅 FOV。

```bash
python3 tools/gen_flying_swords.py --check
python3 tools/validate_rideable_flying_sword.py
python3 tools/validate_mod_items.py
python3 -m unittest tools.tests.test_flying_sword_assets
# 预览依赖 numpy、Pillow；用已有 combat_preview 光栅器，输出 ignored reports
python3 tools/gen_flying_swords.py --check --preview reports/flying-sword-demo
# 仅父代理在指定 Colab 执行，合并渡劫接口后：
./gradlew test --tests '*FlyingSwordFlightTest' --tests '*FlyingSwordInputPayloadTest'
./gradlew build
```

离线预览：`reports/flying-sword-demo/comparison.png` 与 `review.md`，不可提交 reports。Java 源码测试覆盖合法按键、未知位、斜向限速、低灵禁催剑、耗尽降落、短时水平操控、花费分类、输入过期、召回、起飞禁止、owner/passenger/维度/死亡权威、一次归还回执与应急恢复无水平速度。测试源码不等于实际死亡掉落/存档往返证据。

本次真实映射键鼠覆盖青霄唤出、上升、鼠标转向与回转、巡航和催剑、墙面阻挡、耗灵、空手收剑、耗尽禁升与降落、原剑一次归还、空中服务器重启恢复。双客户端提供观察者画面与乘骑归属读回。两档完整动作矩阵、斜向限速实测、水/边界/头顶、输入超时、满背包、死亡掉落、跨维度、普通落地后再跌落等未在本轮实机穷举；玩家外观、手感、风声和真实电脑 FPS 均保持 `not_verified`。
