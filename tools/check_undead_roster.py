"""检查地域怪物的数据、生成归属、UV 和攻击帧；不启动游戏。"""
from __future__ import annotations
import json
from pathlib import Path
from tools.beastgen.undead import appearance
from tools.validate_custom_entities import check_beast_surface
from tools.gen_undead_roster import ROOT,catalogue,validate,outputs
from tools.beastgen.build import Built,same_file

def check_surface(built, errors):
    """Read the two actual UV sets, not the invisible gait measurement boxes."""
    width, height = built.model.texture_size
    name = built.name
    limits = appearance()["triangle_limits"]
    used = bytearray(width * height)
    lit = {y*width+x for y, row in enumerate(built.glow) for x, pixel in enumerate(row) if pixel[3]}
    if not lit:
        errors.append(name + " missing eye highlights")
    for key in ("parts", "far_parts"):
        parts = built.surface[key]
        triangles = 2 * sum(len(p["quads"]) for p in parts)
        if not 0 < triangles <= limits[key]:
            errors.append(f"{name} {key} triangle budget: {triangles}")
        for part in parts:
            indices = []
            for index, face in enumerate(part["quads"]):
                u = [int(value * width) for value in face[3::5]]
                v = [int(value * height) for value in face[4::5]]
                glow = False
                for y in range(min(v), max(v)+1):
                    for x in range(min(u), max(u)+1):
                        offset = y*width+x
                        used[offset] = 1
                        glow |= offset in lit
                if glow:
                    indices.append(index)
            if indices != part["glow"]:
                errors.append(f"{name} {key} incorrect glow faces: {part['bone']}")
    for y, row in enumerate(built.texture):
        for x, pixel in enumerate(row):
            if pixel[3] != used[y*width+x]*255 or built.glow[y][x][3] > pixel[3]:
                errors.append(f"{name} UV alpha mismatch at {x},{y}")
                return
    bones = {bone.name for bone in built.model.bones}
    errors.extend(name + ": " + e for e in check_beast_surface(
        ROOT, built.model.id, built.model_doc["surface_mesh"], bones))


def check(contract_schema=None):
    c=validate(catalogue());errors=[]
    for path,data in outputs().items():
        if not same_file(path,data):errors.append('STALE '+str(path.relative_to(ROOT)))
    for v in c['variants']:
        b=Built(v['id'])
        for p,data in b.outputs().items():
            if not same_file(p,data):errors.append('STALE '+str(p.relative_to(ROOT)))
        check_surface(b, errors)
        clips={a.name:a for a in b.clips}
        for action in v['moves']:
            clip=clips[action['animation']]
            if clip.loop or abs(clip.length-action['total_ticks']/20)>1e-6:errors.append(v['id']+' attack duration differs')
            times={round(k.time*20) for k in clip.keys}
            if not set(action['strike_ticks'])<=times:errors.append(v['id']+' missing attack pose at damage tick')
        # Schema validation is built from the single authoritative catalogue, not a second parameter file.
        from jsonschema import Draft202012Validator
        schema_path=Path(contract_schema) if contract_schema else None
        if schema_path is not None:
            contract={'schema_version':1,'project':c['project'],'entity':{'id':v['id'],'resource_location':'yuanxian:'+v['id'],'display_name':{'zh_cn':v['name'],'en_us':v['name']},'kind':v['family'],'base_class':'UndeadEntity','mob_category':'MONSTER','temperament':'hostile'},'physical':v['physical'],'attributes':v['attributes'],'behavior':{'goals':[],'target_goals':[],'combat':{'source':'catalogue.moves'}},'state':{'synced':[{'name':n} for n in c['contract']['synced']],'persisted':c['contract']['persisted']},'rendering':{'route':'vanilla','base_texture':'yuanxian:textures/entity/'+v['id']+'/'+v['id']+'.png','final_texture_size':dict(zip(('width','height'),b.model.texture_size)),'bones':[n.name for n in b.model.bones],'animations':[{'name':n.name} for n in b.clips]},'acceptance':c['contract']['acceptance']}
            errors.extend(v['id']+' contract '+e.message for e in Draft202012Validator(json.loads(schema_path.read_text())).iter_errors(contract))
    if errors:raise ValueError('\n'.join(errors))
    print('undead roster: 18 variants, data/assets/UV/timing checks passed')
if __name__=='__main__':
    import argparse
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('--contract-schema');a=p.parse_args();check(a.contract_schema)
