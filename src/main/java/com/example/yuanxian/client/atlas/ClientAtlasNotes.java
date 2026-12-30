package com.example.yuanxian.client.atlas;

import com.example.yuanxian.client.townmap.ClientTownMap;
import com.example.yuanxian.worldplan.atlas.AtlasNotes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/** 本机玩家的古迹记录和标记。走进正在追踪的古迹，或删掉正在追踪的标记，追踪随之结束。 */
public final class ClientAtlasNotes {
    private static AtlasNotes notes = AtlasNotes.EMPTY;

    private ClientAtlasNotes() { }

    public static void install() { AtlasNotes.installReceiver(ClientAtlasNotes::accept); }

    public static AtlasNotes get() { return notes; }

    private static void accept(AtlasNotes next) {
        var before = notes;
        notes = next;
        var target = ClientTownMap.target();
        if (target != null && target.place() == null) {
            boolean arrived = next.ruins().stream().anyMatch(r -> r.id().equals(target.id()) && r.state() != AtlasNotes.State.LEAD)
                    && before.ruins().stream().anyMatch(r -> r.id().equals(target.id()) && r.state() == AtlasNotes.State.LEAD);
            var pin = next.pins().stream().filter(p -> p.id().equals(target.id())).findFirst().orElse(null);
            if (arrived || pin == null && target.id().startsWith("pin_")) ClientTownMap.stop();
            else if (pin != null) ClientTownMap.follow(pin.id(), pin.name(), target.position());
        }
        next.ruins().stream().filter(r -> r.id().equals(next.track())).findFirst()
                .ifPresent(r -> ClientTownMap.follow(r.id(), r.name(), new Vec3(r.x() + .5, r.y(), r.z() + .5)));
    }

    public static void logout(ClientPlayerNetworkEvent.LoggingOut ignored) { notes = AtlasNotes.EMPTY; }
}
