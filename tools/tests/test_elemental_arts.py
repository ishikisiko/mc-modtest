import copy
import json
import unittest
from pathlib import Path
from tools import gen_elemental_arts as g

class ElementalArtsTest(unittest.TestCase):
    def setUp(self):self.doc=json.loads((g.ROOT/g.SOURCE).read_text())
    def test_all_five_kits_keep_their_effects_and_only_huang_recipes(self):
        plan = g.plan()
        recipes = []
        for a in self.doc['arts']:
            ident = a['id']
            technique = json.loads(plan[g.DATA / f'yuanxian/technique/{ident}.json'])
            path = g.DATA / f'recipe/manual_{ident}.json'
            unlock = g.DATA / f'advancement/recipes/manual_{ident}.json'
            craftable = technique['grade'] == 1
            self.assertEqual(craftable, path in plan, ident)
            self.assertEqual(craftable, unlock in plan, ident)
            if craftable:
                recipe = json.loads(plan[path])
                self.assertEqual(recipe['result']['components']['yuanxian:technique'], 'yuanxian:' + ident)
                recipes.append(tuple(sorted(json.dumps(i, sort_keys=True) for i in recipe['ingredients'])))
            self.assertNotIn('minimum_element_affinity',technique['requirements'])
            if a['role'] == 'ward':
                self.assertEqual('movement', technique['category'])
                self.assertEqual('yuanxian:' + a['previous'], technique['lineage']['previous'])
                self.assertEqual(a['ward_fraction'], technique['effects']['guard']['reduction'])
                self.assertNotIn('active', technique['effects'])
            else:
                self.assertEqual(a['qi_cost'],technique['effects']['active']['qi_cost'])
        self.assertEqual(10, len(set(recipes)))
    def test_generation_is_current_and_keeps_existing_icon_contract(self):
        self.assertEqual([],g.generate(check=True))
        self.assertFalse(any('cultivation_panel' in str(p) or p.suffix=='.png' for p in g.plan()))
    def test_invalid_boundaries_are_rejected(self):
        for key,value in [('maximum_targets',999),('range',float('nan')),('range',65),('radius',13),('qi_cost',0),('ward_fraction',1),('shape','unknown')]:
            d=copy.deepcopy(self.doc);d['arts'][0][key]=value
            with self.subTest(key=key),self.assertRaises(ValueError):g.validate(d)
    def test_missing_school_or_prerequisite_is_rejected(self):
        d=copy.deepcopy(self.doc);d['schools'].pop()
        with self.assertRaises(ValueError):g.validate(d)
        d=copy.deepcopy(self.doc);d['arts'][1]['previous']='linghuo_shu'
        with self.assertRaises(ValueError):g.validate(d)
    def test_growth_has_playable_early_kit_and_later_area(self):
        for e in g.ELEMENTS:
            kit={a['role']:a for a in self.doc['arts'] if a['element']==e}
            self.assertEqual(['qi_refining'] * 3 + ['foundation_establishment'],
                             [kit[role]['minimum_realm'] for role in ('basic', 'ward', 'burst', 'field')])
            self.assertEqual(kit['basic']['id'],kit['burst']['previous'])
            self.assertEqual(kit['burst']['id'],kit['field']['previous'])
            self.assertEqual(kit['basic']['id'],kit['escape']['previous'])
            self.assertEqual('foundation_establishment', kit['escape']['minimum_realm'])
            if e == 'fire':
                self.assertEqual('golden_core', kit['aura']['minimum_realm'])
                self.assertEqual(kit['ward']['id'], kit['aura']['previous'])

    def test_hand_combos_derive_from_existing_basic_and_do_not_take_an_extra_slot(self):
        data=json.loads(g.plan()[g.DATA/'combat/elemental_arts.json'])
        basics={a['id']: a['elemental']['element'] for a in data['arts'] if a['elemental']['role']=='basic'}
        self.assertEqual(basics.keys(),data['combos'].keys())
        self.assertEqual({'metal':3,'wood':3,'water':4,'fire':3,'earth':2},
                         {basics[k]:len(v['steps']) for k,v in data['combos'].items()})
        malformed=copy.deepcopy(self.doc)
        malformed['combos']['metal']['steps'][0]['rays']=4
        with self.assertRaises(ValueError):
            g.validate(malformed)

if __name__=='__main__':unittest.main()
