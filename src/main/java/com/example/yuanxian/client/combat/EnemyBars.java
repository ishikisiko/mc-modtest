package com.example.yuanxian.client.combat;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.combat.network.ObservationState;
import com.example.yuanxian.combat.network.PoiseState;
import com.example.yuanxian.cultivation.observation.ObservationRules;
import com.example.yuanxian.combat.runtime.PoiseRules;
import com.example.yuanxian.entity.beast.BeastEntity;
import com.example.yuanxian.entity.beast.EliteGuard;
import com.example.yuanxian.entity.beast.YanDengzhenEntity;
import com.example.yuanxian.entity.beast.ZhuJiuyinEntity;
import com.example.yuanxian.entity.npc.NpcEntity;
import it.unimi.dsi.fastutil.ints.Int2FloatOpenHashMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.joml.Vector4f;

/** 观察和命中共用头顶坐标。观察不触发血条、失衡条和掉血动画。 */
@EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
final class EnemyBars {
    private static final double RANGE = 24;
    private static final Map<Integer, EnemyBar> BARS = new HashMap<>();
    private static final Map<Integer, ObservationState.Entry> READINGS = new HashMap<>();
    private static int expires;
    private record Marker(float x, float y, double distance, boolean near, EnemyBar bar, Component label) { }
    private static final List<Marker> MARKERS = new ArrayList<>();
    private record LabelBounds(int left, int right, int top, int bottom) { }

    /** 上一刻的血量比例，用来给第一次命中留出掉血拖尾。 */
    private static Int2FloatOpenHashMap healthBefore = new Int2FloatOpenHashMap();
    private static ClientLevel level;
    private static long lastFrame;
    private static float seconds;

    private EnemyBars() { }

    static void install() {
        PoiseState.install(EnemyBars::receive);
        ObservationState.install(EnemyBars::observe);
        com.example.yuanxian.combat.network.DamageNumber.install(DamageNumbers::receive);
    }

    static void register(RegisterGuiLayersEvent event) {
        event.registerBelow(VanillaGuiLayers.CROSSHAIR,
                ResourceLocation.fromNamespaceAndPath(YuanxianMod.MOD_ID, "enemy_bars"), EnemyBars::render);
    }

    private static boolean eligible(Minecraft mc, Mob mob) {
        return !(mob instanceof EnderDragon) && !(mob instanceof WitherBoss)
                && !(mob instanceof OwnableEntity pet && mc.player.getUUID().equals(pet.getOwnerUUID()));
    }

    private static EnemyBar open(Mob mob, float before) {
        boolean boss = (mob instanceof BeastEntity beast && EliteGuard.isElite(beast))
                || (!(mob instanceof NpcEntity) && PoiseRules.get().boss(EntityType.getKey(mob.getType())));
        return BARS.computeIfAbsent(mob.getId(), id -> new EnemyBar(before, boss));
    }

    private static float health(Mob mob) {
        return mob.getMaxHealth() <= 0 ? 0 : Math.clamp(mob.getHealth() / mob.getMaxHealth(), 0, 1);
    }

    private static boolean observing(Minecraft mc) {
        return mc.player != null && mc.player.isAlive() && mc.player.isShiftKeyDown()
                && !mc.player.isSpectator() && mc.getCameraEntity() == mc.player;
    }

    private static void observe(ObservationState state) {
        var mc = Minecraft.getInstance();
        if (!observing(mc) || level == null || mc.level != level || state.observerId() != mc.player.getId()
                || !state.dimension().equals(level.dimension().location())) return;
        if (state.first()) READINGS.clear();
        for (var entry : state.entries()) READINGS.put(entry.entityId(), entry);
        expires = mc.player.tickCount + ObservationRules.bundled().refreshTicks() * 2;
    }

