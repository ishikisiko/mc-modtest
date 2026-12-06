package com.example.yuanxian.cultivation;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record TechniqueProgress(long masteryPoints, String insight, int insightSpent, long revision, int masteryRemainder, int refinedRealmSteps) {
    public static final TechniqueProgress ZERO = new TechniqueProgress(0);

    private record Saved(long mastery, String insight, int spent, long revision, int remainder, int refined) { }
    private static final Codec<Saved> SAVED = RecordCodecBuilder.create(i -> i.group(
            Codec.LONG.fieldOf("mastery_points").forGetter(Saved::mastery),
            Codec.STRING.optionalFieldOf("insight", "").forGetter(Saved::insight),
            Codec.INT.optionalFieldOf("insight_spent", 0).forGetter(Saved::spent),
            Codec.LONG.optionalFieldOf("growth_revision", 0L).forGetter(Saved::revision),
            Codec.intRange(0, 9999).optionalFieldOf("mastery_remainder", 0).forGetter(Saved::remainder),
            Codec.intRange(0, 4).optionalFieldOf("refined_realm_steps", 0).forGetter(Saved::refined)
    ).apply(i, Saved::new));
    public static final Codec<TechniqueProgress> CODEC = SAVED.comapFlatMap(TechniqueProgress::decode,
            p -> new Saved(p.masteryPoints(), p.insight(), p.insightSpent(), p.revision(), p.masteryRemainder(), p.refinedRealmSteps()));

    public TechniqueProgress(long masteryPoints, String insight, int insightSpent, long revision, int masteryRemainder) {
        this(masteryPoints, insight, insightSpent, revision, masteryRemainder, 0);
    }

    public TechniqueProgress(long masteryPoints, String insight, int insightSpent, long revision) {
        this(masteryPoints,insight,insightSpent,revision,0);
    }

    public TechniqueProgress(long masteryPoints) { this(masteryPoints, "", 0, 0); }

    public TechniqueProgress {
        if (masteryPoints < 0 || masteryRemainder < 0 || masteryRemainder >= 10000 || refinedRealmSteps < 0 || refinedRealmSteps > 4) {
            throw new IllegalArgumentException("Technique mastery must be non-negative, got " + masteryPoints);
        }
        if (insight == null || !insight.matches("[a-z_]{0,32}") || insightSpent < 0 || insightSpent > 1000 || revision < 0)
            throw new IllegalArgumentException("Invalid technique growth account");
        if (insight.isEmpty() && insightSpent != 0) throw new IllegalArgumentException("Spent insight must name a direction");
    }

    public TechniqueProgress withMasteryPoints(long value) {
        return value == masteryPoints ? this : new TechniqueProgress(value, insight, insightSpent, revision, masteryRemainder, refinedRealmSteps);
    }

    public TechniqueProgress choose(String choice, int cost) {
        if (choice.isBlank() || cost < 0) throw new IllegalArgumentException("Invalid insight choice");
        return new TechniqueProgress(masteryPoints, choice, Math.addExact(insightSpent, cost), Math.incrementExact(revision), masteryRemainder, refinedRealmSteps);
    }

    public TechniqueProgress refine() {
        return new TechniqueProgress(masteryPoints, insight, insightSpent, Math.incrementExact(revision),
                masteryRemainder, refinedRealmSteps + 1);
    }

    private static DataResult<TechniqueProgress> decode(Saved saved) {
        try {
            return DataResult.success(new TechniqueProgress(saved.mastery(), saved.insight(), saved.spent(), saved.revision(), saved.remainder(), saved.refined()));
        } catch (IllegalArgumentException exception) {
            return DataResult.error(exception::getMessage);
        }
    }
}
