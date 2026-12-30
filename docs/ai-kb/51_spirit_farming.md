# Spirit farming (0.53.0)

## 异界药材

赤炉藤及熔灰土会在绯红菌林的新区块生成，星露草及星砂土会在末地外岛的高地和内陆新区块生成。成熟野生植株长在各自的专土上。用对应药材可在任意维度的专土上复种。专土不干涸，异界药材在黑暗里也可以生长。成熟植株按原有灵植标准收获 2～4 份。

0.258.0 起，赤炉藤和星露草只能在各自专土上自然生长，原版骨粉无效。丹方用途见[丹炉与丹药](../../guidebook/getting_started/alchemy.md)。异界药材纳入材料储物袋分类，土壤制作说明见[游戏指南](../../guidebook/getting_started/spirit_farming.md#异界药材)。正式模型、贴图、掉落、工作台配方、自然生成和标签均由 `tools/gen_spirit_crops.py` 从 `art/spirit-crops/otherworld/` 发布。

## 六味基础灵植

0.76.0 新增独立[凝元果树与完整木材家族](../features/ningyuan-tree.md)。灵土现在也接受凝元树苗；六味药材仍按下述三阶段规则工作。果树资源归 `tools/gen_ningyuan_tree.py`，不归原灵植生成器。

`yuanxian:spirit_soil` is directly plantable, permanently fertile soil. It has no
moisture property, drying random tick, water search or farmland trampling path.
`SpiritSoilBlock.canSustainPlant` accepts `SpiritCropBlock` and, since 0.76.0, `NingyuanSaplingBlock` above it;
spirit crops independently require spirit soil, excluding vanilla farmland.

The six existing herbs are now `ItemNameBlockItem`s pointing at `<herb>_crop`:
spirit_leaf, dew_blossom, sunroot, blood_berry, cloud_fungus and calm_lotus.
Their item IDs, alchemy recipes and icons are unchanged. No seed item exists.
Normal immature harvest returns one herb; maturity yields 2–4 of that same herb.
Loot tables own yield. Explosion decay remains vanilla. Soil itself drops soil.

Every crop has exactly `age=0,1,2`: seedling, growing, mature. Growth uses
CropBlock's server random ticks, loaded-area check, light threshold, spacing,
fertile-soil multiplier and NeoForge crop growth events. Age persists in normal blockstate/chunk saves; unloaded areas do not grow.
Spirit lotus uses the same soil and needs no standing water.

`tools/gen_spirit_crops.py` owns 18 distinct 3D stage models, six plant atlases,
soil textures/models, blockstates, loot, recipe, plant block names and tag entries.
Each plant is modeled from stems, layered leaves and its own flower/root/berry/
mushroom/lotus geometry. `tools/gen_alchemy_assets.py` still owns existing herb
inventory icons and alchemy language hints. Do not edit generated files.

六味基础药材每次使用骨粉有 25% 概率长一阶，概率由 `orchard/rules.json` 中的 `basic_herb_bonemeal_success` 控制。凝元果枝不接受骨粉。

泥土加一枚下品灵石仍可制作一份灵土。六味初始药材通过药铺购买或探索取得，
原版植物加灵石的六份药材配方已删除。商店每七个游戏日补货，种植仍使用同一种
药材播种、收获。没有新增通用野生药草生成；省城药圃沿用实际蓝图中的植株。

Focused checks: generator `--check`, `tools.tests.test_gen_spirit_crops`, existing
item/alchemy validators, then Modal `--preset crops-build` (SpiritCropsTest + jar).
Actual-model preview: `--preview` under `.venv-preview`, output
`out/preview/spirit_crops/index.html`. Developer previews do not establish owner
appearance, growth pacing or multiplayer acceptance.

See [asset contracts](../contracts/assets.md), [cultivation contracts](../contracts/cultivation.md),
[alchemy](49_alchemy.md), [workflow](../WORKFLOW.md).

0.53.0 focused build/deployment: [verification record](../testing/2026-10-16-spirit-farming.md).

Spirit Soil item presentation uses the Minecraft 1.21.1 block defaults: GUI
rotation 30/225/0 with 0.625 scale, dropped-item scale 0.25 and normal hand/frame
transforms. Placed block geometry remains 16×16×16.
