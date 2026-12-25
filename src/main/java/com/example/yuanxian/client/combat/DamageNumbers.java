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
    private static final List<Popup> active = new ArrayList<>();

    private DamageNumbers() {}

    static void clear() { active.clear(); }

    static void receive(DamageNumber hit) {
        var mc = Minecraft.getInstance();
        if (!EnemyBarConfig.numbers() || mc.level == null || mc.player == null) return;
        for (int i = active.size() - 1; i >= 0; i--) {
            var popup = active.get(i);
            if (popup.canAdd(hit)) {
                popup.add(hit);
                return;
            }
        }
        if (active.size() >= LIMIT) active.removeFirst();
        active.add(new Popup(hit));
    }

    static void capture(RenderLevelStageEvent event, float dt) {
        if (active.isEmpty()) return;
        if (!EnemyBarConfig.numbers()) {
            clear();
            return;
        }
        active.removeIf(p -> (p.age += dt) >= p.lifetime());
        for (var p : active) {
            Vec3 offset = p.point.subtract(event.getCamera().getPosition());
            var screen = new Vector4f((float) offset.x, (float) offset.y, (float) offset.z, 1);
            event.getModelViewMatrix().transform(screen);
            event.getProjectionMatrix().transform(screen);
            p.visible = screen.w > .05F && Math.abs(screen.x) < screen.w && Math.abs(screen.y) < screen.w;
            if (p.visible) {
                p.x = screen.x / screen.w;
                p.y = screen.y / screen.w;
            }
        }
    }

    static void render(GuiGraphics g) {
        var font = Minecraft.getInstance().font;
        for (var p : active) {
            if (!p.visible) continue;
            float t = p.age / p.lifetime();
            int alpha = (int) (255 * Math.min(1F, (1 - t) * 3));
            if (alpha < 5) continue;
            float scale = (p.art ? 1.5F : 1F) * (1 + .25F * Math.max(0, 1 - p.age * 6));
            float x = (.5F + p.x * .5F) * g.guiWidth() + p.side * (9 + 8 * t);
            float y = (.5F - p.y * .5F) * g.guiHeight() - 8 - 29 * t;
            var pose = g.pose();
            pose.pushPose();
            pose.translate(x, y, 0);
            pose.scale(scale, scale, 1);
            int color = (alpha << 24) | (p.opening ? 0xffd35c : 0xfffdf6);
            g.drawString(font, p.text, -font.width(p.text) / 2, -font.lineHeight, color, true);
            pose.popPose();
        }
    }

    private static final class Popup {
        final int targetId;
        final boolean opening, art, periodic;
        final int side;
        Vec3 point;
        double amount;
        String text;
        float age, x, y;
        boolean visible;

        Popup(DamageNumber hit) {
            targetId = hit.targetId();
            opening = hit.opening();
            art = hit.art();
            periodic = hit.periodic();
            side = (active.size() & 1) == 0 ? 1 : -1;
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
