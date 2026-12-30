package com.example.yuanxian.client.hmenu;

import com.example.yuanxian.YuanxianMod;
import com.example.yuanxian.client.townmap.ClientTownMap;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.sim.runtime.net.WorldSimSnapshot;
import com.example.yuanxian.sim.runtime.net.WorldSimSnapshot.PersonSummary;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** 与舆图共用一个追踪目标。化身未加载时明确标山门，不把山门当作人物的实时位置。 */
@EventBusSubscriber(modid = YuanxianMod.MOD_ID, value = Dist.CLIENT)
final class MentorTracker {
    private record Route(int personId, String name, String gateName, Vec3 gate) {
        String id() { return "mentor_" + personId; }
        boolean active() {
            var current = ClientTownMap.target();
            return current != null && id().equals(current.id());
        }
        void follow(Vec3 body) {
            if (body == null && gate == null) ClientTownMap.stop();
            else ClientTownMap.follow(id(), body == null ? gateName : name, body == null ? gate : body);
        }
    }

    private static Route route;

    private static Vec3 body(int person) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.dimension().equals(Level.OVERWORLD)) {
            for (var entity : level.entitiesForRendering()) {
                if (entity instanceof NpcEntity npc && npc.ledgerPersonId() == person && npc.isAlive() && !npc.isRemoved())
                    return npc.position();
            }
        }
        return null;
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        if (route == null) return;
        if (!route.active()) {
            route = null;
            return;
        }
        var player = Minecraft.getInstance().player;
        if (player == null || player.tickCount % 5 != 0 || ClientTownMap.targetInWorld() == null) return;
        var body = body(route.personId);
        var current = ClientTownMap.target();
        if (body != null || !current.name().equals(route.gateName)) route.follow(body);
    }

    @SubscribeEvent
    static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        route = null;
        WorldPage.clearFocus();
    }

    static void button(Board b, HMenuScreen menu, double x, WorldSimSnapshot data, PersonSummary person) {
        if (person == null || !person.alive()) {
            b.dim(x + 210, 942, person == null ? "暂无行踪" : "已经身故", 25).centre().middle();
            return;
        }
        var gate = data.mentorship().gates().stream().filter(g -> g.sectId() == person.sectId()).findFirst().orElse(null);
        var destination = gate == null ? null : new Vec3(gate.x() + .5, gate.y(), gate.z() + .5);
        var next = new Route(person.id(), person.name(), person.sectName() + "山门", destination);
        boolean on = next.active();
        var position = body(person.id());
        boolean available = on || destination != null || position != null;
        String label = on ? "停止追踪" : available ? "追踪" + person.name() : "暂无行踪";
        b.button(x, 906, 420, 72, on);
        b.text(x + 210, 942, label, 29).centre().middle().shrink(384).color(available ? Board.ACCENT : Board.OFF);
        if (!available) return;
        var spot = b.spot(x, 906, 420, 72);
        if (!on && position == null) {
            b.dim(x + 210, 875, "先到" + next.gateName, 21).centre().middle().shrink(410);
            spot.tip(() -> Tip.of(next.gateName).text("在附近见到" + person.name() + "后，标记会跟随本人。"));
        }
        spot.click(() -> {
            if (on) {
                if (next.active()) ClientTownMap.stop();
            } else {
                route = next;
                next.follow(body(person.id()));
                menu.onClose();
            }
        });
    }
}
