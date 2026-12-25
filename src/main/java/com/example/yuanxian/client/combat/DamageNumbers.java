package com.example.yuanxian.client.combat;

import com.example.yuanxian.combat.network.DamageNumber;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector4f;

/** 在受击处短暂上浮。承伤者死亡或快速飞离时，数字仍留在出手位置。 */
final class DamageNumbers {
    private static final int LIMIT = 64;
    private static final List<Popup> ACTIVE = new ArrayList<>();

    private DamageNumbers() {}

    static void clear() { ACTIVE.clear(); }

    static void receive(DamageNumber hit) {
        var mc = Minecraft.getInstance();
        if (!EnemyBarConfig.numbers() || mc.level == null || mc.player == null) return;
        for (int i = ACTIVE.size() - 1; i >= 0; i--) {
            var popup = ACTIVE.get(i);
            if (popup.canAdd(hit)) {
                popup.add(hit);
                return;
            }
        }
        if (ACTIVE.size() >= LIMIT) ACTIVE.removeFirst();
        var target = mc.level.getEntity(hit.targetId());
        ACTIVE.add(new Popup(hit, target == null ? .6F : target.getBbWidth()));
    }

    static void capture(RenderLevelStageEvent event, float dt) {
        if (ACTIVE.isEmpty()) return;
        if (!EnemyBarConfig.numbers()) {
            clear();
            return;
        }
        ACTIVE.removeIf(p -> (p.age += dt) >= p.lifetime());
        for (var p : ACTIVE) {
            Vec3 offset = p.point.subtract(event.getCamera().getPosition());
            var screen = new Vector4f((float) offset.x, (float) offset.y, (float) offset.z, 1);
            event.getModelViewMatrix().transform(screen);
            event.getProjectionMatrix().transform(screen);
            p.visible = screen.w > .05F && Math.abs(screen.x) < screen.w && Math.abs(screen.y) < screen.w;
            if (p.visible) {
                p.x = screen.x / screen.w;
                p.y = screen.y / screen.w;
                p.halfWidth = event.getProjectionMatrix().m00() * p.width * .25F / screen.w;
            }
        }
    }

    static void render(GuiGraphics g) {
        var font = Minecraft.getInstance().font;
        for (var p : ACTIVE) {
            if (!p.visible) continue;
            float t = p.age / p.lifetime();
            int alpha = (int) (255 * Math.min(1F, (1 - t) * 3));
            if (alpha < 5) continue;
            float scale = (p.art ? 1.85F : 1.35F) * (1 + .22F * Math.max(0, 1 - p.age * 6));
            float offset = Math.clamp(p.halfWidth * g.guiWidth(), 7, 40) + 11 + 13 * t;
            float x = (.5F + p.x * .5F) * g.guiWidth() + p.side * offset;
            float y = (.5F - p.y * .5F) * g.guiHeight() - 11 - 32 * t;
            int left = -font.width(p.text) / 2;
            float margin = (2 - left) * scale;
            x = Math.clamp(x, margin, Math.max(margin, g.guiWidth() - margin));
            var pose = g.pose();
            pose.pushPose();
            pose.translate(x, y, 0);
            pose.scale(scale, scale, 1);
            int color = (alpha << 24) | (p.opening ? 0xffd35c : 0xfffdf6);
            int outline = (alpha << 24) | 0x231b19;
            int top = -font.lineHeight;
            g.drawString(font, p.text, left - 1, top, outline, false);
            g.drawString(font, p.text, left + 1, top, outline, false);
            g.drawString(font, p.text, left, top - 1, outline, false);
            g.drawString(font, p.text, left, top + 1, outline, false);
            g.drawString(font, p.text, left, top, color, false);
            pose.popPose();
        }
    }

    private static final class Popup {
        final int targetId;
        final boolean opening, art, periodic;
        final int side;
        final float width;
        Vec3 point;
        double amount;
        String text;
        float age, x, y, halfWidth;
        boolean visible;

        Popup(DamageNumber hit, float width) {
            this.width = width;
            targetId = hit.targetId();
            opening = hit.opening();
            art = hit.art();
            periodic = hit.periodic();
            side = (ACTIVE.size() & 1) == 0 ? 1 : -1;
            add(hit);
        }

        float lifetime() { return periodic ? 1.35F : .92F; }

        boolean canAdd(DamageNumber hit) {
            return hit.targetId() == targetId && opening == hit.opening() && art == hit.art()
                    && periodic == hit.periodic() && age <= (periodic ? 1.1F : art ? .48F : .22F);
        }

        void add(DamageNumber hit) {
            point = hit.point();
            amount += hit.loss();
            age = 0;
            if (amount < .1) text = "<0.1";
            else if (amount < 10 && Math.round(amount * 10) % 10 != 0)
                text = String.format(Locale.ROOT, "%.1f", amount);
            else text = Long.toString(Math.round(amount));
        }
    }
}
