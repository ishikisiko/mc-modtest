# DevBridge

A development-only NeoForge mod that opens a small, token-protected HTTP API into a
running Minecraft instance, plus an MCP server that lets an AI agent on **another
machine** use it.

It is deliberately **independent of any particular mod**: it only speaks Minecraft /
NeoForge concepts (logs, commands, registries, block states, NBT, entities, reflection,
screenshots). Anything specific to the mod you are developing should be exposed by that
mod as a normal `/command` and driven through DevBridge's command endpoint.

```
┌──────────────────────┐   MCP (stdio)   ┌──────────────────────┐   HTTP+token over Tailscale   ┌─────────────────────┐
│ AI agent (Linux box) │ ◄─────────────► │ mcp-server/server.py │ ◄───────────────────────────► │ Minecraft + DevBridge│
└──────────────────────┘                 └──────────────────────┘        100.x.y.z:8787         │   (Windows PC)       │
                                                                                                 └─────────────────────┘
```

Targets **Minecraft 1.21.1 / NeoForge 21.1.233** (any 21.1.x should work).

---

## 1. Build the mod (once)

```bash
cd devbridge
./gradlew build          # first run downloads NeoForge + decompiles; takes a while
# -> build/libs/devbridge-0.6.1.jar  (build also runs selfCheck: names, marker, file moves)
```

(If you don't have the wrapper jar yet: `gradle wrapper` with any Gradle ≥ 8.8 installed, then use `./gradlew`.)

## 2. Load it in *your* mod's dev environment

Nothing in your mod project references DevBridge. Just make the jar available at runtime:

**Option A – drop the jar in the run folder.** Your mod's `runs/client/mods/` (or `run/mods/`,
whatever `gameDirectory` is). NeoForge loads mods from that folder like a normal launcher would.

**Option B – add it as a `localRuntime` dependency** in your mod's `build.gradle`, so it's
present in every run config but never leaks into your published artifact:

```groovy
dependencies {
    localRuntime files("libs/devbridge-0.6.1.jar")
}
```

(The MDK already defines the `localRuntime` configuration.)

Then `./gradlew runClient` as usual. On first start DevBridge writes
`config/devbridge.json` with a random token:

```json
{
  "bind": "127.0.0.1",
  "port": 8787,
  "allowReflect": true,
  "timeoutMillis": 15000,
  "logBufferSize": 5000,
  "token": "…48 hex chars…"
}
```

Every setting can also be overridden with `-Ddevbridge.<key>=…` or `DEVBRIDGE_<KEY>=…`,
which is handy inside a run config:

```groovy
runs {
    client {
        client()
        systemProperty 'devbridge.bind', '100.101.102.103'   // your Tailscale IP
        systemProperty 'devbridge.token', 'dev-token-change-me'
    }
}
```

## 3. Reach it from the other machine (Tailscale)

1. Install Tailscale on the Windows PC and on the Linux server, log both into the same tailnet.
2. Note the Windows machine's Tailscale IP (`tailscale ip -4` → `100.x.y.z`) or its MagicDNS name.
3. Set `"bind": "100.x.y.z"` in `config/devbridge.json` (binding only to the Tailscale
   address means nothing on your LAN or the internet can even see the port).
4. Windows Defender Firewall → new inbound rule → TCP 8787, scope: remote address `100.64.0.0/10`.
5. From the Linux box: `curl http://100.x.y.z:8787/ping` should answer.

Optionally lock it down further with a Tailscale ACL so only the server can hit port 8787.

## 4. Run the MCP server next to your agent

```bash
cd mcp-server
pip install -r requirements.txt          # or: uv sync
export DEVBRIDGE_URL=http://100.x.y.z:8787
export DEVBRIDGE_TOKEN=<token from devbridge.json>
python server.py                          # stdio transport
```

Claude Code / Claude Desktop config:

```json
{
  "mcpServers": {
    "devbridge": {
      "command": "python",
      "args": ["/path/to/devbridge/mcp-server/server.py"],
      "env": {
        "DEVBRIDGE_URL": "http://100.x.y.z:8787",
        "DEVBRIDGE_TOKEN": "…"
      }
    }
  }
}
```

