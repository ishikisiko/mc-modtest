package com.example.yuanxian.cultivation.fate;

import com.example.yuanxian.combat.runtime.CombatDamageService;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.fate.MartialLegacy.Form;
import com.example.yuanxian.cultivation.fate.ability.FateAbilityRuntime;
import com.example.yuanxian.item.ModItems;
import com.example.yuanxian.stats.runtime.StatsRuntime;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class MartialRuntime {
    public static final ResourceLocation MUSTER = ResourceLocation.parse("yuanxian:muster");
    public static final ResourceLocation TRUE_FORM = ResourceLocation.parse("yuanxian:true_form");

    private MartialRuntime() {}

    public static boolean equipmentReady(ServerPlayer player, ResourceLocation id) {
        if (MUSTER.equals(id))
            return MartialCombat.holding(player, "spear") && !FateExtras.of(player).martial().warriors().isEmpty();
        return !TRUE_FORM.equals(id) || MartialCombat.holding(player, "fist");
    }

    static void register() {
        MartialRules.get();
        FateAbilityRuntime.registerExecutor(MUSTER, MusterRuntime::prepare);
        FateAbilityRuntime.registerExecutor(TRUE_FORM, BeastFormRuntime::prepare);
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((PlayerEvent.PlayerLoggedInEvent e) -> joined(e));
        bus.addListener((PlayerEvent.PlayerRespawnEvent e) -> joined(e));
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> joined(e));
        bus.addListener((PlayerEvent.StartTracking e) -> {
            if (e.getEntity() instanceof ServerPlayer observer && e.getTarget() instanceof ServerPlayer owner) {
                var state = status(owner);
                if (state.banner() || state.forms() != 0) PacketDistributor.sendToPlayer(observer, state);
                MusterRuntime.tracking(observer, owner);
            }
        });
    }

    private static void joined(PlayerEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sync(player);
    }

    private static MartialNetwork.Status status(ServerPlayer player) {
        var legacy = FateExtras.of(player).martial();
        boolean banner = MartialFate.GENERAL.of(player).isPresent();
        boolean beast = MartialFate.BEAST.of(player).isPresent();
        return new MartialNetwork.Status(player.getUUID(), banner, banner ? legacy.stages() : 0,
                beast ? legacy.known() : 0, beast ? legacy.selected() : Form.WOLF);
    }

    public static void sync(ServerPlayer owner) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(owner, status(owner));
    }

    private static void replace(ServerPlayer player, MartialLegacy next) {
        var state = FateExtras.of(player);
        if (state.martial() == next) return;
        CultivationService.replaceFateExtras(player, state.withMartial(next));
        sync(player);
    }

    public static void claim(ServerPlayer player) {
        var legacy = FateExtras.of(player).martial();
        if (legacy.received() || MartialFate.BEAST.of(player).isEmpty()) return;
        if (!OpeningGift.deliver(player, List.of(new ItemStack(ModItems.BEAST_PATTERN_GAUNTLET.get())))) {
            player.displayClientMessage(Component.literal("背包已满。腾出一格后，再到测灵碑领取兽纹拳套。"), false);
            return;
        }
        replace(player, legacy.claimed());
    }

    static void select(ServerPlayer player, Form form) {
        if (!FateActors.valid(player) || MartialFate.BEAST.of(player).isEmpty()) return;
        replace(player, FateExtras.of(player).martial().select(form));
    }

    private static ServerPlayer wielder(LivingEntity target, DamageSource source, String family) {
        if (!(source.getEntity() instanceof ServerPlayer player) || source.getDirectEntity() != player
                || !FateActors.valid(player) || CombatDamageService.isDerivedHit(target)
                || CombatDamageService.isResolvingElementalAffinity(target)
                || CombatDamageService.weaponFamilyForHit(target, source).filter(family::equals).isEmpty()
                || !MartialCombat.holding(player, family)) return null;
        return player;
    }

    /** 由首领自己的弱点判定调用，只在这次攻击造成真实伤害之后领悟。 */
    public static void weakPoint(LivingEntity boss, DamageSource source, Form form) {
        var player = wielder(boss, source, "fist");
        if (player == null || MartialFate.BEAST.of(player).isEmpty()) return;
        var legacy = FateExtras.of(player).martial();
        if (form.known(legacy.known())) return;
        replace(player, legacy.learn(form));
        player.displayClientMessage(Component.literal("领悟了" + form.title + "，已切换《真形拳》。" + form.effect), false);
    }

    /** 掉落事件晚于死亡取消判定，且仍在本次武器主击的归属范围内。 */
    static void defeated(LivingEntity enemy, DamageSource source) {
        var player = wielder(enemy, source, "spear");
        if (player == null || MartialFate.GENERAL.of(player).isEmpty()
                || !(enemy instanceof Enemy || enemy instanceof ServerPlayer
                || enemy instanceof com.example.yuanxian.entity.npc.NpcEntity)) return;
        var rules = FateReworkRules.get();
        var realm = CultivationService.getProfile(player).realmId();
        int stage = rules.stage(realm);
        int defeated = enemy instanceof ServerPlayer other ? rules.stage(CultivationService.getProfile(other).realmId())
                : StatsRuntime.assignedRealm(enemy).map(key -> rules.stage(ResourceLocation.parse(key.realmId()))).orElse(-1);
        var state = FateExtras.of(player).martial();
        if (!state.canRecord(stage, defeated)) return;
        replace(player, state.record(MartialLegacy.Warrior.capture(player, stage)));
        player.displayClientMessage(Component.literal("点将幡留下了你在")
                .append(Component.translatable("cultivation.realm.yuanxian." + realm.getPath())).append("的战影。"), false);
    }

    static void tick(MinecraftServer server) {
        SpearFates.tick(server);
        FistFates.tick(server);
        MusterRuntime.tick(server);
        BeastFormRuntime.tick(server);
    }

    static void clear() {
        SpearFates.clear();
        FistFates.clear();
        MusterRuntime.clear();
        BeastFormRuntime.clear();
    }
}
