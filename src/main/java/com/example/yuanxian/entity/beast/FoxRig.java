package com.example.yuanxian.entity.beast;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 原始双骨权重的关节矩阵。仅在九尾妖狐出现时加载；专服不加载三角面或图集。 */
final class FoxRig {
    static final int NODES = 17;
    static final FoxRig INSTANCE = load();
    final int joints;
    final Socket[][] tails = new Socket[FoxRules.TAILS][NODES];
    final Map<String, Socket> sockets = new HashMap<>();
    final Map<String, Track> tracks = new HashMap<>();
    private final Vec3[] carry;

    record Socket(int bone, Vec3 rest) {}

    /** 逐分量的基值和步长，帧数据保持无符号 16 位，运行时只插值所求时刻。 */
    record Track(float duration, int frames, float[] base, float[] step, char[] values) {
        static Track read(DataInputStream in, int stride) throws IOException {
            float duration = in.readFloat();
            int frames = in.readUnsignedShort();
            int bytes = in.readInt();
            if (!(duration > 0 && duration < 60) || frames < 2 || frames > 2000 || bytes != stride * (8 + frames * 2))
                throw new IOException("九尾妖狐动作长度无效");
            byte[] data = in.readNBytes(bytes);
            if (data.length != bytes) throw new IOException("九尾妖狐动作截断");
            var floats = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
            float[] base = new float[stride], step = new float[stride];
            floats.get(base).get(step);
            int count = frames * stride;
            char[] values = new char[count];
            int p = stride * 8;
            for (int component = 0; component < stride; component++) {
                int value = 0;
                for (int offset = component; offset < count; offset += stride, p++) {
                    value = (value + (data[p] & 255) + (data[p + count] << 8)) & 65535;
                    values[offset] = (char) value;
                }
            }
            return new Track(duration, frames, base, step, values);
        }

        void sample(double seconds, float[] out) {
            int stride = base.length;
            double phase = Mth.clamp(seconds / duration, 0, 1) * (frames - 1);
            int left = (int) phase;
            float fraction = (float) (phase - left);
            int a = left * stride, b = Math.min(left + 1, frames - 1) * stride;
            for (int i = 0; i < stride; i++) {
                int start = values[a + i];
                out[i] = base[i] + step[i] * (start + fraction * (values[b + i] - start));
            }
        }
    }

    private FoxRig(DataInputStream in) throws IOException {
        if (in.readInt() != 0x59584131) throw new IOException("九尾妖狐骨架格式无效");
        joints = in.readUnsignedShort();
        int socketCount = in.readUnsignedShort();
        if (joints < 1 || joints > 512 || socketCount > 512) throw new IOException("九尾妖狐骨架数量无效");
        for (int i = 0; i < socketCount; i++) {
            var key = in.readUTF();
            var socket = new Socket(in.readUnsignedShort(), vector(in));
            if (socket.bone >= joints || sockets.put(key, socket) != null) throw new IOException("挂点无效：" + key);
        }
        for (int i = 0; i < tails.length; i++) {
            for (int j = 0; j < NODES; j++) tails[i][j] = socket("tail_" + i + "_" + j);
        }
        carry = new Vec3[in.readUnsignedShort()];
        if (carry.length < 2) throw new IOException("擒龙尾缺少牵引路径");
        for (int i = 0; i < carry.length; i++) carry[i] = vector(in);
        int count = in.readUnsignedShort();
        if (count < 1 || count > 64) throw new IOException("动作数量无效");
        for (int i = 0; i < count; i++) {
            String name = in.readUTF();
            if (tracks.put(name, Track.read(in, joints * 12)) != null) throw new IOException("重复动作：" + name);
        }
        if (in.read() != -1) throw new IOException("骨架尾部存在无效数据");
    }

    Socket socket(String key) {
        var socket = sockets.get(key);
        if (socket == null) throw new IllegalStateException("缺少九尾妖狐挂点：" + key);
        return socket;
    }

    Track track(String key) {
        var track = tracks.get(key);
        if (track == null) throw new IllegalStateException("缺少九尾妖狐动作：" + key);
        return track;
    }

    Vec3 carry(double seconds) {
        double frame = Mth.clamp(seconds / track("snare").duration(), 0, 1) * (carry.length - 1);
        int left = Math.min(carry.length - 2, (int) frame);
        return carry[left].lerp(carry[left + 1], frame - left);
    }

    private static Vec3 vector(DataInputStream in) throws IOException {
        return new Vec3(in.readFloat(), in.readFloat(), in.readFloat());
    }

    private static FoxRig load() {
        String path = "/data/yuanxian/beast/nine_tailed_fox/motion.bin";
        try (var input = FoxRig.class.getResourceAsStream(path)) {
            if (input == null) throw new IOException("动作资源未打包：" + path);
            try (var in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(input)))) {
                return new FoxRig(in);
            }
        } catch (IOException e) {
            throw new IllegalStateException("九尾妖狐骨架损坏", e);
        }
    }
}
