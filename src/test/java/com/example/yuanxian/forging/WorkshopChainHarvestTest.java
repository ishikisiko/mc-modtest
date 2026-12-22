package com.example.yuanxian.forging;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class WorkshopChainHarvestTest {
    @Test void readFiveRealmDefaultsAndScaleConfiguredLimits() {
        var realms=List.of("qi_refining","foundation_establishment","golden_core","nascent_soul","spirit_transformation");
        int[] intervals={10,6,4,2,1};
        for (int rank=0;rank<realms.size();rank++){
            assertEquals(rank,WorkshopChainConfig.rank("yuanxian:"+realms.get(rank)));
            assertEquals(new WorkshopChainConfig.PickaxeLimits(3+3*rank,8<<rank),WorkshopChainConfig.pickaxe(rank));
            assertEquals(intervals[rank],WorkshopChainConfig.axeInterval(rank));
        }
        assertEquals(new WorkshopChainConfig.PickaxeLimits(17,45),WorkshopChainConfig.pickaxe(2,3,7,5,3));
        assertEquals(-1,WorkshopChainConfig.rank("yuanxian:unsupported"));
    }

    @Test void oreSearchUsesConnectedNeighboursAndLimitsIncludingTheInitialBlock() {
        var origin=BlockPos.ZERO;
        var network=Set.of(origin.east(),origin.east(2),origin.east(3),origin.east(4),origin.west(2));
        var broken=new HashSet<BlockPos>();
        assertEquals(3,WorkshopHarvestSearch.mine(origin,new WorkshopChainConfig.PickaxeLimits(3,3),
                p -> network.contains(p)&&broken.add(p)));
        assertEquals(Set.of(origin.east(),origin.east(2)),broken);
        broken.clear();
        assertEquals(4,WorkshopHarvestSearch.mine(origin,new WorkshopChainConfig.PickaxeLimits(3,10),
                p -> network.contains(p)&&broken.add(p)));
        assertEquals(Set.of(origin.east(),origin.east(2),origin.east(3)),broken);
        assertEquals(1,WorkshopHarvestSearch.mine(origin,new WorkshopChainConfig.PickaxeLimits(6,10),
                p -> !p.equals(origin.east())&&network.contains(p)));
    }

    @Test void leafSearchUsesSixConnectedFacesFromEveryActualCutOnlyOnce() {
        var a = BlockPos.ZERO;
        var b = a.above(8);
        var crown = new HashSet<BlockPos>();
        for (int i = 1; i <= 7; i++) crown.add(a.east(i));
        crown.add(b.west());
        crown.add(a.north().above()); // 只有角相接
        crown.add(a.south(2)); // 中间隔着空气或永久叶
        var leaves = WorkshopHarvestSearch.leaves(List.of(a, b), crown::contains);
        assertEquals(7, leaves.size());
        assertTrue(leaves.contains(a.east(6)));
        assertFalse(leaves.contains(a.east(7)));
        assertTrue(leaves.contains(b.west()));
        var overlap = WorkshopHarvestSearch.leaves(List.of(a, a.east(8)), crown::contains);
        assertEquals(7, overlap.size());
        assertEquals(7, Set.copyOf(overlap).size());
    }

    @Test void sameTreeLogCountAddsToEveryLeafBatchWithinTheSpecialtyCap() {
        assertEquals(4, WorkshopChainConfig.leavesPerStep());
        assertEquals(4, WorkshopLeafDecay.amount("forged_axe", 32));
        assertEquals(4, WorkshopLeafDecay.amount("jindan_jinwu_axe", 3));
        assertEquals(6, WorkshopLeafDecay.amount("jindan_jinwu_axe", 4));
        assertEquals(10, WorkshopLeafDecay.amount("jindan_jinwu_axe", 40));
        assertEquals(7, WorkshopLeafDecay.amount("huashen_dari_axe", 8));
        assertEquals(16, WorkshopLeafDecay.amount("huashen_dari_axe", 48));
    }

    @Test void treesKeepTouchingBranchesWithTheirOwnRoot() {
        var root=BlockPos.ZERO;
        var neighbor=root.east(4);
        var branch=root.above(2).east();
        var neighborBranch=neighbor.above(2).west();
        var bridge=root.above(2).east(2);
        var forest=Set.of(root,root.above(),root.above(2),branch,bridge,neighborBranch,
                neighbor,neighbor.above(),neighbor.above(2));
        assertEquals(Set.of(root.above(),root.above(2),branch),Set.copyOf(WorkshopHarvestSearch.tree(root,
                forest::contains,Set.of(root,neighbor)::contains,p -> p.getY()==2,false).logs()));
        assertEquals(List.of(),WorkshopHarvestSearch.tree(root,forest::contains,
                Set.of(root,neighbor)::contains,p -> false,false).logs());
    }

    @Test void giantTreeFellsAllTrunksAndContinuesFromAHighBranch() {
        var base=BlockPos.ZERO;
        var roots=Set.of(base,base.east(),base.south(),base.east().south());
        var tree=new HashSet<BlockPos>();
        for (BlockPos root:roots) for(int y=0;y<12;y++) tree.add(root.above(y));
        var first=base.above(11);
        var plan=WorkshopHarvestSearch.tree(first,tree::contains,roots::contains,p -> p.getY()==11,true);
        assertEquals(47,plan.logs().size());
        assertEquals(roots,Set.copyOf(plan.roots()));
    }

    @Test void infusionUsesOneRecipeMaterialAndKeepsSpecialtyCatalysts() {
        var rules=ForgingRules.get();
        String spirit=WorkshopRules.get().spirit_ingredient();
        Map<String,String> families=Map.of("forged","#yuanxian:forging_materials/xuantie","zhuji_baiqing_lingyun",
                "yuanxian:zhuji_baiqing_lingyun_ingot","jindan_jinwu","yuanxian:jindan_jinwu_ingot");
        families.forEach((prefix,ingot) -> {
            for (String type : WorkshopRules.TOOL_KINDS){
                var recipe=rules.recipe(prefix+"_"+type).orElseThrow();
                assertEquals(Map.of(ingot,1,spirit,2),WorkshopRules.get().infusionCosts(recipe,"tough"));
            }
        });
        var sword=rules.recipe("jindan_jinwu_sword").orElseThrow();
        String ingot="yuanxian:jindan_jinwu_ingot";
        assertEquals(Map.of(ingot,1,spirit,2),WorkshopRules.get().infusionCosts(sword,"channeling"));
        assertEquals(Map.of(ingot,1,spirit,2,"#yuanxian:forging_materials/edge_tempering_sand",1),
                WorkshopRules.get().infusionCosts(sword,"sharp"));
    }
}
