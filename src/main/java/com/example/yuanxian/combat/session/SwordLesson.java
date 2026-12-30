package com.example.yuanxian.combat.session;

import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.combat.art.MentorshipSwordArt;
import com.example.yuanxian.combat.definition.CombatSkillDefinition;
import com.example.yuanxian.combat.definition.CombatStyles;
import com.example.yuanxian.combat.runtime.CombatCaster;
import com.example.yuanxian.cultivation.CultivationProfile;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.TechniqueCategory;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.data.TechniqueEffects;
import com.example.yuanxian.cultivation.technique.TechniqueRequirementEvaluator;
import java.util.Optional;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** 剑灵按功法目录读取剑招。消耗和冷却属于剑本身，不套用主人手中的另一件武器。 */
public record SwordLesson(ResourceLocation id, ArtDefinition art, CombatSkillDefinition wave, int cost,
                          int cooldown, double range, Role role) {
    public enum Role { CLOSE, AREA, RANGED, WARD, SANCTUARY }

    public static Optional<SwordLesson> learned(ServerPlayer owner, ResourceLocation id) {
        return learned(owner.registryAccess(), CombatCaster.profile(owner), id);
    }

    public static Optional<SwordLesson> learned(RegistryAccess registries, CultivationProfile profile, ResourceLocation id) {
        if (!profile.learnedTechniques().containsKey(id)) return Optional.empty();
        var def = ModCultivationRegistries.technique(registries, id).orElse(null);
        if (def == null || def.category() != TechniqueCategory.ACTIVE
                || def.school().flatMap(s -> ModCultivationRegistries.school(registries, s))
                        .flatMap(s -> s.weaponFamily()).filter("sword"::equals).isEmpty()
                || !TechniqueRequirementEvaluator.evaluate(registries, profile, def).satisfied()) return Optional.empty();
        return resolve(id, def);
    }

    static Optional<SwordLesson> resolve(ResourceLocation id, TechniqueDefinition def) {
        var active = def.effects().flatMap(TechniqueEffects::active).orElse(null);
        if (active == null || !active.skill().equals(id) || active.qiCost() <= 0) return Optional.empty();
        var art = ArtDefinition.find(id).orElse(null);
        if (art == null) {
            return CombatStyles.bundled().skill(id).filter(skill -> def.school().filter(skill.school()::equals).isPresent())
                    .map(skill -> new SwordLesson(id, null, skill, active.qiCost(), skill.cooldownTicks(0), skill.range(), Role.RANGED));
        }
        if (!art.family().equals("sword") || art.qiCost() != active.qiCost()
                || def.school().filter(art.school()::equals).isEmpty()) return Optional.empty();
        var mentor = MentorshipSwordArt.find(id).orElse(null);
        Role role;
        double range;
        if (mentor != null) {
            range = mentor.range();
            role = switch (mentor.kind()) {
                case ORBIT -> Role.WARD;
                case SANCTUARY -> Role.SANCTUARY;
                case SWEEP -> Role.RANGED;
                case BARRAGE -> Role.AREA;
            };
        } else if (art.lock().isPresent()) {
            var lock = art.lock().orElseThrow();
            range = lock.range();
            role = lock.strikes() > 1 ? Role.AREA : Role.RANGED;
        } else if (art.realmTimeline().isPresent()) {
            var timeline = art.realmTimeline().orElseThrow();
            range = timeline.range();
            role = timeline.phases().stream().anyMatch(phase -> phase.effect().equals("blade"))
                    ? Role.RANGED : Role.AREA;
        } else {
            range = art.phases().getFirst().reach();
            role = Role.CLOSE;
        }
        return Optional.of(new SwordLesson(id, art, null, active.qiCost(), art.cooldownTicks(), range, role));
    }

    /** 同等适用时按玩家放入的顺序选。没有箭矢威胁就不花灵力开护体剑阵。 */
    public int priority(boolean incomingArrow, boolean defending, boolean clustered, double distance, double close) {
        if (role == Role.WARD) return incomingArrow ? 5 : 0;
        if (role == Role.SANCTUARY) return incomingArrow || defending ? 4 : 0;
        if (distance > range) return 0;
        if (role == Role.CLOSE) return 3;
        if (role == Role.AREA) return clustered ? 4 : 1;
        return distance > close ? 3 : 1;
    }
}
