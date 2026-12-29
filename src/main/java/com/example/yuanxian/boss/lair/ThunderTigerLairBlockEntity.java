package com.example.yuanxian.boss.lair;

import com.example.yuanxian.block.ModBlockEntities;
import com.example.yuanxian.cultivation.time.CultivationCalendarSavedData;
import com.example.yuanxian.entity.beast.ThunderTigerEntity;
import com.example.yuanxian.ruins.BattleReceipts;
import com.example.yuanxian.ruins.RuinRules.Pos;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** One saved boss slot per natural lair, renewed monthly. Never interprets an unloaded entity as a defeat. */
public final class ThunderTigerLairBlockEntity extends BlockEntity {
    private LairProgress progress = new LairProgress("DORMANT", null, LairProgress.NEVER);
    public ThunderTigerLairBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.THUNDER_TIGER_LAIR.get(), pos, state);
    }
    private BlockPos target(Pos pos) {
        int turns = switch (getBlockState().getValue(ThunderTigerLairAnchorBlock.FACING)) {
            case EAST -> 1; case SOUTH -> 2; case WEST -> 3; default -> 0;
        };
        var delta = pos.subtract(ThunderTigerLairRules.get().anchor()).rotate(turns);
        return worldPosition.offset(delta.x(), delta.y(), delta.z());
    }
    public void tick() {
        if (!(level instanceof ServerLevel server)) return;
        var rules = ThunderTigerLairRules.get();
        if (server.getGameTime() % rules.tickInterval() != 0
                || progress.state() == LairProgress.State.DORMANT) return;
        var receipts = BattleReceipts.get(server);
        long month = CultivationCalendarSavedData.month(server);
        if (progress.state() == LairProgress.State.ACTIVE) {
            UUID id = progress.boss();
            switch (receipts.status(id)) {
                case "dead" -> { progress.died(id, month); receipts.forget(id); setChanged(); }
                case "retry" -> { progress.retry(id); receipts.forget(id); setChanged(); }
                default -> { /* Alive, unloaded or unknown identities retain the occupied slot. */ }
            }
        }
        if (progress.renew(month)) setChanged();
        if (progress.state() != LairProgress.State.READY || server.getDifficulty() == Difficulty.PEACEFUL) return;
        BlockPos trigger = target(rules.trigger());
        boolean playerNear = server.players().stream().anyMatch(player -> player.isAlive() && !player.isSpectator()
                && !player.isCreative() && player.distanceToSqr(trigger.getCenter()) <= rules.triggerRadius() * rules.triggerRadius());
        if (!playerNear) return;
        BlockPos home = target(rules.spawn());
        List<BlockPos> pillars = rules.pillars().stream().map(this::target).toList();
        if (!server.hasChunkAt(home) || pillars.stream().anyMatch(p -> !server.hasChunkAt(p))) return;
        var entity = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("yuanxian", "thunder_tiger")).create(server);
        if (!(entity instanceof ThunderTigerEntity boss)) return;
        boolean placed = tryPosition(server, boss, home);
        for (var alternative : rules.fallbackSpawns()) {
            if (placed) break;
            placed = tryPosition(server, boss, target(alternative));
        }
        if (!placed) return;
        boss.setPersistenceRequired();
        boss.setCanPickUpLoot(false);
        boss.bindLair(home, pillars);
        boss.addTag("thunder_tiger_lair_boss");
        boss.getPersistentData().putLong("yuanxian:thunder_tiger_lair_anchor", worldPosition.asLong());
        UUID id = boss.getUUID();
        if (!progress.bind(id)) return;
        receipts.register(id);
        setChanged();
        if (!server.addFreshEntity(boss)) {
            progress.retry(id);
            receipts.forget(id);
            setChanged();
        }
    }

    /** Only the initial position can move. Leash, pillar checks and the saved encounter stay anchored to home. */
    private static boolean tryPosition(ServerLevel server, ThunderTigerEntity boss, BlockPos at) {
        if (!server.hasChunkAt(at)) return false;
        boss.moveTo(at.getX() + .5, at.getY(), at.getZ() + .5, 180, 0);
        var body = boss.getSpawnOccupiedBounds();
        int minX = Mth.floor(body.minX), maxX = Mth.floor(body.maxX - 1.0E-7);
        int minZ = Mth.floor(body.minZ), maxZ = Mth.floor(body.maxZ - 1.0E-7);
        if (!server.hasChunksAt(minX - 1, minZ - 1, maxX + 1, maxZ + 1)) return false;
        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) {
            var floor = new BlockPos(x, at.getY() - 1, z);
            if (!server.getBlockState(floor).isCollisionShapeFullBlock(server, floor)) return false;
        }
        return server.noCollision(boss, body) && !server.containsAnyLiquid(body)
                && server.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, body,
                        entity -> entity.isAlive() && !entity.isSpectator()).isEmpty();
    }
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("LairState", progress.state().name());
        if (progress.boss() != null) tag.putUUID("Boss", progress.boss());
        if (progress.state() == LairProgress.State.CLEARED) tag.putLong("ClearedMonth", progress.clearedMonth());
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        progress = new LairProgress(tag.getString("LairState"), tag.hasUUID("Boss") ? tag.getUUID("Boss") : null,
                tag.contains("ClearedMonth") ? tag.getLong("ClearedMonth") : LairProgress.NEVER);
    }
}
