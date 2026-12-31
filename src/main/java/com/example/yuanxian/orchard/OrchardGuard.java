package com.example.yuanxian.orchard;

import com.example.yuanxian.entity.beast.BeastEntity;
import com.example.yuanxian.entity.beast.EliteGuard;
import com.example.yuanxian.ruins.BattleReceipts;
import com.example.yuanxian.wilderness.BeastBirth;
import com.example.yuanxian.wilderness.WildernessRules;
import com.example.yuanxian.wilderness.runtime.WildernessRuntime;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** 野树按根格绑定一只守兽。守兽所在区块卸载时保留存活回执。 */
final class OrchardGuard {
    private OrchardGuard() {}

    private static UUID id(ServerLevel level, BlockPos pos) {
        String key = "yuanxian:orchard/" + level.getSeed() + "/" + level.dimension().location() + "/" + pos.asLong();
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
    }

    static void watch(ServerLevel level, BlockPos root, BlockState state) {
        var rules = OrchardRules.get().guard();
        UUID id = id(level, root);
        if ("dead".equals(BattleReceipts.get(level).status(id))) {
            if (OrchardPlacement.unlock(level, root, state, NingyuanRootBlock.Phase.WILD)) return;
        } else if (level.getDifficulty() != Difficulty.PEACEFUL && level.getNearestPlayer(root.getX() + .5, root.getY(),
                root.getZ() + .5, rules.triggerRadius(), false) != null) {
            ensureGuard(level, root, state, id);
        }
        level.scheduleTick(root, OrchardContent.ROOT.get(), rules.checkTicks());
    }

    static boolean allowed(ServerLevel level, BlockPos root, BlockState state, Player player) {
        if (level.getDifficulty() == Difficulty.PEACEFUL) return true;
        UUID id = id(level, root);
        if ("dead".equals(BattleReceipts.get(level).status(id))) return true;
        boolean present = ensureGuard(level, root, state, id);
        player.displayClientMessage(Component.literal(present ? "先击败镇守这棵树的妖兽，才能取得胚芽。"
                : "守兽无处落脚，请清理树旁的空地。"), true);
        return false;
    }

    private static boolean ensureGuard(ServerLevel level, BlockPos root, BlockState state, UUID id) {
        var receipts = BattleReceipts.get(level);
        var rules = OrchardRules.get().guard();
        if (level.getEntity(id) instanceof BeastEntity existing) {
            if (!"alive".equals(receipts.status(id))) receipts.register(id);
            boolean idle = existing.getTarget() == null;
            // 大树的根格埋在粗枝中。巡逻和脱战返程共用树下的落脚点，交战时仍以树根限距。
            var home = idle ? patrolCenter(existing, root) : root;
            existing.restrictTo(home, idle ? rules.patrolRadius() : rules.leashRadius());
            if (!root.closerThan(existing.blockPosition(), rules.leashRadius()) && place(level, root, existing, rules)) {
                existing.setTarget(null);
                existing.getNavigation().stop();
            } else if (idle && !home.equals(root) && existing.getNavigation().isDone()
                    && (!existing.isWithinRestriction() || existing.getY() > home.getY())) {
                // 矮栏和粗根就在巡逻半径内。走上去后也要回到树下，避免一直停在栏顶。
                existing.getNavigation().moveTo(home.getX() + .5, home.getY(), home.getZ() + .5, 1);
            }
            return true;
        }
        if ("alive".equals(receipts.status(id))) return true;
        int tier = state.getValue(NingyuanRootBlock.TIER);
        var tree = OrchardRules.get().tier(tier);
        var type = ResourceLocation.parse(tree.guardian());
        if (!(BuiltInRegistries.ENTITY_TYPE.get(type).create(level) instanceof BeastEntity beast)) return false;
        // 先放大，再用实际碰撞箱检查地面、树根和水面。读档时由原版恢复永久属性。
        tree.eliteScale().ifPresent(scale -> EliteGuard.promote(beast, scale));
        if (!place(level, root, beast, rules)) return false;
        beast.setUUID(id);
        beast.setPersistenceRequired();
        // 无州属的普通世界也会长一境树，守兽使用自身的基础属性。
        String profile = WildernessRuntime.regionAt(level, root).orElse("");
        WildernessRules.bundled().region(profile).ifPresent(region -> {
            var realm = switch (tier) {
                case 1 -> region.beast().min();
                case 2 -> region.beast().max();
                default -> region.eliteEncounters().max();
            };
            beast.assignWildernessBirth(new BeastBirth(realm, profile,
                    beast.getBlockX(), beast.getBlockY(), beast.getBlockZ(), false));
        });
        beast.restrictTo(patrolCenter(beast, root), rules.patrolRadius());
        receipts.register(id);
        if (level.addFreshEntity(beast)) return true;
        receipts.forget(id);
        return false;
    }

    private static BlockPos patrolCenter(BeastEntity beast, BlockPos root) {
        return beast.wildernessBirth().map(b -> new BlockPos(b.x(), b.y(), b.z())).orElse(root);
    }

    private static boolean place(ServerLevel level, BlockPos root, BeastEntity beast, OrchardRules.Guard rules) {
        for (int radius = rules.spawnInner(); radius <= rules.spawnOuter(); radius++) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                for (int offset = -radius; offset < radius; offset++) {
                    if (radius * radius + offset * offset > rules.spawnOuter() * rules.spawnOuter()) continue;
                    BlockPos column = root.relative(side, radius).relative(side.getClockWise(), offset);
                    if (!level.isAreaLoaded(column, 2) || !level.isPositionEntityTicking(column)
                            || !level.getWorldBorder().isWithinBounds(column)) continue;
                    for (int dy = 2; dy >= -2; dy--) {
                        BlockPos feet = column.above(dy);
                        BlockPos ground = feet.below();
                        var floor = level.getBlockState(ground);
                        if (floor.is(BlockTags.LEAVES) || NingyuanRootBlock.treeWood(floor)
                                || !floor.isFaceSturdy(level, ground, Direction.UP)) continue;
                        var center = Vec3.atBottomCenterOf(feet);
                        var box = beast.getDimensions(beast.getPose()).makeBoundingBox(center);
                        if (!level.noCollision(box) || level.containsAnyLiquid(box)
                                || !level.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive).isEmpty()) continue;
                        beast.moveTo(center.x, center.y, center.z, 0, 0);
                        return true;
                    }
                }
            }
        }
        return false;
    }

    static void release(ServerLevel level, BlockPos pos) {
        UUID id = id(level, pos);
        BattleReceipts.get(level).forget(id);
        if (level.getEntity(id) instanceof BeastEntity beast && beast.isAlive()) beast.discard();
    }
}
