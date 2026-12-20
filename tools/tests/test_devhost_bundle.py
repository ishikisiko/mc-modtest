"""真实 JDK 21 DevHost + 控制端，在临时实例里验证增量安装。"""

import hashlib
import io
import json
import os
from pathlib import Path
import sys
import threading
import time
import unittest
from unittest.mock import patch
import urllib.parse
import zipfile

from tools.tests.test_devhost_proxy_fallback import CTL, LocalDevHost


def archive(entries):
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", zipfile.ZIP_STORED) as z:
        for name, data in entries.items():
            z.writestr(zipfile.ZipInfo(name), data)
    return buf.getvalue()


def encoded(data):
    return (json.dumps(data, sort_keys=True, separators=(",", ":")) + "\n").encode()


def sha(data):
    return hashlib.sha256(data).hexdigest()


def descriptor(data):
    return {"bytes": len(data), "sha256": sha(data)}


def core(version, split=True):
    entries = {"META-INF/neoforge.mods.toml": f'[[mods]]\nmodId="yuanxian"\nversion="{version}"\n'.encode()}
    if split:
        entries["META-INF/yuanxian-split.json"] = encoded({"schema": 1})
    return archive(entries)


def bundle(version="0.210.0", rules=b"first"):
    parts, files = {}, {}
    for name in CTL.PARTS:
        side = "both" if name in ("core", "world", "rules") else "client"
        if name == "core":
            path = f"mods/yuanxian-{version}.jar"
            data = core(version)
        else:
            path = CTL.CONTENT + name + ".zip"
            data = archive({"test.json": rules if name == "rules" else name.encode()})
        files[path] = data
        parts[name] = {**descriptor(data), "side": side}
    files[CTL.MANIFEST] = encoded({"mod": "yuanxian", "schema": 1, "version": version, "parts": parts})
    return files


def put(root, name, data):
    path = root / name
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(data)
    return path


RULES = CTL.CONTENT + "rules.zip"
CORE = "mods/yuanxian-0.210.0.jar"
TUNING = CTL.YX + "tuning/data/yuanxian/alchemy/rules.json"
ART = CTL.YX + "appearance/assets/yuanxian/lang/zh_cn.json"


