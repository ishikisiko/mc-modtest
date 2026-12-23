"""把真实炉方的单件料费与分档工钱折到州城交货单，原有非套装条目保持不变。"""
from functools import lru_cache
import json
import math
from pathlib import Path
import re

DATA = Path(__file__).resolve().parents[2] / 'src/main/resources/data/yuanxian'


def prices(data=DATA):
    def read(name):
        return json.loads((data / 'forging' / (name+'.json')).read_text())
    grades = read('material_grades')
    policy = read('industry_trade')
    line = read('industry')
    smelt = read('ingots')
    rules = {}
    for realm, tier in enumerate(smelt['tiers']):
        for name, inputs in tier['recipes'].items():
            rules[name] = dict(inputs=inputs, outputs={name:smelt['batch_size']},
                               seconds=grades['seconds'], watts=grades['power'][realm])
    for job in line['recipes']:
        for product in job['outputs']:
            rules.setdefault(product, job)
    weights = policy['coProductWeights']

    @lru_cache(None)
    def unit(key):
        if key in policy['rawPrices']:
            return policy['rawPrices'][key]
        job = rules[key]
        material = sum(unit(item)*n for item,n in job['inputs'].items())
        allocated = sum(n*weights.get(item,1) for item,n in job['outputs'].items())
        energy = job['watts']*job['seconds']/line['energyPerStone']
        return (material+energy)*weights.get(key,1)/allocated

    result = {}
    for grade in grades['tiers']:
        metal = 'yuanxian:'+grade['set']+'_ingot'
        work = policy['equipmentLabor'][grade['realm']]*policy['gradeLabor'][grade['rank']-1]/100
        for slot,n in grades['cost'].items():
            result[grade['set']+'_'+slot] = math.ceil(n*(unit(metal)+work/smelt['batch_size']))
    for key,other in grades['aliases'].items():
        result[key] = result[other]
    return result


def output(data=DATA):
    path = data / 'world_sim/production_orders.json'
    values = prices(data)
    source = path.read_text()
    def replace(m):
        return m[1]+str(values[m[2]]) if m[2] in values else m[0]
    updated = re.sub(r'("yuanxian:([a-z_0-9]+)": \{[^\n]+?"base": )\d+',replace,source)
    return path, updated.encode('utf-8')


if __name__ == '__main__':
    path, raw = output()
    if path.read_bytes() != raw:
        path.write_bytes(raw)
