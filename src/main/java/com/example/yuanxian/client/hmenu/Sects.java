package com.example.yuanxian.client.hmenu;

/** 宗门徽记：按名字里的字挑，挑不到的固定分一枚。 */
final class Sects {
    private static final String[][] BY_NAME = {
            {"青木", "pine"}, {"建木", "tree"}, {"扶桑", "tree"}, {"竹", "bamboo"}, {"莲", "lotus"}, {"花", "flower"}, {"草", "herb"}, {"叶", "wood"},
            {"鹤", "crane"}, {"凤", "phoenix"}, {"乌", "phoenix"}, {"龟", "turtle"}, {"鳌", "turtle"}, {"蛟", "dragon"}, {"龙", "dragon"},
            {"蛇", "beast"}, {"蟾", "beast"}, {"灵枢", "needle"}, {"洪荒", "beast"}, {"八荒", "beast"},
            {"雷", "bolt"}, {"电", "bolt"}, {"霆", "bolt"}, {"寒潭", "s3"}, {"镜", "mirror"}, {"冰", "snow"}, {"霜", "snow"}, {"寒", "snow"},
            {"丹", "gourd"}, {"鼎", "gourd"}, {"霞", "s4"}, {"阳", "s1"}, {"月", "moon"}, {"太阴", "moon"},
            {"魂", "skull"}, {"骨", "skull"}, {"煞", "skull"}, {"血", "skull"}, {"魔", "skull"}, {"冥", "skull"}, {"幽", "skull"},
            {"焰", "firewheel"}, {"火", "firewheel"}, {"焚", "firewheel"}, {"水", "water"}, {"波", "tide"}, {"浪", "tide"}, {"湖", "water"}, {"池", "water"},
            {"瀛", "boat"}, {"岛", "boat"}, {"厚土", "s2"}, {"坤", "s2"}, {"昆", "s2"}, {"不周", "pillar"}, {"崖", "rock"}, {"翠屏", "screenm"}, {"梧", "tree"},
            {"天机", "s5"}, {"天衍", "s5"}, {"两仪", "s6"}, {"太一", "s6"}, {"太初", "s6"}, {"玄黄", "s6"}, {"无极", "s6"}, {"混元", "s6"}, {"太虚", "s6"},
            {"机", "gear"}, {"工", "gear"}, {"炼", "anvil"}, {"紫微", "s0"}, {"星", "star"}, {"曜", "star"}, {"辰", "star"}, {"罡", "star"},
            {"云", "cloud"}, {"风", "vortex"}, {"虹", "road"}, {"霄", "airstep"}, {"天", "wheel"}, {"剑", "swordring"}, {"金", "metal"}};
    private static final String[] REST = {"torii", "bell", "seal", "lantern", "s0", "s6", "pagoda", "scroll"};

    private Sects() { }

    static String icon(String name) {
        for (String[] each : BY_NAME) if (name.contains(each[0]) && Glyphs.has(each[1])) return each[1];
        return REST[Math.floorMod(name.hashCode(), REST.length)];
    }
}
