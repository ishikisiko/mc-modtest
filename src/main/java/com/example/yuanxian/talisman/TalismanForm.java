package com.example.yuanxian.talisman;

import java.util.Arrays;
import java.util.Locale;

public enum TalismanForm {
    LIGHTNING("radius", "amount"), SNARE(), WARD("amount"), HOME(), RECALL(),
    BLADE("range", "amount"), FLAME("range", "amount"), FROST("ticks", "radius"),
    REPEL("radius"), BREAK_SHIELD("amount"), BREAK_ARMOR("amount"), IRON_SKIN("amount"),
    POISE("ticks"), UNBIND("ticks"), HEAL("amount"), REGENERATION("amount");

    public static final int RECIPE_COUNT = Arrays.stream(values())
            .mapToInt(form -> form.battle() ? TalismanRules.REALM_COUNT : 1).sum();
    private final String[] fields;

    TalismanForm(String... fields) { this.fields = fields; }

    public String id() { return name().toLowerCase(Locale.ROOT); }
    public boolean battle() { return fields.length != 0; }
    String[] fields() { return fields; }
}
