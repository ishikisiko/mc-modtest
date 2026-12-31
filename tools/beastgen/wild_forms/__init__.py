"""四足兽可见表面。原定义负责骨骼、接地参考盒、动作和服务器时钟。"""

from importlib import import_module

# 只有下列物种覆盖默认外形。其他兽类沿用各自的原生渲染路线。
NAMES = frozenset(
    {
        "amethyst_echo_beast",
        "cascade_armor_salamander",
        "demon_wolf",
        "ember_toad",
        "green_spotted_gecko",
        "ice_burrow_otter",
        "leafneck_muntjac",
        "moss_horn_antelope",
        "ochre_badger",
        "ochre_tusk_boar",
        "parawing_marten",
        "pine_smoke_fox",
        "redplate_lizard",
        "reed_mat_snapper",
        "reed_parasol_frog",
        "salt_crust_lizard",
        "thornback_badger",
        "thunder_tiger",
        "windridge_frost_wolf",
    }
)
ATLAS_SIZE = 512
ELITE_SKINS = {"pine_smoke_fox", "thornback_badger"}


def build_surface(built):
    from .surface import Sculpt

    artist = import_module(f"{__name__}.{built.name}")
    sculpt = Sculpt(built.name, built.model)
    artist.sculpt(sculpt)
    sculpt.project()
    built.surface = sculpt.surface
    built.surface_regions = sculpt.regions
    built.model.surface = built.surface
    built.model.texture_size = (ATLAS_SIZE, ATLAS_SIZE)
    built.model_doc["texture"] = {"width": ATLAS_SIZE, "height": ATLAS_SIZE}
    built.model_doc["surface_mesh"] = f"yuanxian:beast/{built.name}_surface.json"
    built.texture, built.glow = sculpt.paint(artist.paint)
    built.variants = {}
    if built.name in ELITE_SKINS:
        built.variants["elite"] = sculpt.paint(artist.paint, elite=True)[0]
    if built.name == "thunder_tiger":
        built.variants["phase2"] = sculpt.overlay(artist.phase2)
