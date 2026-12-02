package com.example.yuanxian.spiritstone;

import com.example.yuanxian.YuanxianMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class SpiritStoneInterfaceContent {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    private static final String ID = "spirit_stone_interface";
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(YuanxianMod.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(YuanxianMod.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, YuanxianMod.MOD_ID);
    public static final DeferredBlock<Block> BLOCK = BLOCKS.register(ID, () -> new PortBlock(
            Block.Properties.of().strength(2F, 6F).sound(SoundType.STONE).requiresCorrectToolForDrops()
                    .noOcclusion().pushReaction(PushReaction.BLOCK)));
    private static final java.util.function.Supplier<BlockEntityType<PortEntity>> ENTITY =
            ENTITIES.register(ID, () -> BlockEntityType.Builder.of(PortEntity::new, BLOCK.get()).build(null));

    static { ITEMS.registerSimpleBlockItem(ID, BLOCK); }

    private SpiritStoneInterfaceContent() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        bus.addListener(SpiritStoneInterfaceContent::capabilities);
        bus.addListener(SpiritStoneInterfaceContent::creative);
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ENTITY.get(), PortEntity::capability);
    }

    private static void creative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().location().equals(ResourceLocation.withDefaultNamespace("redstone_blocks"))) {
            event.accept(BLOCK.get());
        }
    }

    public static boolean accepts(ItemStack stack) {
        return !stack.isEmpty() && SpiritStoneDenominations.get().recognizes(stack);
    }

    static Component text(String key, Object... values) {
        return Component.translatable("message.yuanxian.spirit_stone_interface." + key, values);
    }

    private static final class PortBlock extends Block implements EntityBlock {
        PortBlock(Properties properties) {
            super(properties);
            registerDefaultState(defaultBlockState().setValue(FACING, Direction.SOUTH));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getNearestLookingDirection().getOpposite());
        }

        @Override protected BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
        }

        @Override protected BlockState mirror(BlockState state, Mirror mirror) {
            return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
        }

        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new PortEntity(pos, state);
        }

        @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                Player player, InteractionHand hand, BlockHitResult hit) {
            if (!player.mayBuild() || player.isSpectator() || player.isShiftKeyDown() || !accepts(stack))
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if (!level.isClientSide() && level.getBlockEntity(pos) instanceof PortEntity port) port.insertHeld(player, stack);
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }

        @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                Player player, BlockHitResult hit) {
            if (!player.getMainHandItem().isEmpty() || !player.mayBuild() || player.isSpectator()) return InteractionResult.PASS;
            if (!level.isClientSide() && level.getBlockEntity(pos) instanceof PortEntity port) {
                if (player.isShiftKeyDown()) player.getInventory().placeItemBackInInventory(port.stones.extractItem(0, 64, false));
                player.displayClientMessage(text("stored", port.stones.getStackInSlot(0).getCount()), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }

        @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
            if (!next.is(this) && !level.isClientSide() && level.getBlockEntity(pos) instanceof PortEntity port) {
                var stack = port.stones.getStackInSlot(0).copy();
                port.stones.setStackInSlot(0, ItemStack.EMPTY);
                if (!stack.isEmpty()) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
            }
            super.onRemove(state, level, pos, next, moved);
        }
    }

    /** Owns its own stock. A machine may draw from it after verifying that it belongs to that machine. */
    public static final class PortEntity extends BlockEntity {
        private final ItemStackHandler stones = new ItemStackHandler(1) {
            @Override public boolean isItemValid(int slot, ItemStack stack) { return slot == 0 && accepts(stack); }
            @Override protected void onContentsChanged(int slot) { setChanged(); }
        };

        PortEntity(BlockPos pos, BlockState state) { super(ENTITY.get(), pos, state); }

        private boolean live() {
            return level != null && !level.isClientSide() && !isRemoved() && level.hasChunkAt(worldPosition)
                    && level.getBlockEntity(worldPosition) == this;
        }

        public ItemStack takeForHost(int amount, boolean simulate) {
            return live() && accepts(stones.getStackInSlot(0)) ? stones.extractItem(0, amount, simulate) : ItemStack.EMPTY;
        }

        public int storedCount() { return stones.getStackInSlot(0).getCount(); }

        private boolean available(Direction side) {
            return side != null && live() && level.getBlockState(worldPosition).is(BLOCK.get())
                    && level.getBlockState(worldPosition).getValue(FACING) == side;
        }

        private IItemHandler capability(Direction side) {
            if (!available(side)) return null;
            return new IItemHandler() {
                @Override public int getSlots() { return 1; }
                @Override public int getSlotLimit(int slot) { return slot == 0 && available(side) ? stones.getSlotLimit(0) : 0; }
                @Override public boolean isItemValid(int slot, ItemStack stack) { return slot == 0 && available(side) && accepts(stack); }
                @Override public ItemStack getStackInSlot(int slot) {
                    return slot == 0 && available(side) ? stones.getStackInSlot(0).copy() : ItemStack.EMPTY;
                }
                @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                    return isItemValid(slot, stack) ? stones.insertItem(0, stack, simulate) : stack;
                }
                @Override public ItemStack extractItem(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }
            };
        }

        private void insertHeld(Player player, ItemStack stack) {
            var remainder = stones.insertItem(0, stack.copy(), false);
            if (!player.getAbilities().instabuild) stack.shrink(stack.getCount() - remainder.getCount());
            player.displayClientMessage(text("stored", stones.getStackInSlot(0).getCount()), true);
        }

        @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            stones.setStackInSlot(0, ItemStack.parseOptional(registries, tag.getCompound("Stone")));
        }

        @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            var stack = stones.getStackInSlot(0);
            if (!stack.isEmpty()) tag.put("Stone", stack.save(registries));
        }
    }
}