The agent then gets 58 tools (`mc_log`, `mc_command`, `mc_block`, `mc_registry`,
`mc_screenshot`, `mc_reflect_invoke`, …). Run `mc_routes` for the raw route list.

---

## 5. Optional: DevHost (restart the game without the user)

DevBridge dies with the game, so it cannot swap jars or start Minecraft. `devhost/DevHost.java`
runs next to the launcher, in the user's desktop session, and offers fixed verbs over the same
kind of token-protected HTTP API (default port 8790, bound to the Tailscale address):
`/status`, `/stop` (asks DevBridge to save and quit, kills after a timeout), `/mods/install`
(upload with sha256; jars with the same modId move to `devhost-backup/`), `/mods/install-url`
(the same, downloaded by DevHost), `/mods/remove`,
`/launch` (runs the launcher's exported launch script), `/log`, `/crash`,
`/yuanxian/plan` and `/yuanxian/install`. No arbitrary commands.

```bat
rem Windows, once: put DevHost.java, devhost.properties and start-devhost.bat in one folder,
rem export the instance's launch script from the launcher, then
start-devhost.bat            rem shortcut in shell:startup to start it at logon
```

From the agent's machine (`devhost/devhostctl.py`, standard library only, settings in
`~/.config/devbridge/devhost.env`):

```bash
devhostctl.py deploy build/libs/mymod-1.0.jar   # stop -> install -> launch -> wait in world
devhostctl.py status | stop | launch --world W | logs | crash | shot out.png
devhostctl.py world ensure t1                   # game started if needed, t1 created if missing, opened
devhostctl.py worlds                            # saves, bridge-owned or not, snapshots
devhostctl.py world create|open|leave|save|snapshot|restore|reset|delete|snapshots|snapshot-delete ...
```

The `world` commands wait until the operation has finished and exit 1 with its error if it
failed (`--timeout`, default 600 s, goes before the action: `world --timeout 120 save`). `ensure`
needs DevHost only when the game is not running: it launches into the world if it exists, else to
the title screen, then creates it (`--preset`, `--game-mode`, `--rule NAME=VALUE`, `--time`, ... as
for `create`). World operations run through DevBridge.

### 推送源仙客户端分包

升级到 DevHost 0.3.1 时，先停止电脑上的 DevHost，只替换原目录中的 [DevHost.java](devhost/DevHost.java)，再用原来的启动脚本启动。仍使用 JDK 21 的单文件模式，保留个人的 `devhost.properties` 和 Java 路径。控制端换成配套的 [devhostctl.py](devhost/devhostctl.py)，运行 `status` 确认 `devhostVersion` 为 `0.3.1`。

退出游戏后，在控制端仓库根目录运行一条命令：

```sh
python3 -m tools.yxbuild.push
```

脚本默认使用 HEAD 已提交的内容，优先复用与构建输入和 PAL 匹配的本地分包。没有可用分包时，脚本会查找对应的 Colab 作业，必要时构建 `yxBundle`。可以用 `-s 会话名` 或 `YUANXIAN_COLAB_SESSION` 指定会话。安装前自动比对差异，安装后复核设备文件，结果保存在 `reports/yx-push/verified.json`。游戏保持关闭。

已有分包目录或客户端 ZIP 时，将路径作为命令参数，例如 `python3 -m tools.yxbuild.push build/bundle`。只准备分包用 `--build-only`，只比对电脑上的差异用 `--dry-run`。传输中断后重复原命令即可。`devhostctl.py deploy` 还会启停游戏，不用于日常推送。

分包目录使用 `yxBundle` 的输出，客户端 ZIP 使用 `yxDist` 的输出。电脑端按清单核对核心 JAR、六份 ZIP 和 `bundle.json` 的实际 SHA-256。首次安装会补齐缺件，之后只传变化的文件和配套清单。重复安装同一套文件只传比对信息。

