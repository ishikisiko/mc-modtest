package com.example.yuanxian.sim.runtime.player;

import com.example.yuanxian.sim.mentorship.MentorRules;
import com.example.yuanxian.sim.runtime.commerce.CommerceInventory;
import com.example.yuanxian.talisman.TalismanBatch;
import com.example.yuanxian.talisman.TalismanContent;
import com.example.yuanxian.talisman.TalismanForm;
import com.example.yuanxian.talisman.TalismanRules;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MentorCopiesTest {
    @BeforeAll static void bootstrap() {
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test void ownershipAndContentSurviveRenamingAndCopyingWithoutChangingOrdinaryPaper() {
        var owner = UUID.randomUUID();
        var paper = new ItemStack(Items.PAPER);
        CustomData.update(DataComponents.CUSTOM_DATA, paper, tag -> tag.putInt("other", 1));
        var copy = paper.copy();
        var stamp = new MentorCopies.Stamp(owner, "talisman:talisman_ward", 1L << 35);
        stamp.write(copy);
        copy.set(DataComponents.CUSTOM_NAME, Component.literal("素符纸"));
        assertFalse(MentorCopies.bound(paper));
        assertTrue(MentorCopies.bound(copy));
        assertEquals(1, copy.get(DataComponents.CUSTOM_DATA).copyTag().getInt("other"));
        var restored = MentorCopies.Stamp.read(copy.copy());
        assertEquals(stamp, restored);
        assertTrue(restored.matches(owner, stamp.key()));
        assertFalse(restored.matches(UUID.randomUUID(), stamp.key()));
        assertFalse(restored.matches(owner, "talisman:talisman_ward_golden_core"));
        assertEquals(1, CommerceInventory.orderGrade(paper, "material"));
        assertEquals(0, CommerceInventory.orderGrade(copy, "material"));
    }

    @Test void brokenSerialDoesNotTurnACopyIntoAnUnboundItem() {
        var stack = new ItemStack(Items.BOOK);
        new MentorCopies.Stamp(UUID.randomUUID(), "art:jianqi_jue", 0).write(stack);
        assertTrue(MentorCopies.bound(stack));
        assertNull(MentorCopies.Stamp.read(stack));
        assertEquals(0, CommerceInventory.orderGrade(stack, "material"));
    }

    @Test void onlyTheLearnedWardTierGetsAShorterDraftAndTheCostSurvivesReload() {
        int base = TalismanRules.get().draw("pulses");
        var ward = new TalismanContent.Variant(TalismanForm.WARD, 1);
        var advanced = new TalismanContent.Variant(TalismanForm.WARD, 2);
        var other = new TalismanContent.Variant(TalismanForm.LIGHTNING, 1);
        String key = "talisman:talisman_ward";
        assertEquals(base, MentorCopies.pulses(ward, ignored -> false));
        assertEquals(base, MentorCopies.pulses(advanced, key::equals));
        assertEquals(base, MentorCopies.pulses(other, ignored -> true));
        int cost = MentorCopies.pulses(ward, key::equals);
        assertEquals(Math.max(1, base - MentorRules.get().sealPulseReduction()), cost);
        var draft = new TalismanBatch(UUID.randomUUID(), TalismanForm.WARD.ordinal(), 80, 3, 3,
                0, cost, TalismanRules.get().draw("power_per_pulse")).advance();
        assertEquals(draft, TalismanBatch.load(draft.save()));
    }
}
