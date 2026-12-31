"""尾束追随骨盆运动。按弧长逐节恢复长度，沿曲线传递截面方向。"""

from math import cos, pi

import numpy as np

from .geometry import (
    X,
    anchor,
    apply,
    cross,
    lerp,
    normalized,
    rot_y,
    tangent,
)


def between(reference, goal, t):
    # 流线与回卷相差近半圈，以绑定姿势选定弯曲平面，使尾梢不会在中途翻面。
    dot = np.sum(reference * goal, axis=1, keepdims=True).clip(-1.0, 1.0)
    axis = tangent(goal - reference * dot)
    angle = np.arccos(dot) * t
    return reference * np.cos(angle) + axis * np.sin(angle)


def folding(bind, t, i, amount):
    # 贴地的两条尾巴从两侧依次卷来。从尾根到尾尖保持同一回旋方向。
    sign = 1 if i == 7 else -1
    yaw = np.unwrap(np.arctan2(bind[:, 2], bind[:, 0]))
    pitch = np.arcsin(bind[:, 1].clip(-1.0, 1.0))
    u = (t[1:] + t[:-1]) * 0.5
    if i == 7:
        heading = [0.875, 1.384, 2.049, 2.738, 3.119, 3.261, 3.237, 3.537, 4.222]
        lift = [0.133, 0.072, -0.054, -0.147, -0.138, -0.067, -0.044, 0.031, 0.256]
    else:
        heading = [1.077, 1.449, 2.209, 2.843, 3.218, 3.25, 3.225, 3.319, 3.677]
        lift = [0.241, 0.125, -0.025, -0.144, -0.119, -0.059, 0.028, 0.131, 0.35]
    angles = lerp(yaw, sign * np.interp(u, np.linspace(0, 1, len(heading)), heading), amount)
    tilts = lerp(pitch, np.interp(u, np.linspace(0, 1, len(lift)), lift), amount)
    return np.column_stack((np.cos(angles) * np.cos(tilts), np.sin(tilts), np.sin(angles) * np.cos(tilts)))


def unfold(bind, direction, t, index, p):
    # 从根部起扇形展开，各尾的末梢保留一段向内或向外的小卷。
    # 角度在垂直扇面中从正上方量起。正值为近侧，负值为远侧。
    profiles = [
        (-64, 0.31, -1.18, -0.138),
        (-16, -0.34, 1.29, 0.146),
        (15, 0.37, -1.31, 0.55),
        (-39, -0.43, 0.84, 0.56),
        (45, -0.39, 1.16, -0.254),
        (68, 0.33, -0.827, 0.601),
        (-88, 0.51, 0.574, 0.203),
        (105, -0.43, -1.36, 0.362),
        (-116, -0.35, 0.99, 0.043),
    ]
    theta, sway, curl, depth = profiles[index]
    u = (t[1:] + t[:-1]) * 0.5
    outer = np.clip((u - 0.648) / 0.352, 0, 1)
    distal = outer * outer * (3.0 - 2.0 * outer)
    angle = np.radians(theta) + sway * np.sin(2 * pi * u - 0.714) + curl * distal
    pitch = depth + 0.177 * np.cos(2 * pi * u + index) - 0.84 * distal
    wave = p.phase * 2 - index * 0.519 - u * 3.348
    bend = angle + 0.156 * np.sin(wave) * u + p.crest * 0.157 * np.cos(u * pi + 0.81 * index)
    tilt = pitch + 0.232 * np.sin(wave + 0.78) * u - p.crest * 0.866 * u

    def angles(a, b):
        return np.column_stack((np.sin(b), np.cos(a) * np.cos(b), np.sin(a) * np.cos(b)))

    base = angles(angle, pitch)
    live = angles(bend, tilt)
    lag = 0.25 * u + 0.064 * (index % 3)
    amount = np.clip((p.fan * (1.0 + lag) - lag), 0.0, 1.0)
    weight = (amount * amount * (3.0 - 2.0 * amount))[:, None]
    guide = between(bind, base, weight)
    return tangent(guide + (direction - bind) * (1 - weight) + (live - base) * weight)


