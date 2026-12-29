package com.example.yuanxian.entity.flight;

import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.tribulation.TribulationManager;
import com.example.yuanxian.enchanting.SealRune;
import com.example.yuanxian.entity.ModEntities;
import com.example.yuanxian.entity.RideableFlyingSwordEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** 唤剑的唯一入口：手里右键、半空唤剑和御空耗尽时的接引都走这里。 */
public final class FlyingSwordLaunch {
    private static final String MESSAGE = "message.yuanxian.flying_sword.";

    private FlyingSwordLaunch() { }

    /** 成功返回 null，否则返回给玩家看的原因。物品只在真正骑上之后才扣走。 */
    public static Component launch(ServerPlayer p, ItemStack stack) {
        var tier = SwordTier.of(stack);
        if (tier == null || FlyingSwordInventory.occupied(p)) return message("unable");
        boolean surface = tier.skims() && p.isInWater() && !p.isUnderWater();
        if (!FlyingSwordAuthority.mayLaunch(p.isAlive(), p.isSpectator(), p.isPassenger(), p.isSleeping(),
                p.onGround() || surface || tier.midair() && !p.isFallFlying(),
                p.isInLava() || p.isInWaterOrBubble() && !surface, TribulationManager.isActive(p), true))
            return message(TribulationManager.isActive(p) ? "tribulation" : tier.midair() ? "submerged"
                    : tier.skims() ? "footing_water" : "footing");
        if (!p.isCreative() && !reached(p, tier.realm()))
            return Component.translatable(MESSAGE + "realm", Component.translatable(
                    "cultivation.realm.yuanxian." + tier.rules().realm()));
        var flight = FlyingSwordRules.get().flight(tier, SwordRefinement.of(stack), SealRune.JIELING.integer(stack));
        int toll = tier.rules().takeoffCost();
        if (!p.isCreative() && CultivationService.getProfile(p).currentSpiritualPower() < toll + Math.ceil(flight.cruiseCost()))
            return message("qi");
        var level = p.serverLevel();
        var sword = ModEntities.RIDEABLE_FLYING_SWORD.get().create(level);
        if (sword == null) return message("unable");
        boolean airborne = !p.onGround() && !surface;
        var momentum = p.getDeltaMovement();
        sword.moveTo(p.getX(), airborne ? p.getY() - RideableFlyingSwordEntity.RIDER_HEIGHT : p.getY() + .05,
                p.getZ(), p.getYRot(), 0);
        var box = sword.getBoundingBox();
        if (!level.hasChunksAt(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))
                || !level.noBlockCollision(sword, box) || !level.getWorldBorder().isWithinBounds(box)) {
            sword.discard();
            return message("space");
        }
        sword.initializeFlight(p, tier, flight);
        if (airborne) sword.catchRider(momentum);
        p.setShiftKeyDown(false);
        if (!level.addFreshEntity(sword) || !p.startRiding(sword, true)
                || !p.isCreative() && !CultivationService.spendSpiritualPower(p, toll)) {
            sword.discard();
            return message("unable");
        }
        FlyingSwordInventory.take(p, stack, tier);
        p.resetFallDistance();
        return null;
    }

    /** 御空的余量用完了，背包里的太虚飞剑自己来接。 */
    public static boolean catchFalling(ServerPlayer p) {
        var inventory = p.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            var stack = inventory.getItem(i);
            var tier = SwordTier.of(stack);
            if (tier != null && tier.catches()) return launch(p, stack) == null;
        }
        return false;
    }

    private static boolean reached(ServerPlayer p, ResourceLocation realm) {
        var profile = CultivationService.getProfile(p);
        if (!profile.awakened()) return false;
        var realms = p.registryAccess().registryOrThrow(ModCultivationRegistries.REALMS);
        var minimum = realms.get(realm);
        var current = realms.get(profile.realmId());
        return minimum != null && current != null && current.hasStage(profile.stageId())
                && current.sortOrder() >= minimum.sortOrder();
    }

    private static Component message(String id) { return Component.translatable(MESSAGE + id); }
}
