package com.example.yuanxian.exploration.treasure;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.block.ModBlockEntities;
import com.example.yuanxian.block.TreasureChestBlock;
import com.example.yuanxian.wilderness.landmark.LandmarkRuntime;
import com.example.yuanxian.wilderness.runtime.WildernessRuntime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;

/** 同一只结构箱内每名玩家有独立的普通箱子库存，空库存也保留开箱记录。 */
@EventBusSubscriber(modid = YuanxianMod.MOD_ID)
public final class PersonalTreasureChest extends BlockEntity {
    private final Map<UUID, SimpleContainer> inventories = new HashMap<>();
    private volatile boolean viewedByLocalPlayer;

    public PersonalTreasureChest(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PERSONAL_TREASURE.get(), pos, state);
    }

    public boolean openedBy(Player player) { return inventories.containsKey(player.getUUID()); }
    public boolean viewedByLocalPlayer() { return viewedByLocalPlayer; }

    public void open(ServerPlayer player) {
        if (player.isSpectator() || !player.isAlive() || !Container.stillValidBlockEntity(this, player)) return;
        var type = (TreasureChestBlock) getBlockState().getBlock();
        var ticket = com.example.yuanxian.wilderness.dungeon.DungeonChest.at(player,getBlockPos());
        if (ticket != null && !openedBy(player) && !ticket.allowed(player,type.tier())) return;
        player.openMenu(new SimpleMenuProvider((menuId, inventory, viewer) -> {
            if (viewer != player || !Container.stillValidBlockEntity(this, player)) return null;
            SimpleContainer contents = inventories.get(player.getUUID());
            if (contents == null) {
                contents = inventoryFor(player.getUUID());
                var province = WildernessRuntime.regionAt(player.serverLevel(), getBlockPos()).orElse("");
                String pool = ticket != null ? ticket.progressionKey() : null;
                if (ticket == null && LandmarkRuntime.isTreasure(player.serverLevel(), getBlockPos()))
                    pool = "landmark/" + type.tier().getSerializedName();
                if (!TreasureRewards.fill(contents, player, type.tier(), province, ticket, pool)) return null;
                inventories.put(player.getUUID(), contents);
                setChanged();
                sendViewed(player);
            }
            return ChestMenu.threeRows(menuId, inventory, contents);
        }, type.getName()));
        if (openedBy(player)) player.playNotifySound(SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, .5f, 1f);
    }

    private SimpleContainer inventoryFor(UUID owner) {
        SimpleContainer inventory = new SimpleContainer(27) {
            @Override public boolean stillValid(Player player) {
                return owner.equals(player.getUUID()) && Container.stillValidBlockEntity(PersonalTreasureChest.this, player);
            }
        };
        inventory.addListener(ignored -> setChanged());
        return inventory;
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag list = new ListTag();
        inventories.forEach((owner, inventory) -> {
            var entry = new CompoundTag();
            entry.putUUID("Owner", owner);
            ContainerHelper.saveAllItems(entry, inventory.getItems(), registries);
            list.add(entry);
        });
        tag.put("PersonalInventories", list);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        inventories.clear();
        for (var element : tag.getList("PersonalInventories", Tag.TAG_COMPOUND)) {
            var entry = (CompoundTag) element;
            var owner = entry.getUUID("Owner");
            var inventory = inventoryFor(owner);
            ContainerHelper.loadAllItems(entry, inventory.getItems(), registries);
            inventories.put(owner, inventory);
        }
    }

    private void sendViewed(ServerPlayer player) {
        player.connection.send(ClientboundBlockEntityDataPacket.create(this, (entity, registries) -> {
            var tag = new CompoundTag();
            tag.putBoolean("Viewed", true);
            return tag;
        }));
    }

    @SubscribeEvent public static void onChunkSent(ChunkWatchEvent.Sent event) {
        for (var entity : event.getChunk().getBlockEntities().values()) {
            if (entity instanceof PersonalTreasureChest chest && chest.openedBy(event.getPlayer()))
                chest.sendViewed(event.getPlayer());
        }
    }

    // 区块的公共更新标签沿用空标签。私有包只含这一名收件人的颜色状态。
    @Override public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet,
                                        HolderLookup.Provider registries) {
        if (level == null || !level.isClientSide || !packet.getTag().getBoolean("Viewed") || viewedByLocalPlayer) return;
        viewedByLocalPlayer = true;
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }
}
