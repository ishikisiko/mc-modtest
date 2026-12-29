package com.example.yuanxian.tempering;

import com.example.yuanxian.forging.ForgingCosts;
import com.example.yuanxian.forging.ForgingIngredients;
import com.example.yuanxian.spiritstone.SpiritStoneSources;
import com.example.yuanxian.tempering.BodyTempering.Part;
import com.example.yuanxian.tempering.TubBlock.Bath;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** 选部位、放料、入浴。料放在菜单里，入浴时才交给浴桶。 */
public final class TubMenu extends AbstractContainerMenu {
    public static final String TEXT = "screen.yuanxian.bath_tub.", STONES = "#c:spirit_stones/low_grade";
    public static final int WIDTH = 260, HEIGHT = 238, START = Part.values().length;
    public static final int SLOT_X = 137, SLOT_Y = 105;
    private static final int INVENTORY_X = 49, INVENTORY_Y = 156, SIZE = 3, CARCASS = 2;

    private final Inventory inventory;
    private final TubBlockEntity tub;
    private final SimpleContainer tray = new SimpleContainer(SIZE);
    private final DataSlot part = DataSlot.standalone(), cap = DataSlot.standalone(), bath = DataSlot.standalone();
    private final List<DataSlot> levels = IntStream.range(0, START).mapToObj(i -> DataSlot.standalone()).toList();

    public TubMenu(int id, Inventory inventory) { this(id, inventory, null); }

    private TubMenu(int id, Inventory inventory, TubBlockEntity tub) {
        super(TubContent.MENU.get(), id);
        this.inventory = inventory;
        this.tub = tub;
        for (int i = 0; i < SIZE; i++) {
            int index = i;
            addSlot(new Slot(tray, i, SLOT_X + i * 20, SLOT_Y) {
                @Override public boolean mayPlace(ItemStack stack) { return accepts(index, stack); }
            });
        }
        for (int i = 0; i < 27; i++) addSlot(new Slot(inventory, i + 9, INVENTORY_X + i % 9 * 18, INVENTORY_Y + i / 9 * 18));
        for (int i = 0; i < 9; i++) addSlot(new Slot(inventory, i, INVENTORY_X + i * 18, INVENTORY_Y + 58));
        addDataSlot(part);
        addDataSlot(cap);
        addDataSlot(bath);
        levels.forEach(this::addDataSlot);
        refresh();
    }

    static void open(ServerPlayer player, TubBlockEntity tub) {
        if (tub.busy() || player.isPassenger()) {
            player.displayClientMessage(Component.translatable("message.yuanxian.bath_tub." + (tub.busy() ? "busy" : "mounted")), true);
            return;
        }
        player.openMenu(new SimpleMenuProvider((id, inventory, ignored) -> new TubMenu(id, inventory, tub),
                tub.getBlockState().getBlock().getName()));
    }

    public static Component name(Part part) { return Component.translatable(TEXT + part.key()); }
    /** 第 stage 个大境界练满后的称呼，从一数起。 */
    public static Component stage(int stage) { return Component.translatable(TEXT + "stage." + (stage - 1)); }

    public Part part() { return Part.values()[Math.clamp(part.get(), 0, START - 1)]; }
    public int cap() { return cap.get(); }
    public Bath bath() { return Bath.values()[Math.clamp(bath.get(), 0, Bath.values().length - 1)]; }
    public int level(Part each) { return levels.get(each.ordinal()).get(); }
    public BodyTempering body() { return new BodyTempering(level(Part.SKIN), level(Part.BONE), level(Part.SINEW), level(Part.ORGAN)); }
    /** 正要练的那一层，练满后停在最后一层。 */
    public int layer() { return Math.min(level(part()) + 1, TemperingRules.get().maximum()); }
    public String boss() { return TemperingRules.get().boss(part(), layer()); }

    private void refresh() {
        if (tub == null || !(inventory.player instanceof ServerPlayer player)) return;
        var body = BodyTempering.of(player);
        for (var each : Part.values()) levels.get(each.ordinal()).set(body.level(each));
        cap.set(BodyTempering.cap(player));
        bath.set(tub.bath().ordinal());
    }

    private boolean accepts(int slot, ItemStack stack) {
        if (slot == CARCASS) return ForgingIngredients.matches(TemperingRules.get().carcass(part(), layer()), stack);
        return ForgingIngredients.matches(TemperingRules.herb(part()), stack) || boss() != null && ForgingIngredients.matches(boss(), stack);
    }

    private List<ItemStack> offered() { return IntStream.range(0, SIZE).mapToObj(i -> tray.getItem(i).copy()).toList(); }

    /** 盘里放了首领材料就用它，否则按药材和皮骨算。料不够时为空。 */
    private java.util.Optional<ForgingCosts.Reservation> materials() {
        var rules = TemperingRules.get();
        var prime = boss() == null ? java.util.Optional.<ForgingCosts.Reservation>empty() : ForgingCosts.reserve(offered(), Map.of(boss(), 1));
        return prime.isPresent() ? prime : ForgingCosts.reserve(offered(), rules.materials(part(), layer()));
    }

    public boolean supplied() { return materials().isPresent(); }

    @Override public boolean stillValid(Player player) {
        return player == inventory.player && (tub == null || !tub.isRemoved() && !tub.busy() && Container.stillValidBlockEntity(tub, player));
    }

    @Override public boolean clickMenuButton(Player player, int button) {
        if (!(player instanceof ServerPlayer server) || tub == null || !stillValid(player) || button < 0 || button > START) return false;
        if (button == START) return start(server);
        if (button != part.get()) {
            clearContainer(player, tray);
            part.set(button);
        }
        return true;
    }

    private boolean start(ServerPlayer player) {
        refresh();
        int layer = level(part()) + 1;
        if (layer > cap() || layer > TemperingRules.get().maximum() || bath() != Bath.WATER) return true;
        var paid = materials();
        if (paid.isEmpty()) return true;
        var purse = SpiritStoneSources.open(player);
        var fee = ForgingCosts.reserve(purse.copies(), Map.of(STONES, TemperingRules.get().stones(layer)));
        if (fee.isEmpty() || !purse.commit(fee.get().remaining())) return true;
        for (int i = 0; i < SIZE; i++) tray.setItem(i, paid.get().remaining().get(i));
        var held = new ArrayList<>(paid.get().consumed());
        held.addAll(fee.get().consumed());
        var chosen = part();
        player.closeContainer();
        if (!tub.begin(player, chosen, held)) held.forEach(stack -> player.getInventory().placeItemBackInInventory(stack));
        return false;
    }

    @Override public void broadcastChanges() {
        refresh();
        super.broadcastChanges();
    }

    @Override public void removed(Player player) {
        super.removed(player);
        if (!player.level().isClientSide()) clearContainer(player, tray);
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size() || !slots.get(index).hasItem()) return ItemStack.EMPTY;
        var slot = slots.get(index);
        var stack = slot.getItem();
        var original = stack.copy();
        boolean moved = index < SIZE ? moveItemStackTo(stack, SIZE, slots.size(), true)
                : moveItemStackTo(stack, 0, SIZE, false)
                || (index < SIZE + 27 ? moveItemStackTo(stack, SIZE + 27, slots.size(), false) : moveItemStackTo(stack, SIZE, SIZE + 27, false));
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return original;
    }
}
