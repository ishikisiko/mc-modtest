# 筑基后取消自动回血与全境界恢复途径调整方案

2026-12-09 设计，0.196.2 实施。本文记录筑基进入辟谷后取消脱战自动缓回，以及打坐调息、睡床过夜、客栈疗养与丹药的规则、数值与实现入口。羊肉汤加成更新至 0.196.3，客栈州别报价更新至 0.196.4。

---

## 一、调整前的机制

1. **辟谷与饱食度回血**：
   - [KitchenFoodDataMixin.java](../../src/main/java/com/example/yuanxian/mixin/KitchenFoodDataMixin.java) 在玩家处于筑基及以上（`KitchenRuntime.fasting(server)`）时取消 `FoodData.tick`，锁定饱食度为 20 并清空饱和度与疲劳度。
   - [KitchenPlayerFoodMixin.java](../../src/main/java/com/example/yuanxian/mixin/KitchenPlayerFoodMixin.java) 在辟谷期拦截原版自然回血与和平模式回血。
2. **现行筑基后脱战缓回**：
   - [KitchenRuntime.java](../../src/main/java/com/example/yuanxian/kitchen/KitchenRuntime.java) 在玩家脱战满 12 秒（`combat_delay_ticks: 240`）、世界开启 `naturalRegeneration` 且处于辟谷状态时，每 20 tick 恢复 `0.333%` 最大生命（配置位于 [kitchen/rules.json](../../src/main/resources/data/yuanxian/kitchen/rules.json)，空血回满约 5 分钟）。
   - 灵膳「凝露羊肉汤」（`kitchen_dew_lamb`）为炼气期脱战自然回血及筑基后脱战缓回提供 `+20%` 速度加成。
3. **现行休息与客栈入口**：
   - 打坐（[MeditationManager.java](../../src/main/java/com/example/yuanxian/cultivation/meditation/MeditationManager.java)）目前只推进修为、研读、修习并加快灵力恢复，不恢复生命。
   - 睡床目前没有醒来回血挂钩。
   - 客栈疗养（[NpcCommerce.java](../../src/main/java/com/example/yuanxian/sim/runtime/commerce/NpcCommerce.java)、[commerce_rules.json](../../src/main/resources/data/yuanxian/world_sim/commerce_rules.json)）收费 5 下品灵石，单次恢复 `25%` 生命与 `25%` 灵力，冷却 2400 tick（2 分钟），仅白天营业。
4. **现行治疗丹药**：
   - [MedicineRuntime.java](../../src/main/java/com/example/yuanxian/alchemy/MedicineRuntime.java) 与 [alchemy/rules.json](../../src/main/resources/data/yuanxian/alchemy/rules.json) 中的养元丹和回春丹（`ningshen`）在战斗与非战斗状态下均可直接服用，冷却均为 600 tick（30 秒）。回春丹立即回复固定生命；养元丹持续 10 秒每秒回复一次，受到伤害会中断剩余回血。

---

## 二、调整后的整体规则

| 途径 | 适用境界 | 触发与限制条件 | 恢复效果 |
|---|---|---|---|
| 原版饱食度自然回血 | 凡人、炼气 | 炼气脱战时按最大生命折算，受「凝露羊肉汤」`+100%` 加成。筑基进入辟谷后完全停用 | 原版饱食度触发 |
| 筑基站立/赶路脱战缓回 | 取消 | 移除 [KitchenRuntime.java](../../src/main/java/com/example/yuanxian/kitchen/KitchenRuntime.java) 中辟谷期的自动脱战回血逻辑 | 无 |
| 打坐调息回血 | 全境界（已觉醒可打坐者） | 处于普通打坐吐纳（完成准备期，未处于研读、修习、升炼、突破或渡劫）；移动、挥手或受击按现有规则自动中止打坐；不依赖原版 `naturalRegeneration` 规则 | 每 20 tick 恢复 `1.5%` 最大生命（空血回满约 67 秒），食用「凝露羊肉汤」后提高至 `3%` |
| 睡床过夜回血 | 全境界 | 完整睡过一夜跳过黑夜，且事件触发时玩家处于床上睡眠状态；中途手动起床、受击打断或床被破坏不触发 | 恢复 `100%` 最大生命 |
| 客栈疗养 | 全境界 | 掌柜当值、空客床、安全脱战（`rest_safe_ticks: 100`）、未燃烧、存在可恢复资源、按客栈所在州付费及 2400 tick 冷却校验 | 一次恢复 `100%` 最大生命与 `100%` 灵力 |
| 治疗丹药 | 全境界 | 不要求脱战，战斗中可直接服用，继续遵守 600 tick 冷却 | 沿用现有回春丹瞬回与养元丹持续回血规则 |
| 符箓、功法、套装与天命治疗 | 各自原条件 | 保持现状，继续统一经 [HealingRuntime.java](../../src/main/java/com/example/yuanxian/combat/foundation/HealingRuntime.java) 结算 | 保持现状 |

