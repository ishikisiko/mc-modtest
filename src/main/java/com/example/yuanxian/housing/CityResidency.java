package com.example.yuanxian.housing;

import com.example.yuanxian.entity.ModEntities;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.worldplan.capital.CapitalCity;
import com.example.yuanxian.worldplan.runtime.PlannedChunkGenerator;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 城内保留街坊和户籍执事，定居只影响兽潮登记。 */
public final class CityResidency {
    public record Site(CapitalCity city, HousingPlot plot, UUID stewardId) {
        private BlockPos world(BlockPos p) { return p.offset(city.x(), city.originY(), city.z()); }
        public BlockPos origin() { return world(new BlockPos(plot.minX(), plot.floor(), plot.minZ())); }
        public BlockPos steward() { return world(plot.steward()); }
    }
    private static final Map<ServerLevel, List<Site>> SITES = new WeakHashMap<>();
    private CityResidency() {}

    public static List<Site> sites(ServerLevel level) {
        if (level.dimension() != Level.OVERWORLD
                || !(level.getChunkSource().getGenerator() instanceof PlannedChunkGenerator g)) return List.of();
        return SITES.computeIfAbsent(level, ignored -> {
            var result = new ArrayList<Site>();
            for (var city : g.plan().cities()) {
                for (var plot : city.bundle().housingPlots) {
                    String key = level.getSeed() + ":" + city.cityId() + ":" + city.x() + ":" + city.z() + ":" + plot.id();
                    result.add(new Site(city, plot, UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8))));
                }
            }
            return List.copyOf(result);
        });
    }

    public static Optional<Site> registrar(NpcEntity npc) {
        if (!(npc.level() instanceof ServerLevel level) || npc.isLedgerAvatar()) return Optional.empty();
        return sites(level).stream().filter(site -> site.stewardId().equals(npc.getUUID())
                && npc.distanceToSqr(Vec3.atBottomCenterOf(site.steward())) < 1).findFirst();
    }

    static void tick(ServerLevel level) {
        for (var site : sites(level)) {
            BlockPos at = site.steward();
            if (!level.isPositionEntityTicking(at)) continue;
            var existing = level.getEntity(site.stewardId());
            if (existing == null) {
                var npc = ModEntities.CULTIVATOR.get().create(level);
                if (npc == null) throw new IllegalStateException("无法创建户籍执事");
                npc.setUUID(site.stewardId());
                npc.setPersistenceRequired();
                npc.setNoAi(true);
                npc.setInvulnerable(true);
                npc.setCustomName(Component.literal("户籍执事"));
                npc.setCustomNameVisible(true);
                npc.moveTo(at.getX() + .5, at.getY(), at.getZ() + .5, 0, 0);
                if (!level.addFreshEntity(npc)) throw new IllegalStateException("户籍执事加入失败");
            } else if (existing instanceof NpcEntity npc) {
                npc.setNoAi(true);
                npc.setInvulnerable(true);
                npc.setDeltaMovement(Vec3.ZERO);
                if (npc.distanceToSqr(Vec3.atBottomCenterOf(at)) > .01)
                    npc.teleportTo(at.getX() + .5, at.getY(), at.getZ() + .5);
            } else throw new IllegalStateException("户籍执事身份冲突");
        }
    }

    static void clear() { SITES.clear(); }
}
