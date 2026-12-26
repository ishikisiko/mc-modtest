"""Phase-local secondary poses. Server movement owns translation, duration and contact."""
from . import anim


def _pose(**bones):
    return {name: {"rotation": angles} for name, angles in bones.items()}


def _clip(name, pose):
    return anim.Clip("tactic_" + name, 1, False, [
        anim.Key(0, {}), anim.Key(.34, pose), anim.Key(.67, pose), anim.Key(1, {}),
    ])


def _bank(sign):
    inside = "1" if sign > 0 else "_neg_1"
    outside = "_neg_1" if sign > 0 else "1"
    folded = _pose(body=(3, 0, 27 * sign), head=(-5, 14 * sign, -17 * sign))
    folded["wing" + inside] = {"rotation": (0, -42 * sign, 24 * sign)}
    folded["wingtip" + inside] = {"rotation": (0, -31 * sign, 0)}
    folded["wing" + outside] = {"rotation": (-7, 5 * sign, 10 * sign)}
    return _clip("bank_left" if sign > 0 else "bank_right", folded)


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
        yield _clip("glide", _pose(body=(6, 0, 0), head=(-8, 0, 0), wing1=(0, 0, -12), wing_neg_1=(0, 0, 12)))
        yield _bank(1)
        yield _bank(-1)
        spread = _pose(body=(-17, 0, 0), head=(11, 0, 0), wing1=(0, 0, -20), wing_neg_1=(0, 0, 20))
        beat = _pose(body=(-12, 0, 0), head=(9, 0, 0), wing1=(0, 0, 32), wing_neg_1=(0, 0, -32))
        yield anim.Clip("tactic_rise", 1, False, [
            anim.Key(0, {}), anim.Key(.2, spread), anim.Key(.42, beat),
            anim.Key(.62, spread), anim.Key(.82, beat), anim.Key(1, {}),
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
        yield _clip("rise", _pose(body=(-17, 0, 0), head=(12, 0, 0), wing1=(0, 0, -21), wing_neg_1=(0, 0, 21)))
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
