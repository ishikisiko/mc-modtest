package com.example.yuanxian.client.hud;

import com.example.yuanxian.client.combat.ClientSwordQi;
import com.example.yuanxian.client.cultivation.ClientCultivationState;
import com.example.yuanxian.client.cultivation.QiBarLayer;
import com.example.yuanxian.cultivation.qi.SpiritualPower;
import com.example.yuanxian.network.MedicineEffectsPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.FastColor;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

import java.util.List;

/** Renders the survival health row using server-synchronized values. */
public final class HealthBarLayer {
    private record BarColors(int track, int dark, int light, int text) {}

    private static final BarColors HEALTH = new BarColors(0xEE231B1A, 0xFF7E292B, 0xFFC56251, 0xFFFFF0D3);
    private static final BarColors WITHER = new BarColors(HEALTH.track(), 0xFF3E3946, 0xFF998499, HEALTH.text());
    private static final BarColors POISON = new BarColors(HEALTH.track(), 0xFF426A35, 0xFF8AA653, HEALTH.text());
    private static final BarColors FROZEN = new BarColors(HEALTH.track(), 0xFF3E6886, 0xFFA4D6E5, HEALTH.text());
    private static final BarColors QI = new BarColors(0xFF152420, 0xFF275C52, 0xFF479988, 0xFFE4FAEB);

    private static int reservedHeight;
    private static List<ItemStack> medicineIcons = List.of();
    private HealthBarLayer() {}

    public static void install() {
        MedicineEffectsPayload.installReceiver(payload -> medicineIcons = payload.pills().stream()
                .map(BuiltInRegistries.ITEM::get).map(ItemStack::new).filter(stack -> !stack.isEmpty()).toList());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> medicineIcons = List.of());
    }

    public static void register(RegisterGuiLayersEvent event) {
        event.replaceLayer(VanillaGuiLayers.PLAYER_HEALTH, HealthBarLayer::render);
        // Keep armor and food on their original shared baseline, then reserve the resource row
        // for air, mount hearts, item names and action text drawn by later vanilla layers.
        event.wrapLayer(VanillaGuiLayers.ARMOR_LEVEL, original -> (g, delta) -> {
            original.render(g, delta);
            if (visible()) Minecraft.getInstance().gui.leftHeight = Math.max(Minecraft.getInstance().gui.leftHeight, reservedHeight);
        });
        event.wrapLayer(VanillaGuiLayers.FOOD_LEVEL, original -> (g, delta) -> {
            if (!QiBarLayer.usesHotbar()) original.render(g, delta);
            if (visible()) {
                var gui = Minecraft.getInstance().gui;
                gui.rightHeight = Math.max(gui.rightHeight, reservedHeight);
            }
        });
    }

    private static boolean visible() {
        var mc = Minecraft.getInstance();
        return mc.level != null && mc.player != null && mc.gameMode != null && mc.gameMode.canHurtPlayer()
                && !mc.options.hideGui && !mc.player.isSpectator() && mc.getCameraEntity() instanceof Player;
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        if (!visible()) return;
        var mc = Minecraft.getInstance();
        var player = (Player)mc.getCameraEntity();
        boolean qiBesideHealth = QiBarLayer.usesHotbar();
        var box = HealthBarLayout.at(g.guiWidth(), g.guiHeight(), Math.max(mc.gui.leftHeight, mc.gui.rightHeight),
                qiBesideHealth);
        reservedHeight = box.reservedHeight();
        double health = player.getHealth(), maximum = player.getMaxHealth(), absorption = player.getAbsorptionAmount();
        if (player == mc.player && player.isAlive()) {
            int iconBottom = (absorption > 0 ? box.headerY() : box.y()) - 2;
            reservedHeight += HudStatusIcons.render(g, medicineIcons, box.x(), iconBottom, box.width());
        }
        boolean low = HealthBarLayout.ratio(health, maximum) <= .25;
        BarColors colors = HEALTH;
        if (player.hasEffect(MobEffects.WITHER)) colors = WITHER;
        else if (player.hasEffect(MobEffects.POISON)) colors = POISON;
        else if (player.isFullyFrozen()) colors = FROZEN;
        int x = box.x(), y = box.y(), w = box.width();
        int border = player.hurtTime > 0 ? 0xFFF4DBB4 : low ? 0xFFE59078 : 0xFFA58C5E;
        int filled = HealthBarLayout.fill(health, maximum, w - 4);
        drawBar(g, x, y, w, filled, HealthBarLayout.balance(health, maximum), border, colors);
        if (absorption > 0) {
            String shield = "+" + HealthBarLayout.number(absorption);
            text(g, shield, x + w / 2, box.headerY(), w / 2, 0xFFE0BB72, false);
            g.fill(x, box.absorptionY(), x + w, box.absorptionY() + 2, 0xDD18251E);
            g.fill(x, box.absorptionY(), x + HealthBarLayout.fill(absorption, maximum, w), box.absorptionY() + 2, 0xFFD6B669);
        }
        if (qiBesideHealth) {
            ClientCultivationState.snapshot().ifPresent(snapshot -> {
                long cap = SpiritualPower.cap(mc.level.registryAccess(), snapshot.profile(), snapshot.fates())
                        + com.example.yuanxian.equipment.immortal.ArmorSetEquipment.spiritBonus(mc.player, snapshot.profile());
                renderQi(g, box, snapshot.profile().currentSpiritualPower(), cap);
            });
        }
    }

    private static void renderQi(GuiGraphics g, HealthBarLayout box, long current, long maximum) {
        int x = box.qiX(), width = box.width();
        int border = ClientSwordQi.recentlyRefused() ? 0xFFD7B778 : 0xFF83A693;
        int filled = HealthBarLayout.fill(current, maximum, width - 4);
        drawBar(g, x, box.y(), width, filled, current + " / " + maximum, border, QI);
        double charge = ClientSwordQi.localCharge();
        if (charge >= 0) {
            int y = box.chargeY();
            g.fill(x, y, x + width, y + 3, 0xFF15221E);
            int chargeWidth = (int) Math.round(width * charge);
            if (chargeWidth > 0) g.fill(x, y, x + chargeWidth, y + 2, 0xFFD8BD72);
        }
    }

    private static void drawBar(GuiGraphics g, int x, int y, int width, int filled, String balance,
                                int border, BarColors colors) {
        g.fill(x - 1, y - 1, x + width + 1, y + 14, 0xB509110E);
        g.fill(x, y, x + width, y + 13, border);
        g.fill(x + 1, y + 1, x + width - 1, y + 12, colors.track());
        for (int column = 0; column < filled; column++) {
            float t = column / (float) (width - 4);
            int color = FastColor.ARGB32.lerp(t, colors.dark(), colors.light());
            g.fill(x + 2 + column, y + 2, x + 3 + column, y + 11, color);
        }
        text(g, balance, x + 3, y + 3, width - 6, colors.text(), true);
    }

    private static void text(GuiGraphics g,String text,int x,int y,int width,int color,boolean center) {
        var font=Minecraft.getInstance().font;
        float scale=Math.min(1,width/(float)Math.max(1,font.width(text)));
        float offset=center?(width-font.width(text)*scale)/2:width-font.width(text)*scale;
        g.pose().pushPose();g.pose().translate(x+offset,y,0);g.pose().scale(scale,scale,1);
        g.drawString(font,text,0,0,color,true);g.pose().popPose();
    }
}
