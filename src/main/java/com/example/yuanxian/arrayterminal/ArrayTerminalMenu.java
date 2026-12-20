package com.example.yuanxian.arrayterminal;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.arrayterminal.ArrayBlueprint.Cell;
import com.example.yuanxian.arrayterminal.ArrayBlueprint.Family;
import com.example.yuanxian.arrayterminal.ArrayBlueprint.Mark;
import com.example.yuanxian.item.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

public final class ArrayTerminalMenu extends AbstractContainerMenu {
    public static final String TEXT = "screen.yuanxian.array_terminal.";
    public static final int BUILD = 4, DISMANTLE = 8;
    private static final int UPDATE_INTERVAL = 5;
    private static final int FEEDBACK_TICKS = 50;
    private static final int MARKS_PER_FIELD = 8;
    private static final int SELECTED = 0, FORMED = 1, STATUS = 2, FEEDBACK = 3, STOCK = 4;

    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, YuanxianMod.MOD_ID);
    public static final Supplier<MenuType<ArrayTerminalMenu>> TYPE = MENUS.register("array_terminal",
            () -> IMenuTypeExtension.create(ArrayTerminalMenu::new));

    public enum Status {
        LOADING, READY, COMPLETE, SHORT, BLOCKED, OCCUPIED, UNLOADED, FORBIDDEN, SHARED, REJECTED;

        private static final Status[] VALUES = values();

        public Component label() { return Component.translatable(TEXT + "status." + name().toLowerCase(Locale.ROOT)); }
        static Status decode(int id) { return VALUES[id]; }
    }

    private final Player viewer;
    private final ArrayBlueprint site;
    private final List<List<Cell>> layouts;
    private final List<Item> materials;
    private final SimpleContainerData data;
    private final BlockEntity controller;
    private final InteractionHand hand;
    private final ItemStack terminal;
    private long nextUpdate, feedbackUntil;
    private int target;

    public static void register(IEventBus bus) { MENUS.register(bus); }

    private ArrayTerminalMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(id, inventory, new ArrayBlueprint(buffer.readEnum(Family.class), buffer.readBlockPos(),
                Direction.from2DDataValue(buffer.readByte())), null, null, ItemStack.EMPTY, buffer.readByte());
    }

    private ArrayTerminalMenu(int id, Inventory inventory, ArrayBlueprint site, BlockEntity controller,
                              InteractionHand hand, ItemStack terminal, int target) {
        super(TYPE.get(), id);
        viewer = inventory.player;
        this.site = site;
        this.controller = controller;
        this.hand = hand;
        this.terminal = terminal;
        this.target = target;
        var tiers = new ArrayList<List<Cell>>();
        for (int tier = 1; tier <= ArrayBlueprint.MAX_TIER; tier++) tiers.add(site.cells(tier));
        layouts = List.copyOf(tiers);
        materials = layouts.stream().flatMap(List::stream).filter(cell -> !cell.air()).map(Cell::item).distinct().toList();
        int fields = (layouts.getLast().size() + MARKS_PER_FIELD - 1) / MARKS_PER_FIELD;
        data = new SimpleContainerData(STOCK + materials.size() + fields);
        data.set(SELECTED, target);
        addDataSlots(data);
        if (viewer instanceof ServerPlayer player) refresh(player);
    }

    public static boolean open(ServerPlayer player, InteractionHand hand, BlockPos root) {
        var level = player.serverLevel();
        if (!player.isAlive() || player.isSpectator() || !player.mayBuild() || !level.hasChunkAt(root)
                || !player.canInteractWithBlock(root, 0) || !level.mayInteract(player, root)) return false;
        var state = level.getBlockState(root);
        var family = Family.fromController(state);
        var controller = level.getBlockEntity(root);
        var terminal = player.getItemInHand(hand);
        if (family == null || controller == null || controller.isRemoved() || !terminal.is(ModItems.ARRAY_TERMINAL.get()))
            return false;
        var site = new ArrayBlueprint(family, root, state.getValue(BlockStateProperties.HORIZONTAL_FACING));
        int formed = site.formed(level);
        int target = Math.min(ArrayBlueprint.MAX_TIER, formed + 1);
        if (player.isCreative() && formed == 0 && !player.isShiftKeyDown()) {
            var cells = site.cells(target);
            var plan = ArrayTerminalBuild.inspect(player, site, target, cells, terminal);
            if (plan.status() == Status.READY) {
                var result = ArrayTerminalBuild.build(player, site, target, cells, plan,
                        () -> player.isCreative() && player.isAlive() && player.getItemInHand(hand) == terminal
                                && player.level() == level && player.canInteractWithBlock(root, 0)
                                && level.getBlockEntity(root) == controller && level.getBlockState(root) == state);
                if (result == Status.COMPLETE) return true;
                player.displayClientMessage(result.label(), true);
            }
        }
        return player.openMenu(new SimpleMenuProvider((id, inv, owner) ->
                new ArrayTerminalMenu(id, inv, site, controller, hand, terminal, target),
                Component.translatable("item.yuanxian.array_terminal")), buffer -> {
            buffer.writeEnum(family);
            buffer.writeBlockPos(root);
            buffer.writeByte(site.front().get2DDataValue());
            buffer.writeByte(target);
        }).isPresent();
    }

    public ArrayBlueprint site() { return site; }
    public int selected() { return data.get(SELECTED); }
    public int formed() { return data.get(FORMED); }
    public boolean creative() { return viewer.isCreative(); }
    public Status status() { return Status.decode(data.get(STATUS)); }
    public Status feedback() { return Status.decode(data.get(FEEDBACK)); }
    public List<Cell> cells() { return layouts.get(selected() - 1); }

    public int stock(Item item) {
        int index = materials.indexOf(item);
        return index < 0 ? 0 : data.get(STOCK + index);
    }

    public Mark mark(int cellIndex) {
        int field = data.get(STOCK + materials.size() + cellIndex / MARKS_PER_FIELD);
        return Mark.decode((field >>> ((cellIndex % MARKS_PER_FIELD) * 2)) & 3);
    }

    @Override
    public boolean stillValid(Player player) {
        if (player != viewer) return false;
        if (controller == null) return viewer.level().isClientSide();
        var level = player.level();
        if (!player.isAlive() || player.isSpectator() || !player.mayBuild() || level != controller.getLevel()
                || controller.isRemoved() || player.getItemInHand(hand) != terminal || !terminal.is(ModItems.ARRAY_TERMINAL.get())
                || !level.hasChunkAt(site.root()) || !player.canInteractWithBlock(site.root(), 0)
                || !level.mayInteract(player, site.root()) || level.getBlockEntity(site.root()) != controller) return false;
        return level.getBlockState(site.root()).getValue(BlockStateProperties.HORIZONTAL_FACING) == site.front();
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (!(player instanceof ServerPlayer server) || player.containerMenu != this || !stillValid(player)) return false;
        if (button >= 1 && button <= ArrayBlueprint.MAX_TIER) {
            target = button;
            data.set(FEEDBACK, Status.LOADING.ordinal());
        } else if (button == BUILD + target) {
            var cells = layouts.get(target - 1);
            var current = ArrayTerminalBuild.inspect(server, site, target, cells, terminal);
            if (current.status() == Status.READY) {
                var result = ArrayTerminalBuild.build(server, site, target, cells, current, () -> stillValid(server));
                data.set(FEEDBACK, result == Status.COMPLETE ? Status.LOADING.ordinal() : result.ordinal());
                feedbackUntil = player.level().getGameTime() + FEEDBACK_TICKS;
            }
        } else if (button == DISMANTLE) {
            var result = ArrayTerminalBuild.dismantle(server, site, terminal, () -> stillValid(server));
            if (result == Status.COMPLETE) {
                server.closeContainer();
                server.displayClientMessage(Component.translatable(TEXT + "dismantled"), true);
                return true;
            }
            data.set(FEEDBACK, result.ordinal());
            feedbackUntil = player.level().getGameTime() + FEEDBACK_TICKS;
        } else {
            return false;
        }
        refresh(server);
        super.broadcastChanges();
        return true;
    }

    @Override
    public void broadcastChanges() {
        if (viewer instanceof ServerPlayer server && server.level().getGameTime() >= nextUpdate && stillValid(server))
            refresh(server);
        super.broadcastChanges();
    }

    private void refresh(ServerPlayer player) {
        long now = player.level().getGameTime();
        nextUpdate = now + UPDATE_INTERVAL;
        if (now >= feedbackUntil) data.set(FEEDBACK, Status.LOADING.ordinal());

        var plan = ArrayTerminalBuild.inspect(player, site, target, layouts.get(target - 1), terminal);
        data.set(SELECTED, target);
        data.set(FORMED, plan.built());
        data.set(STATUS, plan.status().ordinal());
        for (int i = 0; i < materials.size(); i++) data.set(STOCK + i, plan.backpack().getOrDefault(materials.get(i), 0));
        // The wire format for vanilla menu data is a signed short. Preserve its raw bits.
        for (int first = 0; first < plan.marks().size(); first += MARKS_PER_FIELD) {
            int field = 0;
            for (int bit = 0; bit < MARKS_PER_FIELD && first + bit < plan.marks().size(); bit++)
                field |= plan.marks().get(first + bit).ordinal() << (bit * 2);
            data.set(STOCK + materials.size() + first / MARKS_PER_FIELD, (short) field);
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
}
