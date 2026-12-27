package com.example.yuanxian.talisman;

import com.example.yuanxian.cultivation.CultivationService;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.phys.Vec3;

/** 传送符的服务器校验与结算；可选石碑实现只经接口注入。 */
public final class TalismanTravel {
    /** 只由服务器构造。翻页、确认及传送失败时始终复查最初的手或背包槽。 */
    record Source(InteractionHand hand, int slot) {
        static Source hand(InteractionHand hand) { return new Source(hand, -1); }
        static Source slot(int slot) {
            if (slot < 0 || slot >= Inventory.INVENTORY_SIZE) throw new IllegalArgumentException("符箓槽位越界");
            return new Source(null, slot);
        }
        ItemStack read(Player player) {
            return hand == null ? player.getInventory().getItem(slot) : player.getItemInHand(hand);
        }
    }
    public record WaystoneEntry(UUID id, String name, ResourceLocation dimension, BlockPos pos) { }
    public record Transfer(TravelPoint point, BooleanSupplier perform) { }
    public interface Waystones {
        List<WaystoneEntry> activated(ServerPlayer player);
        Optional<Transfer> prepare(ServerPlayer player, UUID id);
    }
    private static Waystones waystones;
    private TalismanTravel() { }
    public static void installWaystones(Waystones access) { waystones = access; }
    public static boolean waystonesAvailable() { return waystones != null; }
    public static List<WaystoneEntry> activated(ServerPlayer p) {
        return waystones == null ? List.of() : List.copyOf(waystones.activated(p));
    }
    public static boolean usable(ServerPlayer p) {
        return p.getServer() != null && p.getServer().isSameThread() && p.isAlive() && !p.isRemoved()
                && !p.isSpectator() && !p.isPassenger() && !p.isVehicle() && !p.isSleeping();
    }
    static boolean openHome(ServerPlayer p, Source source, int page) {
        ItemStack stack = source.read(p);
        if (!usable(p) || !stack.is(TalismanContent.HOME.get()) || !TalismanRuntime.ready(p, TalismanForm.HOME)) return false;
        if (waystones == null) return refused(p, "回城符需要安装 Waystones 传送石碑模组");
        var entries = activated(p);
        if (entries.isEmpty()) return refused(p, "尚未激活传送石碑，请先亲自激活一块石碑");
        int pages = TalismanTravelMenu.pageCount(entries.size());
        if (page < 0 || page >= pages) return false;
        var shown = TalismanTravelMenu.page(entries, page);
        return p.openMenu(new SimpleMenuProvider((id, inv, viewer) ->
                        new TalismanTravelMenu(id, inv, source, stack, shown, page, pages), Component.literal("回城符：选择石碑")),
                buffer -> TalismanTravelMenu.writePage(buffer, shown, page, pages)).isPresent();
    }
    static boolean home(ServerPlayer p, Source source, UUID id) {
        if (!usable(p) || !source.read(p).is(TalismanContent.HOME.get()) || !TalismanRuntime.ready(p, TalismanForm.HOME)) return false;
        var route = waystones == null ? Optional.<Transfer>empty() : waystones.prepare(p, id);
        if (route.isEmpty()) return refused(p, "石碑未激活、已被拆除或落点不安全，未消耗符箓");
        return payAndTravel(p, source, route.get(), TalismanForm.HOME);
    }
    public static boolean mark(ServerPlayer p, InteractionHand hand) {
        if (!usable(p) || !p.getItemInHand(hand).is(TalismanContent.RECALL.get())) return false;
        var point = TravelPoint.at(p);
        if (!p.onGround() || !safe(p, p.serverLevel(), point))
            return refused(p, "请站在安全的地面上标记，原标记已保留");
        p.setData(TalismanContent.RECALL_MARK.get(), p.getData(TalismanContent.RECALL_MARK.get()).replace(point));
        p.displayClientMessage(Component.literal("闪回地点已更新：" + point.dimension() + " "
                + BlockPos.containing(point.position()).toShortString() + "；标记不消耗符箓"), true);
        return true;
    }
    static boolean recall(ServerPlayer p, Source source) {
        if (!usable(p) || !source.read(p).is(TalismanContent.RECALL.get()) || !TalismanRuntime.ready(p, TalismanForm.RECALL)) return false;
        var mark = p.getData(TalismanContent.RECALL_MARK.get()).point();
        if (mark.isEmpty()) return refused(p, "尚未标记地点，请手持闪回符按 Shift＋右键标记脚下位置");
        var point = mark.get();
        var level = p.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, point.dimension()));
        if (level == null || !safe(p, level, point)) return refused(p, "标记地点已被封堵或不安全，未消耗符箓");
        return payAndTravel(p, source, new Transfer(point,
                () -> p.teleportTo(level, point.x(), point.y(), point.z(), Set.of(), point.yaw(), point.pitch())), TalismanForm.RECALL);
    }

    static boolean enterMine(ServerPlayer p, InteractionHand hand, ServerLevel level, TravelPoint point) {
        if (!usable(p) || !p.getItemInHand(hand).is(TalismanContent.MINE.get())) return false;
        if (!safe(p, level, point)) return refused(p, "矿场落点不安全，已保留入矿符");
        return payAndTravel(p, Source.hand(hand), new Transfer(point,
                () -> p.teleportTo(level, point.x(), point.y(), point.z(), Set.of(), point.yaw(), point.pitch())
                        && p.serverLevel() == level && p.blockPosition().equals(BlockPos.containing(point.position()))), null);
    }

    private static boolean payAndTravel(ServerPlayer p, Source source, Transfer route, TalismanForm form) {
        ItemStack stack = source.read(p), unit = stack.copyWithCount(1);
        boolean activate = form != null; // 开局入矿符不耗灵力，也没有制符冷却。
        boolean consumesItem = !p.getAbilities().instabuild;
        int cost = activate ? TalismanRules.get().use("activation_power") : 0;
        boolean moved = TravelPayment.execute(() -> {
            if (!usable(p) || stack.isEmpty() || source.read(p) != stack) return false;
            if (activate && (!TalismanRuntime.ready(p, form) || !CultivationService.spendSpiritualPower(p, cost))) return false;
            if (consumesItem) stack.shrink(1);
            return true;
        }, route.perform(), () -> {
            if (activate) CultivationService.recoverSpiritualPower(p, cost);
            if (consumesItem) {
                if (source.read(p) == stack) stack.grow(1);
                else if (!p.getInventory().add(unit)) p.drop(unit, false);
            }
        }, () -> {
            if (activate) TalismanContent.startCooldown(p, form);
            if (form == TalismanForm.HOME && source.hand() == null) {
                com.example.yuanxian.quickuse.QuickUseRuntime.afterUse(p, source.slot(), unit.getItem());
            }
            p.fallDistance = 0;
            p.setDeltaMovement(Vec3.ZERO);
            p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, .7F, 1F);
        });
        p.getInventory().setChanged();
        p.containerMenu.broadcastChanges();
        if (!moved) return refused(p, activate ? "传送未完成，符箓与灵力已保留" : "传送未完成，已保留入矿符");
        p.displayClientMessage(Component.literal("已到达目的地"), true);
        return true;
    }
    /** 仅加载目的地身体覆盖的区块，不改地形；检查站立空间、液体、危险方块和脚下支撑。 */
    public static boolean safe(ServerPlayer p, ServerLevel level, TravelPoint point) {
        var body = clearBody(p, level, point);
        return body != null && supported(p, level, body);
    }
    /** Waystones 可能把双格石碑的上半块作为记录位置，原生落点因此比地面高一格半。 */
    public static boolean safeWaystoneArrival(ServerPlayer p, ServerLevel level, TravelPoint point) {
        int halfSteps = TalismanRules.get().landingProbeBlocks() * 2;
        var bodies = new net.minecraft.world.phys.AABB[halfSteps + 1];
        return DescentSafety.supportedWithin(halfSteps, step -> {
            bodies[step] = clearBody(p, level, new TravelPoint(point.dimension(), point.x(), point.y() - step * .5,
                    point.z(), point.yaw(), point.pitch()));
            return bodies[step] != null;
        }, step -> supported(p, level, bodies[step]));
    }
    private static net.minecraft.world.phys.AABB clearBody(ServerPlayer p, ServerLevel level, TravelPoint point) {
        if (!point.valid() || !level.dimension().location().equals(point.dimension())) return null;
        var body = p.getDimensions(Pose.STANDING).makeBoundingBox(point.position());
        if (!level.getWorldBorder().isWithinBounds(body) || body.minY <= level.getMinBuildHeight()
                || body.maxY >= level.getMaxBuildHeight()) return null;
        var low = BlockPos.containing(body.minX, body.minY - 1, body.minZ);
        var high = BlockPos.containing(body.maxX, body.maxY, body.maxZ);
        for (int x = low.getX() >> 4; x <= high.getX() >> 4; x++)
            for (int z = low.getZ() >> 4; z <= high.getZ() >> 4; z++) level.getChunk(x, z);
        for (var at : BlockPos.betweenClosed(low, high)) {
            var state = level.getBlockState(at);
            if (!state.getFluidState().isEmpty() || state.is(BlockTags.FIRE) || state.is(Blocks.MAGMA_BLOCK)
                    || state.is(Blocks.CACTUS) || state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.WITHER_ROSE)
                    || state.is(Blocks.POWDER_SNOW) || CampfireBlock.isLitCampfire(state)) return null;
        }
        return level.noCollision(p, body) ? body : null;
    }
    private static boolean supported(ServerPlayer p, ServerLevel level, net.minecraft.world.phys.AABB body) {
        return level.getBlockCollisions(p, body.move(0, -.6, 0)).iterator().hasNext();
    }
    private static boolean refused(ServerPlayer p, String message) {
        p.displayClientMessage(Component.literal(message), true);
        return false;
    }
}
