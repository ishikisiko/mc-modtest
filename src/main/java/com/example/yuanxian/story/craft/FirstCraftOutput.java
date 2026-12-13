package com.example.yuanxian.story.craft;

import static com.example.yuanxian.story.StoryAttachments.CRAFT_MAKERS;

import com.example.yuanxian.block.entity.AlchemyFurnaceBlockEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Only a committed, successful batch can issue a receipt. Taking from inventory never calls this slot. */
public final class FirstCraftOutput extends Slot {
    private final FirstCraft task;

    public FirstCraftOutput(Container station, int index, int x, int y, FirstCraft task) {
        super(station, index, x, y);
        this.task = task;
    }

    public static void replace(BlockEntity station, FirstCraft task, UUID maker, ItemStack result) {
        if (maker != null && task.matches(result)) station.setData(CRAFT_MAKERS, List.of(maker));
        else clear(station);
    }

    public static void clear(BlockEntity station) {
        if (station.hasData(CRAFT_MAKERS)) station.removeData(CRAFT_MAKERS);
    }

    // The desk alone can add another player's finished sheet to a non-empty stack.
    public static void draw(BlockEntity desk, UUID maker, ItemStack result, ItemStack previous) {
        if (previous.isEmpty() || !FirstCraft.TALISMAN.matches(result)) {
            replace(desk, FirstCraft.TALISMAN, maker, result);
        } else if (!owns(desk, maker)) {
            var makers = new ArrayList<>(desk.getData(CRAFT_MAKERS));
            makers.add(maker);
            desk.setData(CRAFT_MAKERS, List.copyOf(makers));
        }
    }

    static boolean owns(BlockEntity station, UUID player) {
        return station.hasData(CRAFT_MAKERS) && station.getData(CRAFT_MAKERS).contains(player);
    }

    /** Expose a single flag to the viewer, never the other players' identities. */
    public static DataSlot forViewer(Container station, Player viewer) {
        if (!(station instanceof BlockEntity block)) return DataSlot.standalone();
        return new DataSlot() {
            @Override public int get() { return owns(block, viewer.getUUID()) ? 1 : 0; }
            @Override public void set(int value) { }
        };
    }

    @Override public boolean mayPlace(ItemStack stack) { return false; }

    @Override public void onTake(Player player, ItemStack taken) {
        super.onTake(player, taken);
        if (!(player instanceof ServerPlayer server) || !(container instanceof BlockEntity block)
                || !container.stillValid(player) || !task.matches(taken) || !block.hasData(CRAFT_MAKERS)) return;
        var makers = new ArrayList<>(block.getData(CRAFT_MAKERS));
        boolean mine = makers.remove(player.getUUID());
        if (task == FirstCraft.TALISMAN) {
            // At most one outstanding receipt per remaining sheet, even after a partial take by a visitor.
            int surplus = makers.size() - getItem().getCount();
            if (surplus > 0) makers.subList(0, surplus).clear();
        }
        boolean empty = block instanceof AlchemyFurnaceBlockEntity furnace ? furnace.outputEmpty() : !hasItem();
        if (empty || makers.isEmpty()) clear(block);
        else block.setData(CRAFT_MAKERS, List.copyOf(makers));
        if (mine) FirstCraftRuntime.finish(server, task);
    }
}
