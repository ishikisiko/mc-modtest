package com.example.yuanxian.sim.runtime.player;

import com.example.yuanxian.alchemy.AlchemyKnowledge;
import com.example.yuanxian.alchemy.AlchemyRules;
import com.example.yuanxian.aptitude.AptitudeLearning;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.data.ModCultivationRegistries;
import com.example.yuanxian.cultivation.meditation.MeditationManager;
import com.example.yuanxian.cultivation.study.StudyMessages;
import com.example.yuanxian.cultivation.study.StudyStart;
import com.example.yuanxian.forging.ForgingKnowledge;
import com.example.yuanxian.forging.ForgingRules;
import com.example.yuanxian.item.ForgePatternItem;
import com.example.yuanxian.item.FormulaItem;
import com.example.yuanxian.item.TechniqueManualItem;
import com.example.yuanxian.npc.NpcDialogueText;
import com.example.yuanxian.sim.mentorship.MentorRules;
import com.example.yuanxian.sim.runtime.WorldSimRuntime;
import com.example.yuanxian.talisman.TalismanContent;
import com.example.yuanxian.talisman.TalismanForm;
import com.example.yuanxian.talisman.TalismanRules;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** 命簿持有授卷记录。抄本只携带该记录的身份，离师后仍按原记录核验。 */
public final class MentorCopies {
    private static final String MARK = "yuanxian_mentor_copy";

