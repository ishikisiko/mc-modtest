# 淬体

玩家说明见[游戏内指南](../../guidebook/getting_started/body_tempering.md)，玩法与外观以[预览页](previews/body-tempering-flying-swords-20261230.html)为准。0.256.0 加入，尚未实机检查。

## 归属

| 内容 | 唯一入口 |
|---|---|
| 每境层数、时长、药材份数、灵石、生命、四处加成上限、首领材料 | `data/yuanxian/body_tempering/rules.json`，由 `tempering/TemperingRules` 读取 |
| 层数存档与加成换算 | `tempering/BodyTempering`，附件 `CultivationAttachments.BODY_TEMPERING`，死亡保留 |
| 浴桶方块、药浴进程、座位、界面 | `tempering/Tub*`、`client/tempering/TubScreen` |
| 材料标签、浴桶模型与贴图、配方、掉落、中文文字 | `tools/gen_body_refining.py` |

标签 `beast_cores/<境界>`、`beast_hides|beast_bones/<境界>[_fine]`、`body_tempering/<部位>` 供药浴使用，`sword_refining/<方向>` 供[飞剑祭炼](flying-sword-demo.md)使用。新的州域特产要在生成脚本里归到一处，否则泡不了。

## 加成的接入点

- 皮：五行抗性，与生命上限一起由 `StatsRuntime.applyTempering` 换成属性修饰。
- 骨：玩家韧性上限，`CombatReactionService`。
- 筋：闪身冷却在 `CombatDodgeService`；空中余量是 `AirMovementRules.Skill` 的 `body` 项。
- 脏：丹药在 `MedicineRuntime`，灵膳在 `KitchenFoodItem` 和 `MarketFoodItem`。

淬体不加攻击。四处的上限都按总层数 15 换算，生命按四处都练满的大境界累加。

## 药浴进程

服务器上的 `TubBlockEntity` 记录入浴的玩家、部位和已收材料。坐满时长结算一层并用掉这桶水；提前起身时材料和灵石退回，水不变；离线期间材料押在桶里，回来后退还；浴桶被拆就掉在原地。界面只提交部位和开始请求，能否入浴由服务器复查。

## 检查

```bash
python3 tools/gen_body_refining.py --check
python3 tools/gen_body_refining.py --check --preview reports/bath-tub.png
```

管理员可以直接改层数：`/yuanxian cultivation body <玩家> <skin|bone|sinew|organ> <0-15>`，也可写作 `cuiti`。
