package com.example.yuanxian.entity.beast;

import com.example.yuanxian.boss.BossBarPresentation;
import com.example.yuanxian.sim.runtime.WorldSimText;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** 野树的精英守兽。永久体型修饰随实体同步、存档，血条只在有人追踪时存在。 */
public final class EliteGuard {
    private static final ResourceLocation ELITE = ResourceLocation.parse("yuanxian:orchard_elite");

    public static boolean isElite(BeastEntity beast) {
        return beast.getAttributes().hasModifier(Attributes.SCALE, ELITE);
    }

    /** 在分配出生境界前标记，攻防与气血统一由 MonsterGrowthRules 的精英曲线计算。 */
    public static void promote(BeastEntity beast, double scale) {
        if (isElite(beast)) return;
        beast.getAttribute(Attributes.SCALE).addPermanentModifier(
                new AttributeModifier(ELITE, scale - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        beast.refreshDimensions();
        beast.setCustomName(Component.translatable("entity.yuanxian.orchard.elite", beast.getType().getDescription()));
    }

    private final Set<ServerPlayer> tracked = new HashSet<>();
    private final ServerBossEvent bar;

    EliteGuard(BeastEntity beast) {
        var realm = beast.wildernessBirth().map(birth -> WorldSimText.stage(
                ResourceLocation.parse(birth.realm().realmId()).getPath(), birth.realm().stage())).orElseGet(Component::empty);
        var name = Component.translatable(BossBarPresentation.ELITE_KEY, beast.getName(), realm);
        bar = new ServerBossEvent(name, BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
    }

    void track(ServerPlayer player) {
        tracked.add(player);
    }

    boolean untrack(ServerPlayer player) {
        tracked.remove(player);
        bar.removePlayer(player);
        return tracked.isEmpty();
    }

    void update(BeastEntity beast) {
        bar.setProgress(Mth.clamp(beast.getHealth() / beast.getMaxHealth(), 0, 1));
        double range = beast.getAttributeValue(Attributes.FOLLOW_RANGE);
        for (var player : tracked) {
            // 院墙和上下层隔开时不提前亮血条，锁定的目标绕到树后仍可读血量。
            if (player.isAlive() && !player.isSpectator() && player.level() == beast.level()
                    && beast.distanceToSqr(player) <= range * range
                    && (beast.getTarget() == player || beast.getSensing().hasLineOfSight(player))) {
                bar.addPlayer(player);
            } else {
                bar.removePlayer(player);
            }
        }
    }

    void close() {
        bar.removeAllPlayers();
        tracked.clear();
    }
}
