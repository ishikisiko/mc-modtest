import com.jcraft.jzlib.Deflater;
import com.jcraft.jzlib.JZlib;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;

/** 构建时按实际原文件选择横排编码。encode 模式供使用不同系统 zlib 的离线读取工具调用。 */
class CityGzipTool {
    public static void main(String[] args) throws Exception {
        int limit = Integer.parseInt(args[1]);
        if (args[0].equals("encode")) {
            byte[] raw = System.in.readNBytes(limit + 1);
            if (raw.length > limit) throw new IOException("省城 NBT 超出限制");
            System.out.write(deflate(raw, raw.length + raw.length / 8 + 1024));
            return;
        }
        Path root = Path.of(args[2]);
        try (var names = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
            for (String name; (name = names.readLine()) != null;) {
                byte[] source = Files.readAllBytes(root.resolve(name));
                if (source.length < 18 || source[0] != 31 || source[1] != (byte) 139 || source[2] != 8 || source[3] != 0) continue;
                try (var gzip = new GZIPInputStream(new ByteArrayInputStream(source))) {
                    byte[] raw = gzip.readNBytes(limit + 1);
                    if (raw.length > limit) continue;
                    byte[] body = deflate(raw, source.length - 18);
                    if (body != null && Arrays.equals(body, 0, body.length, source, 10, source.length - 8)) {
                        System.out.println(name);
                    }
                }
            }
        }
    }

    private static byte[] deflate(byte[] raw, int limit) throws IOException {
        var codec = new Deflater(9, true);
        try {
            byte[] data = new byte[limit + 1];
            codec.setInput(raw);
            codec.setOutput(data);
            int status = codec.deflate(JZlib.Z_FINISH);
            return status == JZlib.Z_STREAM_END ? Arrays.copyOf(data, codec.next_out_index) : null;
        } finally {
            codec.end();
        }
    }
}
