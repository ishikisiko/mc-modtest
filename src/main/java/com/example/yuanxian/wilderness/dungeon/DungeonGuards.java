package com.example.yuanxian.wilderness.dungeon;

import com.example.yuanxian.entity.beast.BeastEntity;
import com.example.yuanxian.ruins.BattleReceipts;
import com.example.yuanxian.stats.RealmKey;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import com.example.yuanxian.wilderness.BeastBirth;
import com.example.yuanxian.wilderness.WildernessRules;
import com.example.yuanxian.wilderness.dungeon.DungeonLayout.Site;
import com.example.yuanxian.wilderness.dungeon.DungeonProgress.Fight;
import com.example.yuanxian.wilderness.dungeon.DungeonProgress.Slot;
import com.example.yuanxian.wilderness.dungeon.DungeonRules.Combat;
import com.example.yuanxian.wilderness.dungeon.DungeonRules.Rank;
import com.example.yuanxian.wilderness.dungeon.DungeonRules.Room;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

final class DungeonGuards {
    static final String TAG = "yuanxian:dungeon_site";
    static final String ROOM = "yuanxian:dungeon_room";
    private static final ResourceLocation HEALTH = ResourceLocation.parse("yuanxian:dungeon_health");

    record Binding(Site site, Fight fight, Slot slot) {}
    private DungeonGuards() {}

    static Binding binding(LivingEntity mob) {
        if (!(mob.level() instanceof ServerLevel level) || !mob.getPersistentData().contains(TAG)) return null;
        var layout = DungeonRuntime.layout(level);
        if (layout == null) return null;
        String id = mob.getPersistentData().getString(TAG);
        var progress = DungeonData.get(level).find(id);
        if (progress == null) return null;
        var fight = progress.fights.get(mob.getPersistentData().getString(ROOM));
        if (fight == null) return null;
        Slot slot = fight.slot(mob.getUUID());
        if (slot == null || !slot.spawned) return null;
        for (Site site : layout.sites()) if (site.id().equals(id)) return new Binding(site,fight,slot);
        return null;
    }

    static RealmKey realm(long seed, Site site, Slot slot) {
        var region = WildernessRules.bundled().region(site.region()).orElseThrow();
        if (slot.guard.rank() == Rank.BOSS) return region.encounterMax();
        boolean rogue = switch (slot.guard.type()) {
            case "ash_talismanist", "ridge_reaver" -> true;
            default -> false;
        };
        var range = rogue ? region.rogue() : region.beast();
        if (slot.guard.rank() == Rank.ELITE) return range.max();
        int band = site.form().room(slot.source).band();
        int size = range.values().size(), first = band*size/3;
        int count = Math.max(1,(band+1)*size/3-first);
        long input = WildernessRules.mix(seed ^ WildernessRules.mix(site.id().hashCode())
                ^ WildernessRules.mix(slot.source.hashCode()) ^ slot.index);
        return range.values().get(first + Math.floorMod(input,count));
    }

    static String type(Site site, Slot slot) {
        String type = slot.guard.type();
        return switch (type) {
            case "corpse", "bone_archer" -> site.region() + "_" + type;
            default -> type;
        };
    }

    private static EntityType<?> entityType(Site site, Slot slot) {
        var key = ResourceLocation.fromNamespaceAndPath("yuanxian",type(site,slot));
        return BuiltInRegistries.ENTITY_TYPE.getOptional(key).orElseThrow();
    }

