package com.example.yuanxian.aptitude;

import com.example.yuanxian.alchemy.AlchemyKnowledge;
import com.example.yuanxian.alchemy.AlchemyRules;
import com.example.yuanxian.cultivation.CultivationAttachments;
import com.example.yuanxian.cultivation.CultivationService;
import com.example.yuanxian.cultivation.crafting.CraftingRules;
import com.example.yuanxian.combat.definition.CombatStyles;
import com.example.yuanxian.entity.npc.NpcEntity;
import com.example.yuanxian.item.ModItems;
import com.example.yuanxian.sim.runtime.WorldSimRuntime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** 六类培养的正式服务器入口。每次奖励校验玩家、实际行为与当前课程。 */
public final class AptitudeCultivation {
    private static final String OWNER = "yuanxian_memory_owner", COURSE = "yuanxian_memory_course";
    private AptitudeCultivation() { }
    public static void register() {
        NeoForge.EVENT_BUS.addListener(AptitudeCultivation::tick);
        NeoForge.EVENT_BUS.addListener(AptitudeCultivation::death);
        NeoForge.EVENT_BUS.addListener(AptitudeCultivation::interact);
        NeoForge.EVENT_BUS.addListener(AptitudeCultivation::landInteract);
        NeoForge.EVENT_BUS.addListener(AptitudeCultivation::repairAtAnvil);
        NeoForge.EVENT_BUS.addListener(AptitudeCultivation::guardDamage);
        NeoForge.EVENT_BUS.addListener(AptitudeCultivation::guardTick);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent e) -> {
            if (e.getEntity().getPersistentData().hasUUID(OWNER)) e.setDroppedExperience(0);
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) stop(p);
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppingEvent e) -> {
            for (ServerPlayer p : e.getServer().getPlayerList().getPlayers()) stop(p);
            LAND.clear();
        });
    }
    public static int itemLimit(int tier) {
        var r = AptitudeRules.get();
        return tier < 1 || tier > r.growth("item_tiers") ? 0 : r.growth("item_initial_limit") + (tier - 1) * r.growth("item_limit_per_tier");
    }
    private static boolean eligible(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && CultivationService.getProfile(p).awakened();
    }
    public static boolean use(ServerPlayer p, ItemStack stack, String kind) {
        if (!eligible(p)) return reject(p, "先觉醒灵根，才能进行资质培养。");
        CultivationService.initializeAptitudes(p);
        var payload = AptitudeContent.data(stack); String id = payload.getString("aptitude");
        int limit = itemLimit(payload.getInt("tier"));
        boolean restoreOnly = kind.equals("research") && id.equals("alchemy")
                && payload.getInt("tier") == AptitudeRules.get().growth("item_tiers")
                && unknownFormula(p).isPresent();
        if (!AptitudeRules.get().valid(id) || limit == 0 || AptitudeRuntime.score(p, id) >= limit && !restoreOnly)
            return reject(p, "这份材料不适用于当前资质。");
        var rules = AptitudeRules.get();
        if (kind.equals("fruit") || kind.equals("book")) {
            if (kind.equals("fruit") != rules.elements().contains(id)) return false;
            int gain = Math.min(limit - AptitudeRuntime.score(p, id), rules.growth(kind.equals("fruit") ? "fruit_gain" : "book_gain"));
            if (!AptitudeRuntime.add(p, id, gain, kind.equals("fruit") ? "炼化灵果" : "研读资质书")) return false;
        } else {
            if (CultivationService.aptitudes(p).training().isPresent()) return reject(p, "先完成或停止当前研习。");
            boolean started = kind.equals("memory") ? memory(p, id, limit) : research(p, id, limit);
            if (!started) return false;
        }
        if (!p.isCreative()) stack.shrink(1);
        return true;
    }
    static boolean pay(ServerPlayer player, int amount) {
        if (player.isCreative()) return true;
        var source = com.example.yuanxian.spiritstone.SpiritStoneSources.open(player);
        var copies = source.copies();
        return com.example.yuanxian.spiritstone.SpiritStoneStorage.remove(copies,
                s -> s.is(com.example.yuanxian.item.SpiritStoneTags.LOW_GRADE_SPIRIT_STONE), amount) && source.commit(copies);
    }
    private static AptitudeTraining training(ServerPlayer p, String kind, String id, String target, int required, int gain, int teacher, int duration, int ceiling) {
        var pos = p.blockPosition();
        return new AptitudeTraining(kind, id, target, 0, required, gain, AptitudeRuntime.clock(p) + duration,
                p.level().dimension().location().toString(), pos.getX(), pos.getY(), pos.getZ(), teacher, ceiling);
    }
    private static void install(ServerPlayer p, AptitudeTraining course) {
        var state = CultivationService.aptitudes(p);
        CultivationService.replaceAptitudes(p, state.withTraining(Optional.of(course)), true);
    }
    public static void stop(ServerPlayer p) {
        LAND.remove(p.getUUID()); cleanup(p); CultivationService.replaceAptitudes(p, CultivationService.aptitudes(p).withTraining(Optional.empty()), true);
    }
    private static boolean memory(ServerPlayer p, String id, int limit) {
        var r = AptitudeRules.get();
        if (!r.weapons().contains(id) || p.serverLevel().getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL)
            return reject(p, "战意试炼需要非和平难度及兵器传承。");
        String courseId = UUID.randomUUID().toString(); var mobs = new java.util.ArrayList<net.minecraft.world.entity.Mob>();
        int count = r.growth("memory_kills");
        for (int i = 0; i < count; i++) {
            net.minecraft.world.entity.Mob mob = switch(id) {
                case "sword" -> com.example.yuanxian.entity.ModEntities.RIDGE_REAVER.get().create(p.serverLevel());
                case "spear" -> com.example.yuanxian.entity.ModEntities.REDPLATE_LIZARD.get().create(p.serverLevel());
                default -> com.example.yuanxian.entity.ModEntities.DEMON_WOLF.get().create(p.serverLevel());
            };
            if (mob == null) return false;
            double angle = 2 * Math.PI * i / count;
            mob.moveTo(p.getX() + r.growth("memory_spawn_radius") * Math.cos(angle), p.getY(), p.getZ() + r.growth("memory_spawn_radius") * Math.sin(angle), 0, 0);
            if (!p.serverLevel().hasChunkAt(mob.blockPosition()) || !p.serverLevel().noCollision(mob)
                    || !p.serverLevel().getBlockState(mob.blockPosition().below()).isSolidRender(p.level(), mob.blockPosition().below()))
                return reject(p, "周围需要有足够平坦、已加载的演武空地。");
            mob.getPersistentData().putUUID(OWNER, p.getUUID()); mob.getPersistentData().putString(COURSE, courseId);
            mob.setPersistenceRequired(); mob.setCustomName(Component.literal(AptitudeRuntime.name(id) + "战意残影"));
            mob.setCustomNameVisible(true); mob.setTarget(p);
            mobs.add(mob);
        }
        var added = new java.util.ArrayList<net.minecraft.world.entity.Mob>();
        for (var mob : mobs) {
            if (!p.serverLevel().addFreshEntity(mob)) { added.forEach(net.minecraft.world.entity.Mob::discard); return false; }
            added.add(mob);
            var profile = CultivationService.getProfile(p);
            try { var key = com.example.yuanxian.stats.StatsRules.bundled().playerKey(profile.realmId().toString(), profile.stageId().toString());
                com.example.yuanxian.stats.runtime.StatsRuntime.applyRealm(mob, key.realmId(), key.stage());
                mob.setHealth(mob.getMaxHealth());
            } catch (IllegalArgumentException ignored) { }
        }
        install(p, training(p, "memory", id, courseId, count, Math.min(limit - AptitudeRuntime.score(p, id), r.growth("memory_gain")), -1, r.growth("memory_duration_ticks"), limit));
        message(p, "战意已展开，请使用" + AptitudeRuntime.name(id) + "对应兵器击败残影。"); return true;
    }
    private static Optional<AlchemyRules.Recipe> unknownFormula(ServerPlayer player) {
        return AlchemyRules.get().researchTarget(AptitudeRuntime.score(player, "alchemy"),
                player.getData(CultivationAttachments.FORMULAS.get()));
    }
    private static boolean research(ServerPlayer p, String id, int limit) {
        var r = AptitudeRules.get(); if (!r.crafts().contains(id)) return false;
        int quality = r.growth("research_quality");
        if (id.equals("talisman")) {
            int required = CraftingRules.get().thresholds().get(quality - 1).minimum();
            if (AptitudeRuntime.score(p, id) < required)
                return reject(p, "制符资质达到 " + required + " 点后才能画出课题所需的符箓。");
        }
        String target = "craft";
        if (id.equals("forging") && p.getOffhandItem().isDamaged()) {
            ItemStack artifact = p.getOffhandItem();
            if (CombatStyles.bundled().weapon(artifact).isEmpty()
                    || com.example.yuanxian.forging.ForgedEquipment.repairCosts(artifact).isEmpty())
                return reject(p, "副手需要持有可修复的模组兵器。");
            target = UUID.randomUUID().toString();
        }
        if (!pay(p, r.growth("research_cost"))) return reject(p, "研究所需下品灵石不足。");
        if (!target.startsWith("craft")) {
            ItemStack artifact = p.getOffhandItem();
            var data = artifact.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            data.putString("yuanxian_research", target); artifact.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        }
        install(p, training(p, "research", id, target, 1, r.growth("research_gain"), -1, r.growth("memory_duration_ticks"), limit));
        if (target.startsWith("craft")) {
            p.sendSystemMessage(Component.literal(AptitudeRuntime.name(id) + "课题已开始，成品需达到")
                    .append(com.example.yuanxian.alchemy.PillQuality.name(quality)).append("或更高品质。"));
        } else message(p, "修复课题已开始，请在锻台修复副手标记的兵器。");
        return true;
    }
    public static void crafted(ServerPlayer p, String id, String recipe, int quality, ItemStack result) {
        var course = CultivationService.aptitudes(p).training().orElse(null);
        if (course == null || !valid(p, course) || !course.kind().equals("research") || !course.aptitude().equals(id)) return;
        boolean repair = !course.target().startsWith("craft");
        boolean accepted = repair ? result.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag()
                .getString("yuanxian_research").equals(course.target()) && recipe.equals("repair") && !result.isDamaged()
                : !recipe.equals("repair") && quality >= AptitudeRules.get().growth("research_quality");
        if (accepted) finish(p, course);
    }
    static String teachingBlock(ServerPlayer p, NpcEntity npc) {
        var state = CultivationService.aptitudes(p);
        if (state.training().isPresent()) return "请先完成或停止当前研习。";
        long days = state.teachingDaysLeft(WorldSimRuntime.calendarDay(p.getServer()));
        if (days > 0) return "还需等 " + days + " 天才能再次请教。";
        var sim = WorldSimRuntime.sim().orElse(null);
        if (sim == null) return "命簿尚未就绪，暂时无法请教。";
        String player = p.getUUID().toString();
        int sect = npc.isLedgerAvatar() ? sim.sectOf(npc.ledgerPersonId()) : -1;
        int standing = sect < 0 ? 0 : sim.playerMember(player).map(m -> m.standings().getOrDefault(sect, 0)).orElse(0);
        var rules = AptitudeRules.get();
        if (rules.canStudyWith(standing, sim.jianghuReputation(player))) return "";
        String sectRequirement = sect < 0 ? "" : "与老师所在宗门的交情达到 " + rules.growth("teaching_min_standing") + "，或";
        return "请教需要" + sectRequirement + "江湖声望达到 " + rules.growth("teaching_min_reputation") + "。";
    }
    static void teaching(ServerPlayer p, NpcEntity npc, String id, int quotedCost) {
        var rules = AptitudeRules.get();
        if (!eligible(p) || !rules.valid(id) || !npc.isAlive() || npc.level() != p.level() || npc.combatEngaged()
                || p.distanceToSqr(npc) > Math.pow(rules.growth("teaching_range"), 2) || npc.getTarget() != null) return;
        String block = teachingBlock(p, npc);
        if (!block.isEmpty()) { reject(p, block); return; }
        int current = AptitudeRuntime.score(p, id);
        int teacher = AptitudeRuntime.score(npc, id);
        int difference = teacher - current;
        if (difference <= 0) { reject(p, "这位修士当前无法继续指导这一项资质。"); return; }
        int cost = rules.teachingCost(current);
        if (quotedCost != cost) { reject(p, "学费已变化，请重新向老师请教。"); return; }
        if (!pay(p, cost)) { reject(p, "授业需要 " + cost + " 枚下品灵石。"); return; }
        install(p, training(p, "teaching", id, npc.getUUID().toString(), rules.growth("teaching_duration_ticks"),
                Math.min(difference, rules.growth("teaching_gain")), npc.ledgerPersonId(),
                rules.growth("teaching_duration_ticks") * rules.growth("teaching_timeout_multiplier"), teacher));
        message(p, "开始接受" + npc.getName().getString() + "的" + AptitudeRuntime.name(id) + "指导，请留在老师附近。");
    }
    private static void interact(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !(event.getTarget() instanceof NpcEntity npc)
                || !event.getItemStack().is(ModItems.CULTIVATION_HANDBOOK.get()) || !eligible(p) || p.distanceToSqr(npc) > Math.pow(AptitudeRules.get().growth("teaching_range"), 2)) return;
        CultivationService.initializeAptitudes(p);
        if (!npc.isAlive() || npc.getTarget() != null || npc.combatEngaged()) return;
        p.openMenu(new SimpleMenuProvider((id, inventory, owner) -> new AptitudeTeachingMenu(id, p, npc), Component.literal(npc.getName().getString() + " · 资质授业")));
        event.setCancellationResult(InteractionResult.SUCCESS); event.setCanceled(true);
    }
    private static boolean valid(ServerPlayer p, AptitudeTraining course) {
        return eligible(p) && AptitudeRuntime.clock(p) <= course.deadline()
                && p.level().dimension().location().toString().equals(course.dimension());
    }
    private static void tick(ServerTickEvent.Post event) {
        for (ServerPlayer p : event.getServer().getPlayerList().getPlayers()) {
            landTick(p);
            var course = CultivationService.aptitudes(p).training().orElse(null);
            if (course == null) continue;
            if (!valid(p, course)) { stop(p); message(p, "本次研习已结束。"); continue; }
            if (!course.kind().equals("teaching")) continue;
            NpcEntity teacher = p.serverLevel().getEntitiesOfClass(NpcEntity.class, p.getBoundingBox().inflate(AptitudeRules.get().growth("teaching_range")),
                    npc -> npc.isAlive() && (course.teacher() >= 0 ? npc.ledgerPersonId() == course.teacher() : npc.getUUID().toString().equals(course.target())))
                    .stream().findFirst().orElse(null);
            if (teacher == null || teacher.getTarget() != null || teacher.combatEngaged()
                    || p.distanceToSqr(teacher) > Math.pow(AptitudeRules.get().growth("teaching_range"), 2)) {
                stop(p); message(p, "老师已离开或正在交战，本次授业中止。"); continue;
            }
            var next = course.advance(1);
            if (next.progress() >= next.required()) finish(p, next); else installSilent(p, next);
        }
    }
    private static void installSilent(ServerPlayer p, AptitudeTraining course) {
        CultivationService.replaceAptitudes(p, CultivationService.aptitudes(p).withTraining(Optional.of(course)), course.progress() % 20 == 0);
    }
    private static void death(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer dead) { stop(dead); return; }
        CompoundTag tag = event.getEntity().getPersistentData(); if (!tag.hasUUID(OWNER)) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer p) || !tag.getUUID(OWNER).equals(p.getUUID())) return;
        var course = CultivationService.aptitudes(p).training().orElse(null);
        if (course == null || !course.kind().equals("memory") || !valid(p, course) || !course.target().equals(tag.getString(COURSE))) return;
        String family = CombatStyles.bundled().weapon(p.getMainHandItem()).flatMap(w -> w.family()).orElse("");
        if (!family.equals(course.aptitude())) return;
        var next = course.advance(1);
        if (next.progress() >= next.required()) finish(p, next); else { install(p, next); message(p, "战意试炼：" + next.progress() + " / " + next.required()); }
    }
    private static void guardDamage(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof LivingEntity attacker) {
            var attackerData = attacker.getPersistentData();
            if (attackerData.hasUUID(OWNER) && !attackerData.getUUID(OWNER).equals(event.getEntity().getUUID())) {
                event.setCanceled(true); return;
            }
        }
        var tag = event.getEntity().getPersistentData(); if (!tag.hasUUID(OWNER)) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer p) || !tag.getUUID(OWNER).equals(p.getUUID())
                || !event.getSource().is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK)) { event.setCanceled(true); return; }
        var course = CultivationService.aptitudes(p).training().orElse(null);
        String family = CombatStyles.bundled().weapon(p.getMainHandItem()).flatMap(w -> w.family()).orElse("");
        if (course == null || !course.kind().equals("memory") || !course.target().equals(tag.getString(COURSE))
                || !family.equals(course.aptitude())) event.setCanceled(true);
    }
    private static void guardTick(net.neoforged.neoforge.event.tick.EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.Mob mob) || mob.level().isClientSide()) return;
        var tag = mob.getPersistentData(); if (!tag.hasUUID(OWNER)) return;
        var owner = mob.level().getServer().getPlayerList().getPlayer(tag.getUUID(OWNER));
        var course = owner == null ? null : CultivationService.aptitudes(owner).training().orElse(null);
        if (course == null || !course.kind().equals("memory") || !course.target().equals(tag.getString(COURSE))
                || !valid(owner, course) || owner.level() != mob.level()) mob.discard();
        else mob.setTarget(owner);
    }
    private static void finish(ServerPlayer p, AptitudeTraining course) {
        if (!valid(p, course)) return;
        CultivationService.replaceAptitudes(p, CultivationService.aptitudes(p).withTraining(Optional.empty()), false);
        cleanup(p);
        int gain = Math.max(0, Math.min(course.reward(), course.ceiling() - AptitudeRuntime.score(p, course.aptitude())));
        boolean awarded = AptitudeRuntime.add(p, course.aptitude(), gain, switch(course.kind()) {
            case "teaching" -> "名师授业"; case "memory" -> "战意传承"; default -> "完成研究";
        });
        if (awarded && course.kind().equals("teaching")) {
            var state = CultivationService.aptitudes(p);
            CultivationService.replaceAptitudes(p, state.afterTeaching(WorldSimRuntime.calendarDay(p.getServer())), true);
        }
        if (course.kind().equals("research") && course.aptitude().equals("alchemy")) {
            // 按结算后的真实资质和已学丹方选取，避免手记上限或途中学方导致复原落空。
            unknownFormula(p).ifPresent(formula -> {
                if (AlchemyKnowledge.learn(p, formula.id()))
                    p.sendSystemMessage(Component.literal("已根据手记复原丹方：")
                            .append(Component.translatable("item." + formula.formula().replace(':', '.'))));
            });
        }
    }
    private static void cleanup(ServerPlayer p) {
        int radius = AptitudeRules.get().growth("memory_radius");
        for (ServerLevel level : p.getServer().getAllLevels()) for (var mob : level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class,
                new AABB(p.blockPosition()).inflate(radius), e -> e.getPersistentData().hasUUID(OWNER)
                        && e.getPersistentData().getUUID(OWNER).equals(p.getUUID()))) mob.discard();
    }
    private static void repairAtAnvil(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !eligible(p) || !p.isShiftKeyDown()
                || !net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(event.getLevel().getBlockState(event.getPos()).getBlock()).toString().equals("yuanxian:forging_anvil")) return;
        if (!(event.getLevel().getBlockEntity(event.getPos()) instanceof com.example.yuanxian.block.entity.ForgingAnvilBlockEntity anvil)
                || !anvil.available()) return;
        var course = CultivationService.aptitudes(p).training().orElse(null);
        ItemStack original = event.getItemStack();
        if (course == null || !valid(p, course) || !course.kind().equals("research") || !course.aptitude().equals("forging")
                || course.target().startsWith("craft") || !original.isDamaged()
                || !original.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getString("yuanxian_research").equals(course.target())) return;
        ItemStack result = original.copy();
        result.setDamageValue(Math.max(0,result.getDamageValue()-com.example.yuanxian.forging.ForgedEquipment.repairAmount(result)));
        var source = com.example.yuanxian.spiritstone.SpiritStoneSources.open(p);
        var costs = com.example.yuanxian.forging.ForgedEquipment.repairCosts(original);
        if (costs.isEmpty()) { reject(p,"该兵器没有对应的修复材料。"); return; }
        var plan = com.example.yuanxian.forging.ForgingCosts.plan(source.copies(),costs);
        if (plan.isEmpty() || !source.commit(plan.orElseThrow())) { reject(p,"修复课题所需材料不足。"); return; }
        p.setItemInHand(event.getHand(), result); p.getInventory().setChanged();
        AptitudeRuntime.equipmentCompleted(p,result,true);
        if (result.isDamaged()) message(p,"本次修复完成，器物仍有损伤，可以继续修复。");
        event.setCancellationResult(InteractionResult.SUCCESS); event.setCanceled(true);
    }
    private static void landInteract(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getEntity().isShiftKeyDown() || !event.getItemStack().is(ModItems.CULTIVATION_HANDBOOK.get())) return;
        var ground = SpiritGround.at(event.getLevel().getBlockState(event.getPos()));
        if (ground == null) return;
        // 客户端也要消费这次点击，避免随后调用手册的 use 打开指南。
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        if (!eligible(p)) { reject(p, "觉醒灵根后才能炼化灵地。"); return; }
        int missing = ground.missing(p.serverLevel(), event.getPos());
        if (missing > 0) { reject(p, ground.hint(missing)); return; }
        if (LAND.containsKey(p.getUUID())) { reject(p, "已开始灵地炼化，请先完成或使用 /资质 停止。"); return; }
        CultivationService.initializeAptitudes(p);
        String element = ground.element.getPath();
        var r = AptitudeRules.get();
        if (r.landGain(AptitudeRuntime.score(p, element)) == 0) {
            reject(p, "灵地只能将" + AptitudeRuntime.name(element) + "提升到 " + r.growth("land_limit") + " 点，可改用高阶灵果。");
            return;
        }
        var state = CultivationService.aptitudes(p); long now = AptitudeRuntime.clock(p);
        if (state.receipts().getOrDefault("land/" + element, 0L) > now) { reject(p, "这一系灵气尚未重新凝聚。"); return; }
        int cost = r.growth("land_fuel");
        if (!pay(p, cost)) { reject(p, "炼化需要 " + cost + " 枚下品灵石。"); return; }
        LAND.put(p.getUUID(), new Land(ground, event.getPos().immutable(), p.position(), 0,
                now + r.growth("memory_duration_ticks"), p.level().dimension().location().toString()));
        p.displayClientMessage(Component.literal("请按 ").append(Component.keybind("key.yuanxian.start_normal_meditation"))
                .append(" 在原地打坐 " + (r.growth("land_duration_ticks") + 19) / 20 + " 秒，提升" + AptitudeRuntime.name(element) + "。"), false);
    }
    private record Land(SpiritGround ground, BlockPos source, net.minecraft.world.phys.Vec3 origin, int progress, long deadline, String dimension) { }
    private static final Map<UUID, Land> LAND = new java.util.HashMap<>();
    public static void landTick(ServerPlayer p) {
        var work = LAND.get(p.getUUID()); if (work == null) return;
        if (!eligible(p) || !p.level().dimension().location().toString().equals(work.dimension())
                || AptitudeRuntime.clock(p) > work.deadline() || p.position().distanceToSqr(work.origin()) > Math.pow(AptitudeRules.get().growth("land_move_distance"), 2)
                || SpiritGround.at(p.serverLevel().getBlockState(work.source())) != work.ground()
                || work.ground().missing(p.serverLevel(), work.source()) > 0) { LAND.remove(p.getUUID()); return; }
        var meditation = com.example.yuanxian.cultivation.meditation.MeditationManager.status(p);
        if (!meditation.state().meditating() || meditation.study().isPresent() || meditation.practice().isPresent()) return;
        int next = work.progress() + 1;
        if (next < AptitudeRules.get().growth("land_duration_ticks")) {
            LAND.put(p.getUUID(), new Land(work.ground(), work.source(), work.origin(), next, work.deadline(), work.dimension()));
            return;
        }
        LAND.remove(p.getUUID());
        String element = work.ground().element.getPath();
        int gain = AptitudeRules.get().landGain(AptitudeRuntime.score(p, element));
        if (gain == 0) {
            message(p, AptitudeRuntime.name(element) + "已达到灵地炼化上限。");
            return;
        }
        if (AptitudeRuntime.add(p, element, gain, "灵地炼化")) {
            var state = CultivationService.aptitudes(p);
            CultivationService.replaceAptitudes(p, state.counter(true, "land/" + element,
                    AptitudeRuntime.clock(p) + AptitudeRules.get().growth("land_cooldown_ticks")), true);
            AptitudeFruitDrops.landCompleted(p, work.source(), element);
        }
    }
    private static boolean reject(ServerPlayer p, String text) { message(p, text); return false; }
    private static void message(ServerPlayer p, String text) { p.displayClientMessage(Component.literal(text), false); }
}
