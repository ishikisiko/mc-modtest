"""Stone, wood and ape silhouettes. Preserve hand, staff and stele attack anchors."""

from .field_rig import SIDES


def tree_spirit(r):
    r.torso((0, 1.216, 0.021))
    r.grain = {0: "horn", 1: "horn", 3: "horn", 5: "leaf", 6: "leaf"}
    r.steps(0.231, 0.147)
    for s, side in SIDES:
        arm = "arml" if s < 0 else "armr"
        elbow = r.split(arm, "elbow_" + side, (s * 0.794, 1.867, -0.087), [1, 2, 3])
        r.beam(elbow, 3, (s * 0.809, 2.245, 0.026), (s * 0.803, 2.567, 0.172), 0.111, taper=0.69)
        r.beam(elbow, 2, (s * 0.804, 2.552, 0.156), (s * 0.776, 2.49, 0.346), 0.087, taper=0.36)
        r.box(arm, 5, (s * 0.564, 1.681, -0.084), (0.308, 0.219, 0.384), (0, 0, s * 21), taper=0.79)
        r.beam("head", 1, (s * 0.22, 2.099, 0.21), (s * 0.411, 2.268, 0.115), 0.099, taper=0.47)
        r.beam(
            "head", 5, (s * 0.364, 2.211, 0.139), (s * 0.591, 2.167, 0.053), 0.095, 0.153, taper=0.3, fine=True
        )
        r.beam("body", 6, (s * 0.211, 1.342, 0.238), (s * 0.335, 0.816, 0.318), 0.074, taper=0.54)
        r.beam(
            "body", 5, (s * 0.313, 1.203, 0.227), (s * 0.507, 1.052, 0.281), 0.118, 0.091, taper=0.45, fine=True
        )
        start = 8 if s < 0 else 12
        hip, knee, ankle = (s * 0.203, 0.726, -0.034), (s * 0.266, 0.423, 0.169), (s * 0.237, 0.123, 0.061)
        upper, lower, foot = r.leg("leg_" + side, s, 0, hip, knee, ankle)
        r.take("body", [start, start + 1])
        r.take("body", [start + 2], foot)
        r.beam(upper, 1, hip, knee, 0.239, 0.241, taper=0.79)
        r.beam(lower, 2, knee, ankle, 0.202, 0.215, taper=0.81)
        for j in range(2):
            r.beam(
                foot,
                1,
                (s * 0.246, 0.106, 0.261),
                (s * (0.187 + 0.127 * j), 0.054, 0.452),
                0.077,
                taper=0.48,
                fine=True,
            )


