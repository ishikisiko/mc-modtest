package com.example.yuanxian.item;

import com.example.yuanxian.aptitude.AptitudeRuntime;
import com.example.yuanxian.combat.runtime.CombatActors;
import com.example.yuanxian.combat.runtime.CombatTargetLock;
import com.example.yuanxian.combat.session.PlumeScreen;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.entity.ModEntities;
import com.example.yuanxian.entity.beast.BeastGeometry;
import com.example.yuanxian.entity.beast.NascentRules;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 首胜手记用资质系统结算。战利品材料只参与合成，成品法器可重复使用。 */
public final class ArenaRelicItem extends Item {
    private enum Kind {
        FUSHAN_FIST_NOTES("fist"), CINNABAR_NOTES("alchemy"), TIDE_SWORD_NOTES("sword"), QINGQIU_FIRE_NOTES("fire"),
        HEAVEN_STAIR_CORE, DAYNIGHT_LAMP, CRACKED_CORPSE_BELL, SOUL_EYE_PLUME, CORPSE_BELL, SOUL_EYE_FAN;

        final String aptitude;
        Kind(String aptitude) { this.aptitude = aptitude; }
        Kind() { this(""); }
        boolean material() { return this == CRACKED_CORPSE_BELL || this == SOUL_EYE_PLUME; }
    }

    private final Kind kind;
    private ArenaRelicItem(Properties properties, Kind kind) {
        super(properties.stacksTo(kind.aptitude.isEmpty() ? 1 : 16).rarity(Rarity.RARE));
        this.kind = kind;
    }

    static List<DeferredItem<ArenaRelicItem>> register(DeferredRegister.Items items) {
        return Arrays.stream(Kind.values()).map(kind -> items.registerItem(kind.name().toLowerCase(Locale.ROOT),
                props -> new ArenaRelicItem(props, kind))).toList();
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        var rules = NascentRules.get().artifacts();
        String message = switch (kind) {
            case FUSHAN_FIST_NOTES, CINNABAR_NOTES, TIDE_SWORD_NOTES, QINGQIU_FIRE_NOTES ->
                    "右击研读，" + AptitudeRuntime.name(kind.aptitude) + "资质提高 " + rules.notesGain() + " 点。";
            case CRACKED_CORPSE_BELL -> "与赤铜锭、下品灵石一同放入工作台，修复役尸铃。";
            case SOUL_EYE_PLUME -> "与竹子、玄铁锭一同放入工作台，制成照魄翎扇。";
            case CORPSE_BELL -> "右击唤出持钺尸将，协助战斗 " + rules.bellDuration() / 20 + " 秒。";
            case SOUL_EYE_FAN -> "右击在身前立起羽屏，拦截迎面飞来的攻击，持续 " + rules.screenDuration() / 20 + " 秒。";
            case HEAVEN_STAIR_CORE -> "右击踏空而起，获得 " + rules.stepDuration() / 20 + " 秒缓降。";
            case DAYNIGHT_LAMP -> "右击获得夜视，照出周围敌人的轮廓，持续 " + rules.lampDuration() / 20 + " 秒。";
        };
        lines.add(Component.literal(message));
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (kind.material()) return InteractionResultHolder.pass(stack);
        if (!(player instanceof ServerPlayer server)) return InteractionResultHolder.sidedSuccess(stack, true);
        if (!server.isAlive() || server.isSpectator() || server.getCooldowns().isOnCooldown(this))
            return InteractionResultHolder.fail(stack);
        var rules = NascentRules.get().artifacts();
        int cooldown;
        switch (kind) {
            case FUSHAN_FIST_NOTES, CINNABAR_NOTES, TIDE_SWORD_NOTES, QINGQIU_FIRE_NOTES -> {
                if (!CultivationService.getProfile(server).awakened()) return fail(server, stack, "开灵后才能研读。");
                if (!AptitudeRuntime.add(server, kind.aptitude, rules.notesGain(), "研读首胜手记"))
                    return fail(server, stack, AptitudeRuntime.name(kind.aptitude) + "资质已达上限。");
                if (!server.getAbilities().instabuild) stack.shrink(1);
                return InteractionResultHolder.success(stack);
            }
            case HEAVEN_STAIR_CORE -> {
                if (server.isPassenger()) return fail(server, stack, "请先离开坐骑。");
                var velocity = server.getDeltaMovement();
                server.setDeltaMovement(velocity.x, rules.stepLift(), velocity.z);
                server.hurtMarked = true;
                server.fallDistance = 0;
                server.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, rules.stepDuration()));
                server.serverLevel().sendParticles(ParticleTypes.CLOUD, server.getX(), server.getY(), server.getZ(), 18, .6, .08, .6, .04);
                cooldown = rules.stepCooldown();
            }
            case DAYNIGHT_LAMP -> {
                server.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, rules.lampDuration()));
                for (var enemy : level.getEntitiesOfClass(LivingEntity.class, server.getBoundingBox().inflate(rules.lampRadius()),
                        e -> e instanceof Enemy && CombatActors.mayHarm(server, e)))
                    enemy.addEffect(new MobEffectInstance(MobEffects.GLOWING, rules.lampDuration(), 0, false, false));
                cooldown = rules.lampCooldown();
            }
            case CORPSE_BELL -> {
                if (!guard(server)) return fail(server, stack, "周围没有能让尸将站稳的空地。");
                cooldown = rules.bellCooldown();
            }
            case SOUL_EYE_FAN -> {
                if (!PlumeScreen.cast(server)) return fail(server, stack, "身前有阻挡，无法展开羽屏。");
                cooldown = rules.screenCooldown();
            }
            default -> { return InteractionResultHolder.pass(stack); }
        }
        server.getCooldowns().addCooldown(this, cooldown);
        level.playSound(null, player.blockPosition(), kind == Kind.CORPSE_BELL ? SoundEvents.BELL_BLOCK
                : SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.4F, 1.15F);
        return InteractionResultHolder.success(stack);
    }

    private static InteractionResultHolder<ItemStack> fail(ServerPlayer player, ItemStack stack, String reason) {
        player.displayClientMessage(Component.literal(reason), true);
        return InteractionResultHolder.fail(stack);
    }

    private static boolean guard(ServerPlayer player) {
        var level = player.serverLevel();
        var guard = ModEntities.TOMB_CORPSE_KING.get().create(level);
        if (guard == null) return false;
        for (int turn : new int[]{0, -60, 60, 180}) {
            var aim = player.position().add(BeastGeometry.forward(player.getYRot() + turn).scale(2.5));
            for (int dy : new int[]{0, 1, -1}) {
                BlockPos foot = BlockPos.containing(aim).above(dy);
                if (!level.hasChunkAt(foot) || !level.getWorldBorder().isWithinBounds(foot)
                        || !level.getBlockState(foot.below()).isSolidRender(level, foot.below())) continue;
                guard.moveTo(foot.getX() + .5, foot.getY(), foot.getZ() + .5, player.getYRot(), 0);
                if (!level.noCollision(guard) || !CombatTargetLock.clear(player, player.getEyePosition(), guard.getEyePosition())) continue;
                guard.guard(player);
                return level.addFreshEntity(guard);
            }
        }
        return false;
    }
}
