#!/usr/bin/env python3
"""Drive DevHost (launcher side) and DevBridge (in game) from the agent's machine.

    devhostctl.py status
    devhostctl.py install build/bundle [--dry-run]       # 源仙客户端分包目录或客户端 ZIP
    devhostctl.py install-overrides build/overrides       # 单独推送玩法或外观调整
    devhostctl.py install-overrides modpack [--replace]   # 单独推送 FTB 任务书
    devhostctl.py deploy build/libs/mymod-1.0.jar        # stop, install, launch, wait in world
    devhostctl.py launch --world dev1 | --title
    devhostctl.py stop | install JAR... | remove NAME | wait | logs [NAME] | crash | shot OUT.png
    devhostctl.py worlds                                 # saves: owner's and bridge-owned test worlds
    devhostctl.py world ensure t1 [--preset flat ...]    # start the game if needed, create t1 if missing, open it
    devhostctl.py world create|open|leave|save|snapshot|restore|reset|delete|snapshots|snapshot-delete|status ...

World commands wait until the operation has finished and exit 1 with its error if it failed.
Restore, reset and delete only work on worlds DevBridge created (devbridge-world.json).

Settings come from the environment or an env file (default ~/.config/devbridge/devhost.env,
override with --env): DEVHOST_URL, DEVHOST_TOKEN, DEVBRIDGE_URL, DEVBRIDGE_TOKEN. Optional, to have the PC
download jars itself instead of receiving an upload: DEVHOST_PULL_DIR (a local directory that
DEVHOST_PULL_URL serves over http) and DEVHOST_PULL_PROXY (host:port of an HTTP proxy on the PC).
Standard library only.
"""

from __future__ import annotations

import argparse
import base64
from contextlib import contextmanager
import hashlib
import json
import os
import re
import secrets
import shutil
import stat
import sys
import tempfile
import time
import urllib.error
import urllib.parse
import urllib.request
import zipfile
from pathlib import Path
from typing import BinaryIO

DEFAULT_ENV = Path.home() / ".config" / "devbridge" / "devhost.env"
# Screens shown while a world loads; any other screen (e.g. the inventory) means the world is up.
LOADING_SCREENS = ("LevelLoadingScreen", "ReceivingLevelScreen", "GenericMessageScreen", "ProgressScreen",
                   "ConnectScreen", "GenericWaitingScreen")


def load_env(path: Path) -> None:
    if not path.is_file():
        return
    for line in path.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if line and not line.startswith("#") and "=" in line:
            k, v = line.split("=", 1)
            os.environ.setdefault(k.strip(), v.strip())


