# 签名方案与 PoC 验证（2026-12-18）

> 结论先说：**签名已搞定，并在 NAS 上实测跑通整条链路**——匿名设备注册 → 搜索 → 分集列表 → 播放模型（360p–1080p / bytevc1 HEVC）→ 本地算内容密钥 → 视频 URL 可 206 取流。
> 方案 = 开源 SDK **openhongguo**（纯 Go 签名，Apache-2.0）+ **PR #30 补丁**；不需要官方 `.so`，不需要登录，不需要外部签名服务。

---

## 1. 为什么不是从零逆向：GitHub 上的现成实现（按你的建议做的调研）

| 项目 | ★ | 语言/许可 | 与我们相关的能力 |
|---|---|---|---|
| [`beilunyang/openhongguo`](https://github.com/beilunyang/openhongguo) | 721 | Go，Apache-2.0 | **纯 Go 签名**（自称与 App 签名库 v04.10.03 输出一致）；匿名设备注册/搜索/分集/播放/弹幕/内容密钥；有 **Android AAR**（Maven Central）、Node/RN/Flutter/Swift 绑定、CLI；另有 **openhongguo-signer**（unidbg 跑官方 `libmetasec_ml.so` 的 Docker 签名服务，内置签名失效时用） |
| [`N3urda/hongguoTV`](https://github.com/N3urda/hongguoTV) | 2756 | Kotlin 原生 APK，GPL-3.0 | 现成 Android TV 客户端，含**扫码登录**、收藏/云历史、预约、应用内更新；只有 APK+源码，`kotlin-tv/` 可构建 |
| [`aston314/hongguo-tv`](https://github.com/aston314/hongguo-tv) | 118 | Go 核心 + Android 壳 + webOS | **GitHub Actions 多 ABI 构建（arm64-v8a / armeabi-v7a / x86_64）**；扫码登录 + 手机号登录 + 账号云同步；CENC AES-CTR 清晰化、本地代理播放；文档极全（`docs/account-sync.md` 等） |
| [`tsukiyo-zero/hongguoTV`](https://github.com/tsukiyo-zero/hongguoTV) | 380 | Kotlin 原生 | 可登录；**九种播放路径 × 签名组合回退**；匿名播放身份注册；转码伴机 |
| [`jycao2/hongguoTV`](https://github.com/jycao2/hongguoTV) | 224 | Kotlin 原生 | TV 客户端，含本地库/多源 |
| [`lfkdsk/hongguo-webos`](https://github.com/lfkdsk/hongguo-webos) | 6 | JS | LG webOS TV，基于 openhongguo |
| [`wjsqqj/aquan-duanju`](https://github.com/wjsqqj/aquan-duanju) | 42 | Dart/Flutter | 基于 openhongguo 的 Android/Windows 播放器 |
| [`huangqianqian120/red-apple`](https://github.com/huangqianqian120/red-apple) | — | Swift | macOS 播放器，sidecar 用 openhongguo |
| [`linzj/fanqie-dl`](https://github.com/linzj/fanqie-dl) | 40 | Rust | 番茄小说的 libmetasec_ml 逆向笔记（Gorgon/Argus/Ladon 算法分解，WIP） |

旁证（`openhongguo` 的 issue 区）：匿名播放是官方反复调整的易变点（#2/#6/#12/#15/#27），社区通过 PR 跟进（#7、#13 已合并；**#30 还开着但可用**）。说明：**签名能力我们可以直接用开源实现，不必自研**；但要有"接口/签名一变就切备用通道"的预案。

---

## 2. 签名机制要点（逆向结论）

- 红果 App（`com.phoenix.read`，aid=8662，`novelread`）的请求签名由 `libmetasec_ml.so` 生成 6 个头：`X-Gorgon`、`X-Argus`、`X-Ladon`、`X-Khronos`、`X-Helios`、`X-Medusa`（版本 v04.10.03 常量）。设备注册走 `log5-applog-lq.fqnovel.com/service/2/device_register/`（匿名注册不需要签名）。
- openhongguo 的内置签名是**按官方签名库移植的纯 Go 实现**（含 `internal/protocol/sign/` 下 Gorgon/Argus/Ladon/Medusa/Helios 各算法），因此 **ABI 无关**。
- **本次"能播"的关键 = PR #30**（对应 issue #27 的社区修复，改动 2 处）：
  1. `medusaDeviceFlags` 从 `{0x04,0x05,0,...}` 改为全 0（设备风险位清零；此值同时进 x-gorgon 字节 4/5）；
  2. 播放请求**保留 `x-medusa`**（之前代码把 x-medusa 删掉了，服务端 2026-11-23 起要求带它），Argus 的设备型号绑定 query 的 `device_type`。
- **应急通道 `openhongguo-signer`**：在 unidbg（x86 上模拟 ARM64）里跑**官方 `libmetasec_ml.so`** 生成签名，Docker 镜像 `beilunyang/openhongguo-signer`，本地/服务器一条命令；SDK 设 `SignerURL` 即切过去，**不用发新版**。官方升级签名算法时，更新镜像即可。
- **登录不在 openhongguo 内**（它只做匿名）。需要扫码登录时参考 `aston314/hongguo-tv` 的 Go 核心或 `tsukiyo-zero/hongguoTV` 的 Kotlin 实现（Passport `get_qrcode` + 轮询 + `x-tt-token`）。

---

## 3. 我们的 PoC（2026-12-18，NAS 实测）

**环境**：NAS，Go 1.27.5（临时装在 scratch），`openhongguo` @ `cac5dbc`（v0.4.1）+ 应用 PR #30 diff，网络走代理 `192.168.2.5:7893`。代码见 `poc/probe/main.go`。

| 步骤 | 结果 |
|---|---|
| `device_register`（匿名） | `POST log5-applog-lq.fqnovel.com/service/2/device_register/ → 200` |
| 搜索 `"重生"` | `GET /reading/bookapi/search/tab/v → 200`，6 条结果（如"重生归来，我收回侯府一切荣华"） |
| 分集列表 | `POST /novel/player/video_detail/v1/ → 200`，129 集（`vertical=true, playable=true`） |
| **未打补丁** `ResolvePlayback` | ❌ `openhongguo: anonymous response was empty`（连换 5 台新设备、4 部剧、换了集数，全部空） |
| **打 PR#30 补丁** `ResolvePlayback` | ✅ 4/4 部剧成功，每部 **5 档**：360p/480p/540p/720p/**1080p**（bytevc1 = HEVC，`protected=true`） |
| 内容密钥 | ✅ `sdk.ContentKey(pb)` 本地算出 `hex=25e270…` |
| 视频直链探测 | ✅ `HTTP 206`，`Content-Type: video/mp4`，首字节 `ftyp isom`（URL 带过期参数，`expiresAt` ≈ 签发后 1 小时） |

复现命令（scratch 里）：
```bash
cd /vol1/hermes/cache/scratch/poc && \
HTTPS_PROXY=http://192.168.2.5:7893 PATH=/vol1/hermes/cache/scratch/tools/go/bin:$PATH \
GOPATH=/vol1/hermes/cache/scratch/gopath go run .
```

**未验证/已知事实**：
- 播放模型是 **CENC 加密**（`protected=true`）：拿到 URL 还要用内容密钥解密（AES-CTR）才能播。openhongguo 只负责给 Key；TV 端解密/本地代理是阶段 2 的活（`aston314` 的做法可参考）。
- 匿名可用是当前状态（2026-12-18），官方此前多次收紧（"每台设备只给一次"、"新设备也空"）。**要稳定，登录（扫码）基本是必须的**，且匿名设备本身有"被拒/换设备"逻辑。
- `log.snssdk.com` 直接访问经代理 SSL 失败；openhongguo 用的是 `log5-applog-lq.fqnovel.com`，正常。

---

## 4. 对"双 ABI"要求的结论

- openhongguo 的 Android AAR（Maven Central `io.github.beilunyang:openhongguo:0.4.1`，12.5 MB）里 **`jni/arm64-v8a` + `jni/armeabi-v7a` 都有**（还有 x86 / x86_64，各约 7.5 MB 的 `libgojni.so`）。
- 因为签名是纯 Go，不依赖官方 32 位 `.so`，所以 **armeabi-v7a（Z1000 Pro 用）和 arm64-v8a（手机/新盒子用）可以同时打**，满足要求。
- 若不想用 Maven 的 AAR，可自行 `gomobile bind -target android` 构建（`bindings/mobile/build.sh`，需 Android SDK+NDK，放在 GitHub Actions 里即可）。

---

## 5. 结论与下一步

1. **签名路线确定：用 openhongguo（内置 Go 签名）+ PR #30 补丁；备用：openhongguo-signer（unidbg + 官方 so，Docker）**。两条都已有、都开源、ABI 无关。
2. **不需要自研签名**（也不需要学桌面版那套 Go 签名重写）。
3. 待办：
   - [ ] 把 openhongguo 固定到 `v0.4.1 + PR#30`（或维护自己的 fork/补丁）；订阅它的 issue/PR 以及 `aston314`、`tsukiyo-zero` 的更新，作变更预警；
   - [ ] 备用签名服务（`openhongguo-signer` Docker）待需要时部署（NAS 或 VPS 均可；x86 跑 unidbg 即可，不要求 ARM）；
   - [ ] **阶段 2**：扫码登录（Passport QR）+ 播放解密（CENC AES-CTR / 本地代理）PoC；
   - [ ] 之后才写 `docs/PLAN.md`（TV 壳、UI、构建流水线）并动手。

**证据文件**：`analysis/openhongguo-pr30.diff`（PR #30 完整补丁）、`analysis/openhongguo-README.md`；PoC 源码 `poc/probe/main.go`。
