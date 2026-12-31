package com.example.yuanxian.entity.beast;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

/**
 * 受实体追踪距离约束的单向战斗快照。晚加入的观察者也能看到完整状态。
 * 只传脚点、时钟、命中体和已发生的反馈；骨骼、尾迹与粒子不走网络。
 */
public record FoxFrame(long sequence, FoxPose body, FoxPose air, FoxPose flank, FoxPose avatar,
                       Vec3 aim, Vec3 palm, Grip grip, List<Blade> blades, List<Orb> flames,
                       Beam breath, Beam ray, List<Link> links, List<Impact> impacts) {
    public record Grip(int id, Vec3 anchor) {
        /** 对齐本地插值后的受缚者。跨维度、传送或跟踪中断不能把狐尾拉出场外。 */
        FoxPose align(FoxPose pose, Grip before, Vec3 displayedFeet, float partial) {
            Vec3 expected = before != null && before.id == id ? before.anchor.lerp(anchor, partial) : anchor;
            Vec3 offset = displayedFeet.subtract(expected);
            if (offset.lengthSqr() > 36 || offset.lengthSqr() < 1.e-10) return pose;
            return new FoxPose(pose.clip(), pose.time(), pose.feet(), pose.yaw(), pose.pitch(),
                    pose.alpha(), pose.pull().add(offset));
        }
    }

    public record Blade(int index, Vec3 center, Vec3 direction, double radius, double power) {}
    public record Orb(int index, Vec3 at, double power) {}
    public record Beam(Vec3 from, Vec3 to, double power) {}
    public record Link(int id, Vec3 head, double broken) {}
    public record Impact(String type, Vec3 at, Vec3 normal, double age) {}
    static final int MAX_IMPACTS = 32;
    public static final FoxFrame EMPTY = new FoxFrame(0, null, null, null, null, Vec3.ZERO, Vec3.ZERO,
            null, List.of(), List.of(), null, null, List.of(), List.of());

    public FoxFrame {
        blades = List.copyOf(blades);
        flames = List.copyOf(flames);
        links = List.copyOf(links);
        impacts = List.copyOf(impacts);
        if (blades.size() > 5 || flames.size() > FoxRules.TAILS || links.size() > 32 || impacts.size() > MAX_IMPACTS)
            throw new IllegalArgumentException("九尾妖狐快照超出上限");
    }

    public boolean bound() { return grip != null; }

    public Orb orb(int index) {
        for (Orb orb : flames) if (orb.index == index) return orb;
        return null;
    }

    CompoundTag encode() {
        var tag = new CompoundTag();
        if (this == EMPTY) return tag;
        var data = new ByteArrayOutputStream(512);
        try (var out = new DataOutputStream(data)) {
            out.writeLong(sequence);
            pose(out, body);
            pose(out, air);
            pose(out, flank);
            pose(out, avatar);
            point(out, aim);
            point(out, palm);
            out.writeBoolean(bound());
            if (bound()) {
                out.writeInt(grip.id);
                point(out, grip.anchor);
            }
            out.writeByte(blades.size());
            for (Blade blade : blades) {
                out.writeByte(blade.index);
                point(out, blade.center);
                vector(out, blade.direction);
                out.writeFloat((float) blade.radius);
                out.writeFloat((float) blade.power);
            }
            out.writeByte(flames.size());
            for (Orb orb : flames) {
                out.writeByte(orb.index);
                point(out, orb.at);
                out.writeFloat((float) orb.power);
            }
            beam(out, breath);
            beam(out, ray);
            out.writeByte(links.size());
            for (Link link : links) {
                out.writeInt(link.id);
                point(out, link.head);
                out.writeFloat((float) link.broken);
            }
            out.writeByte(impacts.size());
            for (Impact impact : impacts) {
                out.writeUTF(impact.type);
                point(out, impact.at);
                vector(out, impact.normal);
                out.writeFloat((float) impact.age);
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        tag.putByteArray("frame", data.toByteArray());
        return tag;
    }

    static FoxFrame decode(CompoundTag tag) {
        var bytes = tag.getByteArray("frame");
        if (bytes.length == 0) return EMPTY;
        try (var in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            long sequence = in.readLong();
            FoxPose body = pose(in), air = pose(in), flank = pose(in), avatar = pose(in);
            Vec3 aim = point(in), palm = point(in);
            Grip grip = in.readBoolean() ? new Grip(in.readInt(), point(in)) : null;
            var blades = new ArrayList<Blade>();
            for (int n = in.readUnsignedByte(); n > 0; n--) {
                blades.add(new Blade(in.readUnsignedByte(), point(in), vector(in), in.readFloat(), in.readFloat()));
            }
            var flames = new ArrayList<Orb>();
            for (int n = in.readUnsignedByte(); n > 0; n--) {
                flames.add(new Orb(in.readUnsignedByte(), point(in), in.readFloat()));
            }
            Beam breath = beam(in), ray = beam(in);
            var links = new ArrayList<Link>();
            for (int n = in.readUnsignedByte(); n > 0; n--) {
                links.add(new Link(in.readInt(), point(in), in.readFloat()));
            }
            var impacts = new ArrayList<Impact>();
            for (int n = in.readUnsignedByte(); n > 0; n--) {
                impacts.add(new Impact(in.readUTF(), point(in), vector(in), in.readFloat()));
            }
            if (in.read() != -1) throw new IOException("快照包含额外字段");
            return new FoxFrame(sequence, body, air, flank, avatar, aim, palm, grip, blades, flames,
                    breath, ray, links, impacts);
        } catch (IOException e) {
            throw new IllegalArgumentException("九尾妖狐战斗快照损坏", e);
        }
    }

    private static void point(DataOutputStream out, Vec3 at) throws IOException {
        out.writeDouble(at.x);
        out.writeDouble(at.y);
        out.writeDouble(at.z);
    }

    private static Vec3 point(DataInputStream in) throws IOException {
        return new Vec3(in.readDouble(), in.readDouble(), in.readDouble());
    }

    private static void vector(DataOutputStream out, Vec3 v) throws IOException {
        out.writeFloat((float) v.x);
        out.writeFloat((float) v.y);
        out.writeFloat((float) v.z);
    }

    private static Vec3 vector(DataInputStream in) throws IOException {
        return new Vec3(in.readFloat(), in.readFloat(), in.readFloat());
    }

    private static void pose(DataOutputStream out, FoxPose pose) throws IOException {
        out.writeBoolean(pose != null);
        if (pose == null) return;
        out.writeUTF(pose.clip());
        out.writeFloat((float) pose.time());
        point(out, pose.feet());
        out.writeFloat(pose.yaw());
        out.writeFloat(pose.pitch());
        out.writeFloat((float) pose.alpha());
        if (pose.clip().equals("snare")) vector(out, pose.pull());
    }

    private static FoxPose pose(DataInputStream in) throws IOException {
        if (!in.readBoolean()) return null;
        String name = in.readUTF();
        return new FoxPose(name, in.readFloat(), point(in), in.readFloat(), in.readFloat(), in.readFloat(),
                name.equals("snare") ? vector(in) : Vec3.ZERO);
    }

    private static void beam(DataOutputStream out, Beam beam) throws IOException {
        out.writeBoolean(beam != null);
        if (beam == null) return;
        point(out, beam.from);
        point(out, beam.to);
        out.writeFloat((float) beam.power);
    }

    private static Beam beam(DataInputStream in) throws IOException {
        return in.readBoolean() ? new Beam(point(in), point(in), in.readFloat()) : null;
    }
}