def call(base_env: str, method: str, path: str, params: dict | None = None, body: bytes | BinaryIO | None = None,
         timeout: float = 30) -> dict:
    base = os.environ.get(f"{base_env}_URL", "").rstrip("/")
    token = os.environ.get(f"{base_env}_TOKEN", "")
    if not base:
        raise SystemExit(f"{base_env}_URL is not set")
    url = base + path
    if params:
        url += "?" + urllib.parse.urlencode({k: v for k, v in params.items() if v is not None})
    req = urllib.request.Request(url, data=body, method=method, headers={"Authorization": f"Bearer {token}"})
    if body is not None:
        req.add_header("Content-Type", "application/octet-stream")
        if not isinstance(body, bytes):
            req.add_header("Content-Length", str(os.fstat(body.fileno()).st_size))
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return json.loads(r.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        try:
            result = json.loads(e.read().decode("utf-8"))
        except ValueError:
            result = {"ok": False, "error": f"HTTP {e.code}"}
        result["httpStatus"] = e.code
        return result
    except (urllib.error.URLError, TimeoutError, ConnectionError) as e:
        return {"ok": False, "error": f"unreachable: {e}"}


def host(method: str, path: str, **kw) -> dict:
    return call("DEVHOST", method, path, **kw)


def bridge(method: str, path: str, params: dict | None = None, timeout: float = 15) -> dict:
    if method == "POST":
        return call("DEVBRIDGE", "POST", path, body=json.dumps(params or {}).encode(), timeout=timeout)
    return call("DEVBRIDGE", "GET", path, params=params, timeout=timeout)


def must(res: dict, what: str):
    if not res.get("ok"):
        raise SystemExit(f"{what} failed: {res.get('error')}")
    return res["result"]


def show(obj) -> None:
    print(json.dumps(obj, ensure_ascii=False, indent=2))


# ---------------------------------------------------------------- commands

def cmd_status(a) -> None:
    show(must(host("GET", "/status"), "status"))


def cmd_stop(a) -> None:
    show(must(host("POST", "/stop", params={"timeoutSec": a.timeout}, timeout=a.timeout + 30), "stop"))


def install(jar: Path) -> dict:
    if is_bundle(jar):
        return sync_update(jar, "bundle")
    check_jar(jar)
    sha = file_digest(jar)
    pulled = pull_install(jar, None, sha)
    if pulled is not None:
        return pulled
    # The uplink to the PC can be as slow as ~10 KB/s: allow 4 KB/s, and never less than two minutes.
    with jar.open("rb") as stream:
        return must(host("POST", "/mods/install", params={"name": jar.name, "sha256": sha}, body=stream,
                         timeout=max(120, jar.stat().st_size // 4000)), f"install {jar.name}")


def pull_install(jar: Path, data: bytes | None, sha: str, *, update: dict | None = None) -> dict | None:
    """让电脑拉取 JAR 或增量 ZIP；返回 None 时由控制端直接上传。"""
    pull_dir, pull_url = os.environ.get("DEVHOST_PULL_DIR", ""), os.environ.get("DEVHOST_PULL_URL", "").rstrip("/")
    if not pull_dir or not pull_url:
        return None
    slot = secrets.token_hex(8)
    staged = Path(pull_dir) / slot / jar.name
    route = "/yuanxian/install" if update else "/mods/install-url"
    params = update if update else {"name": jar.name}
    try:
        staged.parent.mkdir(parents=True, exist_ok=True)
        if data is None:
            shutil.copyfile(jar, staged)
        else:
            staged.write_bytes(data)
        proxy = os.environ.get("DEVHOST_PULL_PROXY", "")
        for via in [proxy or None, ""]:
            res = host("POST", route, timeout=330, params={
                **params, "url": f"{pull_url}/{slot}/{urllib.parse.quote(jar.name)}", "sha256": sha, "proxy": via})
            if res.get("ok"):
                return res["result"]
            if update and res.get("httpStatus") not in (502, 503, 504):
                raise SystemExit(f"更新没有收到成功回执：{res.get('error')}。请重新比对后再试。")
            label = "默认代理链" if via is None else "proxy " + via if via else "direct"
            print(f"pull {jar.name} ({label}) failed: {res.get('error')}", file=sys.stderr)
            if res.get("error") in ("HTTP 404", "HTTP 405") or "is running" in str(res.get("error")):
                break  # an older DevHost without the route, or nothing a retry fixes
        if "is running" in str(res.get("error")):
            raise SystemExit(f"install {jar.name} failed: {res.get('error')}")
        print(f"uploading {jar.name} instead", file=sys.stderr)
        return None
    finally:
        staged.unlink(missing_ok=True)
        try:
            staged.parent.rmdir()
        except OSError:
            pass


YX = "config/yuanxian/"
QUESTS = "config/ftbquests/quests"
CONTENT = YX + "content/"
MANIFEST = CONTENT + "bundle.json"
PARTS = ("core", "world", "rules", "blocks", "art", "combat", "guide")
MAX_PLAN_BYTES = 1 << 20


def is_bundle(path: Path) -> bool:
    return path.is_dir() or path.suffix.lower() == ".zip"


def check_jar(path: Path) -> None:
    if not path.is_file():
        raise SystemExit(f"找不到 JAR：{path}")
    try:
        with zipfile.ZipFile(path) as jar:
            if "META-INF/yuanxian-split.json" in jar.namelist():
                raise SystemExit("不能单独安装精简核心，请传入 build/bundle 目录或客户端 ZIP")
    except zipfile.BadZipFile as e:
        raise SystemExit(f"JAR 格式错误：{path}") from e


def local_overrides(source: Path) -> dict:
    # 只遍历指定目录下的覆盖区和任务书，不扫描实例的 mods 和 saves。
    source = source.absolute()
    for parent in (source, *source.parents):
        if parent.name in ("yuanxian", "ftbquests") and parent.parent.name == "config":
            root = parent.parent.parent
            break
    else:
        root = source
    files = {}
    for name in (YX + "tuning", YX + "appearance", QUESTS):
        area = root / name
        if source.is_relative_to(area):
            start = source
        elif area.is_relative_to(source):
            start = area
        else:
            continue
        if start.resolve() != root.resolve() / start.relative_to(root):
            raise ValueError(f"不推送指向其他位置的覆盖目录：{start}")
        if start.is_file():
            files[start.relative_to(root).as_posix()] = start
        elif start.is_dir():
            for path in start.rglob("*"):
                if path.is_symlink():
                    raise ValueError(f"不推送符号链接：{path}")
                if path.is_file():
                    files[path.relative_to(root).as_posix()] = path
    return files


def checked_size(file: Path | zipfile.Path) -> int:
    if isinstance(file, Path):
        if not file.is_file() or file.is_symlink():
            raise ValueError(f"缺少普通文件：{file}")
        return file.stat().st_size
    return file.root.getinfo(file.at).file_size


def file_digest(file: Path | zipfile.Path) -> str:
    digest = hashlib.sha256()
    with file.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def read_manifest(path: Path | zipfile.Path) -> tuple[bytes, dict]:
    if checked_size(path) > 65536:
        raise ValueError("bundle.json 超出大小限制")
    raw = path.read_bytes()
    data = json.loads(raw)
    if (not isinstance(data, dict) or data.get("schema") != 1 or data.get("mod") != "yuanxian"
            or not isinstance(data.get("version"), str)
            or not re.fullmatch(r"[a-zA-Z0-9][a-zA-Z0-9.+_-]{0,95}", data["version"])
            or not isinstance(data.get("parts"), dict) or set(data["parts"]) != set(PARTS)):
        raise ValueError("源仙分包清单无效")
    return raw, data


def bundle_files(root: Path | zipfile.Path) -> tuple[bytes, dict, dict]:
    if not (root / MANIFEST).is_file():
        raise ValueError("未找到 bundle.json，请传客户端 ZIP 或 build/bundle 目录。单独推送魔改文件用 install-overrides。")
    raw, manifest = read_manifest(root / MANIFEST)
    files, hashes = {}, {}
    for part in PARTS:
        name = f"mods/yuanxian-{manifest['version']}.jar" if part == "core" else CONTENT + part + ".zip"
        item = manifest["parts"][part]
        file = root / name
        if not file.is_file():
            raise ValueError(f"客户端分包缺少 {name}，请勿使用专服安装包")
        side = "both" if part in ("core", "world", "rules") else "client"
        size = checked_size(file)
        if (not isinstance(item, dict) or item.get("side") != side or size != item.get("bytes")
                or size > 1 << 30 or file_digest(file) != item.get("sha256")):
            raise ValueError(f"源文件与 bundle.json 不符：{name}")
        if part == "core":
            with file.open("rb") as stream, zipfile.ZipFile(stream) as jar:
                if "META-INF/yuanxian-split.json" not in jar.namelist():
                    raise ValueError("客户端分包中需要精简核心，不能使用完整 JAR")
        files[name] = file
        hashes[name] = item["sha256"]
    hashes[MANIFEST] = hashlib.sha256(raw).hexdigest()
    return raw, files, hashes


def override_files(files: dict) -> tuple[bytes, dict, dict]:
    if not 1 <= len(files) <= 4096:
        raise ValueError("需要 1–4096 份 config/yuanxian/tuning、appearance 或 config/ftbquests/quests 文件")
    records = {}
    for name, file in sorted(files.items()):
        if (not re.fullmatch(r"config/yuanxian/(tuning/data|appearance/assets)/[a-z0-9_.-]+/[a-z0-9_./-]+", name)
                and not re.fullmatch(QUESTS + r"/([a-z0-9_]+/)*[a-z0-9_]+\.snbt", name)
                and name not in (YX + "tuning/pack.mcmeta", YX + "appearance/pack.mcmeta")):
            raise ValueError(f"不支持的覆盖路径：{name}")
        if any(not segment or segment.endswith(".") for segment in name.split("/")):
            raise ValueError(f"非法覆盖路径：{name}")
        size = checked_size(file)
        if size > 1 << 30:
            raise ValueError(f"覆盖文件过大：{name}")
        records[name] = {"bytes": size, "sha256": file_digest(file)}
    raw = json.dumps(records, separators=(",", ":")).encode()
    if len(raw) > MAX_PLAN_BYTES:
        raise ValueError("覆盖文件清单过大")
    return raw, files, {name: record["sha256"] for name, record in records.items()}


@contextmanager
def update_source(path: Path, kind: str):
    if not path.is_file() or path.suffix.lower() != ".zip":
        yield bundle_files(path) if kind == "bundle" else override_files(local_overrides(path))
        return
    with zipfile.ZipFile(path) as archive:
        names = set()
        for entry in archive.infolist():
            if entry.filename in names or stat.S_ISLNK(entry.external_attr >> 16):
                raise ValueError(f"安装包包含重名或链接：{entry.filename}")
            names.add(entry.filename)
        root = zipfile.Path(archive)
        if kind == "bundle":
            yield bundle_files(root)
        else:
            files = {f.filename: root / f.filename for f in archive.infolist() if not f.is_dir()}
            yield override_files(files)


def send_delta(kind: str, plan: dict, raw: bytes, files: dict, replace: bool) -> dict:
    descriptor = MANIFEST if kind == "bundle" else "overrides.json"
    # 核心和分包已经压缩过；单独调整的 JSON、指南等按普通 ZIP 压缩。
    compression = zipfile.ZIP_STORED if kind == "bundle" else zipfile.ZIP_DEFLATED
    if plan["changedBytes"] > plan["maxBytes"]:
        raise ValueError("待更新文件展开后超过 DevHost 的 maxPullMiB 限制")
    with tempfile.TemporaryDirectory(prefix="devhost-yx-") as temp:
        delta = Path(temp) / "yuanxian-update.zip"
        with zipfile.ZipFile(delta, "w", compression=compression) as out:
            out.writestr(descriptor, raw)
            for name in plan["changed"]:
                if name != descriptor:
                    with files[name].open("rb") as src, out.open(name, "w") as dst:
                        shutil.copyfileobj(src, dst, 1 << 20)
        size = delta.stat().st_size
        if size > plan["maxBytes"]:
            raise ValueError(f"增量 ZIP 为 {size} 字节，超过 DevHost 的 maxPullMiB 限制")
        digest = file_digest(delta)
        params = {"kind": kind, "base": plan["base"], "replace": "true" if replace else "false"}
        pulled = pull_install(delta, None, digest, update=params)
        if pulled is not None:
            return pulled
        with delta.open("rb") as stream:
            return must(host("POST", "/yuanxian/install", params={**params, "sha256": digest},
                             body=stream, timeout=max(120, size // 4000)), "上传源仙增量")


def sync_update(path: Path, kind: str, *, dry_run: bool = False, replace: bool = False) -> dict:
    try:
        with update_source(path, kind) as (raw, files, hashes):
            reply = host("POST", "/yuanxian/plan", params={"kind": kind}, body=raw, timeout=120)
            if reply.get("httpStatus") in (404, 405):
                raise SystemExit("电脑端尚未支持分包，请先更换 DevHost.java 并重启 DevHost。")
            plan = must(reply, "核对电脑上的源仙文件")
            expected = {name for name, sha in hashes.items() if plan["sha256"].get(name) != sha}
            if set(plan["changed"]) != expected:
                raise ValueError("电脑端和本地的差量核对不一致")
            plan["changedBytes"] = sum(len(raw) if n == MANIFEST else checked_size(files[n]) for n in expected)
            if dry_run:
                return {**plan, "dryRun": True}
            if plan["conflicts"] and not replace:
                raise ValueError("已保留电脑上的文件；确认要覆盖这些路径时加 --replace："
                                 + "、".join(plan["conflicts"]))
            if expected or plan["obsolete"]:
                if plan["running"]:
                    raise ValueError("游戏正在运行，请退出后再安装")
                result = send_delta(kind, plan, raw, files, replace)
            else:
                result = {**plan, "bytes": 0, "via": "unchanged", "backup": None}
            if result["sha256"] != hashes:
                raise ValueError("安装回执与本地文件不符，请重新比对")
            result["unchanged"] = sorted(hashes.keys() - expected)
            if kind == "bundle":
                result["installed"] = Path(next(name for name in files if name.startswith("mods/"))).name
                result["modIds"] = ["yuanxian"]
                result["replaced"] = plan["obsolete"] + [n for n in plan["changed"] if plan["sha256"].get(n)]
            return result
    except (OSError, ValueError, zipfile.BadZipFile) as exc:
        raise SystemExit(f"无法同步 {path}：{exc}") from exc


def cmd_overrides(a) -> None:
    show(sync_update(a.source, "overrides", dry_run=a.dry_run, replace=a.replace))


def install_sources(args) -> list[Path]:
    sources = [Path(j) for j in args.jars]
    if len(sources) > 1 and any(is_bundle(p) for p in sources):
        raise SystemExit("每次只安装一套分包，其他 JAR 请单独安装")
    return sources


def cmd_install(a) -> None:
    sources = install_sources(a)
    if a.dry_run:
        if not is_bundle(sources[0]):
            raise SystemExit("--dry-run 适用于源仙客户端 ZIP 或分包目录")
        show(sync_update(sources[0], "bundle", dry_run=True))
        return
    for source in sources:
        show(install(source))


def cmd_remove(a) -> None:
    show(must(host("POST", "/mods/remove", params={"name": a.name}), "remove"))


def launch_params(a) -> dict:
    if a.title:
        return {"world": ""}
    return {"world": a.world} if a.world else {}


def cmd_launch(a) -> None:
    show(must(host("POST", "/launch", params=launch_params(a)), "launch"))


def wait_in_world(world: str | None, timeout: float) -> dict:
    """Wait for DevBridge, then for the world. Fails fast when the game process is gone."""
    start = time.monotonic()
    seen_running = False
    last = ""
    while time.monotonic() - start < timeout:
        st = host("GET", "/status")
        running = st.get("ok") and st["result"]["running"]
        seen_running = seen_running or running
        if seen_running and not running:
            crash = host("GET", "/crash").get("result") or {}
            tail = host("GET", "/log", params={"name": "latest.log", "lines": 40}).get("result") or {}
            print("game exited before reaching the world", file=sys.stderr)
            if crash.get("name"):
                print(f"newest crash report: {crash['name']}\n{crash.get('text', '')[:3000]}", file=sys.stderr)
            print("\n".join(tail.get("lines", [])), file=sys.stderr)
            raise SystemExit(1)
        w = bridge("GET", "/client/world", timeout=5)
        if w.get("ok"):
            r = w["result"]
            state = bridge("GET", "/client/state", timeout=5).get("result") or {}
            now = f"bridge up, inWorld={r['inWorld']} folder={r.get('folder')} screen={state.get('screen')}"
            screen = state.get("screen") or ""
            loading = any(screen.endswith(name) for name in LOADING_SCREENS)
            if r["inWorld"] and not loading and (world is None or r.get("folder") == world):
                print(f"[{time.monotonic() - start:5.0f}s] in world {r.get('folder')}" + (f" (screen {screen.rsplit('.', 1)[-1]})" if screen else ""))
                return r
            if world == "" and screen.endswith("TitleScreen"):
                print(f"[{time.monotonic() - start:5.0f}s] at the title screen")
                return r
        else:
            now = "game running, bridge not up yet" if running else "waiting for the game process"
        if now != last:
            print(f"[{time.monotonic() - start:5.0f}s] {now}")
            last = now
        time.sleep(3)
    raise SystemExit(f"timed out after {timeout:.0f}s ({last})")


def cmd_wait(a) -> None:
    wait_in_world(a.world, a.timeout)


def cmd_deploy(a) -> None:
    jars = install_sources(a)
    for j in jars:
        if is_bundle(j):
            sync_update(j, "bundle", dry_run=True)
        else:
            check_jar(j)
    st = must(host("GET", "/status"), "status")
    if st["running"]:
        r = must(host("POST", "/stop", params={"timeoutSec": a.stop_timeout}, timeout=a.stop_timeout + 30), "stop")
        print(f"stopped (world={r.get('world')}, forced={r.get('forced')}, {r.get('seconds')}s)")
    for j in jars:
        r = install(j)
        print(f"installed {r['installed']} (modIds {', '.join(r['modIds'])}; replaced {', '.join(r['replaced']) or 'nothing'})")
    r = must(host("POST", "/launch", params=launch_params(a)), "launch")
    print(f"launched, world={r.get('world')!r}")
    if not a.no_wait:
        target = "" if a.title else (a.world or r.get("world"))
        wait_in_world(target, a.timeout)


def cmd_logs(a) -> None:
    r = must(host("GET", "/log", params={"name": a.name, "lines": a.lines}), "log")
    print("\n".join(r["lines"]))


def cmd_crash(a) -> None:
    r = must(host("GET", "/crash", params={"name": a.name}), "crash")
    print("reports:", ", ".join(r["reports"]) or "none")
    if r.get("text"):
        print(f"\n== {r['name']}\n{r['text']}")


# ---------------------------------------------------------------- worlds

def bridge_up() -> bool:
    return bool(bridge("GET", "/ping", timeout=5).get("ok"))


def wait_op(op: dict, timeout: float) -> dict:
    """Poll a world operation until it finishes; print its phases; exit 1 with its error if it failed."""
    start = time.monotonic()
    last, down_since = "", None
    label = f"{op['name']} {op.get('folder') or ''}".strip()
    while time.monotonic() - start < timeout:
        r = bridge("GET", "/client/world/operation", {"id": op["id"]}, timeout=10)
        if r.get("ok"):
            down_since = None
            o = r["result"]
            if o["state"] == "failed":
                raise SystemExit(f"{label} failed: {o.get('error')}")
            if o["state"] == "done":
                print(f"[{time.monotonic() - start:5.0f}s] {label} done ({o.get('millis', 0) / 1000:.1f}s)")
                return o
            if o["state"] != "running":
                raise SystemExit(f"{label}: operation {op['id']} is {o['state']} (did the game restart?)")
            now = f"{label}: {o.get('phase')}"
        else:
            down_since = down_since or time.monotonic()
            now = f"{label}: bridge not answering ({r.get('error')})"
            if time.monotonic() - down_since > 90:
                raise SystemExit(f"DevBridge stopped answering during {label}; did the game exit? (devhostctl.py logs / crash)")
        if now != last:
            print(f"[{time.monotonic() - start:5.0f}s] {now}")
            last = now
        time.sleep(1)
    raise SystemExit(f"timed out after {timeout:.0f}s waiting for {label} (operation {op['id']} may still be running: world status)")


def world_op(path: str, params: dict, timeout: float) -> dict:
    """Start a world operation and wait for it; returns the finished operation."""
    r = must(bridge("POST", path, params, timeout=60), path.rsplit("/", 1)[-1])
    return wait_op(r["operation"], timeout)


def settle(timeout: float) -> dict:
    """Wait until DevBridge answers, the game is at the title screen or in a world, and no world operation runs."""
    start = time.monotonic()
    last, seen_running = "", False
    while time.monotonic() - start < timeout:
        w = bridge("GET", "/client/world", timeout=10)
        if w.get("ok"):
            r = w["result"]
            st = bridge("GET", "/client/state", timeout=10).get("result") or {}
            screen = st.get("screen") or ""
            loading = any(screen.endswith(n) for n in LOADING_SCREENS) or st.get("overlay")
            if r.get("busy"):
                now = f"waiting for {r['busy']} {r['current'].get('folder') or ''} ({r['current'].get('phase')})"
            elif loading or (not r.get("inWorld") and not screen.endswith("TitleScreen")):
                now = f"game loading (screen {screen.rsplit('.', 1)[-1] or 'none'})"
            else:
                return r
        else:
            now = "waiting for DevBridge"
            if os.environ.get("DEVHOST_URL"):
                hs = host("GET", "/status")
                running = bool(hs.get("ok") and hs["result"]["running"])
                if seen_running and not running:
                    raise SystemExit("the game exited before DevBridge was ready (devhostctl.py logs / crash)")
                seen_running = seen_running or running
        if now != last:
            print(f"[{time.monotonic() - start:5.0f}s] {now}")
            last = now
        time.sleep(2)
    raise SystemExit(f"timed out after {timeout:.0f}s ({last})")


def create_params(a, open_world: bool = True) -> dict:
    p = {"folder": a.folder, "preset": a.preset, "gameMode": a.game_mode, "cheats": not a.no_cheats, "open": open_world}
    for key, value in (("name", a.name), ("difficulty", a.difficulty), ("seed", a.seed), ("time", a.time), ("structures", a.structures)):
        if value is not None:
            p[key] = value
    if a.hardcore:
        p["hardcore"] = True
    if a.rule:
        rules = {}
        for r in a.rule:
            if "=" not in r:
                raise SystemExit(f"--rule takes NAME=VALUE, not {r!r}")
            k, v = r.split("=", 1)
            rules[k.strip()] = v.strip()
        p["gameRules"] = rules
    return p


def reopen_param(a, p: dict) -> dict:
    if a.reopen is not None:
        p["reopen"] = a.reopen
    return p


def cmd_worlds(a) -> None:
    r = must(bridge("GET", "/client/worlds"), "worlds")
    if a.json:
        show(r)
        return
    print(f"saves: {r['savesDir']}\nsnapshots: {r['snapshotsDir']}  trash: {r['trashDir']}")
    print(f"{'folder':24} {'name':20} {'mode':9} {'cheats':6} {'bridge':6} {'open':4}  snapshots")
    for w in r["worlds"]:
        snaps = ", ".join(s["name"] for s in w.get("snapshots", []))
        print(f"{w['folder']:24} {str(w.get('name', '?'))[:20]:20} {str(w.get('gameMode', '?')):9} {str(w.get('cheats', '?')):6} "
              f"{'yes' if w.get('bridgeOwned') else 'no':6} {'yes' if w.get('open') else '':4}  {snaps}")


def cmd_world(a) -> None:
    t = a.timeout
    if a.action == "status":
        show(must(bridge("GET", "/client/world"), "world"))
    elif a.action == "snapshots":
        show(must(bridge("GET", "/client/world/snapshots", {"folder": a.folder}), "snapshots"))
    elif a.action == "create":
        show(world_op("/client/world/create", create_params(a, not a.no_open), t))
    elif a.action == "open":
        show(world_op("/client/world/open", {"folder": a.folder}, t))
    elif a.action == "leave":
        world_op("/client/world/leave", {}, t)
    elif a.action == "save":
        show(world_op("/client/world/save", {}, t))
    elif a.action == "snapshot":
        show(world_op("/client/world/snapshot", reopen_param(a, {"folder": a.folder, "name": a.name, "overwrite": a.overwrite}), t))
    elif a.action == "restore":
        show(world_op("/client/world/restore", reopen_param(a, {"folder": a.folder, "name": a.name}), t))
    elif a.action == "reset":
        show(world_op("/client/world/reset", reopen_param(a, {"folder": a.folder}), t))
    elif a.action == "delete":
        show(world_op("/client/world/delete", {"folder": a.folder}, t))
    elif a.action == "snapshot-delete":
        show(world_op("/client/world/snapshot/delete", {"folder": a.folder, "name": a.name}, t))
    elif a.action == "ensure":
        world_ensure(a)


def world_ensure(a) -> None:
    """Make sure world a.folder exists and is open: start the game if needed, create the world if missing."""
    if not bridge_up():
        if not os.environ.get("DEVHOST_URL"):
            raise SystemExit("DevBridge is not answering and DEVHOST_URL is not set, so the game cannot be started from here")
        st = must(host("GET", "/status"), "status")
        if st["running"]:
            print("the game is running but DevBridge is not answering yet; waiting")
        else:
            r = host("POST", "/launch", params={"world": a.folder})
            if not r.get("ok") and "no world folder" in str(r.get("error")):
                print(f"{a.folder} does not exist yet: launching to the title screen")
                r = host("POST", "/launch", params={"world": ""})
            r = must(r, "launch")
            print(f"launched, world={r.get('world')!r}")
    w = settle(a.timeout)
    if w.get("inWorld") and w.get("singleplayer") and w.get("folder") == a.folder:
        print(f"{a.folder} is open")
        return
    worlds = must(bridge("GET", "/client/worlds"), "worlds")["worlds"]
    if any(x["folder"] == a.folder for x in worlds):
        world_op("/client/world/open", {"folder": a.folder}, a.timeout)
    else:
        print(f"{a.folder} does not exist: creating it")
        show(world_op("/client/world/create", create_params(a), a.timeout)["result"])
    print(f"{a.folder} is open")


def cmd_shot(a) -> None:
    r = must(bridge("GET", "/client/screenshot", {"maxWidth": a.max_width}, timeout=60), "screenshot")
    Path(a.out).write_bytes(base64.b64decode(r["base64"]))
    print(a.out)


def main() -> None:
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--env", type=Path, default=DEFAULT_ENV, help=f"env file (default {DEFAULT_ENV})")
    sub = p.add_subparsers(dest="cmd", required=True)

    def world_opts(sp):
        g = sp.add_mutually_exclusive_group()
        g.add_argument("--world", help="saves/ folder to open (default: the world open at the last stop)")
        g.add_argument("--title", action="store_true", help="stay at the title screen")

    sub.add_parser("status").set_defaults(fn=cmd_status)
    sp = sub.add_parser("stop"); sp.add_argument("--timeout", type=int, default=60); sp.set_defaults(fn=cmd_stop)
    sp = sub.add_parser("install", help="安装 JAR，或按差量安装一套源仙客户端分包；不启动游戏")
    sp.add_argument("jars", nargs="+", help="JAR 文件，或 build/bundle 目录、客户端 ZIP")
    sp.add_argument("--dry-run", action="store_true", help="仅比对分包，不安装")
    sp.set_defaults(fn=cmd_install)
    sp = sub.add_parser("install-overrides", help="单独推送源仙玩法、外观覆盖文件或 FTB 任务书")
    sp.add_argument("source", type=Path, help="覆盖目录、保留相对路径的 ZIP 或覆盖区内的单个文件")
    sp.add_argument("--dry-run", action="store_true", help="只检查变化与冲突")
    sp.add_argument("--replace", action="store_true", help="备份后替换指定范围内同名但内容不同的文件")
    sp.set_defaults(fn=cmd_overrides)
    sp = sub.add_parser("remove"); sp.add_argument("name"); sp.set_defaults(fn=cmd_remove)
    sp = sub.add_parser("launch"); world_opts(sp); sp.set_defaults(fn=cmd_launch)
    sp = sub.add_parser("wait"); sp.add_argument("--world"); sp.add_argument("--timeout", type=float, default=300)
    sp.set_defaults(fn=cmd_wait)
    sp = sub.add_parser("deploy", help="停止游戏、安装 JAR 或客户端分包，然后启动游戏")
    sp.add_argument("jars", nargs="+"); world_opts(sp)
    sp.add_argument("--stop-timeout", type=int, default=60)
    sp.add_argument("--timeout", type=float, default=300, help="seconds to wait for the world")
    sp.add_argument("--no-wait", action="store_true"); sp.set_defaults(fn=cmd_deploy)
    sp = sub.add_parser("logs"); sp.add_argument("name", nargs="?", default="latest.log")
    sp.add_argument("--lines", type=int, default=100); sp.set_defaults(fn=cmd_logs)
    sp = sub.add_parser("crash"); sp.add_argument("name", nargs="?"); sp.set_defaults(fn=cmd_crash)
    sp = sub.add_parser("shot"); sp.add_argument("out"); sp.add_argument("--max-width", type=int, default=1600)
    sp.set_defaults(fn=cmd_shot)
    sp = sub.add_parser("worlds", help="list saves (bridge-owned or not, snapshots)"); sp.add_argument("--json", action="store_true")
    sp.set_defaults(fn=cmd_worlds)

    def create_opts(sp):
        sp.add_argument("--name", help="level name (default: the folder)")
        sp.add_argument("--preset", choices=("flat", "default", "void"), default="flat")
        sp.add_argument("--game-mode", choices=("creative", "survival", "adventure", "spectator"), default="creative")
        sp.add_argument("--difficulty", choices=("peaceful", "easy", "normal", "hard"))
        sp.add_argument("--no-cheats", action="store_true")
        sp.add_argument("--seed")
        sp.add_argument("--hardcore", action="store_true")
        g = sp.add_mutually_exclusive_group()
        g.add_argument("--structures", dest="structures", action="store_const", const=True)
        g.add_argument("--no-structures", dest="structures", action="store_const", const=False)
        sp.add_argument("--rule", action="append", metavar="NAME=VALUE", help="game rule, e.g. doDaylightCycle=false (repeatable)")
        sp.add_argument("--time", type=int, help="day time in ticks after creation (6000 = noon)")

    def reopen_opts(sp):
        g = sp.add_mutually_exclusive_group()
        g.add_argument("--reopen", dest="reopen", action="store_const", const=True, help="open the world afterwards")
        g.add_argument("--no-reopen", dest="reopen", action="store_const", const=False, help="stay closed afterwards")

    wp = sub.add_parser("world", help="test worlds: create, open, save, snapshot, restore, reset, delete")
    wp.add_argument("--timeout", type=float, default=600, help="seconds to wait for the operation")
    wsub = wp.add_subparsers(dest="action", required=True)
    wsub.add_parser("status")
    sp = wsub.add_parser("snapshots"); sp.add_argument("folder", nargs="?")
    sp = wsub.add_parser("create"); sp.add_argument("folder"); create_opts(sp)
    sp.add_argument("--no-open", action="store_true", help="go back to the world open before (or the title screen)")
    sp = wsub.add_parser("open"); sp.add_argument("folder")
    wsub.add_parser("leave")
    wsub.add_parser("save")
    sp = wsub.add_parser("snapshot"); sp.add_argument("folder"); sp.add_argument("name"); sp.add_argument("--overwrite", action="store_true")
    reopen_opts(sp)
    sp = wsub.add_parser("restore"); sp.add_argument("folder"); sp.add_argument("name"); reopen_opts(sp)
    sp = wsub.add_parser("reset"); sp.add_argument("folder"); reopen_opts(sp)
    sp = wsub.add_parser("delete"); sp.add_argument("folder")
    sp = wsub.add_parser("snapshot-delete"); sp.add_argument("folder"); sp.add_argument("name")
    sp = wsub.add_parser("ensure", help="start the game if needed, create the world if missing, open it"); sp.add_argument("folder")
    create_opts(sp)
    wp.set_defaults(fn=cmd_world)

    a = p.parse_args()
    load_env(a.env)
    a.fn(a)


if __name__ == "__main__":
    main()
