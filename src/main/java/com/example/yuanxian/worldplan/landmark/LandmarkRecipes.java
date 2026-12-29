package com.example.yuanxian.worldplan.landmark;

import com.example.yuanxian.alchemy.AlchemyRules;
import com.example.yuanxian.alchemy.PillQuality;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.growth.TechniqueTrainingData;
import com.example.yuanxian.exploration.treasure.TechniqueFragmentItem;
import com.example.yuanxian.forging.ForgedEquipment;
import com.example.yuanxian.forging.FoundryEquipment;
import com.example.yuanxian.forging.SwordForge;
import com.example.yuanxian.item.ModDataComponents;
import com.example.yuanxian.item.ModItems;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** 预览和服务器结算共用纯配方计算。每个实体输入槽最多放一份，样卷不参与扣除。 */
public final class LandmarkRecipes {
    private static final LandmarkRules RULES = LandmarkRules.INSTANCE;
    private static final Set<ResourceLocation> PILLS = AlchemyRules.get().recipes().stream()
            .map(recipe -> ResourceLocation.parse(recipe.output())).collect(Collectors.toUnmodifiableSet());

    public record Quote(ItemStack result, int price, int duration, String problem) {
        public boolean valid() { return !result.isEmpty() && problem.isEmpty(); }
    }

    private LandmarkRecipes() {}

    static boolean accepts(LandmarkKind kind, int slot, ItemStack stack) {
        if (stack.isEmpty()) return false;
        return switch (kind) {
            case LINGYUE -> stack.is(ModItems.TECHNIQUE_FRAGMENT.get());
            case BEIYUAN -> slot == 2 ? stack.is(Items.COAL) || stack.is(Items.CHARCOAL) : WarmMealItem.meal(stack) != null;
            case NANJIANG -> PILLS.contains(BuiltInRegistries.ITEM.getKey(stack.getItem()));
            case MOYU -> FoundryEquipment.valid(stack) && stack.has(ModDataComponents.FORGE_MARK.get())
                    || !SwordForge.wash(stack).isEmpty();
            default -> false;
        };
    }

    private static Quote reject(String reason) {
        return new Quote(ItemStack.EMPTY,0,0,reason);
    }

    static Quote preview(LandmarkKind kind, RegistryAccess access, Container inputs, boolean fire) {
        for (int slot = 0; slot < inputs.getContainerSize(); slot++) {
            var item = inputs.getItem(slot);
            if (!item.isEmpty() && (item.getCount() != 1 || !accepts(kind,slot,item))) return reject("材料不符合要求。");
        }
        ItemStack a = inputs.getItem(0);
        if (kind == LandmarkKind.MOYU) {
            if (a.isEmpty()) return reject("放入炼过灵、带辅助火的装备，或祭炼过的飞剑。");
            var sword = SwordForge.wash(a);
            if (!sword.isEmpty()) return new Quote(sword,RULES.traitStones,0,"");
            var result = ForgedEquipment.wash(a,fire);
            if (result.isEmpty()) return reject(fire ? "这件装备没有辅助火。" : "这件装备没有炼灵专长。");
            if (result.getDamageValue() >= result.getMaxDamage()) return reject("耐久不足，请先修理装备。");
            return new Quote(result,fire ? RULES.fireStones : RULES.traitStones,0,"");
        }
        ItemStack b = inputs.getItem(1), c = inputs.getItem(2);
        return switch (kind) {
            case LINGYUE -> fragments(access,a,b,c);
            case BEIYUAN -> stew(a,b,c);
            case NANJIANG -> refine(a,b,c);
            default -> reject("此处不能加工物品。");
        };
    }

    private static Quote fragments(RegistryAccess access, ItemStack a, ItemStack b, ItemStack sample) {
        if (a.isEmpty() || b.isEmpty()) return reject("左托需要两张多余残卷。");
        if (sample.isEmpty()) return reject("右托放一张想凑齐的残卷。");
        var wanted = sample.get(ModDataComponents.TECHNIQUE.get());
        var target = wanted == null ? null : ModCultivationRegistries.technique(access,wanted).orElse(null);
        if (target == null || !TechniqueFragmentItem.eligible(wanted,target)) return reject("引样无效。");
        var training = TechniqueTrainingData.get();
        int realm = training.originalRealm(target);
        for (var donor : new ItemStack[]{a,b}) {
            var id = donor.get(ModDataComponents.TECHNIQUE.get());
            var definition = id == null ? null : ModCultivationRegistries.technique(access,id).orElse(null);
            if (definition == null || !TechniqueFragmentItem.eligible(id,definition)) return reject("左托残卷无效。");
            if (wanted.equals(id)) return reject("左托请换成其他功法的残卷。");
            if (realm < 0 || realm != training.originalRealm(definition)) return reject("三张残卷的学习境界须相同。");
            if (definition.grade() != target.grade()) return reject("三张残卷的品阶须相同。");
        }
        return new Quote(TechniqueFragmentItem.of(wanted),0,0,"");
    }

    private static Quote stew(ItemStack a, ItemStack b, ItemStack fuel) {
        var first = WarmMealItem.meal(a);
        var second = WarmMealItem.meal(b);
        if (first == null || second == null) return reject("放入两道不同的灵膳。");
        if (first.id().equals(second.id())) return reject("两道灵膳不能相同。");
        if (fuel.isEmpty()) return reject("添一块木炭或煤炭。");
        return new Quote(WarmMealItem.cook(first,second),0,RULES.stewTicks,"");
    }

    private static Quote refine(ItemStack a, ItemStack b, ItemStack c) {
        if (a.isEmpty() || b.isEmpty() || c.isEmpty()) return reject("放入三颗同种、同品质的丹药。");
        if (!a.is(b.getItem()) || !a.is(c.getItem())) return reject("丹药种类须相同。");
        int quality = PillQuality.get(a);
        if (quality != PillQuality.get(b) || quality != PillQuality.get(c)) return reject("丹药品质须相同。");
        if (quality >= 3) return reject("只可温润下品或中品丹药。");
        var result = new ItemStack(a.getItem());
        PillQuality.apply(result,quality+1);
        return new Quote(result,0,RULES.pillTicks,"");
    }
}
