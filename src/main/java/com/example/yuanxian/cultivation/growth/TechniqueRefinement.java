package com.example.yuanxian.cultivation.growth;

import com.example.yuanxian.aptitude.AptitudeLearning;
import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.TechniqueCategory;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.ToIntFunction;

public final class TechniqueRefinement {
    private TechniqueRefinement() { }

    public record Offer(ResourceLocation realm, TechniqueTrainingData.Price price,
                        ResourceLocation reference, AptitudeLearning.Shortfall shortage) {
        public boolean ready() { return reference != null && shortage == null; }
    }

    public static Optional<Offer> offer(RegistryAccess registries, CultivationProfile profile,
                                        ResourceLocation id, ToIntFunction<String> aptitude) {
        var lookup = (java.util.function.Function<ResourceLocation, TechniqueDefinition>)
                key -> ModCultivationRegistries.technique(registries, key).orElse(null);
        var art = lookup.apply(id);
        var progress = profile.learnedTechniques().get(id);
        if (art == null || progress == null || progress.revision() == Long.MAX_VALUE
                || com.example.yuanxian.combat.runtime.AirMovementRules.isManual(id)
                || (art.category() != TechniqueCategory.ACTIVE && art.category() != TechniqueCategory.MOVEMENT))
            return Optional.empty();
        var spec = TechniqueGrowth.definition(TechniqueGrowthRules.bundled(), id, lookup).orElse(null);
        if (spec == null || !TechniqueGrowth.mastered(spec, progress)) return Optional.empty();

        var data = TechniqueTrainingData.get();
        int original = data.originalRealm(art);
        int next = original + progress.refinedRealmSteps() + 1;
        if (original < 0 || next >= data.realms() || next > data.realmIndex(profile.realmId())) return Optional.empty();
        var price = data.refine(next, art);
        var realm = data.realm(next);
        var references = profile.learnedTechniques().keySet().stream().filter(key -> !key.equals(id))
                .filter(key -> {
                    var ref = lookup.apply(key);
                    return ref != null && ref.category() == TechniqueCategory.ACTIVE
                            && data.originalRealm(ref) == next && related(registries, art, ref);
                }).sorted(Comparator.<ResourceLocation>comparingInt(key -> lookup.apply(key).grade())
                        .thenComparing(ResourceLocation::toString)).toList();
        if (references.isEmpty()) return Optional.of(new Offer(realm, price, null, null));
        Offer first = null;
        for (var reference : references) {
            var shortfall = AptitudeLearning.shortfall(registries, lookup.apply(reference), aptitude).orElse(null);
            var offer = new Offer(realm, price, reference, shortfall);
            if (offer.ready()) return Optional.of(offer);
            if (first == null) first = offer;
        }
        return Optional.ofNullable(first);
    }

    private static boolean related(RegistryAccess access, TechniqueDefinition art, TechniqueDefinition ref) {
        if (art.school().isPresent() && art.school().equals(ref.school())) return true;
        var firstWeapon = art.school().flatMap(id -> ModCultivationRegistries.school(access, id))
                .flatMap(school -> school.weaponFamily());
        var secondWeapon = ref.school().flatMap(id -> ModCultivationRegistries.school(access, id))
                .flatMap(school -> school.weaponFamily());
        if (firstWeapon.isPresent()) return firstWeapon.equals(secondWeapon);
        if (secondWeapon.isPresent()) return false;
        List<ResourceLocation> elements = art.elements();
        return ref.elements().stream().anyMatch(elements::contains);
    }
}
