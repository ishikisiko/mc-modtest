"""州域四足兽的关节和步幅。可见表面及材质由 wild_forms 按物种生成。"""

from .field_rig import SIDES


def leg_id(prefix, side, row):
    if prefix == "leg_":
        return prefix + ("left" if side < 0 else "right") + ("_front" if row == 0 else "_back")
    return prefix + ("_neg_1" if side < 0 else "1") + ("1" if row == 0 else "_neg_1")


def paws(r, prefix, hips, width, pad):
    """Shoulder and hock bend in opposite directions; keep the named attack joints."""
    for s, _ in SIDES:
        for i, (x, y, z) in enumerate(hips):
            name = leg_id(prefix, s, i)
            hip = (s * x, y, z)
            knee = (s * (x + width * 0.24), y * 0.53 + pad * 0.33, z + (1 if i else -1) * y * 0.247)
            ankle = (s * (x + width * 0.17), pad * 0.68, z + 0.025)
            r.leg(name, s, i, hip, knee, ankle)


def badger(r):
    r.torso((0, 0.50, 0))
    r.steps(0.174, 0.103)
    paws(r, "leg_", [(0.296, 0.443, 0.448), (0.296, 0.456, -0.496)], 0.24, 0.107)
    r.joint("tail", "body", (0, 0.472, -0.63))
    for s, side in SIDES:
        r.joint("ear_" + side, "head", (s * 0.249, 0.709, 0.597))


def deer(r):
    goat = r.name == "moss_horn_antelope"
    r.torso((0, 0.803, 0))
    r.steps(0.247, 0.163)
    x = 0.229 if goat else 0.199
    # 鹿和羚羊站立时前腿接近直立，后肢在飞节处转折。蹄底仍落在原接触点。
    for sign, side in SIDES:
        for row, end, height, z, bend in (
            (0, "front", 0.751, 0.417, -0.044),
            (1, "back", 0.763, -0.462, 0.108),
        ):
            hip = (sign * x, height, z)
            knee = (sign * (x + 0.02), 0.435, z + bend)
            ankle = (sign * (x + 0.167 * 0.17), 0.105 * 0.68, z + 0.025)
            r.leg(f"leg_{side}_{end}", sign, row, hip, knee, ankle)
    r.joint("tail", "body", (0, 0.837, -0.578))
    for s, side in SIDES:
        r.joint("ear_" + side, "head", (s * 0.159, 1.288, 0.555))


def otter(r):
    r.torso((0, 0.364, 0.045))
    r.steps(0.159, 0.101)
    paws(r, "leg_", [(0.208, 0.344, 0.489), (0.201, 0.354, -0.532)], 0.154, 0.083)
    r.joint("tailtip", "tail", (0.066, 0.226, -1.152))
    for s, side in SIDES:
        r.joint("ear_" + side, "head", (s * 0.168, 0.564, 0.759))


def boar(r):
    r.torso((0, 1, -0.027))
    r.steps(0.228, 0.171)
    paws(r, "hoof", [(0.367, 0.762, 0.524), (0.361, 0.74, -0.564)], 0.328, 0.196)
    r.joint("tail", "body", (0, 1.181, -0.814))
    for s, side in SIDES:
        r.joint("ear_" + side, "head", (s * 0.34, 1.431, 0.984))


def wolf(r):
    r.torso((0, 0.991, -0.028))
    r.steps(0.284, 0.193)
    paws(r, "paw", [(0.247, 0.813, 0.473), (0.257, 0.791, -0.571)], 0.255, 0.151)
    r.joint("tailtip", "tail", (0.085, 0.923, -1.216))
    r.joint("jaw", "head", (0, 1.141, 0.932))


def fox(r):
    r.torso((0, 0.718, -0.04))
    r.steps(0.218, 0.149)
    paws(r, "foot", [(0.216, 0.591, 0.394), (0.208, 0.57, -0.46)], 0.188, 0.11)
    for s, side in SIDES:
        tail = "tail_neg_1" if s < 0 else "tail1"
        r.joint("brush_" + side, tail, (s * 0.392, 0.758, -1.052))
        r.joint("tip_" + side, "brush_" + side, (s * 0.606, 0.886, -1.483))
        r.joint("ear_" + side, "head", (s * 0.224, 1.213, 0.671))


def echo(r):
    r.torso((0, 0.691, -0.055))
    r.steps(0.194, 0.139)
    paws(r, "leg_", [(0.404, 0.572, 0.451), (0.402, 0.547, -0.473)], 0.314, 0.204)
    r.joint("tailtip", "tail", (0.046, 0.537, -1.036))


def splayed(r, x, y, front, back, reach, width):
    for s, _ in SIDES:
        for i, z in enumerate((front, back)):
            name = leg_id("leg" if r.name == "salt_crust_lizard" else "leg_", s, i)
            hip = (s * x, y, z)
            knee = (s * (x + reach * 0.65), y * 0.76, z + (-1 if i == 0 else 1) * reach * 0.44)
            ankle = (s * (x + reach), width * 0.329, z + 0.04)
            r.leg(name, s, i, hip, knee, ankle)


def gecko(r):
    r.torso((0, 0.293, 0))
    r.steps(0.156, 0.108)
    splayed(r, 0.219, 0.272, 0.361, -0.382, 0.451, 0.136)
    r.joint("tailtip", "tail", (-0.196, 0.218, -1.118))


def salamander(r):
    r.torso((0, 0.451, -0.056))
    r.steps(0.185, 0.126)
    splayed(r, 0.38, 0.396, 0.412, -0.507, 0.341, 0.187)
    r.joint("jaw", "head", (0, 0.291, 0.695))


def salt_lizard(r):
    r.torso((0, 0.362, -0.05))
    r.steps(0.166, 0.111)
    splayed(r, 0.352, 0.331, 0.44, -0.48, 0.337, 0.182)
    r.joint("tailtip", "tail", (0.136, 0.263, -1.082))
    r.joint("jaw", "head", (0, 0.232, 0.68))


def snapper(r):
    r.torso((0, 0.54, -0.16))
    r.steps(0.172, 0.118)
    splayed(r, 0.495, 0.324, 0.37, -0.636, 0.363, 0.257)
    r.joint("tail", "body", (0, 0.245, -0.773))
    for s, side in SIDES:
        r.joint("reed_" + side, "body", (s * 0.316, 1.095, -0.483))


def frog(r):
    r.torso((0, 0.351, -0.039))
    r.steps(0.139, 0.116)
    r.joint("throat", "head", (0, 0.285, 0.399))
    for s, side in SIDES:
        del r.bones["leg_" + side]
        for i, (a, b, c) in enumerate(
            [
                ((0.31, 0.344, 0.313), (0.439, 0.168, 0.248), (0.394, 0.048, 0.556)),
                ((0.331, 0.361, -0.249), (0.535, 0.236, 0.01), (0.533, 0.073, -0.378)),
            ]
        ):
            hip, knee, ankle = ((s * x, y, z) for x, y, z in (a, b, c))
            r.leg(f"leg_{side}_{i}", s, i, hip, knee, ankle)


BUILDERS = {
    "ochre_badger": badger,
    "leafneck_muntjac": deer,
    "moss_horn_antelope": deer,
    "ice_burrow_otter": otter,
    "ochre_tusk_boar": boar,
    "windridge_frost_wolf": wolf,
    "pine_smoke_fox": fox,
    "amethyst_echo_beast": echo,
    "green_spotted_gecko": gecko,
    "cascade_armor_salamander": salamander,
    "salt_crust_lizard": salt_lizard,
    "reed_mat_snapper": snapper,
    "reed_parasol_frog": frog,
}