class DevHostBundleTest(LocalDevHost):
    def setUp(self):
        super().setUp()
        self.env = {"DEVHOST_URL": self.base, "DEVHOST_TOKEN": "fixture-token", "DEVHOST_PULL_URL": "",
                    "DEVHOST_PULL_DIR": "", "DEVHOST_PULL_PROXY": "", "NO_PROXY": "127.0.0.1"}
        env = patch.dict(os.environ, self.env)
        env.start()
        self.addCleanup(env.stop)
        self.client = self.folder / "client.zip"
        self.client.write_bytes(archive(bundle()))

    def assert_files(self, files, root=None):
        for name, data in files.items():
            self.assertEqual(((root or self.game) / name).read_bytes(), data, name)

    def upload(self, kind, plan, entries, **params):
        data = archive(entries)
        return CTL.host("POST", "/yuanxian/install",
                        params={"kind": kind, "base": plan["base"], "sha256": sha(data), **params}, body=data)

    def test_client_zip_then_incremental_directory_and_same_size_repair(self):
        kept = {ART: b"my art", TUNING: b"my tuning", "saves/own/level.dat": b"own", "mods/other.jar": self.jar}
        old = {CORE: core("0.210.0", False), "mods/renamed.jar": core("0.200.0", False)}
        for name, data in (kept | old).items():
            put(self.game, name, data)
        preview = CTL.sync_update(self.client, "bundle", dry_run=True)
        self.assertEqual(set(preview["changed"]), set(bundle()))
        self.assert_files(kept | old)
        result = CTL.install(self.client)
        self.assert_files(old, Path(result["backup"]))
        self.assertFalse((self.game / "mods/renamed.jar").exists())
        self.assert_files(kept | bundle())
        existing = self.game / CORE
        timestamp = existing.stat().st_mtime_ns
        source = self.folder / "build/bundle"
        updated = bundle(rules=b"second")
        for name, data in updated.items():
            put(source, name, data)
        receipt = CTL.install(source)
        self.assertEqual(set(receipt["changed"]), {RULES, CTL.MANIFEST})
        self.assertLess(receipt["bytes"], result["bytes"])
        self.assert_files({k: bundle()[k] for k in receipt["changed"]}, Path(receipt["backup"]))
        self.assertEqual(existing.stat().st_mtime_ns, timestamp)
        self.assertEqual(CTL.install(source)["bytes"], 0)
        broken = self.game / RULES
        broken.write_bytes(b"x" * broken.stat().st_size)
        self.assertEqual(CTL.install(source)["changed"], [RULES])
        (self.game / (CTL.CONTENT + "world.zip")).unlink()
        self.assertEqual(CTL.install(source)["changed"], [CTL.CONTENT + "world.zip"])
        self.assert_files(kept | updated)

    def test_new_version_retires_old_core_and_full_jar_still_installs(self):
        CTL.install(self.client)
        newer = bundle("0.210.1-fix1")
        self.client.write_bytes(archive(newer))
        receipt = CTL.install(self.client)
        self.assertEqual(receipt["obsolete"], [CORE])
        self.assertFalse((self.game / CORE).exists())
        self.assert_files(newer)
        full = put(self.folder, CORE, core("0.210.0", False))
        result = CTL.install(full)
        self.assertEqual(result["replaced"], ["yuanxian-0.210.1-fix1.jar"])
        self.assertEqual((self.game / CORE).read_bytes(), full.read_bytes())

    def test_reject_lone_core_server_zip_and_bad_manifest_before_mod_changes(self):
        parts = bundle()
        with self.assertRaisesRegex(SystemExit, "精简核心"):
            CTL.install(put(self.folder, CORE, parts[CORE]))
        reply = CTL.host("POST", "/mods/install", params={"name": Path(CORE).name, "sha256": sha(parts[CORE])},
                         body=parts[CORE])
        self.assertEqual(reply["httpStatus"], 400)
        server = {k: v for k, v in parts.items() if k in (CORE, RULES, CTL.MANIFEST, CTL.CONTENT + "world.zip")}
        self.client.write_bytes(archive(server))
        with self.assertRaisesRegex(SystemExit, "专服"):
            CTL.install(self.client)
        self.client.write_bytes(archive({**parts, RULES: b"damage"}))
        with self.assertRaisesRegex(SystemExit, "bundle.json"):
            CTL.install(self.client)
        for broken in (b'{}', parts[CTL.MANIFEST] + b"trailing", parts[CTL.MANIFEST].replace(
                b'"schema":1', b'"schema":1,"schema":1')):
            response = CTL.host("POST", "/yuanxian/plan", params={"kind": "bundle"}, body=broken)
            self.assertEqual(response["httpStatus"], 400)
        self.assertEqual(list((self.game / "mods").iterdir()), [])

    def test_individual_and_zipped_overrides_require_explicit_replace(self):
        src = put(self.folder / "edits", TUNING, b"one")
        CTL.sync_update(src, "overrides")
        extra = CTL.YX + "tuning/data/yuanxian/other.json"
        put(self.game, extra, b"keep")
        sample = put(self.folder, "example.zip", archive({TUNING: b"two", ART: b"text"}))
        plan = CTL.sync_update(sample, "overrides", dry_run=True)
        self.assertEqual(plan["conflicts"], [TUNING])
        with self.assertRaisesRegex(SystemExit, "--replace"):
            CTL.sync_update(sample, "overrides")
        self.assertFalse((self.game / ART).exists())
        receipt = CTL.sync_update(sample, "overrides", replace=True)
        self.assert_files({TUNING: b"one"}, Path(receipt["backup"]))
        self.assert_files({TUNING: b"two", ART: b"text", extra: b"keep"})
        src.write_bytes(b"two")
        self.assertEqual(CTL.sync_update(self.folder / "edits", "overrides")["bytes"], 0)

    def test_stale_plan_and_malformed_delta_leave_previous_install_intact(self):
        first = bundle()
        CTL.install(self.client)
        second = bundle(rules=b"new")
        plan = CTL.host("POST", "/yuanxian/plan", params={"kind": "bundle"}, body=second[CTL.MANIFEST])["result"]
        sent = {k: second[k] for k in (CTL.MANIFEST, RULES)}
        for contents in [{CTL.MANIFEST: sent[CTL.MANIFEST]}, {**sent, RULES: b"x" * len(sent[RULES])},
                         {**sent, "../../x": b"unexpected"}, {**sent, ART: b"wrong category"}]:
            reply = self.upload("bundle", plan, contents)
            self.assertEqual(reply["httpStatus"], 400, reply)
            self.assert_files(first)
        put(self.game, RULES, b"local change")
        reply = self.upload("bundle", plan, sent)
        self.assertEqual(reply["httpStatus"], 409)
        self.assert_files({**first, RULES: b"local change"})
        self.assertFalse(list(self.game.glob(".devhost-yx-*")))

    def test_agent_checks_core_marker_version_and_existing_mod_identity(self):
        for invalid in (core("0.210.0", False), core("0.209.0"), self.jar):
            source = bundle()
            manifest = json.loads(source[CTL.MANIFEST])
            manifest["parts"]["core"].update(descriptor(invalid))
            source[CTL.MANIFEST] = encoded(manifest)
            source[CORE] = invalid
            plan = CTL.host("POST", "/yuanxian/plan", params={"kind": "bundle"}, body=source[CTL.MANIFEST])["result"]
            self.assertEqual(self.upload("bundle", plan, source)["httpStatus"], 400)
            self.assertFalse((self.game / CORE).exists())
        put(self.game, CORE, self.jar)
        with self.assertRaisesRegex(SystemExit, "其他模组"):
            CTL.install(self.client)
        self.assert_files({CORE: self.jar})

    def test_agent_checks_digest_and_limits_both_wire_and_expanded_data(self):
        self.set_limit(1)
        payload = b"a" * (1024 * 1024 + 1)
        raw = encoded({ART: descriptor(payload)})
        plan = CTL.host("POST", "/yuanxian/plan", params={"kind": "overrides"}, body=raw)["result"]
        entries = {"overrides.json": raw, ART: payload}
        self.assertEqual(self.upload("overrides", plan, entries)["httpStatus"], 413)
        buf = io.BytesIO()
        with zipfile.ZipFile(buf, "w", compression=zipfile.ZIP_DEFLATED) as z:
            for name, data in entries.items():
                z.writestr(name, data)
        for digest, status in [("0" * 64, 400), (sha(buf.getvalue()), 413)]:
            params = {"kind": "overrides", "sha256": digest, "base": plan["base"]}
            reply = CTL.host("POST", "/yuanxian/install", params=params, body=buf.getvalue())
            self.assertEqual(reply["httpStatus"], status)
        self.assertFalse((self.game / ART).exists())
        self.assertFalse(list(self.game.glob(".devhost-yx-*")))

    def test_agent_rejects_unsafe_paths_and_directory_links(self):
        for path in ["mods/malicious.jar", "saves/example/level.dat", CTL.MANIFEST, CTL.YX + "tuning/data/../x",
                     ART + "/../../x", ART + "/CON.txt", ART + ":stream", ART + "\\bad", ART + "//bad"]:
            reply = CTL.host("POST", "/yuanxian/plan", params={"kind": "overrides"}, body=encoded({path: descriptor(b"x")}))
            self.assertEqual(reply["httpStatus"], 400, path)
        if sys.platform != "win32":
            root = self.folder / "external"
            root.mkdir()
            (self.game / "config").symlink_to(root, target_is_directory=True)
            with self.assertRaisesRegex(SystemExit, "路径"):
                CTL.install(self.client)
            self.assertEqual(list(root.iterdir()), [])

    def test_unauthorized_running_and_old_agents_never_receive_a_core(self):
        with patch.dict(os.environ, {"DEVHOST_TOKEN": "wrong"}):
            with self.assertRaisesRegex(SystemExit, "bearer"):
                CTL.install(self.client)
        with patch.object(CTL, "host", return_value={"ok": False, "httpStatus": 404}) as call:
            with self.assertRaisesRegex(SystemExit, "DevHost.java"):
                CTL.install(self.client)
            call.assert_called_once()
        put(self.game, "config/devbridge.json", encoded({"bind": "127.0.0.1",
            "port": self.primary.server.server_port, "token": "local-fixture"}))
        with self.assertRaisesRegex(SystemExit, "游戏正在运行"):
            CTL.install(self.client)
        self.assertEqual(list((self.game / "mods").iterdir()), [])

    @unittest.skipIf(sys.platform == "win32" or getattr(os, "geteuid", lambda: 0)() == 0, "需要普通用户的目录写权限检查")
    def test_publish_failure_after_first_replacement_rolls_back(self):
        before = {ART: b"old", TUNING: b"previous"}
        for name, data in before.items():
            put(self.game, name, data)
        sample = put(self.folder, "example.zip", archive({ART: b"new", TUNING: b"second"}))
        locked = (self.game / TUNING).parent
        locked.chmod(0o555)
        try:
            with self.assertRaisesRegex(SystemExit, "AccessDenied"):
                CTL.sync_update(sample, "overrides", replace=True)
        finally:
            locked.chmod(0o755)
        self.assert_files(before)
        self.assertFalse((self.game / "devhost-backup/.yuanxian-pending").exists())
        self.assertIn("已回滚", (self.folder / "devhost.log").read_text())
        CTL.sync_update(sample, "overrides", replace=True)
        self.assert_files({ART: b"new", TUNING: b"second"})

    def test_restart_recovers_replaced_deleted_and_new_files(self):
        self.stop_process()
        backup = "20261220-012345-12345"
        old_jar = "mods/older.jar"
        root = self.game / "devhost-backup"
        put(root / backup, RULES, b"original")
        put(root / backup, old_jar, b"jar")
        put(self.game, RULES, b"changed")
        put(self.game, ART, b"added")
        journal = [backup, f"{sha(b'original')}\t{sha(b'changed')}\t{RULES}",
                   f"{sha(b'jar')}\t-\t{old_jar}", f"-\t{sha(b'added')}\t{ART}"]
        put(root, ".yuanxian-pending", "\n".join(journal).encode())
        self.start_host()
        self.assert_files({RULES: b"original", old_jar: b"jar"})
        self.assertFalse((self.game / ART).exists())
        self.assertFalse((root / ".yuanxian-pending").exists())

    def test_download_then_direct_upload_fallback_and_cleanup(self):
        folder = self.folder / "published"
        env = {"DEVHOST_PULL_URL": "http://127.0.0.1:" + str(self.backup.server.server_port),
               "DEVHOST_PULL_DIR": str(folder)}
        original = CTL.host

        def pull(method, path, **kwargs):
            params = kwargs.get("params", {})
            if "url" in params:
                file = folder / urllib.parse.urlsplit(params["url"]).path.lstrip("/")
                self.primary.body = file.read_bytes()
            return original(method, path, **kwargs)

        with patch.dict(os.environ, env), patch.object(CTL, "host", side_effect=pull):
            first = CTL.install(self.client)
            self.assertEqual(first["via"], "proxy " + self.primary.address)
            self.assertEqual(list(folder.iterdir()), [])
            self.primary.status = self.backup.status = 502
            self.client.write_bytes(archive(bundle(rules=b"changed")))
            second = CTL.install(self.client)
            self.assertEqual(second["via"], "upload")
            self.assertEqual(list(folder.iterdir()), [])
        self.assert_files(bundle(rules=b"changed"))

    def test_concurrent_installs_cannot_interleave(self):
        files = bundle()
        plan = CTL.host("POST", "/yuanxian/plan", params={"kind": "bundle"}, body=files[CTL.MANIFEST])["result"]
        self.primary.body = archive(files)
        self.primary.delay = 8
        result = []
        task = threading.Thread(target=lambda: result.append(
            self.upload("bundle", plan, files, url="http://download.invalid/delta.zip")))
        task.start()
        try:
            deadline = time.monotonic() + 4
            while not self.primary.requests and time.monotonic() < deadline:
                time.sleep(0.02)
            self.assertTrue(self.primary.requests)
            reply = self.upload("bundle", plan, files)
            self.assertEqual(reply["httpStatus"], 409)
            self.assertFalse((self.game / CORE).exists())
        finally:
            self.primary.release.set()
            task.join(10)
        self.assertTrue(result[0]["ok"], result)
        self.assert_files(files)
