package com.example.yuanxian.tempering;

import com.example.yuanxian.tempering.BodyTempering.Part;
import com.example.yuanxian.tempering.TubBlock.Bath;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 泡着的人、淬的部位和押在桶里的材料。练成才扣料，中途起身全部退回。 */
public final class TubBlockEntity extends BlockEntity {
    private static final String TEXT = "message.yuanxian.bath_tub.";
    private UUID bather;
    private Part part;
    private int progress;
    private final List<ItemStack> held = new ArrayList<>();

    public TubBlockEntity(BlockPos pos, BlockState state) { super(TubContent.TUB_ENTITY.get(), pos, state); }

    public boolean busy() { return part != null; }
    public Bath bath() { return getBlockState().getValue(TubBlock.BATH); }
    public Direction facing() { return getBlockState().getValue(TubBlock.FACING); }

    private void fill(Bath bath) { TubBlock.fill(level, worldPosition, facing(), bath); }

    /** 材料已经从玩家身上扣下，交给浴桶押着。坐不进去时返回 false，由菜单原样退回。 */
    boolean begin(ServerPlayer player, Part chosen, List<ItemStack> materials) {
        var seat = new TubSeat(player.serverLevel(), worldPosition, TubBlock.center(worldPosition, facing()));
        if (busy() || !player.serverLevel().addFreshEntity(seat)) return false;
        if (!player.startRiding(seat, true)) {
            seat.discard();
            return false;
        }
        bather = player.getUUID();
        part = chosen;
        progress = 0;
        held.clear();
        held.addAll(materials);
        fill(Bath.of(chosen));
        level.playSound(null, worldPosition, SoundEvents.PLAYER_SPLASH, SoundSource.BLOCKS, .6F, 1.1F);
        setChanged();
        return true;
    }

    void tick() {
        if (!busy() || !(level instanceof ServerLevel server)) return;
        var player = server.getServer().getPlayerList().getPlayer(bather);
        if (player == null) return;
        if (!(player.getVehicle() instanceof TubSeat seat) || !seat.tub().equals(worldPosition) || player.level() != level) {
            giveBack(player);
            return;
        }
        progress++;
        int total = TemperingRules.get().seconds() * 20, layer = BodyTempering.of(player).level(part) + 1;
        if (progress >= total) finish(player, layer);
        else if (progress % 20 == 1) {
            player.displayClientMessage(Component.translatable(TEXT + "progress", TubMenu.name(part), layer,
                    Math.ceilDiv(total - progress, 20)), true);
            setChanged();
        }
    }

    private void finish(ServerPlayer player, int layer) {
        var done = part;
        var before = BodyTempering.of(player);
        var after = before.with(done, layer);
        clear();
        fill(Bath.EMPTY);
        BodyTempering.set(player, after);
        player.stopRiding();
        player.displayClientMessage(Component.translatable(TEXT + "done", TubMenu.name(done), layer), true);
        if (after.stage() > before.stage()) player.sendSystemMessage(Component.translatable(TEXT + "stage",
                TubMenu.stage(after.stage()), after.health() - before.health()));
        level.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1, .8F);
    }

    /** 半途起身：料退回，水留着。 */
    private void giveBack(ServerPlayer player) {
        if (player.isAlive()) held.forEach(stack -> player.getInventory().placeItemBackInInventory(stack));
        else held.forEach(stack -> Block.popResource(level, worldPosition.above(), stack));
        clear();
        fill(Bath.WATER);
        player.displayClientMessage(Component.translatable(TEXT + "left"), true);
    }

    /** 桶被拆：押着的料掉在原地。 */
    void spill() {
        held.forEach(stack -> Block.popResource(level, worldPosition, stack));
        clear();
    }

    private void clear() {
        bather = null;
        part = null;
        progress = 0;
        held.clear();
        setChanged();
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!busy()) return;
        tag.putUUID("bather", bather);
        tag.putString("part", part.name());
        tag.putInt("progress", progress);
        var items = new ListTag();
        held.forEach(stack -> items.add(stack.save(registries)));
        tag.put("held", items);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        held.clear();
        part = null;
        bather = null;
        if (!tag.hasUUID("bather")) return;
        bather = tag.getUUID("bather");
        part = Part.valueOf(tag.getString("part"));
        progress = tag.getInt("progress");
        for (var item : tag.getList("held", Tag.TAG_COMPOUND)) ItemStack.parse(registries, item).ifPresent(held::add);
    }
}
