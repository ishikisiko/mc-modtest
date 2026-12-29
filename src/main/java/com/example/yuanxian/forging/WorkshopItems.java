package com.example.yuanxian.forging;

import com.example.yuanxian.item.ModDataComponents;
import com.example.yuanxian.item.ModItems;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.registries.*;
import java.util.*;

public final class WorkshopItems {
    public static final List<String> STAGES=List.of("rough","shaped","quenched");
    private WorkshopItems(){}
    /** 护甲和拳套淬火后就是成品，没有淬火坯。 */
    public static int lastStage(String recipe){
        return WorkshopRules.bundled().crafts().stream().filter(c->c.recipe().equals(recipe)).allMatch(WorkshopRules.Craft::usesHandle)?2:1;
    }
    public static Map<String,DeferredItem<com.example.yuanxian.item.ForgePatternItem>> registerAdditionalPatterns(DeferredRegister.Items register){
        var result=new LinkedHashMap<String,DeferredItem<com.example.yuanxian.item.ForgePatternItem>>();
        for(var craft:WorkshopRules.bundled().crafts())if(craft.armor()||craft.tool()&&craft.requires_pattern()
                ||craft.weapon()&&!Set.of("qingfeng_sword","lingxiao_spear").contains(craft.recipe())){
            var recipe=ForgingRules.bundled().recipe(craft.recipe()).orElseThrow();
            var id=net.minecraft.resources.ResourceLocation.parse(recipe.pattern()).getPath();
            result.put(id,register.registerItem(id,p->new com.example.yuanxian.item.ForgePatternItem(p,recipe.id())));
        }
        return Collections.unmodifiableMap(result);
    }
    public static Map<String,DeferredItem<WorkpieceItem>> register(DeferredRegister.Items register){
        Map<String,DeferredItem<WorkpieceItem>> result=new LinkedHashMap<>();
        for (var craft : WorkshopRules.bundled().crafts()) {
            if (com.example.yuanxian.forging.array.DingCrafting.requiresDing(craft.recipe())) continue;
            String prefix = "workpiece_" + craft.recipe() + "_";
            int last = lastStage(craft.recipe());
            for (int stage = 0; stage <= last; stage++) {
                final int n=stage;String id=prefix+STAGES.get(stage);
                result.put(id,register.registerItem(id,props->new WorkpieceItem(props,craft.recipe(),n)));
            }
            // 去掉的几个阶段并进最后一个阶段，旧存档里的器坯不丢。
            for (String old : List.of("quenched", "tempered", "ground")) if (!STAGES.get(last).equals(old))
                register.addAlias(id(prefix + old), id(prefix + STAGES.get(last)));
        }
        return Collections.unmodifiableMap(result);
    }
    private static net.minecraft.resources.ResourceLocation id(String path){
        return net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.example.yuanxian.YuanxianMod.MOD_ID,path);
    }
    public static ItemStack blank(Workpiece piece){
        var item=ModItems.WORKPIECES.get("workpiece_"+piece.recipe()+"_"+STAGES.get(piece.stage()));
        if(item==null)throw new IllegalArgumentException("Unknown workpiece");
        var stack=new ItemStack(item.get());stack.set(ModDataComponents.WORKPIECE.get(),piece);return stack;
    }
    public static boolean valid(ItemStack stack){
        var piece=stack.get(ModDataComponents.WORKPIECE.get());
        return stack.getCount()==1&&stack.getItem() instanceof WorkpieceItem item&&piece!=null
                &&piece.recipe().equals(item.recipe())&&piece.stage()==item.stage()
                &&FoundryEquipment.record(stack).manualPoints()<=piece.points()
                &&FoundryEquipment.record(stack).fire().isEmpty()
                &&piece.points()<=WorkshopRules.get().formingPoints(piece.recipe())
                &&(piece.stage()==0?piece.points()<WorkshopRules.get().shapeAt(piece.recipe()):piece.points()>=WorkshopRules.get().shapeAt(piece.recipe()))
                &&(piece.stage()<2||piece.points()==WorkshopRules.get().formingPoints(piece.recipe()));
    }
    /** Stage changes replace the registered blank but retain all earned work and real heat. */
    public static ItemStack advance(ItemStack original,Workpiece piece){
        var result=blank(piece);result.applyComponents(original.getComponentsPatch());
        result.set(ModDataComponents.WORKPIECE.get(),piece);return result;
    }
}
