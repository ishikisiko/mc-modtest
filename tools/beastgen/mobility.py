"""Phase-local secondary poses. Server movement owns translation, duration and contact."""
from . import anim
from .field_rig import rotations
from .field_wings import raptor_wings


def _pose(**bones):
    return {name: {"rotation": angles} for name, angles in bones.items()}


def _clip(name, pose):
    return anim.Clip("tactic_" + name, 1, False, [
        anim.Key(0, {}), anim.Key(.34, pose), anim.Key(.67, pose), anim.Key(1, {}),
    ])


def _flight(name, keys, bank=0):
    # These phases replace cyclic flight. Keep the feet tucked and let the
    # inside wrist fold after the shoulders have rolled into a turn.
    frames = [anim.Key(0, {})]
    for t, pitch, shoulder, wrist, tip in keys:
        angles = {"body": (pitch, 0, 27 * bank), "head": (-pitch * .7, 14 * bank, -17 * bank),
                  "tail": (pitch * .6, -12 * bank, 0)}
        raptor_wings(angles, 0, shoulder, wrist, tip)
        if bank:
            side = "1" if bank > 0 else "_neg_1"
            angles["wing" + side] = (0, -42 * bank, (shoulder + 24) * bank)
            angles["wingtip" + side] = (0, -31 * bank, wrist * bank)
        for side in ("_neg_1", "1"):
            angles["foot" + side] = (38, 0, 0)
            angles["shin_foot" + side] = (27, 0, 0)
        frames.append(anim.Key(t, rotations(angles)))
    frames.append(anim.Key(1, {}))
    return anim.Clip("tactic_" + name, 1, False, frames)


def _dragon():
    coiled = _pose(head=(10, 0, 0), jaw=(-8, 0, 0), gill_left=(0, 13, 0), gill_right=(0, -13, 0))
    coiled["body"] = {"position": (0, -4, 0)}
    yield _clip("brace", coiled)
    rising = _pose(head=(-13, 0, 0), jaw=(-16, 0, 0), leg_left_front=(-25, 0, 12),
                   leg_right_front=(-25, 0, -12), leg_left_back=(26, 0, 7), leg_right_back=(26, 0, -7))
    falling = _pose(head=(10, 0, 0), jaw=(-9, 0, 0), leg_left_front=(-7, 0, 6),
                    leg_right_front=(-7, 0, -6), leg_left_back=(10, 0, 2), leg_right_back=(10, 0, -2))
    for i in range(8):
        rising[f"spine_{i}"] = {"position": (0, -i * 1.25, 0)}
        falling[f"spine_{i}"] = {"position": (0, i * .9, 0)}
    yield anim.Clip("tactic_breach", 1, False, [
        anim.Key(0, {}), anim.Key(.25, rising), anim.Key(.78, falling), anim.Key(1, {}),
    ])


