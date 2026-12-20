package com.example.yuanxian.compat.curios;

import com.example.yuanxian.spiritstone.SpiritStoneSources;
import com.example.yuanxian.spiritstone.SpiritStoneStorage;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import top.theillusivec4.curios.api.CuriosApi;

/** Only loaded with Curios. Cosmetic slots and disabled equipment never pay for anything. */
public final class CuriosSpiritStones {
    private CuriosSpiritStones() {}

    public static void register() {
        SpiritStoneSources.register(ResourceLocation.parse("yuanxian:curios"), CuriosSpiritStones::bags);
    }

    private static List<SpiritStoneSources.Slot> bags(Player player) {
        var result = new ArrayList<SpiritStoneSources.Slot>();
        CuriosApi.getCuriosInventory(player).ifPresent(inventory -> inventory.getCurios().forEach((name, group) -> {
            var slots = group.getStacks();
            var active = group.getActiveStates();
            for (int i = 0; i < slots.getSlots(); i++) {
                if (i >= active.size() || !active.get(i) || !SpiritStoneStorage.isBag(slots.getStackInSlot(i))) continue;
                int index = i;
                result.add(new SpiritStoneSources.Slot("curios:" + name + ":" + index,
                        () -> slots.getStackInSlot(index), stack -> slots.setStackInSlot(index, stack)));
            }
        }));
        return result;
    }
}
