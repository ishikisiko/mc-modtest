// DevHost: the launcher-side half of DevBridge.
//
// DevBridge lives inside Minecraft, so it cannot replace its own jars, start the game or
// survive a crash. DevHost runs next to the launcher in the user's desktop session and offers
// a fixed set of verbs over a token-protected HTTP API: status, stop, install/remove a mod
// jar (uploaded, or downloaded here from a URL and checked against a sha256), launch (and open a
// world), install Yuanxian content/overrides, and read logs and crash reports. No arbitrary commands.
//
// Run with a JDK (source-file mode, no build step):
//     java DevHost.java devhost.properties
// See devhost.properties.example for the settings.

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ProxySelector;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.locks.ReentrantLock;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public class DevHost {
    static final boolean WINDOWS = System.getProperty("os.name").toLowerCase().startsWith("windows");
    static final Pattern JAR_NAME = Pattern.compile("[A-Za-z0-9._+\\-]+\\.jar");
    static final Pattern LOG_NAME = Pattern.compile("[A-Za-z0-9._\\-]+");
    static final String OPEN_WORLD_FILE = "devbridge-open-world.txt";
    static final String VERSION = "0.3.1";
    static final Pattern SHA256 = Pattern.compile("[0-9a-fA-F]{64}");
    static final Pattern PROXY = Pattern.compile("([A-Za-z0-9.\\-]+):(\\d{1,5})");

    static Path configFile, home, gameDir, modsDir, launchScript, actionLog, stateFile;
    static String token;
    static int stopTimeoutSec;
    static int maxPullBytes;
    static boolean noPauseOnLostFocus;
    static List<String> downloadProxies = List.of();
    /** stop / install / remove / launch run one at a time. */
    static final ReentrantLock OPS = new ReentrantLock();
    static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

    public static void main(String[] args) throws Exception {
        configFile = Path.of(args.length > 0 ? args[0] : "devhost.properties").toAbsolutePath();
        home = configFile.getParent();
        actionLog = home.resolve("devhost.log");
        try {
            start();
        } catch (Exception e) {
            log("startup failed: " + trace(e));
            throw e;
        }
    }

    static void start() throws Exception {
        Properties cfg = new Properties();
        try (var r = Files.newBufferedReader(configFile, StandardCharsets.UTF_8)) {
            cfg.load(r);
        }
        maxPullBytes = readMaxPullBytes(cfg);
        token = cfg.getProperty("token", "").strip();
        if (token.isEmpty()) {
            byte[] b = new byte[24];
            new SecureRandom().nextBytes(b);
            token = HexFormat.of().formatHex(b);
            Files.writeString(configFile, "\ntoken=" + token + "\n", StandardCharsets.UTF_8, StandardOpenOption.APPEND);
            log("generated a token in " + configFile);
        }
        gameDir = Path.of(require(cfg, "gameDir")).toAbsolutePath().normalize();
        modsDir = gameDir.resolve("mods");
        launchScript = Path.of(require(cfg, "launch")).toAbsolutePath().normalize();
        stopTimeoutSec = Integer.parseInt(cfg.getProperty("stopTimeoutSec", "60").strip());
        noPauseOnLostFocus = Boolean.parseBoolean(cfg.getProperty("noPauseOnLostFocus", "true").strip());
        downloadProxies = parseProxies(System.getProperty("devhost.downloadProxies", ""));
        stateFile = home.resolve("devhost-state.properties");
        String bind = cfg.getProperty("bind", "auto").strip();
        InetAddress addr = bind.equals("auto") ? tailscaleAddress() : InetAddress.getByName(bind);
        int port = Integer.parseInt(cfg.getProperty("port", "8790").strip());

        HttpServer server = HttpServer.create(new InetSocketAddress(addr, port), 0);
        recoverUpdate();
        server.setExecutor(Executors.newFixedThreadPool(4));
        route(server, "/ping", false, q -> Map.of("devhost", true, "os", System.getProperty("os.name"),
                "version", VERSION, "features", List.of("install-url", "yuanxian-sync")));
        route(server, "/status", true, q -> status());
        route(server, "/stop", true, q -> exclusive(() -> stop(intParam(q, "timeoutSec", stopTimeoutSec))));
        route(server, "/mods/remove", true, q -> exclusive(() -> remove(param(q, "name", null))));
        route(server, "/launch", true, q -> exclusive(() -> launch(q.containsKey("world") ? q.get("world") : null)));
        route(server, "/log", true, q -> readLog(param(q, "name", "latest.log"), intParam(q, "lines", 200)));
        route(server, "/crash", true, q -> readCrash(param(q, "name", null), intParam(q, "maxChars", 20000)));
        route(server, "/mods/install-url", true, q -> exclusive(() -> install(q, null)));
        server.createContext("/mods/install", ex -> handle(ex, true, q -> exclusive(() -> install(q, ex.getRequestBody()))));
        server.createContext("/yuanxian/plan", ex -> handle(ex, true, q -> exclusive(() -> planUpdate(ex, q))));
        server.createContext("/yuanxian/install", ex -> handle(ex, true, q -> exclusive(() -> installUpdate(ex, q))));
        server.start();
        log("listening on http://" + addr.getHostAddress() + ":" + port + "  gameDir=" + gameDir + "  launch=" + launchScript);
    }

    // ---------------------------------------------------------------- verbs

    static Object status() throws Exception {
        Map<String, Object> o = new LinkedHashMap<>();
        o.put("devhostVersion", VERSION);
        o.put("maxPullMiB", maxPullBytes / (1024 * 1024));
        List<Long> pids = gamePids();
        boolean bridge = bridgeUp();
        o.put("running", !pids.isEmpty() || bridge);
        o.put("pids", pids);
        o.put("bridge", bridge);
        o.put("lastWorld", state("lastWorld"));
        o.put("gameDir", gameDir.toString());
        o.put("launch", launchScript.toString());
        o.put("launchExists", Files.isRegularFile(launchScript));
        o.put("mods", listJars());
        return o;
    }

    static Object stop(int timeoutSec) throws Exception {
        Map<String, Object> o = new LinkedHashMap<>();
        boolean running = gameRunning();
        o.put("wasRunning", running);
        if (!running) return o;
        String world = currentWorld();
        if (world != null) setState("lastWorld", world);
        o.put("world", world);
        boolean asked = bridgeCall("POST", "/client/quit") != null;
        o.put("askedToQuit", asked);
        long start = System.nanoTime();
        while (gameRunning() && System.nanoTime() - start < timeoutSec * 1_000_000_000L) Thread.sleep(1000);
        boolean forced = false;
        List<Long> left = gamePids();
        if (!left.isEmpty()) {
            for (long pid : left) kill(pid);
            forced = true;
            Thread.sleep(2000);
        } else if (bridgeUp()) {
            log("stop: DevBridge still answers but no game process was found to kill");
        }
        o.put("forced", forced);
        o.put("seconds", (System.nanoTime() - start) / 1_000_000_000L);
        o.put("stillRunning", gameRunning());
        log("stop: world=" + world + " forced=" + forced);
        return o;
    }

    // 普通 JAR 仍按文件名和 modId 替换。两种安装方式共用接收、备份和回滚步骤。
    static Object install(Map<String, String> q, InputStream upload) throws Exception {
        String name = param(q, "name", "");
        if (!JAR_NAME.matcher(name).matches()) throw new HttpError(400, "name must be a plain .jar file name");
        requireStopped();
        Path stage = Files.createTempDirectory(gameDir, ".devhost-jar-");
        try {
            Transfer received = receive(stage, q, upload, Integer.MAX_VALUE);
            List<String> ids;
            try (ZipFile zip = new ZipFile(received.file.toFile())) {
                if (zip.getEntry(SPLIT_MARKER) != null) throw new HttpError(400, "不能单独安装源仙精简核心，请传客户端 ZIP 或 build/bundle 目录");
                ids = modIds(modMetadata(zip));
            } catch (java.util.zip.ZipException invalid) {
                throw new HttpError(400, "invalid jar");
            }
            if (ids.isEmpty()) throw new HttpError(400, "no [[mods]] modId in META-INF/neoforge.mods.toml or mods.toml");
            String dest = "mods/" + name;
            List<String> replaced = new ArrayList<>(), obsolete = new ArrayList<>();
            Map<String, String> current = new TreeMap<>();
            for (Path existing : jarPaths()) {
                boolean same = existing.equals(modsDir.resolve(name));
                if (!same && Collections.disjoint(ids, installedIds(existing))) continue;
                String path = same ? dest : "mods/" + existing.getFileName();
                current.put(path, sha256(target(gameDir, path)));
                if (!same) obsolete.add(path);
                replaced.add(existing.getFileName().toString());
            }
            Files.createDirectory(stage.resolve("mods"));
            Files.move(received.file, stage.resolve(dest));
            Update update = new Update(null, Map.of(dest, new Asset(received.bytes, received.hash)));
            Installation installation = publishUpdate(stage, update, new Diff(current, List.of(dest), obsolete, List.of()));
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("installed", name);
            result.put("modIds", ids);
            result.put("replaced", replaced);
            result.put("backup", replaced.isEmpty() ? null : installation.backup.resolve("mods").toString());
            result.put("sha256", installation.verified.get(dest));
            received.report(result);
            log("install: " + name + " modIds=" + ids + " replaced=" + replaced + " via " + received.via);
            return result;
        } finally {
            cleanStage(stage);
        }
    }

    record Transfer(Path file, String hash, long bytes, String via, long millis) {
        void report(Map<String, Object> result) {
            result.put("via", via);
            result.put("bytes", bytes);
            if (!via.equals("upload")) result.put("downloadMillis", millis);
        }
    }

    // 上传直接写入暂存文件。URL 拉取沿用代理链；每次尝试写独立文件，避免超时响应污染下一次下载。
    static Transfer receive(Path stage, Map<String, String> q, InputStream upload, int uploadLimit) throws Exception {
        String expected = param(q, "sha256", "");
        if (!SHA256.matcher(expected).matches()) throw new HttpError(400, "sha256 (64 hex digits) is required");
        long start = System.nanoTime();
        String via = "upload";
        String hash;
        Path file;
        if (upload == null) {
            int timeout = intParam(q, "timeoutSec", 300);
            if (timeout < 1) throw new HttpError(400, "timeoutSec must be positive");
            Download download = downloadFromUrl(downloadUri(q), proxiesFor(q), timeout, stage);
            via = download.via();
            file = download.file();
            hash = sha256(file);
        } else {
            file = stage.resolve("incoming");
            hash = copyChecked(upload, file, uploadLimit);
        }
        if (!hash.equalsIgnoreCase(expected)) throw new HttpError(400, "sha256 mismatch: got " + hash);
        return new Transfer(file, hash, Files.size(file), via, (System.nanoTime() - start) / 1_000_000L);
    }

    static void cleanStage(Path stage) {
        try (Stream<Path> files = Files.walk(stage)) {
            for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(file);
        } catch (IOException e) {
            log("清理更新临时目录失败：" + e);
        }
    }

    static URI downloadUri(Map<String, String> q) throws HttpError {
        URI uri;
        try {
            uri = URI.create(param(q, "url", ""));
        } catch (IllegalArgumentException e) {
            throw new HttpError(400, "url is not a valid URL");
        }
        if (uri.getHost() == null || !("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))) {
            throw new HttpError(400, "url must be http(s)://host/...");
        }
        return uri;
    }

    static List<String> parseProxies(String value) throws HttpError {
        if (value.isBlank()) return List.of();
        List<String> proxies = new ArrayList<>();
        for (String part : value.split(",", -1)) {
            String proxy = part.strip();
            proxyAddress(proxy);
            if (!proxies.contains(proxy)) proxies.add(proxy);
        }
        return List.copyOf(proxies);
    }

    static InetSocketAddress proxyAddress(String proxy) throws HttpError {
        Matcher m = PROXY.matcher(proxy);
        if (!m.matches()) throw new HttpError(400, "proxy must be host:port");
        int port = Integer.parseInt(m.group(2));
        if (port < 1 || port > 65535) throw new HttpError(400, "proxy port must be 1..65535");
        return new InetSocketAddress(m.group(1), port);
    }

    static List<String> proxiesFor(Map<String, String> q) throws HttpError {
        if (!q.containsKey("proxy")) return downloadProxies.isEmpty() ? List.of("") : downloadProxies;
        String proxy = q.get("proxy").strip();
        if (proxy.isEmpty()) return List.of("");
        proxyAddress(proxy);
        int index = downloadProxies.indexOf(proxy);
        // 指定默认链中的代理时，仍允许回退；其他地址只使用调用方指定的代理。
        return index < 0 ? List.of(proxy) : downloadProxies.subList(index, downloadProxies.size());
    }

    record Download(Path file, String via) {}

    static class DownloadFailure extends HttpError {
        DownloadFailure(int status, String message) { super(status, message); }
    }

    static class DownloadTooLarge extends RuntimeException {}

    static int readMaxPullBytes(Properties cfg) {
        try {
            int mib = Integer.parseInt(cfg.getProperty("maxPullMiB", "256").strip());
            if (mib >= 1 && mib <= 1024) return mib * 1024 * 1024;
        } catch (NumberFormatException ignored) { }
        throw new IllegalArgumentException("maxPullMiB 必须为 1–1024 的整数");
    }

    /** Enforce the same limit when a server omits Content-Length or streams chunks. */
    static class LimitedDownload implements HttpResponse.BodySubscriber<Path> {
        final HttpResponse.BodySubscriber<Path> body;
        final int maximum;
        Flow.Subscription subscription;
        long received;
        boolean finished;

        LimitedDownload(Path stage, int maximum) {
            this.body = HttpResponse.BodySubscribers.ofFile(stage.resolve(UUID.randomUUID() + ".part"),
                    StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            this.maximum = maximum;
        }
        public CompletionStage<Path> getBody() { return body.getBody(); }
        public void onSubscribe(Flow.Subscription next) { subscription = next; body.onSubscribe(next); }
        public void onNext(List<ByteBuffer> buffers) {
            if (finished) return;
            for (ByteBuffer buffer : buffers) {
                received += buffer.remaining();
                if (received > maximum) {
                    finished = true;
                    body.onError(new DownloadTooLarge());
                    subscription.cancel();
                    return;
                }
            }
            body.onNext(buffers);
        }
        public void onError(Throwable error) { if (!finished) { finished = true; body.onError(error); } }
        public void onComplete() { if (!finished) { finished = true; body.onComplete(); } }
    }

    static Download downloadFromUrl(URI uri, List<String> proxies, int timeoutSec, Path stage) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSec);
        List<String> failures = new ArrayList<>();
        int status = 502;
        for (int i = 0; i < proxies.size(); i++) {
            String proxy = proxies.get(i);
            String via = proxy.isEmpty() ? "direct" : "proxy " + proxy;
            // 所有尝试共享总超时，并给后续代理保留时间，避免首选卡住后无法回退。
            long budget = (deadline - System.nanoTime()) / (proxies.size() - i);
            if (budget <= 0) { status = 504; break; }
            try {
                return new Download(downloadAttempt(uri, proxy, budget, stage), via);
            } catch (DownloadFailure e) {
                status = e.status;
                failures.add(via + ": " + e.getMessage());
                log("install-url 下载失败 " + via + ": " + e.getMessage()
                        + (i + 1 < proxies.size() ? "；尝试备用代理" : ""));
            }
        }
        throw new HttpError(status, "download failed: " + String.join("; ", failures));
    }

    static Path downloadAttempt(URI uri, String proxy, long budgetNanos, Path stage) throws Exception {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofNanos(Math.min(TimeUnit.SECONDS.toNanos(10), budgetNanos)))
                .followRedirects(HttpClient.Redirect.NEVER)
                .proxy(ProxySelector.of(proxy.isEmpty() ? null : proxyAddress(proxy))).build();
        CompletableFuture<HttpResponse<Path>> pending = client.sendAsync(HttpRequest.newBuilder(uri).GET().build(), info -> {
            // replacing(null) 仍会消费整个响应；传输中断会掩盖超限原因，错误触发回退。
            if (info.headers().firstValueAsLong("Content-Length").orElse(0) > maxPullBytes) throw new DownloadTooLarge();
            return new LimitedDownload(stage, maxPullBytes);
        });
        try {
            HttpResponse<Path> r = pending.get(budgetNanos, TimeUnit.NANOSECONDS);
            int code = r.statusCode();
            if (code == 502 || code == 503 || code == 504) throw new DownloadFailure(502, "HTTP " + code);
            if (code != 200) throw new HttpError(502, "download failed: HTTP " + code + " from " + uri);
            return r.body();
        } catch (TimeoutException e) {
            throw new DownloadFailure(504, "download timed out");
        } catch (ExecutionException e) {
            if (e.getCause() instanceof DownloadTooLarge) throw new HttpError(413, "the download is larger than " + maxPullBytes + " bytes");
            if (e.getCause() instanceof IOException) throw new DownloadFailure(502, e.getCause().toString());
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw e;
        } finally {
            pending.cancel(true);
            client.shutdownNow();
        }
    }

    static Object remove(String name) throws Exception {
        if (name == null || !JAR_NAME.matcher(name).matches()) throw new HttpError(400, "name must be a plain .jar file name");
        if (gameRunning()) throw new HttpError(409, "the game is running (its jars are locked); stop it first");
        Path jar = modsDir.resolve(name);
        if (!Files.isRegularFile(jar)) throw new HttpError(404, "no mods/" + name);
        Path backup = newBackupDir();
        Files.move(jar, backup.resolve(name));
        log("remove: " + name);
        return Map.of("removed", name, "backup", backup.toString());
    }

    // ---------------------------------------------------------------- 源仙分包和独立覆盖文件

    static final String YX = "config/yuanxian/";
    static final String CONTENT = YX + "content/";
    static final String MANIFEST = CONTENT + "bundle.json";
    static final String SPLIT_MARKER = "META-INF/yuanxian-split.json";
    static final Set<String> SHARED_PARTS = Set.of("core", "world", "rules");
    static final List<String> PARTS = List.of("core", "world", "rules", "blocks", "art", "combat", "guide");
    static final int MAX_OVERRIDES = 4096;
    static final int MAX_PLAN_BYTES = 1 << 20;
    static final Pattern RESOURCE_PATH = Pattern.compile("config/yuanxian/(tuning/data|appearance/assets)/[a-z0-9_.-]+/[a-z0-9_./-]+");
    static final Pattern QUEST_PATH = Pattern.compile("config/ftbquests/quests/([a-z0-9_]+/)*[a-z0-9_]+\\.snbt");
    static final Pattern DEVICE_NAME = Pattern.compile("(?i)(con|prn|aux|nul|com[1-9]|lpt[1-9])(\\..*)?");

    static String sha256(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }

    static String sha256(Path path) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (var in = new DigestInputStream(Files.newInputStream(path), digest)) {
            in.transferTo(OutputStream.nullOutputStream());
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    // DevHost 由 JDK 直接运行。两份协议清单只含至多三层的对象、ASCII 标识和非负整数。
    // 拒绝重复键、转义路径及尾随内容；不在电脑上引入 Minecraft 或 JSON 库。
    static final class UpdateJson {
        static final Pattern TOKEN = Pattern.compile("\"[a-zA-Z0-9_./+\\-]+\"|0|[1-9][0-9]*|[{}:,]");
        final String text;
        int cursor;

        UpdateJson(byte[] data) {
            text = new String(data, StandardCharsets.UTF_8);
        }

        void whitespace() {
            while (cursor < text.length() && " \t\r\n".indexOf(text.charAt(cursor)) >= 0) cursor++;
        }

        String next() {
            whitespace();
            Matcher token = TOKEN.matcher(text).region(cursor, text.length());
            if (!token.lookingAt()) throw new IllegalArgumentException();
            cursor = token.end();
            return token.group();
        }

        String string(String token) {
            if (!token.startsWith("\"")) throw new IllegalArgumentException();
            return token.substring(1, token.length() - 1);
        }

        Map<String, Object> object(int depth) {
            if (depth > 3) throw new IllegalArgumentException();
            Map<String, Object> values = new LinkedHashMap<>();
            while (true) {
                String key = string(next());
                if (values.size() >= MAX_OVERRIDES || values.containsKey(key) || !next().equals(":")) {
                    throw new IllegalArgumentException();
                }
                String token = next();
                Object value;
                if (token.equals("{")) value = object(depth + 1);
                else if (token.startsWith("\"")) value = string(token);
                else value = Long.parseLong(token);
                values.put(key, value);
                String separator = next();
                if (separator.equals("}")) return values;
                if (!separator.equals(",")) throw new IllegalArgumentException();
            }
        }

        Map<String, Object> read() throws HttpError {
            try {
                if (!next().equals("{")) throw new IllegalArgumentException();
                var doc = object(1);
                whitespace();
                if (cursor != text.length()) throw new IllegalArgumentException();
                return doc;
            } catch (IllegalArgumentException e) {
                throw new HttpError(400, "源仙更新清单格式错误");
            }
        }
    }

    record Asset(long bytes, String sha256) {
        static Asset parse(Object entry, String side) throws HttpError {
            if (!(entry instanceof Map<?, ?> fields)
                    || fields.size() != (side == null ? 2 : 3)
                    || (side != null && !side.equals(fields.get("side")))
                    || !(fields.get("bytes") instanceof Long size) || size < 0
                    || !(fields.get("sha256") instanceof String hash) || !hash.matches("[a-f0-9]{64}")) {
                throw new HttpError(400, "文件大小、SHA-256 或分包归属无效");
            }
            return new Asset(size, hash);
        }
    }

    static boolean overrideName(String name) {
        return name.equals(YX + "tuning/pack.mcmeta") || name.equals(YX + "appearance/pack.mcmeta")
                || RESOURCE_PATH.matcher(name).matches() || QUEST_PATH.matcher(name).matches();
    }

    static void checkName(String name) throws HttpError {
        if (name.length() > 1024 || name.contains("\\") || name.contains(":") || name.chars().anyMatch(c -> c < 32)) {
            throw new HttpError(400, "非法文件名");
        }
        for (String segment : name.split("/", -1)) {
            if (segment.isEmpty() || segment.endsWith(".") || segment.endsWith(" ") || DEVICE_NAME.matcher(segment).matches()) {
                throw new HttpError(400, "非法路径：" + name);
            }
        }
    }

    // 逐级检查现有父目录，避免通过链接、联接点或普通文件跳出实例目录。
    static Path target(Path root, String name) throws IOException, HttpError {
        checkName(name);
        Path file = root.resolve(name);
        Path path = root;
        for (Path part : root.relativize(file)) {
            path = path.resolve(part);
            if (Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) break;
            var attrs = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            if (attrs.isOther() || attrs.isSymbolicLink()
                    || (WINDOWS && !path.toRealPath().equals(root.toRealPath().resolve(root.relativize(path))))
                    || (path.equals(file) ? !attrs.isRegularFile() : !attrs.isDirectory())) {
                throw new HttpError(409, "路径不是普通目录或文件：" + path);
            }
        }
        return file;
    }

    record Update(String version, Map<String, Asset> files) {
        boolean bundle() { return version != null; }
        static String coreName(String version) { return "mods/yuanxian-" + version + ".jar"; }

        static Update parse(String kind, byte[] raw) throws Exception {
            Map<String, Object> doc = new UpdateJson(raw).read();
            Map<String, Asset> files = new LinkedHashMap<>();
            if (kind.equals("overrides")) {
                for (var entry : doc.entrySet()) {
                    String name = entry.getKey();
                    checkName(name);
                    if (!overrideName(name)) throw new HttpError(400, "只能单独更新 tuning、appearance 或 FTB 任务书：" + name);
                    files.put(name, Asset.parse(entry.getValue(), null));
                }
                return new Update(null, files);
            }
            if (raw.length > 65536 || doc.size() != 4 || !Long.valueOf(1).equals(doc.get("schema"))
                    || !"yuanxian".equals(doc.get("mod")) || !(doc.get("version") instanceof String version)
                    || !version.matches("[a-zA-Z0-9][a-zA-Z0-9.+_-]{0,95}")
                    || !(doc.get("parts") instanceof Map<?, ?> parts) || parts.size() != PARTS.size()) {
                throw new HttpError(400, "需要源仙客户端的完整分包清单");
            }
            for (String part : PARTS) {
                String name = part.equals("core") ? coreName(version) : CONTENT + part + ".zip";
                String side = SHARED_PARTS.contains(part) ? "both" : "client";
                files.put(name, Asset.parse(parts.get(part), side));
            }
            // 清单最后发布。源仙启动时会重新核对整套文件。
            files.put(MANIFEST, new Asset(raw.length, sha256(raw)));
            return new Update(version, files);
        }
    }

    record Diff(Map<String, String> current, List<String> changed, List<String> obsolete, List<String> conflicts) {
        String base() throws Exception {
            return sha256(json(current).getBytes(StandardCharsets.UTF_8));
        }

        Map<String, Object> report() throws Exception {
            Map<String, Object> report = new LinkedHashMap<>();
            report.put("base", base());
            report.put("changed", changed);
            report.put("obsolete", obsolete);
            report.put("conflicts", conflicts);
            report.put("sha256", current);
            return report;
        }
    }

    static Diff inspect(Update update) throws Exception {
        Map<String, String> current = new TreeMap<>();
        List<String> changed = new ArrayList<>(), conflicts = new ArrayList<>(), obsolete = new ArrayList<>();
        for (var entry : update.files.entrySet()) {
            String name = entry.getKey();
            Path file = target(gameDir, name);
            String hash = Files.isRegularFile(file) ? sha256(file) : null;
            current.put(name, hash);
            if (entry.getValue().sha256.equals(hash)) {
                if (Files.size(file) != entry.getValue().bytes) throw new HttpError(400, "文件大小与清单不符：" + name);
            } else {
                changed.add(name);
                if (hash != null && !update.bundle()) conflicts.add(name);
            }
        }
        if (update.bundle()) {
            Path core = gameDir.resolve(Update.coreName(update.version));
            for (Path path : jarPaths()) {
                List<String> ids = installedIds(path);
                if (ids.size() > 1 && ids.contains("yuanxian")) throw new HttpError(409, "旧源仙 JAR 还包括其他模组：" + path);
                if (path.equals(core)) {
                    if (!ids.isEmpty() && !ids.contains("yuanxian")) throw new HttpError(409, "核心文件名被其他模组占用：" + path);
                } else if (ids.contains("yuanxian")) {
                    String name = "mods/" + path.getFileName();
                    current.put(name, sha256(target(gameDir, name)));
                    obsolete.add(name);
                }
            }
        }
        return new Diff(current, changed, obsolete, conflicts);
    }

    static String updateKind(HttpExchange ex, Map<String, String> q) throws HttpError {
        if (!ex.getRequestMethod().equals("POST")) throw new HttpError(405, "请使用 POST");
        String kind = param(q, "kind", "");
        if (!kind.equals("bundle") && !kind.equals("overrides")) throw new HttpError(400, "未知的更新种类");
        return kind;
    }

    static byte[] readPlan(InputStream in) throws IOException, HttpError {
        byte[] data = in.readNBytes(MAX_PLAN_BYTES + 1);
        if (data.length > MAX_PLAN_BYTES) throw new HttpError(413, "更新清单超出大小限制");
        return data;
    }

    static Object planUpdate(HttpExchange ex, Map<String, String> q) throws Exception {
        String kind = updateKind(ex, q);
        Update update = Update.parse(kind, readPlan(ex.getRequestBody()));
        var report = inspect(update).report();
        report.put("running", gameRunning());
        report.put("maxBytes", maxPullBytes);
        return report;
    }

    static String copyChecked(InputStream input, Path file, long limit) throws Exception {
        Files.createDirectories(file.getParent());
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (var out = Files.newOutputStream(file, StandardOpenOption.CREATE_NEW)) {
            byte[] buffer = new byte[65536];
            for (int n; (n = input.read(buffer)) != -1; ) {
                limit -= n;
                if (limit < 0) throw new HttpError(413, "接收的文件超过大小限制");
                digest.update(buffer, 0, n);
                out.write(buffer, 0, n);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    static void verifyCore(Path file, String version) throws Exception {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            ZipEntry marker = zip.getEntry(SPLIT_MARKER);
            String toml = modMetadata(zip);
            Matcher declared = Pattern.compile("(?m)^\\s*version\\s*=\\s*\"([^\"]+)\"").matcher(toml);
            if (marker == null || !modIds(toml).equals(List.of("yuanxian"))
                    || !declared.find() || !declared.group(1).equals(version)) {
                throw new HttpError(400, "需要与 bundle.json 版本一致的源仙精简核心");
            }
            try (var in = zip.getInputStream(marker)) {
                if (!new UpdateJson(readPlan(in)).read().equals(Map.of("schema", 1L))) {
                    throw new HttpError(400, "不支持的精简核心格式");
                }
            }
        }
    }

    static void stageUpdate(ZipFile zip, Path stage, String descriptor, Update update, Diff diff) throws Exception {
        Set<String> missing = new HashSet<>(diff.changed);
        missing.add(descriptor);
        long remaining = maxPullBytes;
        var entries = zip.entries();
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            String name = entry.getName();
            if (entry.isDirectory() || !missing.remove(name)) throw new HttpError(400, "更新包内存在额外或重复的文件：" + name);
            if (name.equals(descriptor) && !diff.changed.contains(name)) continue;
            Asset expected = update.files.get(name);
            if (entry.getSize() != expected.bytes) throw new HttpError(400, "更新文件大小错误：" + name);
            remaining -= expected.bytes;
            if (remaining < 0) throw new HttpError(413, "更新包展开后超过大小限制");
            Path file = stage.resolve(name);
            try (var in = zip.getInputStream(entry)) {
                if (!copyChecked(in, file, expected.bytes).equals(expected.sha256) || Files.size(file) != expected.bytes) {
                    throw new HttpError(400, "更新文件摘要不匹配：" + name);
                }
            }
            if (update.bundle() && name.endsWith(".zip")) {
                try (ZipFile part = new ZipFile(file.toFile())) {
                    if (part.size() == 0) throw new HttpError(400, "空的资源包：" + name);
                }
            }
        }
        if (!missing.isEmpty()) throw new HttpError(400, "更新包缺少文件：" + missing);
        if (update.bundle()) {
            String name = Update.coreName(update.version);
            verifyCore(diff.changed.contains(name) ? stage.resolve(name) : gameDir.resolve(name), update.version);
        }
    }

    static final String JOURNAL = "devhost-backup/.yuanxian-pending";

    static void requireStopped() throws Exception {
        if (gameRunning()) throw new HttpError(409, "the game is running (its jars are locked); stop it first");
    }

    // 仅在替换期间存在。进程被关闭时，下次启动从同一份记录恢复；重复恢复不会删除原件。
    static void recoverUpdate() throws Exception {
        if (Files.notExists(gameDir.resolve(JOURNAL), LinkOption.NOFOLLOW_LINKS)) return;
        requireStopped();
        Path journal = target(gameDir, JOURNAL);
        List<String> rows = Files.readAllLines(journal);
        String folder = rows.getFirst();
        if (!folder.matches("[0-9]{8}-[0-9]{6}-[0-9]+")) throw new IOException("更新备份目录无效");
        for (int i = rows.size() - 1; i > 0; i--) {
            String[] fields = rows.get(i).split("\t", 3);
            if (fields.length != 3) throw new IOException("更新回滚记录不完整");
            String before = fields[0], after = fields[1], name = fields[2];
            if (!(name.matches("mods/[^/]+\\.jar") || name.equals(MANIFEST)
                    || name.matches(CONTENT + "(world|rules|blocks|art|combat|guide)\\.zip") || overrideName(name))) {
                throw new IOException("非法回滚路径：" + name);
            }
            Path live = target(gameDir, name);
            Path saved = target(gameDir, "devhost-backup/" + folder + "/" + name);
            String now = Files.exists(live) ? sha256(live) : "-";
            if (now.equals(before)) continue;
            if (!now.equals("-") && !now.equals(after)) throw new IOException("文件在更新期间被修改，保留备份：" + name);
            if (before.equals("-")) {
                Files.deleteIfExists(live);
            } else {
                if (!before.equals(sha256(saved))) throw new IOException("备份不匹配：" + name);
                Files.move(saved, live, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        Files.delete(journal);
        log("已回滚未完成的源仙更新：" + folder);
    }

    record Installation(Path backup, Map<String, String> verified) {}

    static Installation publishUpdate(Path stage, Update update, Diff diff) throws Exception {
        List<String> paths = new ArrayList<>(diff.obsolete);
        paths.addAll(diff.changed);
        if (paths.isEmpty()) return new Installation(null, diff.current);
        requireStopped();
        // 解包、校验期间，玩家也可能在本机编辑覆盖文件。
        for (String name : paths) {
            Path file = target(gameDir, name);
            String before = diff.current.get(name);
            if (before == null ? Files.exists(file) : !Files.isRegularFile(file) || !before.equals(sha256(file))) {
                throw new HttpError(409, "文件在准备更新期间发生变化：" + name);
            }
        }
        Path journal = target(gameDir, JOURNAL);
        Path backup = newBackupDir();
        List<String> rows = new ArrayList<>();
        rows.add(backup.getFileName().toString());
        for (String name : paths) {
            String before = diff.current.get(name);
            Asset after = update.files.get(name);
            rows.add((before == null ? "-" : before) + "\t" + (after == null ? "-" : after.sha256) + "\t" + name);
        }
        Path record = backup.resolve("changes.tsv");
        Files.write(record, rows, StandardOpenOption.CREATE_NEW);
        Files.move(record, journal, StandardCopyOption.ATOMIC_MOVE);
        try {
            for (String name : paths) {
                Path live = target(gameDir, name);
                String before = diff.current.get(name);
                if (before != null) {
                    Path saved = backup.resolve(name);
                    Files.createDirectories(saved.getParent());
                    Files.move(live, saved, StandardCopyOption.ATOMIC_MOVE);
                }
                if (update.files.containsKey(name)) {
                    Files.createDirectories(live.getParent());
                    Files.move(stage.resolve(name), live, StandardCopyOption.ATOMIC_MOVE);
                }
            }
            Diff installed = inspect(update);
            if (!installed.changed.isEmpty() || !installed.obsolete.isEmpty()) throw new IOException("安装后回读与清单不一致");
            Files.move(journal, record, StandardCopyOption.ATOMIC_MOVE);
            return new Installation(backup, installed.current);
        } catch (Exception failure) {
            try {
                recoverUpdate();
            } catch (Exception rollback) {
                rollback.addSuppressed(failure);
                throw new IOException("自动回滚未完成，请保留备份并检查日志：" + backup, rollback);
            }
            throw failure;
        }
    }

    static Object installUpdate(HttpExchange ex, Map<String, String> q) throws Exception {
        String kind = updateKind(ex, q);
        String base = param(q, "base", "");
        if (!SHA256.matcher(base).matches()) throw new HttpError(400, "缺少安装前状态的 SHA-256");
        requireStopped();
        Path stage = Files.createTempDirectory(gameDir, ".devhost-yx-");
        try {
            InputStream upload = q.containsKey("url") ? null : ex.getRequestBody();
            Transfer received = receive(stage, q, upload, maxPullBytes);
            Update update;
            Diff diff;
            try (ZipFile zip = new ZipFile(received.file.toFile())) {
                String descriptor = kind.equals("bundle") ? MANIFEST : "overrides.json";
                ZipEntry meta = zip.getEntry(descriptor);
                if (meta == null) throw new HttpError(400, "缺少 " + descriptor);
                try (var in = zip.getInputStream(meta)) {
                    update = Update.parse(kind, readPlan(in));
                }
                diff = inspect(update);
                if (!diff.base().equals(base)) throw new HttpError(409, "电脑上的文件已经变化，请重新比对");
                if (!diff.conflicts.isEmpty() && !"true".equals(q.get("replace"))) {
                    throw new HttpError(409, "保留电脑上已有的文件：" + diff.conflicts);
                }
                stageUpdate(zip, stage, descriptor, update, diff);
            } catch (java.util.zip.ZipException badZip) {
                throw new HttpError(400, "无效的更新包或分包：" + badZip.getMessage());
            }
            Installation installation = publishUpdate(stage, update, diff);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("changed", diff.changed);
            result.put("obsolete", diff.obsolete);
            result.put("sha256", installation.verified);
            result.put("backup", installation.backup == null ? null : installation.backup.toString());
            received.report(result);
            log("源仙更新 " + kind + "：写入 " + diff.changed.size() + " 个文件，" + received.bytes + " 字节，" + received.via);
            return result;
        } finally {
            cleanStage(stage);
        }
    }

    /** world: null = the last world stop() saw, "" = stay at the title screen, else a saves/ folder name. */
    static Object launch(String world) throws Exception {
        if (gameRunning()) throw new HttpError(409, "the game is already running");
        if (!Files.isRegularFile(launchScript)) throw new HttpError(404, "launch script not found: " + launchScript);
        if (world == null) world = state("lastWorld");
        Path request = gameDir.resolve("config").resolve(OPEN_WORLD_FILE);
        if (world != null && !world.isEmpty()) {
            if (!Files.isRegularFile(gameDir.resolve("saves").resolve(world).resolve("level.dat"))) {
                throw new HttpError(404, "no world folder saves/" + world);
            }
            Files.createDirectories(request.getParent());
            Files.writeString(request, world, StandardCharsets.UTF_8);
        } else {
            Files.deleteIfExists(request);
        }
        if (noPauseOnLostFocus) setOption("pauseOnLostFocus", "false");

        Path out = gameDir.resolve("logs").resolve("devhost-launch.log");
        Files.createDirectories(out.getParent());
        ProcessBuilder pb = WINDOWS
                ? new ProcessBuilder("cmd.exe", "/c", launchScript.toString())
                : new ProcessBuilder("sh", launchScript.toString());
        pb.directory(launchScript.getParent().toFile());
        pb.redirectErrorStream(true);
        pb.redirectOutput(ProcessBuilder.Redirect.to(out.toFile()));
        Process p = pb.start();
        p.getOutputStream().close(); // a trailing "pause" in the script must not wait forever
        launched = p;
        log("launch: world=" + world + " pid=" + p.pid());
        Map<String, Object> o = new LinkedHashMap<>();
        o.put("launcherPid", p.pid());
        o.put("world", world);
        o.put("output", out.toString());
        return o;
    }

    static Object readLog(String name, int lines) throws Exception {
        if (!LOG_NAME.matcher(name).matches()) throw new HttpError(400, "bad log name");
        Path file = gameDir.resolve("logs").resolve(name);
        if (!Files.isRegularFile(file)) throw new HttpError(404, "no logs/" + name);
        List<String> all = readLines(file);
        Map<String, Object> o = new LinkedHashMap<>();
        o.put("name", name);
        o.put("totalLines", all.size());
        o.put("lines", all.subList(Math.max(0, all.size() - lines), all.size()));
        return o;
    }

    static Object readCrash(String name, int maxChars) throws Exception {
        Path dir = gameDir.resolve("crash-reports");
        List<Path> reports = new ArrayList<>();
        if (Files.isDirectory(dir)) try (Stream<Path> s = Files.list(dir)) {
            s.filter(f -> f.getFileName().toString().endsWith(".txt")).forEach(reports::add);
        }
        reports.sort(Comparator.comparingLong(DevHost::mtime).reversed());
        Map<String, Object> o = new LinkedHashMap<>();
        List<String> names = new ArrayList<>();
        for (Path r : reports) names.add(r.getFileName().toString());
        o.put("reports", names.subList(0, Math.min(10, names.size())));
        Path pick = null;
        if (name != null) {
            if (!LOG_NAME.matcher(name).matches()) throw new HttpError(400, "bad report name");
            pick = dir.resolve(name);
            if (!Files.isRegularFile(pick)) throw new HttpError(404, "no crash-reports/" + name);
        } else if (!reports.isEmpty()) {
            pick = reports.get(0);
        }
        if (pick != null) {
            String text = String.join("\n", readLines(pick));
            o.put("name", pick.getFileName().toString());
            o.put("modified", mtime(pick));
            o.put("text", text.length() > maxChars ? text.substring(0, maxChars) : text);
        }
        return o;
    }

    // ---------------------------------------------------------------- game process

    /** A game process was found, or DevBridge answers (which means a game is up even if the process match failed). */
    static boolean gameRunning() throws Exception {
        return !gamePids().isEmpty() || bridgeUp();
    }

    /** The launch script process from the last launch(); its java children are the game. */
    static Process launched;

    /**
     * The game's JVMs, by any of: the command line mentions the game directory (launchers pass
     * --gameDir; on Linux also a working directory equal to it), the pid DevBridge reports, or a
     * java process under the last launch script.
     */
    static List<Long> gamePids() throws Exception {
        long self = ProcessHandle.current().pid();
        List<Long> out = new ArrayList<>();
        String dir = gameDir.toString();
        if (WINDOWS) {
            // Java cannot read other processes' arguments on Windows; CIM can. The script goes in
            // as -EncodedCommand: Java does not escape embedded double quotes in Windows arguments.
            String ps = "Get-CimInstance Win32_Process | "
                    + "Where-Object { ($_.Name -eq 'javaw.exe' -or $_.Name -eq 'java.exe') -and $_.CommandLine -and "
                    + "$_.CommandLine.ToLower().Contains('" + dir.toLowerCase().replace("'", "''") + "') } | "
                    + "ForEach-Object { $_.ProcessId }";
            String encoded = java.util.Base64.getEncoder().encodeToString(ps.getBytes(StandardCharsets.UTF_16LE));
            for (String line : run("powershell.exe", "-NoProfile", "-NonInteractive", "-EncodedCommand", encoded)) {
                line = line.strip();
                if (line.matches("\\d+")) addPid(out, Long.parseLong(line), self);
            }
        } else {
            ProcessHandle.allProcesses()
                    .filter(DevHost::isJava)
                    .filter(h -> h.info().commandLine().map(c -> c.contains(dir)).orElse(false) || cwdIsGameDir(h.pid()))
                    .forEach(h -> addPid(out, h.pid(), self));
        }
        Long bridgePid = bridgePid();
        if (bridgePid != null && ProcessHandle.of(bridgePid).map(ProcessHandle::isAlive).orElse(false)) addPid(out, bridgePid, self);
        if (launched != null) launched.descendants().filter(DevHost::isJava).forEach(h -> addPid(out, h.pid(), self));
        return out;
    }

    static void addPid(List<Long> out, long pid, long self) {
        if (pid != self && !out.contains(pid)) out.add(pid);
    }

    static boolean isJava(ProcessHandle h) {
        return h.info().command().map(c -> c.toLowerCase().matches(".*[\\\\/]javaw?(\\.exe)?$")).orElse(false);
    }

    static boolean cwdIsGameDir(long pid) {
        try {
            return Files.isSameFile(Path.of("/proc", Long.toString(pid), "cwd").toRealPath(), gameDir);
        } catch (Exception e) {
            return false;
        }
    }

    static void kill(long pid) throws Exception {
        if (WINDOWS) {
            run("taskkill.exe", "/PID", Long.toString(pid), "/T", "/F");
        } else {
            ProcessHandle.of(pid).ifPresent(h -> {
                h.descendants().forEach(ProcessHandle::destroyForcibly);
                h.destroyForcibly();
            });
        }
    }

    static List<String> run(String... cmd) throws Exception {
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        p.getOutputStream().close();
        String text = new String(p.getInputStream().readAllBytes(), nativeCharset());
        p.waitFor();
        return text.lines().toList();
    }

    // ---------------------------------------------------------------- DevBridge (inside the game)

    static String bridgeUrl, bridgeToken;

    /** Reads config/devbridge.json each time: the game writes it on first start. */
    static boolean loadBridgeConfig() {
        Path f = gameDir.resolve("config").resolve("devbridge.json");
        if (!Files.isRegularFile(f)) return false;
        try {
            String json = Files.readString(f, StandardCharsets.UTF_8);
            String bind = jsonValue(json, "bind");
            String port = jsonValue(json, "port");
            bridgeToken = jsonValue(json, "token");
            if (bind == null || bind.equals("0.0.0.0")) bind = "127.0.0.1";
            bridgeUrl = "http://" + bind + ":" + (port == null ? "8787" : port);
            return bridgeToken != null;
        } catch (IOException e) {
            return false;
        }
    }

    static String jsonValue(String json, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\"?([^\",}\\s]+)\"?").matcher(json);
        return m.find() ? m.group(1) : null;
    }

    static boolean bridgeUp() {
        return bridgePing() != null;
    }

    /** DevBridge's /ping body, or null when it does not answer. */
    static String bridgePing() {
        if (!loadBridgeConfig()) return null;
        try {
            var r = HTTP.send(HttpRequest.newBuilder(URI.create(bridgeUrl + "/ping")).timeout(Duration.ofSeconds(3)).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            return r.statusCode() == 200 ? r.body() : null;
        } catch (Exception e) {
            return null;
        }
    }

    /** The game's pid as DevBridge reports it (0.4.0+), or null. */
    static Long bridgePid() {
        String body = bridgePing();
        if (body == null) return null;
        Matcher m = Pattern.compile("\"pid\":(\\d+)").matcher(body);
        return m.find() ? Long.parseLong(m.group(1)) : null;
    }

    /** Calls DevBridge; null when it is not reachable or answers with an error. */
    static String bridgeCall(String method, String path) {
        if (!loadBridgeConfig()) return null;
        try {
            var b = HttpRequest.newBuilder(URI.create(bridgeUrl + path)).timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Bearer " + bridgeToken);
            b = method.equals("POST") ? b.POST(HttpRequest.BodyPublishers.ofString("{}")) : b.GET();
            var r = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return r.statusCode() == 200 && r.body().contains("\"ok\":true") ? r.body() : null;
        } catch (Exception e) {
            return null;
        }
    }

    static String currentWorld() {
        String body = bridgeCall("GET", "/client/world");
        if (body == null || !body.contains("\"singleplayer\":true")) return null;
        Matcher m = Pattern.compile("\"folder\":\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(body);
        return m.find() ? unescapeJson(m.group(1)) : null;
    }

    // ---------------------------------------------------------------- files

    static List<Path> jarPaths() throws IOException {
        List<Path> out = new ArrayList<>();
        if (Files.isDirectory(modsDir)) try (Stream<Path> s = Files.list(modsDir)) {
            s.filter(f -> f.getFileName().toString().endsWith(".jar") && Files.isRegularFile(f)).sorted().forEach(out::add);
        }
        return out;
    }

    static List<String> listJars() throws IOException {
        List<String> out = new ArrayList<>();
        for (Path p : jarPaths()) out.add(p.getFileName().toString());
        return out;
    }

    /** 只读中央目录中的声明，不为查找旧版本而解压所有已安装模组。 */
    static String modMetadata(ZipFile zip) throws IOException {
        StringBuilder text = new StringBuilder();
        for (String name : List.of("META-INF/neoforge.mods.toml", "META-INF/mods.toml")) {
            ZipEntry entry = zip.getEntry(name);
            if (entry == null) continue;
            try (InputStream in = zip.getInputStream(entry)) {
                text.append(new String(in.readAllBytes(), StandardCharsets.UTF_8)).append('\n');
            }
        }
        return text.toString();
    }

    static List<String> installedIds(Path file) {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            return modIds(modMetadata(zip));
        } catch (IOException unreadable) {
            return List.of();
        }
    }

    /** modIds declared under [[mods]] (not under [[dependencies.*]]). */
    static List<String> modIds(String text) {
        List<String> ids = new ArrayList<>();
        boolean inMods = false;
        for (String line : text.lines().toList()) {
            String t = line.strip();
            if (t.startsWith("[")) inMods = t.equals("[[mods]]");
            Matcher m = Pattern.compile("^modId\\s*=\\s*\"([^\"]+)\"").matcher(t);
            if (inMods && m.find() && !ids.contains(m.group(1))) ids.add(m.group(1));
        }
        return ids;
    }

    static Path newBackupDir() throws IOException {
        Path root = Files.createDirectories(gameDir.resolve("devhost-backup"));
        return Files.createTempDirectory(root, LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-")));
    }

    /** Sets key:value in the game's options.txt if the file exists (the game creates it). */
    static void setOption(String key, String value) throws IOException {
        Path f = gameDir.resolve("options.txt");
        if (!Files.isRegularFile(f)) return;
        List<String> lines = new ArrayList<>(Files.readAllLines(f, StandardCharsets.UTF_8));
        boolean found = false;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).startsWith(key + ":")) {
                lines.set(i, key + ":" + value);
                found = true;
            }
        }
        if (!found) lines.add(key + ":" + value);
        Files.write(f, lines, StandardCharsets.UTF_8);
    }

    static List<String> readLines(Path f) throws IOException {
        byte[] b = Files.readAllBytes(f);
        try {
            return StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(b)).toString().lines().toList();
        } catch (java.nio.charset.CharacterCodingException e) {
            return new String(b, nativeCharset()).lines().toList(); // e.g. GBK output on Chinese Windows
        }
    }

    static long mtime(Path p) {
        try {
            return Files.getLastModifiedTime(p).toMillis();
        } catch (IOException e) {
            return 0;
        }
    }

    static String state(String key) {
        Properties p = new Properties();
        if (Files.isRegularFile(stateFile)) try (var r = Files.newBufferedReader(stateFile, StandardCharsets.UTF_8)) {
            p.load(r);
        } catch (IOException ignored) {
        }
        return p.getProperty(key);
    }

    static void setState(String key, String value) throws IOException {
        Properties p = new Properties();
        if (Files.isRegularFile(stateFile)) try (var r = Files.newBufferedReader(stateFile, StandardCharsets.UTF_8)) {
            p.load(r);
        }
        p.setProperty(key, value);
        try (var w = Files.newBufferedWriter(stateFile, StandardCharsets.UTF_8)) {
            p.store(w, "DevHost state");
        }
    }

    // ---------------------------------------------------------------- HTTP plumbing

    interface Handler { Object handle(Map<String, String> query) throws Exception; }
    interface Op { Object run() throws Exception; }

    static class HttpError extends Exception {
        final int status;
        HttpError(int status, String msg) { super(msg); this.status = status; }
    }

    static Object exclusive(Op op) throws Exception {
        if (!OPS.tryLock()) throw new HttpError(409, "another stop/install/remove/launch is in progress");
        try {
            recoverUpdate();
            return op.run();
        } finally {
            OPS.unlock();
        }
    }

    static void route(HttpServer server, String path, boolean auth, Handler h) {
        server.createContext(path, ex -> handle(ex, auth, h));
    }

    static void handle(HttpExchange ex, boolean auth, Handler h) throws IOException {
        int status = 200;
        String body;
        try {
            if (!ex.getRequestURI().getPath().equals(ex.getHttpContext().getPath())) throw new HttpError(404, "no route");
            if (auth && !authorized(ex)) throw new HttpError(401, "missing or invalid bearer token");
            body = "{\"ok\":true,\"result\":" + json(h.handle(query(ex))) + "}";
        } catch (HttpError e) {
            status = e.status;
            body = "{\"ok\":false,\"error\":" + json(e.getMessage()) + "}";
        } catch (Exception e) {
            status = 500;
            log("error on " + ex.getRequestURI().getPath() + ": " + trace(e));
            body = "{\"ok\":false,\"error\":" + json(e.toString()) + "}";
        }
        byte[] out = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(status, out.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(out);
        }
    }

    static boolean authorized(HttpExchange ex) {
        String h = ex.getRequestHeaders().getFirst("Authorization");
        String given = h != null && h.startsWith("Bearer ") ? h.substring(7).strip() : "";
        return MessageDigest.isEqual(given.getBytes(StandardCharsets.UTF_8), token.getBytes(StandardCharsets.UTF_8));
    }

    static Map<String, String> query(HttpExchange ex) {
        Map<String, String> q = new LinkedHashMap<>();
        String raw = ex.getRequestURI().getRawQuery();
        if (raw == null) return q;
        for (String part : raw.split("&")) {
            if (part.isEmpty()) continue;
            int i = part.indexOf('=');
            String k = URLDecoder.decode(i < 0 ? part : part.substring(0, i), StandardCharsets.UTF_8);
            String v = i < 0 ? "" : URLDecoder.decode(part.substring(i + 1), StandardCharsets.UTF_8);
            q.put(k, v);
        }
        return q;
    }

    static String param(Map<String, String> q, String key, String def) {
        String v = q.get(key);
        return v == null || v.isEmpty() ? def : v;
    }

    static int intParam(Map<String, String> q, String key, int def) throws HttpError {
        String v = param(q, key, null);
        if (v == null) return def;
        try {
            return Integer.parseInt(v);
        } catch (NumberFormatException e) {
            throw new HttpError(400, key + " must be an integer");
        }
    }

    static String json(Object v) {
        if (v == null) return "null";
        if (v instanceof Boolean || v instanceof Number) return v.toString();
        if (v instanceof Map<?, ?> m) {
            StringBuilder sb = new StringBuilder("{");
            for (var e : m.entrySet()) {
                if (sb.length() > 1) sb.append(',');
                sb.append(json(String.valueOf(e.getKey()))).append(':').append(json(e.getValue()));
            }
            return sb.append('}').toString();
        }
        if (v instanceof Iterable<?> it) {
            StringBuilder sb = new StringBuilder("[");
            for (Object o : it) {
                if (sb.length() > 1) sb.append(',');
                sb.append(json(o));
            }
            return sb.append(']').toString();
        }
        String s = v.toString();
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        return sb.append('"').toString();
    }

    static String unescapeJson(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '\\' || i + 1 >= s.length()) {
                sb.append(c);
                continue;
            }
            char n = s.charAt(++i);
            switch (n) {
                case 'n' -> sb.append('\n');
                case 't' -> sb.append('\t');
                case 'r' -> sb.append('\r');
                case 'u' -> {
                    sb.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16));
                    i += 4;
                }
                default -> sb.append(n);
            }
        }
        return sb.toString();
    }

    // ---------------------------------------------------------------- misc

    /** The first address in Tailscale's 100.64.0.0/10 range; 127.0.0.1 if there is none. */
    static InetAddress tailscaleAddress() throws IOException {
        for (NetworkInterface nif : Collections.list(NetworkInterface.getNetworkInterfaces())) {
            for (InetAddress a : Collections.list(nif.getInetAddresses())) {
                byte[] b = a.getAddress();
                if (a instanceof Inet4Address && (b[0] & 0xff) == 100 && (b[1] & 0xc0) == 64) return a;
            }
        }
        log("no Tailscale address found; binding to 127.0.0.1 only");
        return InetAddress.getLoopbackAddress();
    }

    static Charset nativeCharset() {
        String n = System.getProperty("native.encoding");
        try {
            return n == null ? Charset.defaultCharset() : Charset.forName(n);
        } catch (Exception e) {
            return Charset.defaultCharset();
        }
    }

    static String require(Properties cfg, String key) {
        String v = cfg.getProperty(key, "").strip();
        if (v.isEmpty()) throw new IllegalStateException(key + " is not set in " + configFile);
        return v;
    }

    static synchronized void log(String msg) {
        String line = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME) + "  " + msg + System.lineSeparator();
        System.out.print(line);
        try {
            Files.writeString(actionLog, line, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ignored) {
        }
    }

    static String trace(Throwable t) {
        StringWriter w = new StringWriter();
        t.printStackTrace(new PrintWriter(w));
        return w.toString();
    }
}
