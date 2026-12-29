"""Shared scroll support with an emblem from the actual equipment art.

Quality affects the support only. Current patterns use the default presentation;
this module does not assign gameplay quality or alter learned recipes.
"""
from __future__ import annotations

import io
import json
from pathlib import Path

import numpy as np
from PIL import Image

from tools.combat_preview import item_model as im
from tools.equipment import mesh
from tools.forging import armor_sets
from tools.forging.models import Catalogue, ROOT, palette_texture


from tools.scroll_art import load, support, compose


class PatternArt:
    def __init__(self, root=ROOT, catalogue=None, *, equipment=None):
        self.root = Path(root)
        self.config = load(self.root)
        self.views = json.loads((self.root / "tools/forging/patterns.json").read_text())["views"]
        self.catalogue = catalogue or Catalogue(self.root)
        self.equipment = armor_sets.pieces(self.root) if equipment is None else equipment
        self.textures = {}
        self.emblems = {}
        self.generated_textures = dict(self.catalogue.material_outputs)
        for name, palette in self.catalogue.authored['palette'].items():
            self.generated_textures[f'assets/yuanxian/textures/equipment/forging/{name}.png'] = palette_texture(name, palette)

    def texture(self, ref):
        if ref not in self.textures:
            namespace, path = ref.split(':', 1)
            rel = f'assets/{namespace}/textures/{path}.png'
            data = self.generated_textures.get(rel)
            if data is None:
                data = (self.root / 'src/main/resources' / rel).read_bytes()
            self.textures[ref] = np.asarray(Image.open(io.BytesIO(data)).convert('RGBA'), dtype=float) / 255
        return self.textures[ref]

    def emblem(self, recipe):
        armor = self.catalogue.kinds.get(recipe) in armor_sets.SLOT_KIND.values()
        if (armor or recipe in self.equipment or recipe == "jindan_jinwu_gauntlet") and recipe not in self.emblems:
            path = self.root / f'src/main/resources/assets/yuanxian/textures/item/{recipe}.png'
            with Image.open(path) as icon:
                rgba = icon.convert('RGBA')
            self.emblems[recipe] = rgba.crop(rgba.getbbox())
        if recipe not in self.emblems:
            faces = self.catalogue.sources[recipe]
            view = self.views.get(self.catalogue.kinds[recipe], {})
            if 'width_scale' in view:
                # A pictogram may exaggerate blade and grip width for the 16 px inventory slot.
                width_scale = view['width_scale']
                faces = mesh.map_points(faces, lambda point: (8 + (point[0] - 8) * width_scale, point[1], point[2]))
            quads = [im.Quad(f['points'], uv=[[u*16,v*16] for u,v in f['uv']], tex=self.texture(f['texture'])) for f in faces]
            rotation, extent = mesh.gui_profile(root=self.root)
            display = mesh.gui_transform(faces, view.get('rotation',rotation), extent)
            quads = im.transform_quads(quads, im.display_matrix(display))
            camera = im.Camera((0,0,1))
            rendered = im.render(quads, camera, 128, margin=.02, bg=(0,0,0), ss=1, cull=False)[0]
            masks = [im.Quad(q.pos, color=(1,1,1), shade=False) for q in quads]
            alpha = np.asarray(im.render(masks, camera, 128, margin=.02, bg=(0,0,0), ss=1, cull=False)[0])[:,:,0]
            rgba = Image.fromarray(np.dstack((np.asarray(rendered), alpha)))
            bounds = rgba.getbbox()
            if bounds is None:
                raise ValueError('空器物图案: ' + recipe)
            self.emblems[recipe] = rgba.crop(bounds)
        return self.emblems[recipe].copy()

    def icon(self, recipe, quality=None):
        return compose(self.emblem(recipe), self.config, quality)

def outputs(root=ROOT, catalogue=None, *, recipes=None, equipment=None):
    art = PatternArt(root, catalogue, equipment=equipment)
    base = Path(root) / 'src/main/resources/assets/yuanxian'
    if recipes is None:
        recipes = json.loads((Path(root) / 'src/main/resources/data/yuanxian/forging/rules.json').read_text())['recipes']
    result = {}
    for recipe in recipes:
        namespace, item = recipe['pattern'].split(':', 1)
        if namespace != 'yuanxian':
            raise ValueError('器谱 namespace 不匹配')
        image = art.icon(recipe['id'])
        out = io.BytesIO()
        image.save(out, format='PNG')
        result[base / f'textures/item/{item}.png'] = out.getvalue()
        result[base / f'models/item/{item}.json'] = (json.dumps({
            'parent': 'minecraft:item/generated', 'textures': {'layer0': f'yuanxian:item/{item}'}
        }, ensure_ascii=False, indent=2) + '\n').encode()
    return result
