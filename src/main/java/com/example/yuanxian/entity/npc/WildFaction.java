package com.example.yuanxian.entity.npc;

/** 野外三方相互敌对。散修还会主动攻击怪物，邪修和劫修还会袭击玩家。 */
enum WildFaction {
    ROGUE, EVIL, REAVER;

    boolean targets(WildFaction other) {
        return other != null && other != this;
    }

    boolean huntsPlayers() {
        return this != ROGUE;
    }

    boolean huntsMonsters() {
        return this == ROGUE;
    }
}