    private static void receive(PoiseState state) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.level != level || mc.player == null
                || !(mc.level.getEntity(state.entityId()) instanceof Mob mob)) return;
        var bar = BARS.get(mob.getId());
        if (bar == null) {
            if (state.attackerId() != mc.player.getId() || !eligible(mc, mob)) return;
            bar = open(mob, healthBefore.getOrDefault(mob.getId(), health(mob)));
        }
        bar.poise(state.lost(), state.stun() / 20F, state.guard() / 20F, state.slowMove());
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.level != level) {
            DamageNumbers.clear();
            BARS.clear();
            READINGS.clear();
            MARKERS.clear();
            healthBefore.clear();
            level = mc.level;
        }
        if (!observing(mc) || mc.player.tickCount >= expires) READINGS.clear();
        if (level == null || mc.player == null || mc.isPaused()) return;
        var now = new Int2FloatOpenHashMap();
        for (var entity : level.entitiesForRendering()) {
            if (!(entity instanceof Mob mob)) continue;
            int id = mob.getId();
            float health = health(mob), before = healthBefore.getOrDefault(id, health);
            now.put(id, health);
            var bar = BARS.get(id);
            if (bar == null) {
                var source = mob.getLastDamageSource();
                if (source == null || source.getEntity() != mc.player || !mob.isAlive() && health >= before
                        || !eligible(mc, mob)) continue;
                bar = open(mob, before);
            }
            bar.health(health);
            bar.visible = mc.player.distanceToSqr(mob) <= RANGE * RANGE && !mob.isInvisibleTo(mc.player)
                    && mc.player.hasLineOfSight(mob);
        }
        healthBefore = now;
        BARS.entrySet().removeIf(entry -> entry.getValue().done() || !(level.getEntity(entry.getKey()) instanceof Mob));
    }

    @SubscribeEvent
    static void capture(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        var mc = Minecraft.getInstance();
        long now = Util.getNanos();
        float dt = lastFrame == 0 || mc.isPaused() ? 0 : Math.clamp((now - lastFrame) * 1.0E-9F, 0, .1F);
        lastFrame = now;
        seconds = (seconds + dt) % 3600;
        MARKERS.clear();
        if (mc.level != level || level == null || mc.player == null) return;
        DamageNumbers.capture(event, dt);
        if (BARS.isEmpty() && READINGS.isEmpty()) return;
        var rules = PoiseRules.get();
        BARS.forEach((id, bar) -> {
            if (!(level.getEntity(id) instanceof Mob mob)) return;
            boolean slow = mob instanceof BeastEntity beast
                    && beast.shownMove().filter(move -> move.windupTicks() >= rules.heavyWindup()).isPresent();
            bar.advance(dt, mob.isAlive(), slow, rules.heavyFactor());
            project(event, mob, bar);
        });
        for (int id : READINGS.keySet()) {
            if (!BARS.containsKey(id) && level.getEntity(id) instanceof LivingEntity target) project(event, target, null);
        }
    }

    private static void project(RenderLevelStageEvent event, LivingEntity target, EnemyBar bar) {
        var mc = Minecraft.getInstance();
        var reading = READINGS.get(target.getId());
        Component label = reading != null && target.getUUID().equals(reading.uuid()) && target.isAlive()
                && !target.isInvisibleTo(mc.player) && observing(mc) ? reading.label() : null;
        if (bar == null && label == null) return;
        // 碰撞体只覆盖躯干，预留冠、石阶及上层角灯的高度。
        double height = target instanceof YanDengzhenEntity ? 4.68
                : target instanceof ZhuJiuyinEntity ? 9.45 : target.getBbHeight();
        double lift = height + (target.shouldShowName() || target instanceof Player ? .75 : .26);
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var at = target.getPosition(partial).add(0, lift, 0).subtract(event.getCamera().getPosition());
        var clip = new Vector4f((float) at.x, (float) at.y, (float) at.z, 1);
        event.getModelViewMatrix().transform(clip);
        event.getProjectionMatrix().transform(clip);
        if (clip.w <= .05F) return;
        double distance = at.length();
        boolean near = distance < (bar == null || bar.near ? 5.5 : 4.5);
        if (bar != null) bar.near = near;
        MARKERS.add(new Marker(clip.x / clip.w, clip.y / clip.w, distance, near, bar, label));
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        var mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.level != level || mc.player == null) return;
        DamageNumbers.render(g);
        if (MARKERS.isEmpty()) return;
        boolean health = EnemyBarConfig.health(), poise = EnemyBarConfig.poise();
        var window = mc.getWindow();
        int width = window.getWidth(), height = window.getHeight();
        float toGui = (float) (1 / window.getGuiScale());
        MARKERS.sort(Comparator.comparingDouble(Marker::distance).reversed());
        var labels = new ArrayList<LabelBounds>();
        for (Marker marker : MARKERS) {
            int x = Math.round((marker.x * .5F + .5F) * width);
            int y = Math.round((.5F - marker.y * .5F) * height);
            // 按屏幕像素取整格。1080p 下近处 3 像素一格，离开 5 格后 2 像素一格。
            int unit = Math.max(1, Math.round(height / (marker.near ? 360F : 540F)));
            if (Math.abs(x - width / 2) > width / 2 + 80 * unit || y < -20 * unit || y > height + 28 * unit) continue;
            var pose = g.pose();
            pose.pushPose();
            pose.scale(toGui, toGui, 1);
            pose.translate(x, y, 0);
            pose.scale(unit, unit, 1);
            var bar = marker.bar;
            if (bar != null && (health || poise))
                g.drawManaged(() -> EnemyBarPainter.paint(g, bar, health, poise, seconds));
            if (marker.label != null && observing(mc)) {
                boolean hasHealth = bar != null && health && !bar.boss && bar.healthAlpha > .01F;
                boolean hasPoise = bar != null && poise && bar.poiseAlpha > .01F;
                int bottom = y - (hasHealth ? 16 : hasPoise ? 9 : 2) * unit;
                int halfWidth = (mc.font.width(marker.label) + 2) * unit / 2;
                int labelHeight = (mc.font.lineHeight + 1) * unit;
                // 已放置的范围按下缘从低到高排列，遇到重叠时将新读数往上挪一行。
                for (var placed : labels) {
                    if (x + halfWidth > placed.left && x - halfWidth < placed.right
                            && bottom > placed.top && bottom - labelHeight < placed.bottom) bottom = placed.top;
                }
                var bounds = new LabelBounds(x - halfWidth, x + halfWidth, bottom - labelHeight, bottom);
                int index = 0;
                while (index < labels.size() && labels.get(index).bottom > bottom) index++;
                labels.add(index, bounds);
                g.drawCenteredString(mc.font, marker.label, 0, Math.floorDiv(bounds.top - y, unit), 0xFFFFE6AA);
            }
            pose.popPose();
        }
    }
}
