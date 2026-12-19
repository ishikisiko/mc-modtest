package com.example.yuanxian.sim;

import com.example.yuanxian.sim.data.ContentTables;
import com.example.yuanxian.sim.data.EncounterTable;
import com.example.yuanxian.sim.data.NpcHeartCatalogue;
import com.example.yuanxian.sim.data.RealmTable;
import com.example.yuanxian.sim.data.Rules;
import com.example.yuanxian.sim.data.SimResources;
import com.example.yuanxian.sim.commerce.CommerceRules;
import com.example.yuanxian.sim.profession.ProfessionRules;
import com.example.yuanxian.sim.life.LifeRules;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * Everything the world sim reads from {@code data/yuanxian/world_sim/}: the core's rules, realms
 * and encounters plus the content tables (names, techniques, lore, heritages, sect tasks). Load it with
 * {@link WorldSim#loadData}; it is immutable.
 */
public record SimData(
        Rules rules,
        RealmTable realms,
        EncounterTable encounters,
        ContentTables.Names names,
        List<ContentTables.Technique> techniques,
        ContentTables.Lore lore,
        List<ContentTables.Heritage> heritages,
        List<ContentTables.SectTask> sectTasks,
        LifeRules lifeRules, com.example.yuanxian.sim.commerce.CommerceRules commerceRules,
        com.example.yuanxian.sim.profession.ProfessionRules professionRules,
        com.example.yuanxian.sim.fate.NpcFatePool npcFates,
        com.example.yuanxian.sim.economy.PlayerEconomyRules playerEconomy,
        NpcHeartCatalogue npcHearts, boolean liveTrade) {
    public SimData(Rules rules, RealmTable realms, EncounterTable encounters, ContentTables.Names names,
            List<ContentTables.Technique> techniques, ContentTables.Lore lore, List<ContentTables.Heritage> heritages,
            List<ContentTables.SectTask> sectTasks, LifeRules lifeRules, CommerceRules commerceRules,
            ProfessionRules professionRules, com.example.yuanxian.sim.fate.NpcFatePool npcFates,
            com.example.yuanxian.sim.economy.PlayerEconomyRules playerEconomy, NpcHeartCatalogue npcHearts) {
        this(rules, realms, encounters, names, techniques, lore, heritages, sectTasks, lifeRules,
                commerceRules, professionRules, npcFates, playerEconomy, npcHearts, false);
    }

    /** 仅在线命簿跟随服务器已通过校验的报价和丹方；离线模拟保持调用方指定的固定输入。 */
    public SimData withLiveTrade() {
        return new SimData(rules, realms, encounters, names, techniques, lore, heritages, sectTasks, lifeRules,
                commerceRules, professionRules, npcFates, playerEconomy, npcHearts, true);
    }

    public CommerceRules commerceRules() {
        var trade = liveTrade ? SimResources.trade() : null;
        return trade == null ? commerceRules : trade.commerce();
    }

    public ProfessionRules professionRules() {
        var trade = liveTrade ? SimResources.trade() : null;
        return trade == null ? professionRules : trade.professions();
    }

    public SimData(Rules rules, RealmTable realms, EncounterTable encounters, ContentTables.Names names,
            List<ContentTables.Technique> techniques, ContentTables.Lore lore, List<ContentTables.Heritage> heritages,
            List<ContentTables.SectTask> sectTasks, LifeRules lifeRules,
            com.example.yuanxian.sim.commerce.CommerceRules commerceRules,
            com.example.yuanxian.sim.profession.ProfessionRules professionRules,
            com.example.yuanxian.sim.fate.NpcFatePool npcFates,
            com.example.yuanxian.sim.economy.PlayerEconomyRules playerEconomy) {
        this(rules, realms, encounters, names, techniques, lore, heritages, sectTasks, lifeRules, commerceRules,
                professionRules, npcFates, playerEconomy, NpcHeartCatalogue.bundled());
    }
    public SimData(Rules rules, RealmTable realms, EncounterTable encounters, ContentTables.Names names,
            List<ContentTables.Technique> techniques, ContentTables.Lore lore,
            List<ContentTables.Heritage> heritages, List<ContentTables.SectTask> sectTasks, LifeRules lifeRules,
            com.example.yuanxian.sim.commerce.CommerceRules commerceRules,
            com.example.yuanxian.sim.profession.ProfessionRules professionRules,
            com.example.yuanxian.sim.fate.NpcFatePool npcFates) {
        this(rules, realms, encounters, names, techniques, lore, heritages, sectTasks, lifeRules,
                commerceRules, professionRules, npcFates, com.example.yuanxian.sim.economy.PlayerEconomyRules.disabled());
    }
    public SimData(Rules rules, RealmTable realms, EncounterTable encounters, ContentTables.Names names,
            List<ContentTables.Technique> techniques, ContentTables.Lore lore,
            List<ContentTables.Heritage> heritages, List<ContentTables.SectTask> sectTasks, LifeRules lifeRules,
            com.example.yuanxian.sim.commerce.CommerceRules commerceRules,
            com.example.yuanxian.sim.profession.ProfessionRules professionRules) {
        this(rules, realms, encounters, names, techniques, lore, heritages, sectTasks, lifeRules,
                commerceRules, professionRules, com.example.yuanxian.sim.fate.NpcFatePool.bundled());
    }
    public SimData(Rules rules, RealmTable realms, EncounterTable encounters, ContentTables.Names names,
            List<ContentTables.Technique> techniques, ContentTables.Lore lore,
            List<ContentTables.Heritage> heritages, List<ContentTables.SectTask> sectTasks, LifeRules lifeRules,
            com.example.yuanxian.sim.commerce.CommerceRules commerceRules) {
        this(rules,realms,encounters,names,techniques,lore,heritages,sectTasks,lifeRules,commerceRules,
                com.example.yuanxian.sim.profession.ProfessionRules.disabled());
    }
    public SimData(Rules rules, RealmTable realms, EncounterTable encounters, ContentTables.Names names,
            List<ContentTables.Technique> techniques, ContentTables.Lore lore,
            List<ContentTables.Heritage> heritages, List<ContentTables.SectTask> sectTasks, LifeRules lifeRules) {
        this(rules,realms,encounters,names,techniques,lore,heritages,sectTasks,lifeRules,
                com.example.yuanxian.sim.commerce.CommerceRules.disabled());
    }

    public static final String DIRECTORY = "data/yuanxian/world_sim/";

    /** Opens one data path (relative, no leading slash); returns null when it does not exist. */
    @FunctionalInterface
    public interface ResourceOpener {
        InputStream open(String path) throws IOException;
    }

    /** Technique by id, or null. */
    public ContentTables.Technique technique(String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        for (ContentTables.Technique t : techniques) {
            if (t.id().equals(id)) {
                return t;
            }
        }
        return null;
    }

    /** Heritage by id, or null. */
    public ContentTables.Heritage heritage(String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        for (ContentTables.Heritage h : heritages) {
            if (h.id().equals(id)) {
                return h;
            }
        }
        return null;
    }

    /** The heritage whose chain holds a technique, or null. */
    public ContentTables.Heritage heritageOfTechnique(String techniqueId) {
        if (techniqueId == null || techniqueId.isEmpty()) {
            return null;
        }
        for (ContentTables.Heritage h : heritages) {
            if (h.techniques().contains(techniqueId)) {
                return h;
            }
        }
        return null;
    }

    /** Sect task by id, or null. */
    public ContentTables.SectTask sectTask(String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        for (ContentTables.SectTask t : sectTasks) {
            if (t.id().equals(id)) {
                return t;
            }
        }
        return null;
    }

    /** Artifact by id, or null. */
    public ContentTables.Artifact artifact(String id) {
        for (ContentTables.Artifact a : lore.artifacts()) {
            if (a.id().equals(id)) {
                return a;
            }
        }
        return null;
    }
}
