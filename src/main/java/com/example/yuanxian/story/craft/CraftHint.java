package com.example.yuanxian.story.craft;

import net.minecraft.core.BlockPos;

/** The server selects the next real action; an optional position marks a nearby loaded workstation. */
public record CraftHint(Step step, BlockPos target) {
    public static final CraftHint NONE = new CraftHint(Step.NONE, null);

    public enum Step {
        NONE("", ""),
        AWAKEN("在修炼页觉醒灵根，确认天命", "spirit_testing_stele"),
        CONFIRM_FATE("在先天页确认天命", "spirit_testing_stele"),
        FORMULA("在工作台合成回灵丹方", "formula_huiling"),
        LEARN("拿着回灵丹方，对空右键研读", "formula_huiling"),
        FURNACE("右键打开青铜丹炉", "alchemy_furnace"),
        TAKE_PILL("回丹炉取回灵丹", "pill_huiling"),
        PAPER("在工作台合成素符纸", "talisman_paper"),
        INK("在工作台合成朱砂灵墨", "spiritual_ink"),
        DESK("右键打开朱纹制符案", "talisman_desk"),
        RESUME("回到制符案继续画", "talisman_desk"),
        TAKE_SHEET("回制符案取镇步符", "talisman_snare"),
        DING("右键打开炼器鼎，选精铁镐", "forging_table"),
        TAKE_BLANK("空手潜行右键炼器鼎，取出镐坯", "forging_table"),
        KILN("拿着镐坯潜行右键加热窑", "heating_kiln"),
        FUEL("右键打开加热窑，放入煤炭", "minecraft:coal"),
        HEATING("等镐坯烧热", "heating_kiln"),
        TRANSFER("持锤潜行右键锻器台，接过热坯", "forging_hammer"),
        MOVE_BACK("持锤潜行右键锻器台，放回镐坯", "forging_hammer"),
        LIFT("空手潜行右键取出镐坯", "heating_kiln"),
        PLACE("拿着镐坯潜行右键锻器台", "forging_anvil"),
        STRIKE("持锤潜行右键敲打镐坯", "forging_hammer"),
        REHEAT("镐坯冷了，持锤潜行右键加热窑", "forging_hammer"),
        REMOVE("空手潜行右键取下镐坯", "forging_anvil"),
        TROUGH("把淬火水槽紧挨着锻器台放", "quenching_trough"),
        FILL("拿水桶右键淬火水槽", "minecraft:water_bucket"),
        WORKSHOP("右键打开锻器台", "forging_anvil"),
        TEMPER("持锤潜行右键加热窑，给镐坯回火", "heating_kiln"),
        TEMPERING("等镐坯回火", "heating_kiln"),
        HANDLE("在工作台合成普通木柄", "wood_handle"),
        ASSEMBLE("右键打开组装台", "assembly_table"),
        TAKE_PICKAXE("取走精铁镐", "forged_pickaxe");

        public final String text;
        public final String icon;
        Step(String text, String icon) {
            this.text = text;
            this.icon = icon.isEmpty() || icon.contains(":") ? icon : "yuanxian:" + icon;
        }

        public boolean crafting() {
            return this == FORMULA || this == PAPER || this == INK || this == HANDLE;
        }

        public boolean needsStele() { return this == AWAKEN || this == CONFIRM_FATE; }
    }
}