    private MentorCopies() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, MentorCopies::readSeal);
    }

    private static ResourceLocation art(String path) {
        return ResourceLocation.fromNamespaceAndPath("yuanxian", path);
    }

    private static TalismanContent.Variant ward(String path) {
        for (var variant : TalismanContent.VARIANTS) {
            if (variant.form() == TalismanForm.WARD && variant.itemId().equals(path)) return variant;
        }
        return null;
    }

    private static ItemStack original(ServerPlayer player, ResourceLocation lesson) {
        String path = lesson.getPath();
        return switch (lesson.getNamespace()) {
            case "art" -> TechniqueManualItem.manualFor(player.registryAccess(), art(path));
            case "alchemy" -> AlchemyRules.get().recipe(path)
                    .map(recipe -> BuiltInRegistries.ITEM.get(ResourceLocation.parse(recipe.formula())))
                    .filter(item -> item instanceof FormulaItem formula && path.equals(formula.recipeId()))
                    .map(ItemStack::new).orElse(ItemStack.EMPTY);
            case "forging" -> ForgingRules.get().recipe(path)
                    .map(recipe -> BuiltInRegistries.ITEM.get(ResourceLocation.parse(recipe.pattern())))
                    .filter(item -> item instanceof ForgePatternItem pattern && path.equals(pattern.recipeId()))
                    .map(ItemStack::new).orElse(ItemStack.EMPTY);
            case "talisman" -> ward(path) == null ? ItemStack.EMPTY : new ItemStack(TalismanContent.PAPER.get());
            default -> ItemStack.EMPTY;
        };
    }

    public static String name(ServerPlayer player, String key) {
        var lesson = ResourceLocation.tryParse(key);
        if (lesson == null) return "";
        if (lesson.getNamespace().equals("art")) {
            return ModCultivationRegistries.technique(player.registryAccess(), art(lesson.getPath()))
                    .map(def -> NpcDialogueText.of(Component.translatable(def.translationKey()))).orElse("");
        }
        if (lesson.getNamespace().equals("talisman")) {
            var variant = ward(lesson.getPath());
            return variant == null ? "" : NpcDialogueText.of(variant.name()) + "式";
        }
        var stack = original(player, lesson);
        return stack.isEmpty() ? "" : NpcDialogueText.of(stack.getHoverName());
    }

    public static String icon(ServerPlayer player, String key) {
        var lesson = ResourceLocation.tryParse(key);
        var stack = lesson == null ? ItemStack.EMPTY : original(player, lesson);
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    public static boolean known(ServerPlayer player, String key) {
        var lesson = ResourceLocation.tryParse(key);
        if (lesson == null) return false;
        String path = lesson.getPath();
        return switch (lesson.getNamespace()) {
            case "art" -> CultivationService.getProfile(player).learnedTechniques().containsKey(art(path));
            case "alchemy" -> AlchemyKnowledge.knows(player, path);
            case "forging" -> ForgingKnowledge.knows(player, path);
            case "talisman" -> ward(path) != null && learnedSeal(player, key);
            default -> false;
        };
    }

    /** 只查单卷的学习条件。师承关系、卷次、领取资格由授卷处另查。 */
    public static String blocked(ServerPlayer player, String key) {
        var lesson = ResourceLocation.tryParse(key);
        if (lesson == null || original(player, lesson).isEmpty()) return "找不到这份抄本。";
        if (known(player, key)) return "你已经学会了这一卷。";
        String path = lesson.getPath();
        return switch (lesson.getNamespace()) {
            case "art" -> artBlocked(player, art(path));
            case "alchemy" -> {
                var recipe = AlchemyRules.get().recipe(path).orElseThrow();
                int score = CultivationService.craftingAptitudes(player).alchemy();
                yield recipe.eligible(score) ? "" : "需要炼丹资质 " + recipe.requiredAptitude() + "，当前 " + score + "。";
            }
            // 普通器谱只要求配方有效，成器时再按工坊规则结算资质与品质。
            case "forging" -> "";
            case "talisman" -> {
                var variant = ward(path);
                if (CultivationService.getProfile(player).spiritualRoot().isEmpty()) yield "需要先觉醒灵根。";
                yield variant.allows(player) ? "" : "需要达到" + TalismanRules.get().realms().get(variant.realm() - 1).label() + "。";
            }
            default -> "找不到这份抄本。";
        };
    }

    private static String artBlocked(ServerPlayer player, ResourceLocation id) {
        var techniques = player.registryAccess().registryOrThrow(ModCultivationRegistries.TECHNIQUES);
        var definition = techniques.get(id);
        var realms = MeditationManager.realmLookup(player);
        var refusal = StudyStart.learnRefusal(id, CultivationService.getProfile(player), techniques::get,
                realms, MeditationManager.elementLookup(player)).orElse(null);
        if (refusal == StudyStart.Refusal.REALM_TOO_LOW) {
            var requirements = definition.requirements();
            var realm = realms.apply(requirements.minimumRealm().orElseThrow());
            String label = requirements.minimumStage().flatMap(realm::stage)
                    .map(stage -> stage.translationKey()).orElse(realm.translationKey());
            return "需要达到" + NpcDialogueText.of(Component.translatable(label)) + "。";
        }
        if (refusal == null || refusal == StudyStart.Refusal.AFFINITY_TOO_LOW) {
            var missing = AptitudeLearning.shortfall(player, definition);
            if (missing.isPresent()) return missing.get().message().getString();
        }
        if (refusal != null) {
            var subject = switch (refusal) {
                case PREVIOUS_REQUIRED, PREVIOUS_MASTERY_REQUIRED, PREVIOUS_INSIGHT_REQUIRED ->
                        definition.previous().map(techniques::get).orElse(null);
                default -> definition;
            };
            var title = subject == null ? Component.literal("前卷") : Component.translatable(subject.translationKey());
            return NpcDialogueText.of(Component.translatable(StudyMessages.key(refusal), title));
        }
        return "";
    }

    public static ItemStack make(ServerPlayer player, String key, long serial) {
        var lesson = ResourceLocation.tryParse(key);
        if (lesson == null || serial <= 0) return ItemStack.EMPTY;
        var stack = original(player, lesson);
        if (stack.isEmpty()) return ItemStack.EMPTY;
        new Stamp(player.getUUID(), key, serial).write(stack);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("师传抄本：" + name(player, key)));
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("仅限 " + player.getGameProfile().getName() + " 右键研读。"))));
        return stack;
    }

    /** 损坏的印记也算绑定件，不能降级为普通物品。 */
    public static boolean bound(ItemStack stack) {
        return !stack.isEmpty() && stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).contains(MARK);
    }

    record Stamp(UUID owner, String key, long serial) {
        void write(ItemStack stack) {
            var tag = new CompoundTag();
            tag.putUUID("Owner", owner);
            tag.putString("Key", key);
            tag.putLong("Serial", serial);
            CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> data.put(MARK, tag));
        }

        static Stamp read(ItemStack stack) {
            var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound(MARK);
            if (!tag.hasUUID("Owner") || tag.getString("Key").isEmpty()
                    || !tag.contains("Serial", Tag.TAG_LONG) || tag.getLong("Serial") <= 0) return null;
            return new Stamp(tag.getUUID("Owner"), tag.getString("Key"), tag.getLong("Serial"));
        }

        boolean matches(UUID player, String content) {
            return owner.equals(player) && key.equals(content);
        }
    }

    private static boolean valid(ServerPlayer player, Stamp stamp, String content) {
        return stamp != null && stamp.matches(player.getUUID(), content) && WorldSimRuntime.sim()
                .filter(sim -> sim.validMentorCopy(stamp.owner().toString(), content, stamp.serial())).isPresent();
    }

    public static boolean canReadRecipe(ServerPlayer player, ItemStack stack) {
        if (!bound(stack)) return true;
        String content = switch (stack.getItem()) {
            case FormulaItem formula -> "alchemy:" + formula.recipeId();
            case ForgePatternItem pattern -> "forging:" + pattern.recipeId();
            default -> "";
        };
        if (valid(player, Stamp.read(stack), content)) return true;
        player.displayClientMessage(Component.literal("这份抄本不属于你或已失效。"), true);
        return false;
    }

    /** 普通秘籍用 0，未获授权的抄本用 -1；正数必须与开始研读时一致。 */
    public static long studySerial(ServerPlayer player, ItemStack stack, ResourceLocation technique) {
        if (!bound(stack)) return com.example.yuanxian.combat.art.MentorshipSwordArt.find(technique).isPresent() ? -1 : 0;
        var stamp = Stamp.read(stack);
        if (!technique.getNamespace().equals("yuanxian") || !valid(player, stamp, "art:" + technique.getPath())
                || TechniqueManualItem.technique(stack, player.registryAccess()).filter(technique::equals).isEmpty()) return -1;
        return stamp.serial();
    }

    private static boolean learnedSeal(ServerPlayer player, String key) {
        return WorldSimRuntime.sim().filter(sim -> sim.learnedMentorSeal(player.getUUID().toString(), key)).isPresent();
    }

    private static void readSeal(PlayerInteractEvent.RightClickItem event) {
        var stack = event.getItemStack();
        if (!bound(stack) || !stack.is(TalismanContent.PAPER.get())) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isSpectator() || !player.isAlive()) return;
        var stamp = Stamp.read(stack);
        if (stamp == null || !stamp.key().startsWith("talisman:") || !valid(player, stamp, stamp.key())) {
            player.displayClientMessage(Component.literal("这份抄本不属于你或已失效。"), true);
            return;
        }
        String problem = blocked(player, stamp.key());
        if (!problem.isEmpty()) {
            player.displayClientMessage(Component.literal(problem), true);
            return;
        }
        var sim = WorldSimRuntime.sim().orElseThrow();
        if (!sim.learnMentorSeal(player.getUUID().toString(), stamp.key(), stamp.serial())) return;
        WorldSimPlayers.markDirty(player.getServer());
        if (!player.getAbilities().instabuild) stack.shrink(1);
        player.displayClientMessage(Component.literal("已学会" + name(player, stamp.key()) + "。"), true);
    }

    public static int requiredPulses(ServerPlayer player, TalismanContent.Variant variant) {
        return pulses(variant, key -> player != null && learnedSeal(player, key));
    }

    static int pulses(TalismanContent.Variant variant, Predicate<String> learned) {
        int base = TalismanRules.get().draw("pulses");
        if (variant.form() != TalismanForm.WARD || !learned.test("talisman:" + variant.itemId())) return base;
        return Math.max(1, base - MentorRules.get().sealPulseReduction());
    }
}