def solve(m, p, frames):
    hip = frames["hip"]
    for i, tail in m.tails.items():
        home = tail.spine
        origin = apply(hip, home[0])
        t = np.linspace(0.0, 1.0, len(home))
        phase = p.phase - 0.826 * i - t * 2.56
        power = np.sin(t * pi * 0.5) ** 1.42
        u = home - home[0]
        sign = 1 if i in (2, 4, 5, 7) else -1
        # 尾根贴胯，尾尖晚于背部抬起。远近两组在不同平面回旋。
        offset = np.zeros_like(u)
        offset[:, 1] = (0.094 + 0.103 * (i % 3)) * np.sin(phase) * power
        offset[:, 2] = (0.203 + 0.091 * (i % 2)) * np.sin(phase + 0.78) * power
        offset[:, 0] = 0.104 * np.cos(phase + i * 0.41) * power
        offset *= p.energy
        if i in (7, 8):
            offset[:, 1] *= 0.22
        target = origin + u @ rot_y(p.twist * 0.53).T + offset
        target[:, 2] += (p.spread - 1.0) * sign * 1.73 * power
        target[:, 1] += (p.spread - 1.0) * (1.04 if i < 5 else 0.49) * power
        target[:, 1] += p.burst * power * (1.82 if i in (5, 6, 7, 8) else 0.9)
        target[:, 2] += p.burst * sign * 1.6 * power
        target[:, 2] += p.wave * power * (1.89 - 0.161 * i)
        target[:, 0] += p.wave * np.sin(t * pi) * (0.44 + 0.27 * cos(2 * i))
        if p.fold > 0:
            target[:, 1] -= p.fold * power * (0.577 if i < 6 else 0.746)
            target[:, 2] += p.fold * sign * 0.666 * power
        # 传递各小段自己的切向，不反复追逐绝对坐标，以免尾尖越过目标后抽动。
        bind = tangent(np.diff(home, axis=0))
        direction = tangent(np.diff(target, axis=0))
        if p.stream > 0:
            straight = np.tile(X, (len(bind), 1))
            drive = np.zeros_like(home)
            drive[:, 2] = power * (sign * (0.52 + 0.194 * (i % 4)) + 0.296 * np.sin(phase))
            drive[:, 1] = power * ((3 - i) * 0.315 + 0.255 * np.cos(phase + i * 0.287))
            drive[:, 1] += 0.254 * np.sin(t * pi) * cos(i)
            guide = between(bind, straight, p.stream)
            direction = tangent(
                guide
                + (direction - bind) * (1 - p.stream)
                + p.stream * np.diff(drive, axis=0) / tail.lengths[:, None]
            )
        if (i == 7 or i == 8) and p.curl > 0:
            guide = folding(bind, t, i, p.curl)
            direction = tangent(guide + (direction - bind) * (1.0 - p.curl))
        if p.fan > 0:
            direction = unfold(bind, direction, t, i, p)
        points = np.zeros_like(home)
        points[0] = origin
        for j, L in enumerate(tail.lengths):
            v = direction[j] * L
            floor = tail.radius[j + 1] * 1.176 + 0.063
            if points[j, 1] + v[1] < floor:
                v[1] = np.clip(floor - points[j, 1], -L * 0.997, L * 0.997)
                scale = np.sqrt(max(L * L - v[1] * v[1], 0)) / max(np.hypot(v[0], v[2]), 1.0e-7)
                v[0] *= scale
                v[2] *= scale
            points[j + 1] = points[j] + v
        dirs = tangent(np.gradient(points, axis=0))
        left = tail.axes[0, :, 0]
        # 根部使用最短旋转，避免突然调转羽纹朝向。
        old = tail.axes[0, :, 2]
        v = cross(old, dirs[0])
        left = left + cross(v, left) + cross(v, cross(v, left)) / max(1.0e-6, 1.0 + old @ dirs[0])
        for j, (joint, d) in enumerate(zip(tail.bones, dirs)):
            across = normalized(cross(d, left))
            left = cross(across, d)
            axes = np.column_stack((left, across, d))
            frames[joint] = anchor(axes @ tail.axes[j].T, home[j], points[j])
