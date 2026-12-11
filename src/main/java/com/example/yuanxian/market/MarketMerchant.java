package com.example.yuanxian.market;

import com.example.yuanxian.item.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

final class MarketMerchant implements Merchant {
    private final MerchantOffers offers = new MerchantOffers();
    private final ServerLevel level;
    private final BlockPos pos;
    private final BlockState counter;
    private Player customer;

    static void open(ServerPlayer player, BlockPos pos, Block block, MarketContent.Shop shop) {
        var merchant = new MarketMerchant(player, pos, shop);
        var title = block instanceof StreetBlock ? Component.literal(shop.name()) : Component.translatable(block.getDescriptionId());
        player.openMenu(new SimpleMenuProvider((id, inventory, viewer) -> new MerchantMenu(id, inventory, merchant) {
            @Override
            public ItemStack quickMoveStack(Player player, int index) {
                if (index != RESULT_SLOT) return super.quickMoveStack(player, index);
                // The vanilla result shortcut plays sound by casting Merchant to Entity.
                var slot = getSlot(RESULT_SLOT);
                if (!stillValid(player) || !slot.hasItem()) return ItemStack.EMPTY;
                ItemStack remaining = slot.getItem();
                ItemStack original = remaining.copy();
                if (!moveItemStackTo(remaining, 3, slots.size(), true)) return ItemStack.EMPTY;
                slot.onQuickCraft(remaining, original);
                if (remaining.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
                else slot.setChanged();
                slot.onTake(player, remaining);
                return original;
            }
        }, title)).ifPresent(id -> player.sendMerchantOffers(id, merchant.offers, 1, 0, false, false));
    }

    private MarketMerchant(ServerPlayer player, BlockPos pos, MarketContent.Shop shop) {
        this.customer = player;
        this.level = player.serverLevel();
        this.pos = pos.immutable();
        this.counter = level.getBlockState(pos);
        for (var row : shop.offers()) {
            var id = ResourceLocation.parse(row.get(0).getAsString());
            var item = BuiltInRegistries.ITEM.get(id);
            if (!BuiltInRegistries.ITEM.containsKey(id)) throw new IllegalStateException("Unknown market product " + id);
            offers.add(new MerchantOffer(new ItemCost(ModItems.LOW_GRADE_SPIRIT_STONE.get(), row.get(2).getAsInt()),
                    new ItemStack(item, row.get(1).getAsInt()), Integer.MAX_VALUE, 0, 0F));
        }
    }
    @Override public void setTradingPlayer(Player player) { customer = player; }
    @Override public Player getTradingPlayer() {
        if (customer == null || !customer.isAlive() || customer.level() != level
                || customer.distanceToSqr(Vec3.atCenterOf(pos)) > 64 || level.getBlockState(pos) != counter) return null;
        return customer;
    }
    @Override public MerchantOffers getOffers() { return offers; }
    @Override public void overrideOffers(MerchantOffers offers) { }
    @Override public void notifyTrade(MerchantOffer offer) {
        offer.increaseUses();
        level.playSound(null, pos, getNotifyTradeSound(), SoundSource.BLOCKS, 1, 1);
    }
    @Override public void notifyTradeUpdated(ItemStack stack) { }
    @Override public int getVillagerXp() { return 0; }
    @Override public void overrideXp(int experience) { }
    @Override public boolean showProgressBar() { return false; }
    @Override public SoundEvent getNotifyTradeSound() { return SoundEvents.VILLAGER_YES; }
    @Override public boolean isClientSide() { return false; }
}
