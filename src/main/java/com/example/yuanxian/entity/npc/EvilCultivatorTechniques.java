package com.example.yuanxian.entity.npc;

import com.example.yuanxian.combat.definition.CombatStyles;
import com.example.yuanxian.combat.art.ArtDefinition;
import com.example.yuanxian.aptitude.AptitudeRuntime;
import com.example.yuanxian.entity.tactics.TacticalRules;
import com.example.yuanxian.combat.elemental.ElementalRules;
import com.example.yuanxian.combat.runtime.CombatCaster;
import com.example.yuanxian.combat.runtime.CombatDamageService;
import com.example.yuanxian.cultivation.data.HeartMethod.Slot;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.data.SchoolDefinition;
import com.example.yuanxian.cultivation.data.SchoolRuntime;
import com.example.yuanxian.cultivation.data.TechniqueCategory;
import com.example.yuanxian.cultivation.data.TechniqueDefinition;
import com.example.yuanxian.cultivation.technique.HeartTechniques;
import com.example.yuanxian.item.TechniqueManualItem;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** Birth loadouts and manual rewards use the same current, public technique catalogue. */
final class EvilCultivatorTechniques {
    record Entry(ResourceLocation id, TechniqueDefinition definition, SchoolDefinition school) {
        int grade() { return definition.grade(); }
        boolean commonHeart() {
            return definition.isCore() && definition.school().isEmpty() && definition.elements().isEmpty();
        }
        boolean matches(AttackStyle style) {
            if (commonHeart()) return true;
            if (definition.category() == TechniqueCategory.MOVEMENT && school == null) {
                var guard = definition.effects().flatMap(e -> e.guard());
                return guard.isEmpty() || guard.get().weapon().isEmpty() || guard.get().weapon().equals(style.family());
            }
            if (school == null) return false;
            if (style.element() != null) return school.runtime().orElse(null) == SchoolRuntime.SPELL
                    && school.elementLean().contains(style.element());
            return school.weaponFamily().filter(style.family()::equals).isPresent();
        }
    }

    record AttackStyle(String family, ResourceLocation element) {
        static final AttackStyle SWORD = new AttackStyle("sword", null);
        boolean known() { return !family.isEmpty() || element != null; }
    }

    private EvilCultivatorTechniques() { }

    private static List<Entry> publicTechniques(RegistryAccess access) {
        var exclusive = access.registryOrThrow(ModCultivationRegistries.HERITAGES).stream()
                .filter(heritage -> heritage.exclusive()).flatMap(heritage -> heritage.techniques().stream())
                .collect(Collectors.toUnmodifiableSet());
        var techniques = access.registryOrThrow(ModCultivationRegistries.TECHNIQUES);
        return techniques.entrySet().stream()
                .filter(entry -> entry.getValue().grade() > 0 && !exclusive.contains(entry.getKey().location())
                        && !com.example.yuanxian.combat.definition.BasicCombat.manual(entry.getKey().location()))
                .map(entry -> new Entry(entry.getKey().location(), entry.getValue(),
                        entry.getValue().school().flatMap(id -> ModCultivationRegistries.school(access, id)).orElse(null)))
                .sorted(Comparator.comparing(Entry::id)).toList();
    }

