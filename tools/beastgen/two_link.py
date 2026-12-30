"""Two rigid links with a free end orientation, solved once during asset generation."""

import math

from . import cuboid


def _sub(a, b):
    return tuple(x - y for x, y in zip(a, b))


def _dot(a, b):
    return sum(x * y for x, y in zip(a, b))


def _unit(v):
    length = math.hypot(*v)
    return tuple(x / length for x in v)


def _align(a, b):
    """Shortest rotation between two limb vectors, in the same parent space."""
    x, y, z = _unit(a)
    u, v, w = _unit(b)
    axis = (y * w - z * v, z * u - x * w, x * v - y * u)
    cosine = x * u + y * v + z * w
    if cosine < -0.99999:
        raise ValueError("pose reverses a bone")
    out = cuboid.mat_identity()
    for i in range(3):
        j, k = (i + 1) % 3, (i + 2) % 3
        out[i][i] = cosine
        out[i][j] = -axis[k]
        out[i][k] = axis[j]
        for h in range(3):
            out[i][h] += axis[i] * axis[h] / (1 + cosine)
    return out


def degrees(m):
    return tuple(
        map(
            math.degrees,
            (
                math.atan2(m[2][1], m[2][2]),
                math.atan2(-m[2][0], math.hypot(m[0][0], m[1][0])),
                math.atan2(m[1][0], m[0][0]),
            ),
        )
    )


def solve(a, b, ray, pole):
    """Return the local rotations of both links for an attainable target in the parent frame."""
    length = math.hypot(*ray)
    direction = _unit(ray)
    bend = _unit(_sub(pole, [v * _dot(pole, direction) for v in direction]))
    reach = (_dot(a, a) + length * length - _dot(b, b)) / (2 * length)
    radius = math.sqrt(_dot(a, a) - reach * reach)
    elbow = [v * reach + p * radius for v, p in zip(direction, bend)]
    upper = _align(a, elbow)
    lower = _align(b, cuboid.mat_apply_dir(cuboid.mat_inverse_rigid(upper), _sub(ray, elbow)))
    return upper, lower
