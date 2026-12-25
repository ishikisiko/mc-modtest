package com.example.yuanxian.aptitude;

import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import java.util.Optional;
import java.util.function.ToIntFunction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** 灵根和兵器资质的学习门槛在开始研读与每次结算时复查。 */
public final class AptitudeLearning {
    private AptitudeLearning() { }

    public record Shortfall(String id, int required, int actual, boolean weapon) {
        public Component message() {
            return Component.literal("学习这门功法需要" + AptitudeRuntime.name(id) + (weapon ? "资质 " : " ")
                    + required + "，当前 " + actual);
        }
    }

    public static boolean accepts(ServerPlayer player, TechniqueDefinition technique, boolean notify) {
        if (technique == null) return false;
        var shortfall = shortfall(player, technique);
        if (notify) shortfall.ifPresent(missing -> player.sendSystemMessage(missing.message()));
        return shortfall.isEmpty();
    }

    public static Optional<Shortfall> shortfall(ServerPlayer player, TechniqueDefinition technique) {
        return shortfall(player.registryAccess(), technique, id -> AptitudeRuntime.score(player, id));
    }

    public static Optional<Shortfall> shortfall(RegistryAccess registries, TechniqueDefinition technique,
                                                ToIntFunction<String> score) {
        for (var element : technique.elements()) {
            int required = requiredElement(technique, element);
            int actual = score.applyAsInt(element.getPath());
            if (actual < required) return Optional.of(new Shortfall(element.getPath(), required, actual, false));
        }
        String family = weapon(registries, technique).orElse(null);
        if (family == null) return Optional.empty();
        int minimum = AptitudeRules.get().minimumForGrade(technique.grade());
        int actual = score.applyAsInt(family);
        return actual < minimum ? Optional.of(new Shortfall(family, minimum, actual, true)) : Optional.empty();
    }

    public static int requiredElement(TechniqueDefinition technique, ResourceLocation element) {
        return Math.max(AptitudeRules.get().minimumForGrade(technique.grade()),
                technique.requirements().minimumElementAptitude().getOrDefault(element, 0));
    }

    public static Optional<String> weapon(RegistryAccess registries, TechniqueDefinition technique) {
        return technique.school().flatMap(id -> ModCultivationRegistries.school(registries, id))
                .flatMap(school -> school.weaponFamily()).filter(AptitudeRules.get().weapons()::contains);
    }
}
