package com.example.yuanxian.worldplan.landmark;

import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.TechniqueProgress;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.growth.TechniqueGrowth;
import com.example.yuanxian.cultivation.growth.TechniqueGrowthRules;
import com.example.yuanxian.cultivation.growth.TechniqueTrainingData;
import java.util.HashMap;
import java.util.Locale;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/** The same bounded quote drives the preview and the server's one-profile commit. */
public final class MasteryTransfer {
    public static final String TEXT = "screen.yuanxian.donghuang_transfer.";
    private static final TechniqueGrowthRules RULES = TechniqueGrowthRules.bundled();

    public enum Problem {
        NONE, SELECT, SAME, REALM, GRADE, FULL, EMPTY, STALE, INVALID;

        public Component message() {
            return Component.translatable(TEXT + "problem." + name().toLowerCase(Locale.ROOT));
        }
    }

    public record Entry(ResourceLocation id, TechniqueDefinition definition, TechniqueGrowthRules.Technique growth,
                        TechniqueProgress progress, int originalRealm) {
        public long points() { return progress.masteryPoints(); }
        public int cap() { return growth.cap(); }
        public String stage(long points) { return RULES.stageNames().get(growth.stage(points)); }
        public Component name() { return Component.translatable(definition.translationKey()); }
    }

    public record Quote(Problem problem, int limit) {}

    private MasteryTransfer() {}

    public static @Nullable Entry entry(RegistryAccess access, CultivationProfile profile, ResourceLocation id) {
        var progress = profile.learnedTechniques().get(id);
        if (progress == null) return null;
        var definition = ModCultivationRegistries.technique(access, id).orElse(null);
        if (definition == null) return null;
        var growth = TechniqueGrowth.definition(RULES, id, key -> definition).orElse(null);
        int realm = TechniqueTrainingData.get().originalRealm(definition);
        return growth == null || realm < 0 ? null : new Entry(id, definition, growth, progress, realm);
    }

    public static Quote quote(@Nullable Entry from, @Nullable Entry to) {
        if (from == null || to == null) return new Quote(Problem.SELECT, 0);
        if (from.id().equals(to.id())) return new Quote(Problem.SAME, 0);
        if (from.originalRealm() != to.originalRealm()) return new Quote(Problem.REALM, 0);
        if (from.definition().grade() != to.definition().grade()) return new Quote(Problem.GRADE, 0);
        if (to.points() >= to.cap()) return new Quote(Problem.FULL, 0);
        if (from.points() == 0) return new Quote(Problem.EMPTY, 0);
        return new Quote(Problem.NONE, (int) Math.min(from.points(), to.cap() - to.points()));
    }

    static CultivationProfile replacement(CultivationProfile profile, Entry from, Entry to, int amount) {
        var learned = new HashMap<>(profile.learnedTechniques());
        learned.put(from.id(), from.progress().withMasteryPoints(from.points() - amount));
        learned.put(to.id(), to.progress().withMasteryPoints(to.points() + amount));
        return profile.withLearnedTechniques(learned);
    }
}
