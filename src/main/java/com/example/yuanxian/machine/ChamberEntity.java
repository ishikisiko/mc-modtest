package com.example.yuanxian.machine;

import com.example.yuanxian.item.ModItems;
import com.example.yuanxian.item.SpiritStoneTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

public final class ChamberEntity extends BlockEntity {
    public enum Mode {
        INPUT("进料舱"), OUTPUT("出料舱"), SPIRIT("供灵舱");

        public final String label;
        Mode(String label) { this.label = label; }
    }

    private Mode mode = Mode.INPUT;
    private int route;
    private final ItemStackHandler stones = new ItemStackHandler(3) {
        @Override public boolean isItemValid(int slot, ItemStack stack) { return acceptsStone(slot, stack); }
        @Override protected void onContentsChanged(int slot) { setChanged(); }
    };

    public ChamberEntity(BlockPos pos, BlockState state) { super(ChamberContent.ENTITY.get(), pos, state); }

    public static boolean acceptsStone(int slot, ItemStack stack) {
        return switch (slot) {
            case 0 -> stack.is(ModItems.HIGH_GRADE_SPIRIT_STONE.get());
            case 1 -> stack.is(ModItems.MEDIUM_GRADE_SPIRIT_STONE.get());
            case 2 -> SpiritStoneTags.isLowGrade(stack);
            default -> false;
        };
    }

    public Mode mode() { return mode; }
    public int route() { return route; }
    public Direction outward() { return getBlockState().getValue(ChamberBlock.FACING); }

    public java.util.List<ItemStack> recoveryContents() {
        return java.util.stream.IntStream.range(0, stones.getSlots()).mapToObj(stones::getStackInSlot)
                .filter(stack -> !stack.isEmpty()).map(ItemStack::copy).toList();
    }

    ItemStack dropStone(int grade) { return stones.extractItem(grade, 64, false); }

    public ItemStack takeStone(int grade, int count, boolean simulate) {
        return acceptsStone(grade, stones.getStackInSlot(grade)) ? stones.extractItem(grade, count, simulate) : ItemStack.EMPTY;
    }

    boolean live() {
        return level != null && !isRemoved() && level.hasChunkAt(worldPosition) && level.getBlockEntity(worldPosition) == this;
    }

    public ChamberHost owner() { return resolve(true); }
    public ChamberHost presentation() { return resolve(false); }

    private ChamberHost resolve(boolean validate) {
        if (!live() || validate && level.isClientSide) return null;
        ChamberHost match = null;
        int cx = worldPosition.getX() >> 4, cz = worldPosition.getZ() >> 4;
        for (int x = cx - 1; x <= cx + 1; x++) for (int z = cz - 1; z <= cz + 1; z++) {
            if (!(level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false) instanceof LevelChunk chunk)) continue;
            for (var entity : chunk.getBlockEntities().values()) {
                if (!(entity instanceof ChamberHost host) || entity.isRemoved()
                        || entity.getBlockPos().distManhattan(worldPosition) > 30) continue;
                boolean installed = host.chamberSeats(false).stream()
                        .anyMatch(seat -> seat.pos().equals(worldPosition) && seat.faces(outward()));
                if (installed && validate) installed = host.chamberSeats(true).stream()
                        .anyMatch(seat -> seat.pos().equals(worldPosition) && seat.faces(outward()));
                if (installed) {
                    if (match != null) return null;
                    match = host;
                }
            }
        }
        return match;
    }

    public void open(ServerPlayer player, ChamberHost parent) {
        if (!usable(player, parent)) return;
        player.openMenu(new SimpleMenuProvider(
                (id, inventory, actor) -> new ChamberMenu(id, inventory, this, parent),
                Component.translatable("block.yuanxian.machine_chamber")));
    }

    boolean usable(Player player, ChamberHost parent) {
        if (!live() || player.level() != level || !player.isAlive() || player.isSpectator()) return false;
        if (parent instanceof BlockEntity root)
            return Container.stillValidBlockEntity(root, player) && owner() == parent;
        return Container.stillValidBlockEntity(this, player);
    }

    boolean choose(Mode next) {
        if (next == mode) return true;
        if (mode == Mode.SPIRIT && java.util.stream.IntStream.range(0, 3)
                .anyMatch(slot -> !stones.getStackInSlot(slot).isEmpty())) return false;
        mode = next;
        route = 0;
        sync();
        return true;
    }

    boolean cycleRoute() {
        var host = owner();
        if (mode != Mode.OUTPUT || host == null || host.chamberRoutes() == 0) return false;
        route = (route + 1) % (host.chamberRoutes() + 1);
        sync();
        return true;
    }

    int routes() { var host = owner(); return host == null ? 0 : host.chamberRoutes(); }

    private void sync() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    IItemHandler items() {
        if (!live()) return null;
        if (mode == Mode.SPIRIT) return stones;
        var host = owner();
        return host == null || route > host.chamberRoutes() ? null : host.chamberItems(mode, route);
    }

    IItemHandler capability(Direction side) {
        if (!live() || side != outward()) return null;
        return new IItemHandler() {
            private IItemHandler liveItems() {
                return side == outward() ? items() : null;
            }
            @Override public int getSlots() { return ChamberMenu.BUFFER_SIZE; }
            @Override public ItemStack getStackInSlot(int slot) {
                var handler = liveItems();
                return valid(handler, slot) ? handler.getStackInSlot(slot).copy() : ItemStack.EMPTY;
            }
            @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                var handler = liveItems();
                return mode != Mode.OUTPUT && valid(handler, slot) ? handler.insertItem(slot, stack, simulate) : stack;
            }
            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                var handler = liveItems();
                return mode == Mode.OUTPUT && valid(handler, slot)
                        ? handler.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
            }
            @Override public int getSlotLimit(int slot) {
                var handler = liveItems();
                return valid(handler, slot) ? handler.getSlotLimit(slot) : 0;
            }
            @Override public boolean isItemValid(int slot, ItemStack stack) {
                var handler = liveItems();
                return mode != Mode.OUTPUT && valid(handler, slot) && handler.isItemValid(slot, stack);
            }
        };
    }

    static boolean valid(IItemHandler handler, int slot) {
        return handler != null && slot >= 0 && slot < handler.getSlots();
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Mode", mode.ordinal());
        tag.putInt("Route", route);
        tag.put("Stones", stones.serializeNBT(registries));
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        readPresentation(tag);
        if (tag.contains("Stones")) stones.deserializeNBT(registries, tag.getCompound("Stones"));
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        tag.putInt("Mode", mode.ordinal());
        tag.putInt("Route", route);
        return tag;
    }

    private void readPresentation(CompoundTag tag) {
        mode = Mode.values()[Math.clamp(tag.getInt("Mode"), 0, Mode.values().length - 1)];
        route = Math.clamp(tag.getInt("Route"), 0, 4);
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
