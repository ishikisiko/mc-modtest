package com.example.yuanxian.client.alchemy;
import com.example.yuanxian.alchemy.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.*;
import net.minecraft.resources.ResourceLocation;
public final class RecipeText {
    private RecipeText(){}
    public static Component name(AlchemyRules.Recipe r){
        Component item=BuiltInRegistries.ITEM.get(ResourceLocation.parse(r.output())).getDescription();
        return item.copy().append(" · 难度"+r.difficulty());
    }
    public static Component tooltip(AlchemyRules.Recipe r, boolean array){
        MutableComponent text=Component.empty();
        for(int i=0;i<r.ingredients().size();i++)text.append(BuiltInRegistries.ITEM.get(ResourceLocation.parse(r.ingredients().get(i))).getDescription()).append(" ×"+r.count(i)+"\n");
        text.append("炼丹资质 ≥ " + r.requiredAptitude() + " · 难度 " + r.difficulty());
        text.append("\n每炉 " + r.fuelCount() + " 灵石 · " + r.durationTicks() / 20.0 + " 秒");
        if (r.qualityCap() < 4) text.append("\n品质上限：").append(PillQuality.name(r.qualityCap()));
        if (array || !r.allowsSingle()) text.append("\n最低炉阵：" + r.minimumArray().label());
        else text.append("\n点击从背包补齐一炉材料与灵石");
        return text;
    }
}