预览中的 `changed` 列出要写入的路径，`obsolete` 列出要备份移走的旧源仙 JAR。`changedBytes` 是待写入文件的总字节数。正式安装回执的 `bytes` 是增量 ZIP 的传输字节数，`sha256` 是电脑端实际回读的结果。

分包更新不会修改 `tuning/`、`appearance/` 或存档。使用 `install-overrides` 单独推送[魔改文件](../docs/features/yuanxian-content-packs.md)。可传入保留 `config/yuanxian/` 层级的目录、ZIP，或目录内的单个文件。默认遇到同名且不同内容的文件时整次停止。检查 `conflicts` 后，明确要替换时加 `--replace`。未指定的文件不会删除。

```sh
python3 devbridge/devhost/devhostctl.py install-overrides build/overrides --dry-run
python3 devbridge/devhost/devhostctl.py install-overrides build/overrides/config/yuanxian/tuning/data/yuanxian/alchemy/rules.json --replace
```

FTB 任务书也走这条命令，需要 DevHost 0.3.1。只接受 `config/ftbquests/quests/` 下的 `.snbt` 文件。电脑上的任务书在游戏里改过时会列为冲突，加 `--replace` 后先备份再替换：

```sh
python3 devbridge/devhost/devhostctl.py install-overrides modpack --dry-run
python3 devbridge/devhost/devhostctl.py install-overrides modpack --replace
```

两个新接口都要求 Bearer Token。`POST /yuanxian/plan` 核对实际文件，`POST /yuanxian/install` 在同一把操作锁内复查比对结果，接收直传或 URL 下载的 ZIP。增量包和展开内容都受 `maxPullMiB` 限制。DevHost 核对增量和各文件摘要后，先将旧文件按相对路径移入实例的 `devhost-backup/<编号>/`，最后发布配套清单。写入失败自动回滚，替换中途退出时会在下次启动时先恢复。遇到断线可重新运行 `--dry-run` 核实。

独立完整版仍用 `install 完整版.jar`。精简核心不能单独安装；请勿将专服 ZIP 作为客户端安装包。控制端发现旧 DevHost 不支持分包时会停止，不会退回到只推送核心。

### 下载上限与代理

电脑接收上传较慢时，`/mods/install-url` 可让电脑自行下载并核对 SHA-256。
参数为 `url`、`name`、`sha256`、可选 `proxy` 和总超时 `timeoutSec`（默认 300 秒）；
仅允许 HTTP(S)，不跟随重定向。主动下载的默认上限为 256 MiB，在电脑上的
`devhost.properties` 添加 `maxPullMiB=256` 可明确设置；允许范围为 1–1024 MiB。
修改后重启 DevHost，`status` 返回的 `maxPullMiB` 表示已经生效的值。
响应声明的长度和实际接收的流式数据均受该上限约束，超限立即取消下载；SHA-256 校验继续执行。
旧 DevHost 的 64 MiB 上限写在代码中，需要先替换新版 `DevHost.java`，只改配置文件不会生效。

`start-devhost.bat` 中的 `DOWNLOAD_PROXIES` 配置下载代理顺序，默认
`127.0.0.1:7897,127.0.0.1:7890`，通过 `-Ddevhost.downloadProxies=...` 传给 Java。
连接/传输失败、超时或 HTTP 502/503/504 时尝试下一个代理；多个尝试共享总超时，
首选尝试会为备用代理保留时间。HTTP 404/407、文件过大、SHA-256 不匹配等不触发代理切换。
代理链仅用于下载模组，不改变 Minecraft 或 DevBridge 的网络设置。

- 省略 `proxy`：使用启动配置中的顺序；未配置代理链时直连。
- 指定 `proxy=host:port`：若地址在配置链中，从该地址继续依次尝试；其他地址单独使用。
- 显式传 `proxy=`：强制直连，不使用 Java 默认代理选择器。
- `devhost.log` 保留各次失败和切换原因；成功响应的 `via` 表示最终使用的代理。

