import unittest
from tools.alchemy_evidence import stacks, medicine, meditation_bindings, ROOT

class AlchemyEvidenceTest(unittest.TestCase):
    def test_fresh_options_use_actual_registered_defaults(self):
        source = (ROOT/'src/main/java/com/example/yuanxian/client/cultivation/ClientCultivationKeyMappings.java').read_text()
        self.assertEqual(meditation_bindings({}, source), {
            'start_normal_meditation': {'key': 'semicolon', 'source': 'registered_default'},
            'stop_meditation': {'key': 'period', 'source': 'registered_default'},
        })
        changed = source.replace('GLFW.GLFW_KEY_SEMICOLON,', 'GLFW.GLFW_KEY_Z,')
        with self.assertRaisesRegex(RuntimeError, 'Unexpected mapped key'):
            meditation_bindings({}, changed)
        with self.assertRaisesRegex(RuntimeError, 'Cannot establish'):
            meditation_bindings({}, '')
        options = {'key_key.yuanxian.start_normal_meditation': 'key.keyboard.z'}
        with self.assertRaisesRegex(RuntimeError, 'Unexpected mapped key'):
            meditation_bindings(options, source)

    def test_reads_block_and_player_stacks_with_typed_slots(self):
        value = '[{Slot: 0b, id: "yuanxian:formula_huiling", count: 1}, {count: 2, Slot: 4b, id: "yuanxian:pill_huiling"}]'
        for prefix in ('0, -60, 3 has the following block data: ', 'Player has the following entity data: '):
            self.assertEqual(stacks(prefix+value), {0: {'id':'yuanxian:formula_huiling','count':1},4:{'id':'yuanxian:pill_huiling','count':2}})
        self.assertEqual(stacks('Player has the following entity data: []'), {})

    def test_missing_or_partial_inventory_cannot_pass_as_empty(self):
        for value in ('Could not get the block entity', 'has the following block data: [{Slot: 0b}]',
                      'data: [{Slot: 0b,id:"a:b",count:1},{Slot:0b,id:"a:b",count:1}]'):
            with self.assertRaises(ValueError): stacks(value)

    def test_medicine_readback_distinguishes_empty_from_error(self):
        self.assertEqual(medicine('Found no elements matching NeoForgeData.yuanxian_medicine.ningshen', 'ningshen')['cooldown_ticks'], 0)
        self.assertEqual(medicine('Player has the following entity data: {cooldown_ticks: 483, effect_ticks: 1083, healing_elapsed: 0, quality: 1}', 'ningshen')['effect_ticks'], 1083)
        for value in ('No entity was found', 'data: {effect_ticks:900}'):
            with self.assertRaises(ValueError): medicine(value, 'ningshen')

if __name__ == '__main__': unittest.main()
