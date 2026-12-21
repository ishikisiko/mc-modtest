"""制符资源闭环与关键服务器事务边界；不启动 Minecraft。"""
import json
import unittest
from pathlib import Path
from tools import gen_talisman_assets as gen

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT/'src/main/java/com/example/yuanxian'

class TalismanAssetsTest(unittest.TestCase):
    def test_seals_remain_distinct_in_slots_and_each_realm_uses_its_binding(self):
        names = gen.read('rules.json')['names']
        forms = [key for key in names if key.startswith('talisman_') and key not in ('talisman_desk', 'talisman_paper')]
        silhouettes = set()
        for form in forms:
            image = gen.icon(form)
            # Compare ink marks alone at inventory resolution so paper colour cannot mask a duplicate.
            _, ink, accent = gen.SEAL_PALETTES[gen.SEALS[form.removeprefix('talisman_')][0]]
            silhouettes.add(tuple(pixel[:3] in (ink, accent)
                                  for row in image.rows[9:24:2] for pixel in row[8:23:2]))
        self.assertEqual(len(forms), len(silhouettes))
        rules = gen.read('rules.json')
        for realm in list(rules['realms'])[1:]:
            binding = f'talisman_binding_{realm}'
            self.assertTrue((ROOT / gen.ASSETS / f'textures/item/{binding}.png').is_file())
            for kind in rules['battle']:
                model = json.loads((ROOT / gen.ASSETS / f'models/item/talisman_{kind}_{realm}.json').read_text())
                self.assertEqual('yuanxian:item/' + binding, model['textures']['layer1'])

    def test_every_owned_output_matches_generator_and_recipes_have_real_inputs(self):
        for path, data in gen.outputs().items():
            with self.subTest(path=path): self.assertEqual(data, (ROOT/path).read_bytes())
        recipes=gen.read('recipes.json')
        self.assertEqual({'talisman_desk','talisman_paper','spiritual_ink'},set(recipes))
        for recipe in recipes.values():
            self.assertTrue(recipe.get('ingredients') or recipe.get('key'))
            self.assertGreater(recipe['result']['count'],0)
    def test_all_items_have_models_textures_names_and_registration(self):
        source=gen.read('rules.json'); content=(JAVA/'talisman/TalismanContent.java').read_text()
        names=source['names']
        lang=json.loads((ROOT/gen.ASSETS/'lang/zh_cn.json').read_text())
        for item,name in names.items():
            if item in ('talisman_desk','talisman_paper','spiritual_ink'):
                self.assertIn('"'+item+'"',content)
            self.assertTrue((ROOT/gen.ASSETS/f'models/item/{item}.json').is_file())
            if item!='talisman_desk': self.assertTrue((ROOT/gen.ASSETS/f'textures/item/{item}.png').is_file())
            if item.removeprefix('talisman_') not in source['battle']:
                self.assertEqual(name,lang[('block' if item=='talisman_desk' else 'item')+'.yuanxian.'+item])
        rules=json.loads((ROOT/gen.DATA/'talisman/rules.json').read_text())
        self.assertNotIn('names',rules)
        self.assertEqual(4,len(rules['snare']['root_ticks']))
        self.assertEqual(13,len(rules['battle']))
        self.assertEqual(5,len(rules['realms']))
        for index,(realm,label) in enumerate(rules['realms'].items()):
            for kind,fields in rules['battle'].items():
                item='talisman_'+kind
                variant=item if index==0 else f'{item}_{realm}'
                self.assertEqual(f'{label}·{names[item]}',lang[f'item.yuanxian.{variant}'])
                self.assertTrue((ROOT/gen.ASSETS/f'models/item/{variant}.json').is_file())
                self.assertTrue(all(len(table)==5 and len(table[index])==4 for table in fields.values()))
    def test_block_drops_only_one_sealed_inventory_and_has_no_automation(self):
        block=(JAVA/'talisman/TalismanDeskBlock.java').read_text()
        self.assertIn('desk.saveToItem',block);self.assertNotIn('dropContents',block)
        desk=(JAVA/'talisman/TalismanDeskBlockEntity.java').read_text()
        self.assertIn('getSlotsForFace(Direction d) { return new int[0]; }',desk)
        self.assertIn('session.pulse(',desk);self.assertIn('needsRelease = true',desk)
        self.assertIn('ContainerHelper.saveAllItems',desk);self.assertIn('t.put("Batch", batch.save())',desk)
    def test_only_variants_of_the_committed_form_cool_down(self):
        content=(JAVA/'talisman/TalismanContent.java').read_text()
        runtime=(JAVA/'talisman/TalismanRuntime.java').read_text()
        travel=(JAVA/'talisman/TalismanTravel.java').read_text()
        self.assertIn('if (VARIANTS.get(i).form() == form) player.getCooldowns().addCooldown(FORMULAS.get(i).get(), ticks)', content)
        self.assertIn('isOnCooldown(TalismanContent.baseItem(form))', runtime)
        self.assertIn('if (!ready(p, form)) return false', runtime)
        self.assertIn('TalismanContent.startCooldown(p, form)', runtime)
        self.assertIn('TalismanContent.startCooldown(p, form)', travel)
        for form in ('HOME', 'RECALL'):
            self.assertIn(f'TalismanRuntime.ready(p, TalismanForm.{form})', travel)
        self.assertNotIn('coolingDown(p);',runtime)

    def test_paid_shield_and_target_checks_use_existing_authority(self):
        runtime=(JAVA/'talisman/TalismanRuntime.java').read_text()
        self.assertIn('ShieldRuntime.grantPaid',runtime)
        self.assertIn('CultivationService.spendSpiritualPower',runtime)
        self.assertIn('CombatDamageService.hurtDerived',runtime)
        self.assertIn('ControlService.root',runtime);self.assertIn('CombatActors.mayHarm',runtime)
        self.assertNotIn('EntityType.LIGHTNING_BOLT',runtime)
        self.assertNotIn('MeditationManager',runtime)
    def test_common_package_cannot_import_client_and_status_schema_is_stable(self):
        for source in (JAVA/'talisman').glob('*.java'):
            self.assertNotIn('import net.minecraft.client.',source.read_text())
        source=(JAVA/'talisman/TalismanCommands.java').read_text()
        self.assertIn('"TALISMAN_STATUS "',source);self.assertIn('addProperty("schema", 1)',source)
        self.assertNotIn('spendSpiritualPower',source)
        data=(JAVA/'talisman/TalismanDeskBlockEntity.java').read_text()
        for key in ('progress','required','batch','frozenQuality','holding','owner','inventory'):
            self.assertIn('"'+key+'"',data)

if __name__=='__main__':unittest.main()
