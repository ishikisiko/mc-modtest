"""生成折街共用构件模型、像素纹理、掉落和商品图标。"""
import json
from pathlib import Path
import random

from PIL import Image, ImageColor, ImageDraw

ROOT = Path(__file__).resolve().parents[2] / "src/main/resources"
DATA = ROOT / "data/yuanxian"
ASSETS = ROOT / "assets/yuanxian"
def read(p):
    return json.loads(p.read_text(encoding="utf-8"))

def write(p, value):
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(json.dumps(value, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

def save(image, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path)

def block(id, shape, parts, color, wood=False):
    texture = Image.new("RGB", (32, 32))
    rng = random.Random(id)
    rgb = ImageColor.getrgb(color)
    for y in range(32):
        for x in range(32):
            shade = rng.randint(-9, 9) + (x * 13 + (y//5)*7) % 12 - (20 if y in (0, 15, 31) else 0)
            texture.putpixel((x,y), tuple(max(0,min(255,c+shade)) for c in rgb))
    # The trim tile is used for hems, box lips, ties and brass on the same geometry.
    save(texture, ASSETS / f"textures/block/market/{id}.png")
    model = f"yuanxian:block/market/{id}"
    face_names = ("north","south","east","west","up","down")
    elements=[]
    for i, b in enumerate(parts):
        use_trim = i > 0 and (shape in {"lamp","fish","awning","sack","bales","counter"} or wood)
        faces={face: {"texture": "#trim" if use_trim else "#body"} for face in face_names}
        elements.append({"from": b[:3], "to": b[3:], "faces":faces})
    trim = "yuanxian:block/market/bronze" if shape in ("fish","lamp") else "yuanxian:block/market/oak_trim"
    write(ASSETS / f"models/block/market/{id}.json",
          {"parent":"minecraft:block/block","textures":{"body":model,"particle":model,"trim":trim},"elements":elements})
    write(ASSETS / f"blockstates/{id}.json", {"variants":{"":{"model":model}}})
    write(ASSETS / f"models/item/{id}.json", {"parent":model})
    write(DATA / f"loot_table/blocks/{id}.json", {"type":"minecraft:block","pools":[{"rolls":1,
          "conditions":[{"condition":"minecraft:survives_explosion"}],"entries":[{"type":"minecraft:item","name":f"yuanxian:{id}"}]}]})

def icon(id, food):
    image=Image.new("RGBA",(16,16))
    draw=ImageDraw.Draw(image)
    tint=ImageColor.getrgb(food["tint"])
    base=(52,34,29); light=tuple(min(255,c+35) for c in tint)
    if food["kind"]=="tea":
        draw.polygon([(1,5),(14,5),(13,12),(10,14),(5,14),(2,11)],fill=base)
        draw.ellipse((1,3,14,9),fill=(219,225,203),outline=base)
        draw.ellipse((3,4,12,7),fill=tint)
        draw.line((3,9,5,12,11,12),fill=(157,181,156),width=2)
        draw.line((6,1,7,0),fill=(203,196,176))
    elif food["kind"]=="meal":
        draw.polygon([(0,7),(15,7),(14,12),(11,15),(4,15),(1,12)],fill=base)
        draw.ellipse((0,3,15,11),fill=(196,210,187),outline=base)
        draw.ellipse((2,4,13,9),fill=tint)
        draw.line((4,7,7,5,10,8,12,6),fill=(235,200,120),width=2)
        draw.point([(4,6),(10,5),(10,8)],fill=(91,143,81))
    else:
        draw.line((5,15,10,7),fill=(117,80,51),width=2)
        draw.polygon([(1,2),(5,4),(8,1),(12,2),(15,5),(12,8),(8,10),(5,7),(1,8)],fill=base)
        draw.polygon([(2,3),(5,5),(9,2),(13,3),(14,5),(11,7),(8,9),(5,6),(2,7)],fill=tint)
        draw.line((7,5,9,3,12,4),fill=light)
        draw.point((12,5),fill=base)
    save(image,ASSETS / f"textures/item/market/{id}.png")
    if food["effect"] == f"yuanxian:{id}":
        effect_icon = Image.new("RGBA", (18, 18))
        effect_icon.paste(image, (1, 1))
        save(effect_icon, ASSETS / f"textures/mob_effect/{id}.png")
    write(ASSETS / f"models/item/{id}.json",{"parent":"minecraft:item/generated","textures":{"layer0":f"yuanxian:item/market/{id}"}})

def main():
    catalog=read(DATA / "market/catalog.json");shapes=read(DATA / "market/shapes.json")
    for name, rgb in {"bronze":(114,79,43),"oak_trim":(113,71,40)}.items():
        im=Image.new("RGB",(16,16));rng=random.Random(name)
        im.putdata([tuple(max(0,min(255,c+n)) for c in rgb) for n in (rng.randrange(-11,13) for _ in range(256))])
        save(im, ASSETS / f"textures/block/market/{name}.png")
    names = {
        "itemGroup.yuanxian.market": "州城街市",
        "tooltip.yuanxian.market.nutrition": "饱食度 +%s 点",
        "tooltip.yuanxian.market.effect": "%s %s，持续 %s 秒",
        "tooltip.yuanxian.market.qi": "回复 %s 点灵力",
    }
    cities = read(ROOT.parents[2] / "blueprints/province_capitals/renovation/cities.json")
    for region, city in cities.items():
        # 新四城的街坊施工器与东荒折街、灵岳下市、北原夜市的细木作都各占一种街坊方块。
        title = city.get("streetscape") or city.get("street_details")
        if title:
            names[f"block.yuanxian.capital_street_{region}"] = title
    for id,(name,shape,color,_) in catalog["blocks"].items():
        block(id,shape,shapes[shape],color)
        names[f"block.yuanxian.{id}"]=name
    for id,shop in catalog["shops"].items():
        name=f"market_trade_{id}"
        block(name,"counter",shapes["counter"],"#8d5735",wood=True)
        names[f"block.yuanxian.{name}"]=shop["name"]
    for id,food in catalog["foods"].items():
        icon(id,food)
        names[f"item.yuanxian.{id}"]=food["name"]
        if "description" in food:
            names[f"tooltip.yuanxian.{id}"]=food["description"]
        if "protection" in food:
            names[f"tooltip.yuanxian.{id}.protection"] = food["protection"]
        if food["effect"] == f"yuanxian:{id}":
            names[f"effect.yuanxian.{id}"]=food["name"]
    path=ASSETS / "lang/zh_cn.json"
    existing=read(path)
    for id in catalog["foods"]:
        key = f"tooltip.yuanxian.{id}"
        if key not in names:
            existing.pop(key, None)
    existing.update(names)
    write(path,existing)

if __name__ == "__main__":
    main()
