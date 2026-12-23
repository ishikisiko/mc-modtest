package com.example.yuanxian.enchanting;

import static com.example.yuanxian.enchanting.RuneStorage.*;
import com.example.yuanxian.industry.IndustryRules;
import com.example.yuanxian.kitchen.KitchenRuntime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;

/** Only the inactive set of runes travels inside the seal. Active runes remain on the actual armor. */
public final class WardrobeSeal {
    private static final List<EquipmentSlot> SLOTS = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST,
            EquipmentSlot.LEGS, EquipmentSlot.FEET);
    private static final String BINDING = "YxWardrobe";
    private WardrobeSeal() {}

    private static CompoundTag snapshot(ItemStack stack) {
        var tag = new CompoundTag();
        effects(stack).forEach((rune,level) -> {
            if (supported(rune,level)) tag.putInt(EnchantingRules.key(rune),level);
        });
        return tag;
    }

    private static ItemStack change(ServerPlayer player, ItemStack input, CompoundTag draft, CompoundTag ledger) {
        var next = effects(input);
        next.entrySet().removeIf(e -> supported(e.getKey(),e.getValue()));
        var registry = player.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        for (String key : draft.getAllKeys()) {
            var id = ResourceLocation.tryParse(key);
            if (id == null) return ItemStack.EMPTY;
            var rune = registry.getHolder(id).orElse(null);
            int level = draft.getInt(key);
            if (rune == null || !supported(rune,level) || !rune.value().isSupportedItem(input) || !compatible(rune,next)
                    || next.containsKey(rune)) return ItemStack.EMPTY;
            if (ledger != null && (EnchantingDevice.recorded(ledger,key) < level
                    || !EnchantingDevice.adjust(ledger,key,-points(level),0))) return ItemStack.EMPTY;
            next.put(rune,level);
        }
        return write(input,next);
    }

    private static InteractionResult say(ServerPlayer player, String text) {
        player.displayClientMessage(Component.literal(text),true);
        return InteractionResult.CONSUME;
    }

    public static InteractionResult bind(UseOnContext ctx) {
        if (ctx.getLevel().isClientSide()) return InteractionResult.SUCCESS;
        if (!(ctx.getPlayer() instanceof ServerPlayer player) || !player.mayBuild()
                || ctx.getHand() != InteractionHand.MAIN_HAND || !player.canInteractWithBlock(ctx.getClickedPos(),1)
                || !player.level().mayInteract(player,ctx.getClickedPos())
                || !(player.level().getBlockEntity(ctx.getClickedPos()) instanceof EnchantingDevice library)
                || !library.library() || !library.verifyStructure()) return InteractionResult.FAIL;
        var seal = ctx.getItemInHand();
        var data = read(seal);
        var ledger = library.ledgerCopy();
        if (data.hasUUID(BINDING)) {
            if (!data.getUUID("Owner").equals(player.getUUID())) return say(player,"请由封装者拆封");
            if (!player.isShiftKeyDown()) return say(player,"潜行右键拆封，退回闲置配法点数");
            for (int i=0;i<4;i++) {
                var dormant = data.getCompound("Spare"+i);
                for (var key : dormant.getAllKeys()) {
                    int level = dormant.getInt(key);
                    if (!EnchantingDevice.adjust(ledger,key,points(level),level)) return say(player,"馆中点数已满");
                }
            }
            library.replaceLedger(ledger);
            for (var slot : SLOTS) {
                var armor = player.getItemBySlot(slot);
                if (matches(armor,data)) update(armor,tag -> tag.remove(BINDING));
            }
            seal.shrink(1);
            return say(player,"已退回闲置配法点数");
        }
        var slip = player.getOffhandItem();
        if (!slip.is(EnchantingContent.SLIP.get())) return say(player,"副手持配装玉简，主手换装印放在快捷栏前四格");
        int index = player.getInventory().selected;
        if (index > 3) return say(player,"快捷栏第 1 至 4 格依次对应头、胸、腿、靴");
        String label = player.isShiftKeyDown() ? "ArrayPreset1" : "ArrayPreset0";
        var preset = read(slip);
        if (!preset.contains(label)) return say(player,"请先在玉简保存这套配法");
        var stack = player.getItemBySlot(SLOTS.get(index));
        if (stack.isEmpty() || change(player,stack,preset.getCompound(label),null).isEmpty())
            return say(player,"玉简配法与对应部位不兼容");
        data.put("Spare"+index,preset.getCompound(label).copy());
        int ready = 0;
        for (int i=0;i<4;i++) if (data.contains("Spare"+i)) ready++;
        if (ready < 4) {
            update(seal,tag -> { for (var key : data.getAllKeys()) tag.put(key,data.get(key)); });
            return say(player,"已记录 "+ready+" / 4 件");
        }
        var token = UUID.randomUUID();
        for (int i=0;i<4;i++) {
            var item = player.getItemBySlot(SLOTS.get(i));
            if (item.isEmpty() || read(item).hasUUID(BINDING)
                    || change(player,item,data.getCompound("Spare"+i),ledger).isEmpty())
                return say(player,"请核对穿戴的四件防具、已有封印与可用点数");
            data.put("Active"+i,snapshot(item));
        }
        library.replaceLedger(ledger);
        data.putUUID(BINDING,token);
        data.putUUID("Owner",player.getUUID());
        data.putInt("Uses", IndustryRules.config().wardrobeUses());
        for (var slot : SLOTS) update(player.getItemBySlot(slot),tag -> tag.putUUID(BINDING, token));
        update(seal,tag -> { for (var key : data.getAllKeys()) tag.put(key,data.get(key)); });
        return say(player,"四件防具已封装");
    }

    private static boolean matches(ItemStack item, CompoundTag data) {
        var binding = read(item);
        return binding.hasUUID(BINDING) && binding.getUUID(BINDING).equals(data.getUUID(BINDING));
    }

    public static InteractionResultHolder<ItemStack> swap(Player actor, ItemStack seal) {
        if (!(actor instanceof ServerPlayer player)) return InteractionResultHolder.success(seal);
        var data = read(seal);
        if (!data.hasUUID(BINDING) || !data.getUUID("Owner").equals(player.getUUID())) {
            say(player,"在仙纹图书馆封装四件防具后使用");
        } else if (data.getInt("Uses") <= 0) {
            say(player,"请在仙纹图书馆潜行右键退回闲置点数");
        } else if (!KitchenRuntime.outOfCombat(player, IndustryRules.config().stopCombat())) {
            say(player,"需脱战 10 秒");
        } else {
            var results = new ArrayList<ItemStack>();
            for (int i=0;i<4;i++) {
                var item = player.getItemBySlot(SLOTS.get(i));
                if (!matches(item,data) || !snapshot(item).equals(data.getCompound("Active"+i))) {
                    say(player,"请穿齐绑定的四件防具，保持原配法");
                    return InteractionResultHolder.fail(seal);
                }
                var changed = change(player,item,data.getCompound("Spare"+i),null);
                if (changed.isEmpty()) return InteractionResultHolder.fail(seal);
                data.put("Spare"+i,snapshot(item));
                data.put("Active"+i,snapshot(changed));
                results.add(changed);
            }
            data.putInt("Uses",data.getInt("Uses")-1);
            for (int i=0;i<4;i++) player.setItemSlot(SLOTS.get(i),results.get(i));
            net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA,seal,
                    tag -> { for (String key : data.getAllKeys()) tag.put(key,data.get(key)); });
            say(player,"已切换配法，剩余 "+data.getInt("Uses")+" 次");
        }
        return InteractionResultHolder.consume(seal);
    }
}