---

## 三、各模块细则

### 3.1 取消辟谷自动缓回并改为全境界打坐调息回血

1. **普通打坐判定**：
   - [CultivationEvents.java](../../src/main/java/com/example/yuanxian/cultivation/CultivationEvents.java) 在处理当 tick 的打坐中断和试炼后调用回血入口。判定与 [SpiritualPowerRuntime.java](../../src/main/java/com/example/yuanxian/cultivation/qi/SpiritualPowerRuntime.java) 一致，普通打坐和灵石吐纳均须满足 `status.state().meditating() && status.study().isEmpty() && status.practice().isEmpty()`。
   - 准备期（`PREPARATION_TICKS`）、研读秘籍、修习/升炼招式、大境界试炼及冲关突破均不触发此回血。
2. **结算方式与数据来源**：
   - 复用 [kitchen/rules.json](../../src/main/resources/data/yuanxian/kitchen/rules.json) 中的 `recovery_interval_ticks`（保持 `20`）与 `recovery_fraction`（从 `0.0033333333333333335` 调整为 `0.015`，位于 [KitchenRules.java](../../src/main/java/com/example/yuanxian/kitchen/KitchenRules.java) 既有的 `[0.00001, 0.1]` 合法区间内）。
   - 服务端每次结算走 `HealingRuntime.heal(player, amount, MEDITATION_HEAL)`，使用独立来源 ID（例如 `yuanxian:kitchen/meditation_recovery`），确保受治疗上限、增疗/减疗修饰符和死亡保护统一约束。
   - 玩家存活、非旁观、生命未满且满足普通打坐条件时生效，不检查 `fasting(player)`，也不检查 `GameRules.RULE_NATURAL_REGENERATION`。
3. **灵膳「凝露羊肉汤」衔接**：
   - 炼气期脱战状态下的原版自然回血继续乘以 `1 + percent(server, "kitchen_dew_lamb") / 100.0F`。
   - 全境界打坐调息回血同样乘以 `1 + percent(player, "kitchen_dew_lamb") / 100.0F`。
   - 修改 [tools/kitchen/generate.py](../../tools/kitchen/generate.py) 中 `TOOLTIPS["dew_lamb"]` 文案（改为说明加成脱战自然回血与打坐调息回血速度），重新运行生成器刷新 `zh_cn.json` 与 `en_us.json`，并通过 `python3 tools/validate_language_assets.py` 校验。

### 3.2 全境界睡床过夜回血

1. **服务端事件选择**：
   - 监听 NeoForge `SleepFinishedTimeEvent`（在 `ServerLevel` 确认玩家睡满整夜并推进至天亮前触发一次）。
   - 该事件不会在玩家提前按 Esc 起床、受到攻击惊醒或床铺被拆时触发，能够直接防止反复点床刷血。
2. **结算范围与行为**：
   - 确认事件将推进日光时间，然后遍历当前维度玩家。对仍躺在有效床上、存活、非旁观且生命未满的玩家调用 `HealingRuntime.heal(player, player.getMaxHealth(), SLEEP_HEAL)`（来源 `yuanxian:kitchen/sleep_recovery`）。
   - 全境界（含凡人、炼气及筑基以上）统一生效。
   - 只恢复生命，不改动现有睡觉跳过黑夜与共享日历分离的规则。

### 3.3 全境界客栈疗养回满

1. **配置调整**：
   - 将 [commerce_rules.json](../../src/main/resources/data/yuanxian/world_sim/commerce_rules.json) 中的 `rest_health_fraction` 从 `0.25` 改为 `1.0`，`rest_qi_fraction` 从 `0.25` 改为 `1.0`。
   - [CommerceRules.java](../../src/main/java/com/example/yuanxian/sim/commerce/CommerceRules.java) 已将两项比例上限校验为 `[0, 1]`，直接支持 `1.0`。
