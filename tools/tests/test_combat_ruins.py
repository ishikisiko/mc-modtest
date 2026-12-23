import gzip
import json
from collections import deque
import unittest
from tools import gen_combat_ruins as gen
from tools.buildgen.nbtread import read_gzipped_nbt, state_string

class CombatRuinsTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):cls.sites={k:gen.blueprint(k) for k in gen.IDS}
    def test_native_template_determinism_and_closed_resources(self):
        files=gen.outputs()
        for name,(r,d,b,e) in self.sites.items():
            blob=gen.template_bytes(d,b,e)
            self.assertEqual(blob,files[gen.DATA/f'structure/{name}.nbt'])
            self.assertEqual(gzip.decompress(blob)[0],10)
            self.assertFalse(e,'Guardians must be bound at runtime, not untracked template entities')
            cache=b[tuple(r['cache'])];self.assertEqual(cache['BattleState'],'READY');self.assertNotIn('Items',cache)
            for block in d['blocks']:self.assertTrue(all(0<=v<limit for v,limit in zip(block['pos'],r['size'])))
            structure=json.loads(files[gen.DATA/f'worldgen/structure/{name}.json'])
            pool=json.loads(files[gen.DATA/f'worldgen/template_pool/{name}.json'])
            self.assertEqual(pool['elements'][0]['element']['override_liquid_settings'],'ignore_waterlogging')
            self.assertGreater(structure['size'],0);self.assertEqual(structure['start_height']['absolute'],-r['surface_y'])
            for path in [f'worldgen/template_pool/{name}.json',f'worldgen/structure_set/{name}.json',f'tags/worldgen/biome/has_{name}.json']:self.assertIn(gen.DATA/path,files)
    def test_fuyao_checkerboard_and_roof_opening_are_already_in_the_native_template(self):
        _, template = read_gzipped_nbt(gen.DATA / 'structure' / 'fuyao_ruin.nbt')
        palette = [state_string(entry).split('[')[0] for entry in template['palette']]
        blocks = {tuple(block['pos']): palette[block['state']] for block in template['blocks']}
        for x in range(20, 25):
            for z in range(28, 33):
                state = 'chiseled_deepslate' if (x + z) % 2 else 'oxidized_copper'
                self.assertEqual(blocks[x, 4, z], 'minecraft:' + state)
        for pos in [(15, 4, 30), (29, 4, 30), (17, 6, 39), (27, 6, 39)]:
            self.assertEqual(blocks[pos], 'minecraft:oxidized_cut_copper' if pos[1] == 4 else 'minecraft:soul_lantern')
        # 两格在同一模板分块内；右侧台阶和墙体的断口已经写成空气。
        self.assertEqual(blocks[27, 16, 24], 'minecraft:deepslate_tile_stairs')
        self.assertEqual(blocks[28, 16, 24], 'minecraft:air')
        self.assertEqual(blocks[30, 11, 23], 'minecraft:tuff_bricks')
        self.assertEqual(blocks[30, 12, 23], 'minecraft:air')
        self.assertEqual(blocks[30, 21, 36], 'minecraft:deepslate_tile_stairs')

    def test_native_combat_ruins_reserve_their_air_carved_footprints_from_large_vegetation(self):
        tag = gen.DATA / 'tags/worldgen/structure/vegetation_clearance.json'
        self.assertEqual(set(json.loads(tag.read_text())['values']),
                         {f'yuanxian:{name}' for name in gen.IDS} | {'yuanxian:thunder_tiger_lair'})

    def test_entry_every_spawn_and_cache_reachable_without_breaking_blocks(self):
        for name,(r,d,b,e) in self.sites.items():
            blocks={tuple(v['pos']):v['state'] for v in d['blocks']}
            def empty(p):return blocks.get(p,'minecraft:air').split('[')[0] in {'minecraft:air','minecraft:oak_sign','minecraft:wall_torch','minecraft:soul_wall_torch'}
            def walkable(p):
                x,y,z=p
                return empty(p) and empty((x,y+1,z)) and not empty((x,y-1,z))
            start=tuple(r['entry']);self.assertTrue(walkable(start),(name,start));seen={start};q=deque([start])
            while q:
                x,y,z=q.popleft()
                for dx,dz in [(1,0),(-1,0),(0,1),(0,-1)]:
                    for dy in [0,-1,1]:
                        v=(x+dx,y+dy,z+dz)
                        if v in seen or not all(0<=a<lim for a,lim in zip(v,r['size'])) or not walkable(v):continue
                        if dy==1 and not empty((x,y+2,z)):continue
                        if dy==-1 and not empty((v[0],y+1,v[2])):continue
                        seen.add(v);q.append(v)
            goals=[tuple(w['trigger']) for w in r['waves']]+[tuple(g['pos']) for w in r['waves'] for g in w['guards']]
            x,y,z=r['cache'];goals.append((x,y,z-1))
            for goal in goals:self.assertIn(goal,seen,(name,'unreachable',goal))
            for wave in r['waves']:
                for guard in wave['guards']:
                    x,y,z=guard['pos']
                    # Wolf bodies are wider than one block; the surrounding floor must be free.
                    if guard['entity']=='yuanxian:demon_wolf':
                        for dx,dz in [(0,0),(1,0),(-1,0),(0,1),(0,-1)]:self.assertTrue(empty((x+dx,y,z+dz)),(name,guard['pos']))
    def test_authored_rewards_resolve_and_generated_closure_hook_exists(self):
        lang=json.loads((gen.ASSETS/'lang/zh_cn.json').read_text())
        for r,_,_,_ in self.sites.values():
            self.assertIn('structure.yuanxian.'+r['id'],lang)
            self.assertTrue((gen.DATA/'yuanxian/technique'/f'{r["manual"].split(":")[1]}.json').exists())
        self.assertIn('gen_combat_ruins.py',(gen.ROOT/'tools/generate_all_structures.py').read_text())
if __name__=='__main__':unittest.main()
