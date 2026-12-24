package com.example.yuanxian.market;

import com.example.yuanxian.kitchen.FoodTier;
import com.example.yuanxian.kitchen.KitchenFoodItem;
import com.example.yuanxian.sim.runtime.commerce.CommerceIntentPayload;
import com.example.yuanxian.sim.runtime.commerce.CommerceMenus;
import com.example.yuanxian.spiritstone.SpiritStoneSources;
import com.example.yuanxian.spiritstone.SpiritStoneStorage;
import com.example.yuanxian.spiritstone.WalletMenu;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class MarketMenu extends WalletMenu {
    public record Price(ItemStack coin, int count) {
        public BigInteger total(int lots) { return BigInteger.valueOf(count).multiply(BigInteger.valueOf(lots)); }
    }
    public record Offer(ItemStack product, List<Price> prices) {
        public int maxLots() { return Math.min(CommerceIntentPayload.MAX_QUANTITY, 36 * product.getMaxStackSize() / product.getCount()); }
    }
    private record Counter(ServerLevel level, BlockPos pos, BlockState state) {}
    private final Counter counter;
    private final long token;
    private final List<Offer> offers;

    static void open(ServerPlayer player, BlockPos pos, Block block, MarketCatalog.Shop shop) {
        var level = player.serverLevel();
        var counter = new Counter(level, pos.immutable(), level.getBlockState(pos));
        var title = block instanceof QuarterBlock ? Component.literal(shop.name()) : Component.translatable(block.getDescriptionId());
        var stock = shop.offers().stream().map(row -> offer(row, shop.tier())).toList();
        long token = player.getRandom().nextLong();
        player.openMenu(new SimpleMenuProvider((id, inventory, viewer) ->
                new MarketMenu(id, inventory, counter, token, stock), title), buf -> {
            buf.writeLong(token);
            buf.writeVarInt(stock.size());
            for (var offer : stock) {
                ItemStack.STREAM_CODEC.encode(buf, offer.product());
                buf.writeVarInt(offer.prices().size());
                for (var price : offer.prices()) {
                    ItemStack.STREAM_CODEC.encode(buf, price.coin());
                    buf.writeVarInt(price.count());
                }
            }
        });
    }

    private static Offer offer(MarketCatalog.Offer row, int tier) {
        var product = item(row.item()).copyWithCount(row.count());
        if (product.getCount() > product.getMaxStackSize()) throw new IllegalStateException("街市商品单份过多：" + row.item());
        if (product.getItem() instanceof KitchenFoodItem || product.getItem() instanceof MarketFoodItem) {
            FoodTier.apply(product, tier);
        }
        return new Offer(product, row.payments().stream().map(price -> new Price(item(price.item()), price.count())).toList());
    }

    private static ItemStack item(ResourceLocation id) {
        return BuiltInRegistries.ITEM.getOptional(id)
                .orElseThrow(() -> new IllegalStateException("未知街市物品：" + id)).getDefaultInstance();
    }

    public MarketMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, null, buf.readLong(), readOffers(buf));
    }

    private static List<Offer> readOffers(RegistryFriendlyByteBuf buf) {
        int count = buf.readVarInt();
        if (count <= 0 || count > CommerceIntentPayload.MAX_SELECTIONS) throw new IllegalArgumentException("街市货单长度错误");
        var offers = new ArrayList<Offer>(count);
        for (int i = 0; i < count; i++) {
            var product = ItemStack.STREAM_CODEC.decode(buf);
            int size = buf.readVarInt();
            if (size < 1 || size > com.example.yuanxian.spiritstone.SpiritStoneDenominations.get().tiers().size()) {
                throw new IllegalArgumentException("街市售价品级错误");
            }
            var prices = new ArrayList<Price>(size);
            for (int j = 0; j < size; j++) prices.add(new Price(ItemStack.STREAM_CODEC.decode(buf), buf.readVarInt()));
            offers.add(new Offer(product, List.copyOf(prices)));
        }
        return List.copyOf(offers);
    }

    private MarketMenu(int id, Inventory inventory, Counter counter, long token, List<Offer> offers) {
        super(CommerceMenus.MARKET.get(), id, inventory, 0, 0, -1);
        this.counter = counter;
        this.token = token;
        this.offers = offers;
    }

    @Override protected boolean showsInventory() { return false; }
    public List<Offer> offers() { return offers; }
    public long token() { return token; }

    @Override public boolean stillValid(Player player) {
        return super.stillValid(player) && (player.level().isClientSide() || counter != null
                && player.level() == counter.level() && player.distanceToSqr(Vec3.atCenterOf(counter.pos())) <= 64
                && counter.level().getBlockState(counter.pos()) == counter.state());
    }

    public void buy(ServerPlayer player, CommerceIntentPayload intent) {
        if (player.containerMenu != this || intent.menuId() != containerId || intent.token() != token
                || intent.sequence() != sequence() || !stillValid(player) || intent.offer() >= offers.size()) return;
        var offer = offers.get(intent.offer());
        int lots = intent.quantity();
        if (lots > offer.maxLots() || !getCarried().isEmpty()) return;
        var payment = SpiritStoneSources.open(player);
        var plan = payment.copies();
        // Multiply the quoted denominations, never silently exchange a different grade for a bulk order.
        for (var price : offer.prices()) {
            if (!SpiritStoneStorage.remove(plan, SpiritStoneStorage.ordinary(price.coin()), price.total(lots))) {
                finish(Result.SHORT);
                return;
            }
        }
        var product = offer.product();
        if (SpiritStoneStorage.insertLoose(plan, product, product.getCount() * lots, 36) != 0) {
            finish(Result.FULL);
            return;
        }
        if (!payment.commit(plan)) {
            finish(Result.CHANGED);
            return;
        }
        finish(Result.BOUGHT);
        counter.level().playSound(null, counter.pos(), SoundEvents.VILLAGER_YES, SoundSource.BLOCKS, 1, 1);
    }
}
