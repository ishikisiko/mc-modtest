package com.example.yuanxian.entity.npc;

/** 只有参加野外遭遇的三方才会主动寻找对手。 */
enum WildFaction {
    ROGUE, EVIL, REAVER;

    boolean targets(WildFaction other) {
        return other != null && other != this;
    }

    boolean huntsPlayers() {
        return this != ROGUE;
    }
}