def sentinel(r):
    stone = r.name == "old_ford_guard"
    r.grain = (
        {0: "stone", 1: "stone", 2: "stone", 3: "leaf", 4: "leaf"}
        if stone
        else {0: "stone", 1: "stone", 4: "stone", 5: "stone"}
    )
    r.torso((0, 1.27 if stone else 1.5, 0))
    r.steps(0.267 if stone else 0.321, 0.174 if stone else 0.19)
    if stone:
        r.split("body", "sash", (0.086, 0.98, 0.224), [5])
        r.box("head", 0, (0, 2.13, 0.292), (0.511, 0.078, 0.127), taper=1.12)
        r.box("head", 2, (0, 1.943, 0.299), (0.178, 0.138, 0.084), taper=1.17)
        r.box("body", 5, (0, 1.044, 0.047), (0.656, 0.135, 0.517), taper=0.97)
        r.box("body", 6, (0, 1.046, 0.311), (0.173, 0.151, 0.057))
        r.box("staff", 6, (0.807, 2.468, 0.445), (0.26, 0.095, 0.23), (0, 0, -12), taper=0.89)
    else:
        r.box("head", 0, (0, 2.417, 0.319), (0.633, 0.09, 0.114), taper=1.13)
        r.box("body", 5, (0, 1.78, -0.389), (0.845, 0.606, 0.237), taper=0.79)
        r.box("body", 0, (0, 1.157, 0.338), (0.565, 0.237, 0.214), taper=1.19)
    for s, side in SIDES:
        suffix = "_neg_1" if s < 0 else "1"
        name = ("boot" if stone else "foot") + suffix
        arm = "arm" + suffix
        hip = r.bones[name]["origin"]
        x, y, _ = hip
        knee = (x, y * 0.604, 0.241 if stone else 0.279)
        ankle = (x, 0.154, 0.013) if stone else (x, 0.199, 0.036)
        upper, lower, foot = r.leg(name, s, 0, hip, knee, ankle)
        r.take(name, [0, 1])
        r.take(name, [2], foot)
        w = 0.262 if stone else 0.406
        r.beam(upper, 1, hip, knee, w, w * 1.17, taper=0.93)
        r.beam(lower, 0, knee, ankle, w, w * 1.2, taper=0.88)
        r.box(
            lower,
            2 if stone else 5,
            (x, knee[1], knee[2] + w * 0.457),
            (w * 1.093, w * 0.784, w * 0.482),
            taper=1.12,
        )
        elbow = r.split(
            arm, "elbow_" + side, (s * 0.593, 1.292, 0.128) if stone else (s * 0.829, 1.472, 0.101), [2, 3]
        )
        if stone:
            r.box(arm, 2, (s * 0.505, 1.772, 0.042), (0.344, 0.216, 0.498), (0, 0, -s * 11), taper=0.83)
            r.beam(
                "body",
                3,
                (s * 0.293, 1.692, 0.299),
                (s * 0.256, 1.256, 0.321),
                0.12,
                0.079,
                taper=0.69,
                fine=True,
            )
            r.box(elbow, 6, (s * 0.621, 1.177, 0.289), (0.211, 0.086, 0.234), (-7, 0, 0), fine=True)
        else:
            r.box(arm, 1, (s * 0.791, 2.033, -0.047), (0.583, 0.308, 0.682), (0, 0, -s * 12), taper=0.72)
            r.box(elbow, 0, (s * 0.855, 1.355, 0.205), (0.491, 0.162, 0.56), taper=0.97)
            for i in range(3):
                r.box(
                    elbow,
                    5,
                    (s * 0.869 + (i - 1) * 0.128, 1.011, 0.393),
                    (0.105, 0.191, 0.211),
                    taper=0.85,
                    fine=True,
                )
            r.box("body", 2, (s * 0.317, 1.811, -0.506), (0.068, 0.408, 0.047), fine=True)
    if stone:
        r.bones["staff"]["parent"] = "elbow_right"


def ape(r):
    r.distance = 52
    r.steps(0.805, 0.55)
    r.grain = {0: "fur", 3: "fur", 4: "stone", 5: "stone", 6: "stone", 11: "stone", 12: "stone"}
    for s, side in SIDES:
        first = 5 if s < 0 else 11
        hip, knee, ankle = (s * 1.784, 3.272, -0.24), (s * 2.252, 1.892, 0.602), (s * 2.316, 0.661, -0.215)
        upper, lower, foot = r.leg("leg_" + side, s, 0, hip, knee, ankle, parent="hips")
        r.take("hips", [first], upper)
        r.take("hips", [first + 1], lower)
        r.take("hips", range(first + 2, first + 6), foot)
        r.box(upper, 4, (s * 2.111, 2.184, 0.326), (1.926, 1.768, 2.341), (-12, 0, 0), taper=0.91)
        r.box(lower, 6, (s * 2.224, 1.756, 1.079), (1.572, 1.026, 0.626), taper=1.12)
        arm = "arm_" + side
        elbow = r.split(arm, "elbow_" + side, (s * 4.126, 5.404, 1.203), [3, 4, 5, 6, 7, 10, 11, 12, 13])
        r.beam(arm, 0, (s * 4.241, 7.219, 0.081), (s * 4.85, 6.031, -0.021), 1.18, 1.214, taper=0.49)
        r.box(elbow, 7, (s * 5.306, 4.673, 1.561), (0.532, 1.291, 1.482), (-13, 0, s * 7), taper=0.76)
        for j in range(3):
            r.beam(
                "head",
                0,
                (s * (1.101 + 0.155 * j), 9.336, 2.986 - j * 0.443),
                (s * (1.54 + 0.165 * j), 7.827, 3.327 - j * 0.541),
                0.638,
                0.679,
                taper=0.39,
                fine=j == 1,
            )
        r.box("head", 3, (s * 1.16 + 0.233, 9.799, 3.784), (0.861, 0.424, 0.582), (0, 5, s * 16), taper=0.71)
        r.box("body", 6, (s * 2.659, 7.903, 2.128), (0.817, 0.607, 0.597), (0, 0, s * 7), taper=0.81)
        r.beam("body", 2, (s * 2.773, 7.467, 2.588), (s * 2.541, 5.069, 2.283), 0.124, 0.153, fine=True)
