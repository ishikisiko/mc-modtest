"""保存正式设施和供分城改造使用的街坊，两步分别发布。"""
import os
import sys
from types import SimpleNamespace

from province_capitals.game import compile_v11 as v11


def main(step):
    workers = int(os.environ.get('YX_CITY_WORKERS', '1'))
    generated = v11.ROOT / 'build/generated'
    facilities = generated / 'capital_facilities/resources'
    neighborhood = generated / 'capital_donors/resources'
    if step == 'facilities':
        geometry = generated / 'housing_geometry'
        inputs = SimpleNamespace(v10_out=v11.V10, v9_out=v11.V9, legacy_out=v11.LEGACY,
                                 housing_geometry=geometry if geometry.exists() else None)
        v11.export_facilities(inputs, facilities, workers=workers)
    elif step == 'neighborhoods':
        v11.export_neighborhoods(facilities, neighborhood, workers=workers)
        v11.prepare_city_donors(neighborhood)
    else:
        raise ValueError(step)


if __name__ == '__main__':
    main(sys.argv[1])
