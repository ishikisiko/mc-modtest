package com.example.yuanxian.equipment.traits;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class InnateGearRulesTest {
    @Test void runtimeCatalogueCoversEveryApprovedTrait() throws Exception {
        String page = Files.readString(Path.of("docs/features/previews/weapon-tool-traits.html"));
        String begin = "<script type=\"application/json\" id=\"data\">";
        int at = page.indexOf(begin)+begin.length();
        var catalogue = JsonParser.parseString(page.substring(at, page.indexOf("</script>",at))).getAsJsonObject();
        var rules = InnateGearRules.entries();
        assertEquals(catalogue.getAsJsonArray("entries").size(), rules.size());
        for (var node : catalogue.getAsJsonArray("entries")) {
            var row = node.getAsJsonArray();
            var key = ResourceLocation.fromNamespaceAndPath("yuanxian",row.get(0).getAsString());
            var traits = rules.get(key);
            assertNotNull(traits, key.toString());
            var expected = new java.util.HashSet<String>();
            row.get(5).getAsJsonArray().forEach(feature -> expected.add(feature.getAsJsonArray().get(1).getAsString()));
            Set<String> actual = traits.stream().map(InnateGearRules.Trait::name).collect(Collectors.toSet());
            assertEquals(expected,actual,key.toString());
        }
    }

    @Test void ironSwordKeepsTheApprovedWindowAndReuseInterval() {
        var sword = InnateGearRules.traits(ResourceLocation.parse("yuanxian:xuantie_sword"));
        assertEquals(.10, sword.getFirst().value());
        var damage = sword.getLast();
        assertEquals(InnateGearRules.Signal.HURT, damage.signal());
        assertEquals(InnateGearRules.Check.MELEE, damage.check());
        assertEquals(.08, damage.value());
        assertEquals(30, damage.duration());
        assertEquals(120, damage.cooldown());
    }
}