配置 `DEVHOST_PULL_DIR` 和 `DEVHOST_PULL_URL` 后，`install`、`deploy`、`install-overrides` 都会让电脑先尝试下载。
先用 `DEVHOST_PULL_PROXY` 或 DevHost 默认代理链。下载失败后尝试直连，仍失败则回到上传。
分包校验失败、文件有冲突或游戏正在运行时会停止安装。临时文件使用随机目录并在结束后清理。
只有需要调整代理顺序时才修改 `start-devhost.bat` 并重启 DevHost。

`/launch` reopens the world that was open at the last `/stop` (or `world=`): it writes the folder
name to `config/devbridge-open-world.txt`, which DevBridge reads at startup and opens once the
title screen is up, so the launch script stays untouched. DevHost finds the game by the game
directory in its command line, the pid DevBridge reports on `/ping`, or java children of the
launch script. It is remote code execution by design too (it installs jars): keep the token
secret and the bind on Tailscale.

---

## HTTP API

All routes return `{"ok": true, "result": …}` or `{"ok": false, "error": "…", "trace": "…"}`.
Auth: `Authorization: Bearer <token>` (or `X-DevBridge-Token`). `/ping` needs no auth.
GET routes take query parameters; POST routes take a JSON object body. Either method works
for any route.

| Route | What it does |
|---|---|
| `GET /ping` | liveness |
| `GET /routes` | list all routes with descriptions |
| `GET /info` | versions, dist, server status, players, dimensions, tick time |
| `GET /mods` | loaded mods |
| `GET /registries` · `GET /registry?id=&namespace=&contains=` · `GET /registry/entry?id=&key=` | registry inspection |
| `GET /log?level=&logger=&contains=&since=&limit=` | in-memory ring buffer of **all** log output, with sequence numbers for polling |
| `POST /log/clear` · `GET /log/file?name=&lines=` | clear buffer / tail a file in `logs/` |
| `GET /crashes` · `GET /crashes/read?name=` | crash reports |
| `POST /command {command, as, dimension, x,y,z}` | run any command at op level 4, output captured, not broadcast |
| `GET /command/tree` · `GET /command/usage?name=` | discover commands |
| `GET /world/block?x=&y=&z=` | block state + block entity NBT |
| `GET /world/area?x1..z2&positions=` | block-state histogram of a box |
| `POST /world/block {x,y,z,state}` | set a block (command syntax incl. NBT) |
| `GET /world/entities` · `GET /world/entity?uuid=` | entities, optional NBT |
| `GET /player?name=` · `GET /players` | server-side player state incl. inventory |
| `GET /world/chunk` · `GET /world/biome` | chunk load status, biome |
| `GET /reflect/describe?class=` | fields/methods of any class |
| `POST /reflect/field {class, field, target}` | read a field |
| `POST /reflect/invoke {class, method, args, target}` | call a method |
| `GET /reflect/targets` | valid `target` strings |
| `GET /client/state` | fps, screen, local player, crosshair target *(client only)* |
| `GET /client/screenshot?maxWidth=` | PNG as base64 *(client only)* |
| `GET /client/screen` · `POST /client/screen/close` | inspect / close GUI *(client only)* |
| `POST /client/chat {text}` · `POST /client/look {yaw,pitch}` | act as the local player *(client only)* |
| `GET /client/keys` · `POST /client/key {names, action, ticks}` · `POST /client/key/release` | press, hold or release key mappings by name (move, jump, sprint, attack, use, hotbar, F5, ...) *(client only)* |
| `POST /client/hotbar {slot}` · `POST /client/perspective {mode}` · `POST /client/hud {hidden}` | hotbar slot, first/back/front camera, F1 *(client only)* |
| `POST /client/option {name, value, save}` | read or set an option such as `fov`, `renderDistance`, `gamma` *(client only)* |
| `POST /client/screen/click {widget \| x,y, button}` · `POST /client/screen/type {text, key}` | click and type in the open GUI *(client only)* |
| `GET /client/window` · `POST /client/window {width, height, x, y}` · `POST /client/mouse {grab}` | window size/position; watch mode (free mouse) or play *(client only)* |
| `GET /client/world` | open world (saves folder, name) and world operations: `busy`, `current`, `lastOperation`, `lastError` *(client only)* |
| `GET /client/worlds` | saves list: folder, name, gameMode, cheats, difficulty, open, `bridgeOwned`, snapshots *(client only)* |
| `GET /client/world/operation?id=` | one world operation: `running` (with phase) / `done` / `failed` (with error), result *(client only)* |
| `POST /client/world/leave` · `POST /client/world/open {folder}` | save and quit to title; open a save in watch mode (leaving the current one) *(client only, operation)* |
| `POST /client/world/create {folder, name, preset, gameMode, difficulty, cheats, seed, hardcore, structures, gameRules, time, open}` | new bridge-owned test world, opened in watch mode *(client only, operation)* |
| `POST /client/world/save` | save the open world now without leaving it *(client only, operation)* |
| `POST /client/world/snapshot {folder, name, overwrite, reopen}` · `GET /client/world/snapshots?folder=` | copy any save to `devbridge-snapshots/<folder>/<name>`; list *(client only, operation)* |
| `POST /client/world/restore {folder, name, reopen}` · `POST /client/world/reset {folder, reopen}` | bridge-owned only: put a snapshot back / recreate from the stored settings *(client only, operation)* |
| `POST /client/world/delete {folder}` · `POST /client/world/snapshot/delete {folder, name}` | bridge-owned, not open: move to `devbridge-trash/`; a snapshot to the trash *(client only)* |
| `POST /client/quit` | save and close the game *(client only)* |