    private static void prepare(ServerLevel level, Site site, Combat rules, Fight fight, Mob mob, Slot slot, BlockPos pos) {
        mob.setUUID(slot.id);
        mob.getPersistentData().putString(TAG,site.id());
        mob.getPersistentData().putString(ROOM,fight.room);
        mob.setPersistenceRequired();
        mob.setCanPickUpLoot(false);
        var room = site.form().room(fight.room);
        BlockPos center = room.marker().above();
        var bounds = room.bounds();
        int dx = Math.max(center.getX()-bounds.get(0),bounds.get(3)-center.getX());
        int dz = Math.max(center.getZ()-bounds.get(2),bounds.get(5)-center.getZ());
        mob.restrictTo(site.block(center),(int)Math.ceil(Math.hypot(dx,dz))+rules.leash());
        for (var equipment : EquipmentSlot.values()) mob.setDropChance(equipment,0);
        RealmKey realm = realm(level.getSeed(),site,slot);
        if (slot.guard.rank() == Rank.BOSS && mob instanceof com.example.yuanxian.entity.npc.NpcEntity)
            mob.getPersistentData().putBoolean(com.example.yuanxian.entity.npc.NpcEquipment.FIXED_LOADOUT, true);
        if (mob instanceof BeastEntity beast) {
            beast.assignWildernessBirth(new BeastBirth(realm,site.region(),pos.getX(),pos.getY(),pos.getZ(),false));
        } else {
            StatsRuntime.applyRealm(mob,realm.realmId(),realm.stage());
        }
        double scale = switch (slot.guard.rank()) {
            case REGULAR -> 1;
            case ELITE -> rules.eliteHealth();
            case BOSS -> rules.bossHealth()*rules.healthByParty().get(fight.partySize-1);
        };
        if (scale != 1) {
            var health = mob.getAttribute(Attributes.MAX_HEALTH);
            if (health == null) throw new IllegalStateException("古迹守卫缺少气血属性");
            health.removeModifier(HEALTH);
            health.addPermanentModifier(new AttributeModifier(HEALTH,scale-1,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        if (slot.guard.rank() == Rank.BOSS) {
            mob.setCustomName(Component.literal(site.form().boss()));
            mob.setCustomNameVisible(true);
        } else if (slot.guard.rank() == Rank.ELITE) {
            mob.setCustomName(site.hasLamp(fight.room) ? Component.literal("掌灯校尉")
                    : Component.literal("精英·").append(mob.getType().getDescription()));
        }
        mob.setHealth(slot.health > 0 ? Math.min(slot.health,mob.getMaxHealth()) : mob.getMaxHealth());
    }

    private static boolean safe(ServerLevel level, BlockPos pos, EntityType<?> type, int distance) {
        if (!level.isPositionEntityTicking(pos) || !level.getWorldBorder().isWithinBounds(pos)) return false;
        Vec3 feet = Vec3.atBottomCenterOf(pos);
        for (var player : level.players()) {
            if (!player.isSpectator() && player.distanceToSqr(feet) < (double)distance*distance) return false;
        }
        AABB box = type.getDimensions().makeBoundingBox(feet);
        for (int cx = ((int)Math.floor(box.minX)-1)>>4; cx <= ((int)Math.floor(box.maxX)+1)>>4; cx++)
            for (int cz = ((int)Math.floor(box.minZ)-1)>>4; cz <= ((int)Math.floor(box.maxZ)+1)>>4; cz++)
                if (level.getChunkSource().getChunkNow(cx,cz) == null || !level.areEntitiesLoaded(ChunkPos.asLong(cx,cz)))
                    return false;
        return level.getBlockState(pos.below()).isFaceSturdy(level,pos.below(),Direction.UP)
                && level.noCollision(box) && !level.containsAnyLiquid(box)
                && level.getEntitiesOfClass(LivingEntity.class,box,LivingEntity::isAlive).isEmpty();
    }

    private static BlockPos choose(ServerLevel level, Site site, Combat rules, Room room, Fight fight, Slot slot) {
        var type = entityType(site,slot);
        var points = room.stands();
        boolean incoming = !slot.source.equals(room.id());
        int first = incoming ? 0 : slot.index % points.size();
        BlockPos best = null;
        double closest = Double.POSITIVE_INFINITY;
        boolean atAltar = slot.guard.rank() == Rank.BOSS && !room.relic().isEmpty();
        for (int i = 0; i < points.size(); i++) {
            BlockPos local = points.get((i+first)%points.size());
            BlockPos world = site.block(local);
            if (fight.slots.stream().anyMatch(s -> s.warning > 0 && BlockPos.of(s.position).distSqr(world) < 4)) continue;
            if (!safe(level,world,type,rules.spawnDistance())) continue;
            if (!incoming && !atAltar) return world;
            // 援兵从前门赶到，首领在主坛一侧出场。
            double distance = incoming ? local.getZ()-room.bounds().get(2) : room.relicDistanceSquared(local);
            if (distance < closest) {
                closest = distance;
                best = world;
            }
        }
        return best;
    }

    static int count(Fight fight) {
        int taken = 0;
        for (Slot slot : fight.slots) if (!slot.dead && (slot.spawned || slot.warning > 0)) taken++;
        return taken;
    }

    static int deploy(ServerLevel level, Site site, Fight fight, Room room, Combat rules,
                      List<ServerPlayer> players, int available) {
        int roomSpace = rules.roomLimit()-count(fight);
        for (Slot slot : fight.slots) {
            if (slot.dead || slot.spawned) continue;
            if (slot.warning == 0) {
                if (roomSpace <= 0 || available <= 0 || fight.delay > rules.warning()) continue;
                var pos = choose(level,site,rules,room,fight,slot);
                if (pos == null) {
                    if (level.getGameTime()%rules.hintInterval() == 0)
                        for (var p : players) DungeonRuntime.hint(p,room.name()+"的守位受阻，请离开印石附近并清出空地。");
                    continue;
                }
                slot.position = pos.asLong();
                slot.warning = rules.warning();
                available--;
                roomSpace--;
            }
            var pos = BlockPos.of(slot.position);
            if (slot.warning % 5 == 0) level.sendParticles(ParticleTypes.SOUL,pos.getX()+.5,pos.getY()+.3,
                    pos.getZ()+.5,6,.38,.18,.38,.015);
            if (--slot.warning != 0) continue;
            var type = entityType(site,slot);
            if (!safe(level,pos,type,rules.spawnDistance())) continue;
            if (!(type.create(level) instanceof Mob mob)) throw new IllegalStateException("古迹守卫类型无效 " + type);
            mob.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
            prepare(level,site,rules,fight,mob,slot,pos);
            var receipts = BattleReceipts.get(level);
            slot.spawned = true;
            receipts.register(slot.id);
            if (!level.addFreshEntity(mob)) {
                slot.spawned = false;
                receipts.forget(slot.id);
                continue;
            }
            if (!players.isEmpty()) mob.setTarget(players.getFirst());
        }
        return available;
    }

    static void reconcile(ServerLevel level, Fight fight) {
        var receipts = BattleReceipts.get(level);
        for (Slot slot : fight.slots) {
            if (slot.dead || !slot.spawned) continue;
            String status = receipts.status(slot.id);
            if (status.equals("dead")) {
                slot.dead = true;
                receipts.forget(slot.id);
            } else if (status.equals("retry") && level.getEntity(slot.id) == null) {
                slot.spawned = false;
                receipts.forget(slot.id);
            } else if (status.equals("unknown") && level.getEntity(slot.id) instanceof Mob) {
                receipts.register(slot.id);
            }
        }
    }

    // Deliberately withdraw only observed survivors. A missing UUID may be in an unloaded chunk.
    static void rest(ServerLevel level, Fight fight) {
        if (!fight.paused) DungeonData.get(level).setDirty();
        for (Slot slot : fight.slots) {
            slot.warning = 0;
            if (slot.spawned && !slot.dead && level.getEntity(slot.id) instanceof Mob mob && mob.isAlive()) {
                DungeonData.get(level).setDirty();
                slot.health = mob.getHealth();
                slot.spawned = false;
                BattleReceipts.get(level).forget(slot.id);
                mob.discard();
            }
        }
        fight.paused = true;
    }
}
