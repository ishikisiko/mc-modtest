package com.example.yuanxian.tuning;

import com.example.yuanxian.alchemy.AlchemyRules;
import com.example.yuanxian.resources.BuiltinResources;
import com.example.yuanxian.sim.data.SimResources;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.LoggerFactory;

/** 游戏完成整个数据包重载后才切换快照。失败的候选随对应的资源管理器释放。 */
public final class GameplayTuning {
    // 单机创建世界时会重新打开资源管理器，但沿用选世界时构建的配方管理器。
    private static final Map<RecipeManager, TuningSnapshot> PENDING = Collections.synchronizedMap(new WeakHashMap<>());
    private static volatile TuningSnapshot active;
    private static volatile boolean hosting;

    static {
        SimResources.bindTrade(() -> {
            var snapshot = active;
            return snapshot == null ? null : snapshot.trade();
        });
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> {
            var recipes = event.getServerResources().getRecipeManager();
            event.addListener((ResourceManagerReloadListener) resources -> PENDING.put(recipes, prepare(resources)));
        });
        NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent event) -> {
            activate(event.getServer());
            hosting = true;
        });
        NeoForge.EVENT_BUS.addListener(GameplayTuning::sync);
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            active = null;
            hosting = false;
            PENDING.clear();
        });
    }

    public static TuningSnapshot current() {
        return active;
    }

    public static InputStream alchemyDefinitions() throws IOException {
        var snapshot = active;
        return snapshot == null ? BuiltinResources.open(AlchemyRules.RESOURCE)
                : new ByteArrayInputStream(snapshot.source().bytes(AlchemyRules.RESOURCE));
    }

    private static TuningSnapshot prepare(ResourceManager resources) {
        try {
            var source = TuningPayload.read(path -> resources.open(ResourceLocation.fromNamespaceAndPath(
                    "yuanxian", path.substring("data/yuanxian/".length()))));
            var candidate = TuningSnapshot.parse(source);
            candidate.checkItems(GameplayTuning::checkItem);
            return candidate;
        } catch (IOException | RuntimeException error) {
            throw new IllegalArgumentException("源仙制作或交易规则加载失败：" + error.getMessage(), error);
        }
    }

    private static void checkItem(String item) {
        if (item.startsWith("#")) return;
        var id = ResourceLocation.parse(item);
        if (id.equals(BuiltInRegistries.ITEM.getDefaultKey()) || !BuiltInRegistries.ITEM.containsKey(id)) {
            throw new IllegalArgumentException("物品未注册或为空气：" + item);
        }
    }

    private static void activate(MinecraftServer server) {
        var snapshot = PENDING.remove(server.getRecipeManager());
        if (snapshot == null) snapshot = prepare(server.getResourceManager());
        active = snapshot;
        LoggerFactory.getLogger(GameplayTuning.class).info("源仙制作和交易规则已生效：丹方 {}，器谱 {}，灵膳 {}，商铺报价 {}",
                snapshot.alchemy().recipes().size(), snapshot.forging().recipes().size(),
                snapshot.kitchen().meals.size(), snapshot.trade().commerce().offers().size());
    }

    private static void sync(OnDatapackSyncEvent event) {
        if (event.getPlayer() == null) activate(event.getPlayerList().getServer());
        var payload = active.source();
        event.getRelevantPlayers().forEach(player -> PacketDistributor.sendToPlayer(player, payload));
    }

    public static void receive(TuningPayload payload) {
        // 单机与局域网主机的客户端共用服务器快照，不能反向覆盖服务器状态。
        if (!hosting) active = TuningSnapshot.parse(payload);
    }

    public static void disconnect() {
        if (!hosting) active = null;
    }

    private GameplayTuning() {}
}