Everything that touches game state runs on the server (or client) thread via
`submit()`; HTTP threads never touch the world directly.

## Test worlds

The agent makes and reuses its own disposable worlds instead of playing in the owner's.

- **Operations.** Open, leave, create, save, snapshot, restore, reset and delete run one at a time
  and outlast an HTTP call: the route returns `{"operation": {"id", "name", "folder"}}` at once
  (another operation while one runs gets 409). Wait with `GET /client/world/operation?id=` until
  `state` is `done` or `failed`; `GET /client/world` shows `busy`, `current.phase`,
  `lastOperation` and `lastError`. A world that fails to load (back at the title screen, or stuck
  on a prompt screen for 2 minutes) fails the operation with the last logged warnings.
- **Create.** `folder` is required and must not exist. Defaults: `preset` flat (`default` = normal
  terrain, `void` = vanilla's void superflat), creative, normal, cheats on, random seed,
  structures only with the `default` preset; `hardcore` means survival on hard. `gameRules` uses
  `/gamerule` names (`{"doDaylightCycle": false}`) and is checked first; `time` sets the day time
  once loaded. `open=false` goes back to the world that was open before (the game can only create
  a world by loading it). The folder gets `devbridge-world.json`: who created it and the settings,
  with the seed actually used.
- **Safety rule.** Restore, reset and delete only act on **bridge-owned** saves: a valid
  `devbridge-world.json` written for that very folder name (a copied or renamed save is not
  bridge-owned). Anything else is refused with 403 and left untouched; the owner's saves can be
  listed, opened, left, saved and snapshotted, never replaced or removed. Folder and snapshot names
  are one path segment by Windows rules (no `/ \ : * ? " < > |`, no `..` or leading dot, no trailing
  dot or space, no `CON`, `NUL`, `COM1`, ...).
- **Nothing is erased.** Snapshots are copies in `<gameDir>/devbridge-snapshots/<folder>/<name>`
  (an existing name needs `overwrite`, and the old one goes to the trash). Restore keeps the save
  it replaces, reset keeps the old world, delete keeps the world: all in
  `<gameDir>/devbridge-trash/<yyyyMMdd-HHmmss>-<what>-<folder>`. Empty the trash by hand.
- **Closed before copying.** A world that is open is left (saved, server stopped, `session.lock`
  released) before it is copied or replaced, and reopened afterwards (`reopen`, default: if it was
  open). A save whose `session.lock` is held by another game is refused. Copies go to a staging
  directory first and every move is a single rename inside the game directory, so a failure (a file
  held open by another program on Windows, say) leaves the old save in place and says so.

## Typical agent loop

1. `mc_log_clear` → reproduce (`mc_command "mymod debug spawn_thing"` or `mc_set_block`) →
   `mc_log level=WARN logger=mymod`.
2. `mc_block` / `mc_reflect_field target=blockentity:minecraft:overworld:x:y:z` to check internal state.
3. `mc_screenshot` to confirm rendering / GUI.
4. `mc_command "test runall"` if you use the GameTest framework.

## Gotchas

- **Client joined to a remote server**: `/command`, `/world/*` and `/player*` need a server
  in the same JVM (singleplayer, LAN host or dedicated server). A client connected to a
  remote server only has `/client/*`, logs, registries and client-side reflection. To drive
  the world *and* see it, install DevBridge on both the server and the client (different
  machines, or different ports) and register two MCP servers, one per URL.
- **Command output and WorldEdit**: `/command` captures what a command sends to its source.
  Mods that message the player directly (WorldEdit) skip that; read their replies with
  `/log?contains=CHAT` on the client instead. Pass `as` with the player name so WorldEdit
  uses that player's selection and undo history, and send `//set` as written.
- **Window and mouse on a shared desktop**: an automated launch (one with an open-world
  request) resizes the window to `automationWindow` (default `1600x900`, empty = leave it).
  With `keepMouseFree` (default true) a world DevBridge opens starts in *watch mode*: the game
  does not capture the user's cursor on its own (joining, closing a screen). A click into the
  game view is the user taking over: it captures the mouse for normal play, and that click does
  not attack. Leaving the window (Alt+Tab) returns to watch mode. The toggle key (default F8,
  in Controls under DevBridge) switches either way; `POST /client/mouse {grab}` does the same.
  A game started by hand behaves normally until F8 is pressed.
  `automationScreen` (default empty) can be set to `inventory` to open the player's inventory
  once such a world has been up for a second.
- **Held keys and focus**: keys are pressed through the game's key mappings, so the user's
  bindings don't matter. Continuous mining (holding attack) needs the window focused because
  vanilla requires a grabbed mouse; a click is enough in creative.
- **MCP SDK**: `server.py` uses `mcp.server.fastmcp`, which mcp 2.x renamed, so the
  dependency is pinned to `mcp<2`.
- **Pause**: in singleplayer the game pauses when the window loses focus, and the server
  thread stops ticking → game-thread calls time out. Press **F3+P** once in-game to disable
  pause-on-lost-focus (or run a dedicated server instead).
- **Dedicated server**: works, just without `/client/*`. Reflection target `minecraft` is unavailable.
- **`jdk.httpserver`**: DevBridge uses the JDK's built-in HTTP server. If you ever see
  `NoClassDefFoundError: com/sun/net/httpserver/HttpServer`, add `--add-modules jdk.httpserver`
  to the run's JVM args (not needed with standard launchers).
- **Security**: this is a remote code execution endpoint by design (reflection + op commands).
  Keep it bound to the Tailscale interface, keep the token secret, set `allowReflect=false`
  if you don't need it, and never ship the jar with your mod.

## Extending

New route = one line in an endpoint class:

```java
http.get("/my/thing", "description", req -> GameAccess.onServer(server -> { ... return json; }));
```

If a mod wants to contribute its own routes without DevBridge depending on it, the cleanest way
is for that mod to look up `dev.devbridge.DevBridge` reflectively — or, simpler, just register a
command and call it through `/command`.

## 导入独立测试存档（0.6.1）

`POST /client/world/import` 接收 `folder`、`sha256`、`archiveBase64`，只发布到不存在的新存档目录。ZIP 根部必须含 `level.dat`；压缩体上限 64 MiB，展开上限 512 MiB，最多 20000 条目。路径按 Windows 规则校验并拒绝重名，先校验 SHA-256，再在临时目录展开，成功后才移动到目标。旧存档不覆盖；不会继承 `session.lock` 或 `devbridge-world.json` 的管理权限。

接口返回操作 ID，通过 `/client/world/operation` 等待完成，然后使用既有 `/client/world/open` 载入。导入本身不离开玩家当前世界。`archiveCheck` 检查旧档保留、哈希、路径逃逸、重名、缺失根数据和导入权限。