    static NpcSkillLoadout birthLoadout(EvilCultivatorEntity npc) {
        var tier = EvilCultivatorRules.get().tier(npc.prodigy());
        var style = new AttackStyle(NpcEquipment.family(npc), null);
        var catalogue = publicTechniques(npc.registryAccess());
        var eligible = catalogue.stream()
                .filter(entry -> entry.grade() <= tier.learnedMaxGrade() && entry.matches(style))
                .filter(entry -> CombatCaster.eligible(npc, entry.definition()))
                .toList();
        var core = best(eligible.stream().filter(entry -> entry.definition().isCore()
                && HeartTechniques.slot(entry.definition()) == Slot.SPIRIT).toList(), npc.getRandom());
        var learned = new ArrayList<NpcSkillLoadout.Learned>();
        core.ifPresent(entry -> learned.add(new NpcSkillLoadout.Learned(entry.id().toString(), tier.startingMastery(), false, 1)));
        addOffense(npc, tier, style, catalogue, learned);
        var defense = eligible.stream().filter(entry -> entry.definition().category() == TechniqueCategory.MOVEMENT
                && NpcSkillRuntime.executable(entry.id(), entry.definition())
                && entry.definition().previous().isEmpty()).toList();
        for (boolean guard : List.of(false, true)) {
            best(defense.stream().filter(entry -> entry.definition().effects().flatMap(e -> e.guard()).isPresent() == guard)
                    .toList(), npc.getRandom()).ifPresent(entry -> learned.add(
                            new NpcSkillLoadout.Learned(entry.id().toString(), tier.startingMastery(), true, 1)));
        }
        return new NpcSkillLoadout("", core.map(entry -> entry.id().toString()).orElse(""), learned);
    }

    private enum Use { MELEE, RANGE, AREA, TRAVEL, AIR }

    private record Option(Entry entry, Use use, String element) {}

    private static Option option(Entry entry, AttackStyle style, int rank) {
        var art = ArtDefinition.find(entry.id()).orElse(null);
        var spell = art == null ? null : art.elemental().orElse(null);
        if (spell != null) {
            if (rank < 2 || !(spell.role().equals("basic") || spell.role().equals("escape"))) return null;
            Use use = spell.utility() ? Use.TRAVEL : NpcSkillRuntime.airSpell(art) ? Use.AIR : Use.RANGE;
            return new Option(entry, use, spell.element().id());
        }
        if (!entry.matches(style)) return null;
        if (art == null) return new Option(entry, Use.RANGE, "");
        if (art.phases().stream().anyMatch(p -> p.shape().equals("ring") || p.arc() >= 180))
            return new Option(entry, Use.AREA, "");
        double far = TacticalRules.get().band(style.family(), rank).getLast();
        return new Option(entry, NpcSkillRuntime.range(art) > far ? Use.RANGE : Use.MELEE, "");
    }

    private static void addOffense(EvilCultivatorEntity npc, EvilCultivatorRules.Tier tier, AttackStyle style,
                                   List<Entry> catalogue, List<NpcSkillLoadout.Learned> learned) {
        int rank = TacticalRules.rank(npc);
        var choices = catalogue.stream().filter(e -> e.definition().category() == TechniqueCategory.ACTIVE
                        && e.grade() <= tier.activeGrades().get(rank) && NpcSkillRuntime.executable(e.id(), e.definition()))
                .map(e -> option(e, style, rank)).filter(java.util.Objects::nonNull)
                .filter(o -> CombatCaster.eligible(npc, o.entry().definition())).toList();
        var used = java.util.EnumSet.noneOf(Use.class);
        var known = new java.util.HashSet<ResourceLocation>();
        learned.forEach(row -> known.add(ResourceLocation.parse(row.id())));
        for (int slot = 0; slot < tier.activeCounts().get(rank); slot++) {
            boolean first = slot == 0;
            var options = choices.stream().filter(o -> !known.contains(o.entry().id()))
                    .filter(o -> o.entry().definition().previous().map(known::contains).orElse(true))
                    .filter(o -> !first || o.element().isEmpty())
                    .filter(o -> !used.contains(o.use())).toList();
            if (options.isEmpty()) break;
            int priority = options.stream().mapToInt(o -> preference(o, used, rank)).max().orElseThrow();
            var pool = options.stream().filter(o -> preference(o, used, rank) == priority).toList();
            String element = pool.stream().map(Option::element).filter(s -> !s.isEmpty()).distinct()
                    .sorted(Comparator.<String>comparingInt(e -> AptitudeRuntime.score(npc, e)).reversed()
                            .thenComparing(Comparator.naturalOrder())).findFirst().orElse("");
            var choice = best(pool.stream().filter(o -> o.element().equals(element)).map(Option::entry).toList(),
                    npc.getRandom()).orElseThrow();
            known.add(choice.id());
            used.add(option(choice, style, rank).use());
            learned.add(new NpcSkillLoadout.Learned(choice.id().toString(), tier.startingMastery(), true, 0));
        }
    }