2. **服务端恢复入口**：
   - [NpcCommerce.java](../../src/main/java/com/example/yuanxian/sim/runtime/commerce/NpcCommerce.java) 中的 `restore` 方法通过 `HealingRuntime.heal` 结算生命恢复（来源 `yuanxian:commerce/inn_rest`），并通过 `CultivationService.recoverSpiritualPower` 补满已有的灵力。睡床与疗养按最大生命提交治疗量，实际回血受治疗修饰和生命上限约束。
   - 营业、空客床、距离视线、近期未受击、未燃烧和 2400 tick 冷却校验沿用客栈规则（实现背景见 [KB58](../ai-kb/58_yunshan_living_city.md)）。
   - 东荒疗养只收配置基价 5 枚下品灵石。其余州的报价等于基价加上 `rest_price_quadratic × (档位序号 + 1)²`，默认公式为 `5 + 4(x + 1)²`。档位从东荒的 0 开始编号，同档同价。服务端报价同时用于界面显示、背包扣款和账本入账。

### 3.4 全境界丹药恢复边界

1. **无脱战限制**：
   - [MedicineRuntime.java](../../src/main/java/com/example/yuanxian/alchemy/MedicineRuntime.java) 保持战斗中与脱战状态下均可服用养元丹和回春丹。
2. **两项待确认的后续细项**：
   - **养元丹受击中断**：现行养元丹受伤后中断剩余 10 秒回血，天命「丹盾」说明（`fate.yuanxian.pill_aegis.description`）也写明保留此规则。实施时默认维持现状；若后续需要让养元丹在受击时继续生效，需同步修改 `MedicineRuntime.damaged`、丹药提示文案及「丹盾」描述。
   - **元婴与化神阶治疗丹药**：当前 [alchemy/rules.json](../../src/main/resources/data/yuanxian/alchemy/rules.json) 的养元丹与回春丹仅覆盖 1/2/3 阶（炼气/筑基/金丹），而 [progression.json](../../src/main/resources/data/yuanxian/stats/progression.json) 中元婴与化神阶段生命上限继续大幅增长。后续可在炼丹专项中补充 4/5 阶治疗丹药。

---

## 四、实施文件与检查项

### 4.1 改动文件

- `src/main/java/com/example/yuanxian/kitchen/KitchenRuntime.java`：移除辟谷脱战自动缓回；新增全境界普通打坐调息回血与 `SleepFinishedTimeEvent` 睡床过夜回满逻辑。
- `src/main/resources/data/yuanxian/kitchen/rules.json`：将 `recovery_fraction` 更新为打坐调息每秒回血比例（`0.015`）。
- `src/main/resources/data/yuanxian/world_sim/commerce_rules.json`：将 `rest_health_fraction` 与 `rest_qi_fraction` 调整为 `1.0`。
- `src/main/java/com/example/yuanxian/sim/runtime/commerce/NpcCommerce.java`：核对 `restore` 走统一治疗入口并保持全境界生效。
- `tools/kitchen/generate.py` 及生成的 `zh_cn.json` / `en_us.json`：更新「凝露羊肉汤」说明词条并重新生成。
- `guidebook/getting_started/kitchen.md`（以及客栈/修炼相关指南条目）：同步更新辟谷后取消自动回血、打坐/睡床/客栈恢复说明。

### 4.2 实施后的最小验证项

1. **资源与语言校验**：重新运行 `tools/kitchen/generate.py` 后执行 `python3 tools/validate_language_assets.py`，确认共享语言键无顺序漂移或格式差异。
2. **规则与商业单元测试**：运行 `CommerceRules` / `WorldSimCommerceTest` 及厨房规则加载测试，确认 `rest_health_fraction = 1.0`、`rest_qi_fraction = 1.0` 和 `recovery_fraction = 0.015` 解析通过。
3. **新增或补充行为校验**：
   - 筑基期脱战站立/行走不自动回血；
   - 凡人/炼气/筑基及以上在普通打坐时按比例回血，在研读、修习或受击中断时不触发调息回血，携带「凝露羊肉汤」效果时调息回血速度翻倍；
   - 完整睡过一夜后仅正在床上睡眠的玩家回满生命，中途提前起床不回血；
   - 客栈疗养一次回满生命与灵力并正常进入冷却。
