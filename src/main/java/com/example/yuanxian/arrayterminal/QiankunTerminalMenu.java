package com.example.yuanxian.arrayterminal;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.arrayterminal.ArrayBlueprint.Cell;
import com.example.yuanxian.arrayterminal.ArrayBlueprint.Mark;
import com.example.yuanxian.arrayterminal.ArrayTerminalMenu.Status;
import com.example.yuanxian.item.ModItems;
import com.example.yuanxian.qiankun.QiankunContent;
import com.example.yuanxian.qiankun.QiankunCoreBlock;
import com.example.yuanxian.qiankun.QiankunCoreEntity;
import com.example.yuanxian.qiankun.QiankunLayout;
import com.example.yuanxian.qiankun.QiankunShape;
import com.example.yuanxian.qiankun.QiankunSites;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

public final class QiankunTerminalMenu extends AbstractContainerMenu {
    public static final String TEXT = "screen.yuanxian.qiankun_terminal.";
    public static final int RECTANGLE = 1;
    public static final int TOGGLE = RECTANGLE + QiankunShape.SIDE * QiankunShape.SIDE;
    public static final int BUILD = TOGGLE + QiankunShape.SIDE * QiankunShape.SIDE;

    private static final int INSTALLED = 0, TARGET = 4, BATCH = 8, STATE = 12, EXTEND = 13, STOCK = 14;
    private static final int UPDATE_INTERVAL = 10;
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, YuanxianMod.MOD_ID);
    public static final Supplier<MenuType<QiankunTerminalMenu>> TYPE =
            MENUS.register("qiankun_terminal", () -> IMenuTypeExtension.create(QiankunTerminalMenu::new));

    private final Player viewer;
    private final QiankunLayout layout;
    private final QiankunCoreEntity core;
    private final InteractionHand hand;
    private final ItemStack terminal;
    private long initialProgress;
    private final List<Item> materials;
    private final SimpleContainerData data;
    private final int marks;
    private long target;
    private long nextInspection;
    private long feedbackUntil;
    private Status feedback = Status.LOADING;

    private long previewInstalled, previewBatch;
    private List<Cell> preview = List.of();

    private long plannedFrom, plannedTo;
    private List<Cell> requested = List.of(), oneParcel = List.of();

    private record Job(long shape, List<Cell> cells, ArrayTerminalBuild.Plan plan) { }

    public static void register(IEventBus bus) { MENUS.register(bus); }

    private QiankunTerminalMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(id, inventory, new QiankunLayout(buffer.readBlockPos(), Direction.from2DDataValue(buffer.readByte())),
                null, null, ItemStack.EMPTY, buffer.readLong());
    }

    private QiankunTerminalMenu(int id, Inventory inventory, QiankunLayout layout, QiankunCoreEntity core,
                                InteractionHand hand, ItemStack terminal, long installed) {
        super(TYPE.get(), id);
        this.viewer = inventory.player;
        this.layout = layout;
        this.core = core;
        this.hand = hand;
        this.terminal = terminal;
        initialProgress = installed == QiankunShape.CORE ? installed : 0;
        target = installed;
        materials = List.of(QiankunContent.FLOOR.get().asItem(), QiankunContent.COLUMN.get().asItem(),
                QiankunContent.BEAM.get().asItem(), QiankunContent.SOCKET.get().asItem());
        marks = STOCK + materials.size() * 2;
        int maximum = layout.cells(QiankunShape.FULL).size();
        data = new SimpleContainerData(marks + (maximum + 7) / 8);
        putMask(INSTALLED, installed);
        putMask(TARGET, installed);
        putMask(BATCH, installed);
        addDataSlots(data);
        if (viewer instanceof ServerPlayer player) refresh(player, installed, inspect(player, installed));
    }

    static QiankunCoreEntity findCore(ServerPlayer player, InteractionHand hand, BlockPos pos) {
        var level = player.serverLevel();
        if (!player.isAlive() || player.isSpectator() || !player.mayBuild()
                || !level.hasChunkAt(pos) || !player.canInteractWithBlock(pos, 0) || !level.mayInteract(player, pos)
                || !player.getItemInHand(hand).is(ModItems.ARRAY_TERMINAL.get())) return null;
        return level.getBlockEntity(pos) instanceof QiankunCoreEntity entity && !entity.isRemoved() ? entity : null;
    }

    static boolean open(ServerPlayer player, InteractionHand hand, QiankunCoreEntity core) {
        var pos = core.getBlockPos();
        var front = core.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
        var layout = new QiankunLayout(pos, front);
        var terminal = player.getItemInHand(hand);
        long installed = QiankunSites.get(player.serverLevel()).shape(core);
        if (player.isCreative() && installed == QiankunShape.CORE && player.level().isEmptyBlock(pos.below())) {
            var sites = QiankunSites.get(player.serverLevel());
            var cells = layout.cells(installed);
            var plan = ArrayTerminalBuild.inspectCells(player, pos, cells, terminal, sites.overlaps(layout, cells));
            if (plan.status() == Status.READY) {
                var result = ArrayTerminalBuild.place(player, plan, cells,
                        () -> player.isCreative() && findCore(player, hand, pos) == core && sites.shape(core) == installed,
                        () -> cells.stream().allMatch(cell -> cell.matches(player.level().getBlockState(cell.pos()))),
                        () -> sites.commit(core, layout, installed));
                if (result == Status.COMPLETE) return true;
                player.displayClientMessage(result.label(), true);
            }
        }
        return player.openMenu(new SimpleMenuProvider((id, inv, owner) ->
                new QiankunTerminalMenu(id, inv, layout, core, hand, terminal, installed),
                Component.translatable(TEXT + "title")), buffer -> {
            buffer.writeBlockPos(pos);
            buffer.writeByte(front.get2DDataValue());
            buffer.writeLong(installed);
        }).isPresent();
    }

    public long installed() { return mask(INSTALLED); }
    public long selected() { return mask(TARGET); }
    public long batch() { return mask(BATCH); }
    public Status status() { return Status.decode(data.get(STATE)); }
    public boolean canExtend() { return data.get(EXTEND) != 0; }
    public boolean creative() { return viewer.isCreative(); }
    public List<Item> materials() { return materials; }
    public int stock(int index) { return data.get(STOCK + index * 2); }
    public int cost(int index) { return data.get(STOCK + index * 2 + 1); }

    public List<Cell> cells() {
        long installed = installed(), batch = batch();
        if (previewInstalled != installed || previewBatch != batch) {
            previewInstalled = installed;
            previewBatch = batch;
            preview = cellsFor(layout, installed, batch);
        }
        return preview;
    }

    public Mark mark(int index) {
        int field = data.get(marks + index / 8);
        return Mark.decode((field >>> ((index % 8) * 2)) & 3);
    }

    private long mask(int start) {
        long result = 0;
        for (int i = 0; i < 4; i++) result |= (data.get(start + i) & 0xffffL) << (16 * i);
        return (result & QiankunShape.FULL) | QiankunShape.CORE;
    }

    private void putMask(int start, long value) {
        for (int i = 0; i < 4; i++) data.set(start + i, (short)(value >>> (16 * i)));
    }

    @Override
    public boolean stillValid(Player player) {
        if (viewer != player) return false;
        if (core == null) return player.level().isClientSide();
        return player instanceof ServerPlayer server && player.level() == core.getLevel()
                && player.getItemInHand(hand) == terminal && findCore(server, hand, layout.root()) == core
                && core.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING) == layout.front();
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (!(player instanceof ServerPlayer server) || player.containerMenu != this || !stillValid(player)) return false;
        var level = server.serverLevel();
        var sites = QiankunSites.get(level);
        long installed = sites.shape(core);
        target |= installed;
        feedback = Status.LOADING;
        if (button == BUILD) {
            var job = inspect(server, installed);
            if (state(job, installed) == Status.READY) {
                var result = ArrayTerminalBuild.place(server, job.plan, job.cells,
                        () -> stillValid(player) && sites.shape(core) == installed && (job.shape == installed || extend(server)),
                        () -> sites.overlaps(layout, job.cells).isEmpty() && job.cells.stream().allMatch(cell ->
                                level.hasChunkAt(cell.pos()) && cell.matches(level.getBlockState(cell.pos()))),
                        () -> {
                            sites.commit(core, layout, job.shape);
                            if (initialProgress == installed) initialProgress = job.shape;
                            for (var cell : job.cells) {
                                if (level.getBlockState(cell.pos()) != cell.state())
                                    level.setBlock(cell.pos(), cell.state(), Block.UPDATE_CLIENTS);
                            }
                        });
                if (result != Status.COMPLETE) {
                    feedback = result;
                    feedbackUntil = level.getGameTime() + 50;
                }
            }
        } else {
            if (!extend(server)) return false;
            long next;
            if (button >= RECTANGLE && button < TOGGLE) {
                int size = button - RECTANGLE;
                next = QiankunShape.rectangle(size / QiankunShape.SIDE + 1, size % QiankunShape.SIDE + 1, installed);
            } else if (button >= TOGGLE && button < BUILD) {
                next = target ^ (1L << (button - TOGGLE));
            } else return false;
            if (!QiankunShape.valid(next) || (next & installed) != installed) return false;
            target = next;
        }
        long current = sites.shape(core);
        refresh(server, current, inspect(server, current));
        super.broadcastChanges();
        return true;
    }

    private boolean extend(ServerPlayer player) {
        return initialProgress == QiankunSites.get(player.serverLevel()).shape(core)
                || QiankunTerminalMark.matches(terminal, player.serverLevel(), core);
    }

    private Job inspect(ServerPlayer player, long installed) {
        boolean repair = installed != QiankunShape.CORE && !core.getBlockState().getValue(QiankunCoreBlock.FORMED);
        long desired = extend(player) && !repair ? target | installed : installed;
        if (plannedFrom != installed || plannedTo != desired) {
            plannedFrom = installed;
            plannedTo = desired;
            requested = cellsFor(layout, installed, desired);
            oneParcel = cellsFor(layout, installed, QiankunShape.next(installed, desired));
        }
        var sites = QiankunSites.get(player.serverLevel());
        var complete = ArrayTerminalBuild.inspectCells(player, layout.root(), requested, terminal, sites.overlaps(layout, requested));
        long next = QiankunShape.next(installed, desired);
        // A full layout can require more stacks than fit in a player's inventory.
        if (complete.status() != Status.READY && next != installed && next != desired) {
            var stage = ArrayTerminalBuild.inspectCells(player, layout.root(), oneParcel, terminal, sites.overlaps(layout, oneParcel));
            return new Job(next, oneParcel, stage);
        }
        return new Job(desired, requested, complete);
    }

    static List<Cell> cellsFor(QiankunLayout layout, long installed, long batch) {
        var all = layout.cells(batch);
        if (installed == batch || installed == QiankunShape.CORE) return all;
        Map<BlockPos, BlockState> old = new HashMap<>();
        for (var cell : layout.cells(installed)) old.put(cell.pos(), cell.state());
        return all.stream().filter(cell -> cell.pos().equals(layout.root()) || old.get(cell.pos()) != cell.state()).toList();
    }

    private Status state(Job job, long installed) {
        if (job.plan.status() == Status.READY && job.shape == installed && job.plan.additions().isEmpty()
                && job.cells.stream().allMatch(cell -> core.getLevel().getBlockState(cell.pos()) == cell.state()))
            return Status.COMPLETE;
        return job.plan.status();
    }

    private void refresh(ServerPlayer player, long installed, Job job) {
        nextInspection = player.level().getGameTime() + UPDATE_INTERVAL;
        if (player.level().getGameTime() >= feedbackUntil) feedback = Status.LOADING;
        target |= installed;
        putMask(INSTALLED, installed);
        putMask(TARGET, target);
        putMask(BATCH, job.shape);
        data.set(EXTEND, extend(player) ? 1 : 0);
        data.set(STATE, (feedback == Status.LOADING ? state(job, installed) : feedback).ordinal());
        for (int i = 0; i < materials.size(); i++) {
            data.set(STOCK + i * 2, job.plan.backpack().getOrDefault(materials.get(i), 0));
            data.set(STOCK + i * 2 + 1, job.plan.cost().getOrDefault(materials.get(i), 0));
        }
        for (int start = 0; start < job.cells.size(); start += 8) {
            int field = 0;
            for (int bit = 0; bit < 8 && start + bit < job.cells.size(); bit++)
                field |= job.plan.marks().get(start + bit).ordinal() << (bit * 2);
            data.set(marks + start / 8, (short)field);
        }
    }

    @Override
    public void broadcastChanges() {
        if (viewer instanceof ServerPlayer player && player.level().getGameTime() >= nextInspection && stillValid(player)) {
            long installed = QiankunSites.get(player.serverLevel()).shape(core);
            refresh(player, installed, inspect(player, installed));
        }
        super.broadcastChanges();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
}