    private static int preference(Option option, java.util.Set<Use> used, int rank) {
        if (used.isEmpty()) return 0;
        if (rank >= 3 && !used.contains(Use.AIR) && option.use() == Use.AIR) return 4;
        if (rank >= 3 && (option.use() == Use.TRAVEL || option.use() == Use.AREA)) return 3;
        if (used.contains(Use.RANGE) || used.contains(Use.AIR))
            return option.use() == Use.TRAVEL || option.use() == Use.MELEE ? 2 : 1;
        return option.use() == Use.RANGE || option.use() == Use.AIR ? 2 : 1;
    }

    private static Optional<Entry> best(List<Entry> entries, RandomSource random) {
        if (entries.isEmpty()) return Optional.empty();
        int highest = entries.stream().mapToInt(Entry::grade).max().orElseThrow();
        var pool = entries.stream().filter(entry -> entry.grade() == highest).toList();
        return Optional.of(pool.get(random.nextInt(pool.size())));
    }

    static ItemStack manual(EvilCultivatorEntity npc, DamageSource source) {
        var rules = EvilCultivatorRules.get();
        var tier = rules.tier(npc.prodigy());
        var random = npc.getRandom();
        if (random.nextDouble() >= tier.manualChance()) return ItemStack.EMPTY;
        return pick(publicTechniques(npc.registryAccess()), tier, attackStyle(npc, source), rules.manualPreference(), random)
                .map(entry -> TechniqueManualItem.manualFor(npc.registryAccess(), entry.id()))
                .orElse(ItemStack.EMPTY);
    }

    /** Draw the preference bucket before the grade so the 50% is conditional on a manual drop. */
    static Optional<Entry> pick(List<Entry> entries, EvilCultivatorRules.Tier tier, AttackStyle style,
            double preference, RandomSource random) {
        var allowed = entries.stream().filter(entry -> tier.gradeWeight(entry.grade()) > 0).toList();
        if (allowed.isEmpty()) return Optional.empty();
        var pool = allowed;
        if (style.known()) {
            boolean prefer = random.nextDouble() < preference;
            var bucket = allowed.stream().filter(entry -> entry.matches(style) == prefer).toList();
            if (!bucket.isEmpty()) pool = bucket;
        }
        int weight = pool.stream().map(Entry::grade).distinct().mapToInt(tier::gradeWeight).sum();
        int ticket = random.nextInt(weight);
        for (int grade = 1; grade <= TechniqueManualItem.MAX_GRADE; grade++) {
            int selectedGrade = grade;
            var atGrade = pool.stream().filter(entry -> entry.grade() == selectedGrade).toList();
            if (atGrade.isEmpty()) continue;
            ticket -= tier.gradeWeight(grade);
            if (ticket < 0) return Optional.of(atGrade.get(random.nextInt(atGrade.size())));
        }
        throw new IllegalStateException("Manual grade draw did not select an available grade");
    }

    private static AttackStyle attackStyle(LivingEntity victim, DamageSource source) {
        var element = ElementalRules.type(source);
        if (element.isPresent()) {
            return new AttackStyle("", ResourceLocation.fromNamespaceAndPath("yuanxian", element.get().id()));
        }
        String weaponFamily = CombatDamageService.weaponFamilyForHit(victim, source).orElseGet(() -> {
            if (!(source.getEntity() instanceof LivingEntity attacker) || source.getDirectEntity() != attacker
                    || !source.is(DamageTypes.PLAYER_ATTACK) && !source.is(DamageTypes.MOB_ATTACK)) return "";
            var weapon = attacker.getMainHandItem();
            return CombatStyles.bundled().weapon(weapon).flatMap(weaponDefinition -> weaponDefinition.family())
                    .orElseGet(() -> weapon.is(ItemTags.SWORDS) ? "sword" : weapon.isEmpty() ? "fist" : "");
        });
        return new AttackStyle(weaponFamily, null);
    }
}
