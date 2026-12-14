"""从成品山体边缘提取岩层接续点。基础地形在世界生成时沿这些点向城外过渡。"""
import json

from province_capitals.game.compile import write
from province_capitals.game.market_support import ground_reader, load_tiles


def compile_cliff(out, author):
    city_path = out/f"data/yuanxian/capitals/v4/{author['city']}/city.json"
    city = json.loads(city_path.read_text())
    w, _, d = city['size']
    ground = ground_reader(out, city)
    layers, strata, band = author['depth'], author['strata'], author['band_height']
    coords = ([(x,0) for x in range(w)], [(x,d-1) for x in range(w)],
              [(0,z) for z in range(d)], [(w-1,z) for z in range(d)])
    matches = set()
    checked = set()
    for a,b,A,B in [(0,0,w-1,0),(0,d-1,w-1,d-1),(0,0,0,d-1),(w-1,0,w-1,d-1)]:
        for ref,_,cells,_ in load_tiles(out,city,(a,0,b,A,city['size'][1],B)):
            tx,tz = ref['x'],ref['z']
            if (tx,tz) in checked:continue
            checked.add((tx,tz))
            for (u,y,v), row in cells.items():
                x,z = tx+u,tz+v
                if ((x in (0,w-1) or z in (0,d-1)) and y==ground(x,z) and row[0] in strata):
                    matches.add((x,z))
    if not matches:
        raise ValueError('城郊岩层在成品切片边缘没有接续面')
    city['terrain']['perimeter_cliff'] = {
        'depth': layers, 'band_height': band, 'strata': strata,
        'edges': [''.join('1' if p in matches else '0' for p in row) for row in coords],
    }
    write(city_path,city)
    return len(matches)