def clips(server):
    name = server["entity"].split(":")[-1]
    if name == "windridge_frost_wolf":
        yield _clip("bound", _pose(body=(-7, 0, 0), head=(6, 0, 0), tail=(-18, 0, 0),
                                  paw_neg_11=(-32, 0, 0), paw11=(-26, 0, 0),
                                  paw_neg_1_neg_1=(27, 0, 0), paw1_neg_1=(32, 0, 0)))
        tuck = {"head": {"rotation": (24, 0, 0), "position": (0, -2, 0)}}
        yield anim.Clip("tactic_crouch", 1, False, [
            anim.Key(0, {}), anim.Key(.25, {}), anim.Key(.5, tuck), anim.Key(2 / 3, tuck), anim.Key(1, {}),
        ])
    elif name == "thunder_tiger":
        yield _clip("bound", _pose(chest=(-6, 0, 0), neck=(10, 0, 0), head=(6, 0, 0),
                                  front_left_upper=(-27, 0, 0), front_right_upper=(-18, 0, 0),
                                  hind_left_upper=(21, 0, 0), hind_right_upper=(27, 0, 0)))
    elif name == "windcut_vulture":
        yield _flight("glide", [(.29, 4, -15, 7, 5), (.66, 7, -9, -6, 2), (.86, 5, -3, -5, -6)])
        turn = [(.24, 3, -17, 4, 5), (.47, 4, -9, -14, 3), (.72, 1, 6, -7, -12), (.88, -3, 4, 8, -3)]
        yield _flight("bank_left", turn, 1)
        yield _flight("bank_right", turn, -1)
        yield _flight("rise", [
            (.15, -14, -35, -8, 4), (.26, -17, -14, -17, -7), (.39, -12, 29, 8, -11),
            (.5, -9, 5, 17, 8), (.62, -16, -29, -6, 12), (.73, -15, -10, -18, -4),
            (.84, -12, 26, 11, -7), (.93, -5, 9, 7, 11),
        ])
    elif name == "tide_dragon":
        yield from _dragon()
    elif name == "stele_ape":
        yield _clip("brace", _pose(body=(9, 0, 0), arm_left=(-42, 12, 0), arm_right=(-15, 0, 0)))
        yield _clip("step", _pose(body=(5, 0, 4), arm_left=(11, 0, 15), arm_right=(-9, 0, -16)))
    elif name == "tomb_corpse_king":
        yield _clip("step", _pose(body=(4, -12, 0), cape=(9, 0, 0), arm_right=(-15, 4, 0)))
    elif name == "hook_jaw_scorpion":
        yield _clip("retreat", _pose(stinger=(-25, 0, 0), claw_left=(-9, 10, 0), claw_right=(-9, -10, 0)))
    elif name == "ochre_tusk_boar":
        yield _clip("step", _pose(body=(5, 0, 0), head=(13, 0, 0), hoof11=(-24, 0, 0), hoof_neg_11=(17, 0, 0)))
    elif name == "redplate_lizard":
        yield _clip("step", _pose(head=(-4, -17, 0), front_right=(-22, 0, 0), hind_left=(21, 0, 0)))
    elif name in {"lu_tingzhou", "han_fushan", "wen_jiansu"}:
        brace = _pose(body=(9, -6, 0), head=(-8, 0, 0))
        brace["stance"] = {"position": (0, -1, 0)}
        yield _clip("brace", brace)
        if name == "han_fushan":
            yield _clip("bound", _pose(boot_r=(-24, 0, 0), boot_l=(12, 0, 0)))
        else:
            yield _clip("rise", _pose(boot_r=(19, 0, 0), boot_l=(-16, 0, 0), body=(-6, 0, 0)))
            yield _clip("descend", _pose(boot_r=(-12, 0, 0), boot_l=(8, 0, 0)))
        if name == "wen_jiansu":
            yield _clip("retreat", _pose(boot_l=(12, 0, 0), boot_r=(-16, 0, 0)))
    elif name == "ash_talismanist":
        yield _clip("retreat", _pose(body=(-9, -14, 0), arm_right=(-33, 0, -14), sash=(18, 0, 10)))
    elif name == "frostplume_pheasant":
        yield _clip("bound", _pose(body=(-14, 0, 0), head=(10, 0, 0), wing_right=(0, 0, -56),
                                  wing_left=(0, 0, 56), leg_right=(23, 0, 0), leg_left=(24, 0, 0)))
    elif name == "ember_toad":
        yield _clip("bound", _pose(body=(-12, 0, 0), leg_front_left=(-27, 0, 0), leg_front_right=(-27, 0, 0),
                                  leg_back_left=(39, 0, 0), leg_back_right=(39, 0, 0)))
    elif name == "oak_canopy_owl":
        yield _flight("rise", [
            (.19, -11, -46, -7, 2), (.34, -17, -19, -22, -9), (.52, -12, 27, 2, -13),
            (.68, -7, 12, 19, 6), (.85, 8, -27, -9, 8),
        ])
    elif name == "hanging_root_fiend":
        yield _clip("climb", _pose(body=(11, 0, 0), arml=(-65, 0, 12), armr=(-38, 0, -12)))
    elif name == "buttress_root_mantis":
        yield _clip("climb", _pose(body=(24, 0, 0), blade1=(-36, 0, 14), blade_neg_1=(-36, 0, -14)))
    elif name == "coral_crown_scorpionfish":
        yield _clip("swim", _pose(fin_neg_1=(0, -18, -21), fin1=(0, 18, 21), tail=(0, 22, 0)))
    elif name == "icecrack_blind_eel":
        yield anim.Clip("tactic_swim", 1, False, [
            anim.Key(0, {}), anim.Key(.28, _pose(head=(22, 0, 0), tail=(-17, 18, 0))),
            anim.Key(.73, _pose(head=(-16, 0, 0), tail=(11, -23, 0))), anim.Key(1, {}),
        ])
    elif name == "pine_smoke_fox":
        yield _clip("feint", _pose(body=(12, 0, 0), head=(-10, 0, 0), tail1=(-14, 18, 0), tail_neg_1=(-14, -18, 0)))
    elif name == "salt_crust_lizard":
        yield _clip("feint", _pose(body=(5, 0, 0), head=(-8, 0, 0), tail=(0, 32, 0)))
