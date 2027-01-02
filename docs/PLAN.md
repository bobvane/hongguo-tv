# hongguo-tv 开发计划（v1.0）

> 唯一基准文档（2026-12-18 所有者批准「可以，非常不错……开始干吧」）。与 `docs/PREMISE.md`（前提）、`docs/FEASIBILITY.md`（阶段 0 调研）、`docs/SIGNING.md`（签名 PoC）、`docs/UI-NOTES.md` + `design/mockup.html`（界面设计稿）配套阅读；冲突时以本文件为准。

> 版本号规则（2026-12-25 所有者要求）：版本号每段只能 0–9，**逢 10 进 1**（0.8.9 之后是 0.9.0，0.9.9 之后是 1.0.0）；禁止出现 10/11/12 等 ≥10 的段。`0.8.14` 是旧规则遗留的最后一个版本，自 **v0.9.0** 起执行；`.github/workflows/release.yml` 会校验 tag 每段为单个数字。

## 0. 一句话

给芝杜 Z1000 Pro（Android 9 / 32 位）做红果短剧的**非官方 Android TV 客户端**：遥控器友好、白/灰双主题、竖屏全屏播放；同时支持 arm64-v8a 以便手机/新盒子。

## 1. v1.0 范围与验收

**做**（首版）：首页（Hero + 继续观看 + 热播精选）、找剧（搜索 + 筛选 + 海报墙）、排行榜、新剧（上新日历）、详情（选集/简介 + 相关推荐）、播放（竖屏 + 两侧剧照模糊底 + 选集/清晰度/倍速/自动连播 + 断点续播 + 本机历史）、我的（本机收藏 / 历史 / 点赞 / 预约）、设置（主题 白/灰、画质上限、自动连播、缓存清理、检查更新、关于）。
**不做但界面留位（标「预留」，点击 toast）**：扫码登录、弹幕（条+输入+开关）、评论、剧评、下载、消息、追更提醒、预约提交、分享、搜索输入法（先只读热词/推荐词）。

**v1.0 验收（真机，所有者用遥控器实测）**
1. 首页 5 秒内出内容（冷启动），方向键/OK/返回全流程可用；
2. 搜索 → 详情 → 播放（1080p HEVC）→ 播完自动下一集；暂停/继续；左右 seek；上下换集；
3. 断点续播：退出重进，从上次集数与秒数继续；
4. 历史/收藏重启后仍在；设置里白/灰主题切换立即生效并持久化；
5. 安装包同时含 `armeabi-v7a` + `arm64-v8a`；Z1000 Pro 可装可跑（不依赖 GMS / WebView）；
6. GitHub Release 资产 `hongguo-tv-vX.Y.Z.apk`，打 tag 自动构建；应用内「检查更新」可跳转下载新 APK。

## 2. 技术方案（已定）

| 层 | 选型 | 理由 |
|---|---|---|
| 语言/UI | **Kotlin + Jetpack Compose**（Material3，`minSdk 21`、`targetSdk 34`、`compileSdk 34`），自有 D-pad 焦点（`FocusRequester`/`focusRestorer`），不用 Leanback | 不用 XML 也能写出与设计稿一致的界面；Z1000 Pro 是 tablet 系统无 Leanback；WebView 66 太老不能做 H5 壳 |
| 协议/签名 | **fork `beilunyang/openhongguo`（v0.4.1 + PR #30 补丁）**，GitHub Actions 用 `gomobile bind` 产出 AAR，打进 APK（`jniLibs` 含 arm64-v8a / armeabi-v7a） | 纯 Go 签名、ABI 无关、Apache-2.0；已有 PoC 验证（`docs/SIGNING.md`）；不引入官方 32 位 .so |
| 播放 | **AndroidX Media3 (ExoPlayer)** 播放 MP4 直链；CENC 用 **ClearKey**（或应用内本地代理解密）——阶段 2 先做 PoC 定路线 | 固件 `OMX.realtek.video.dec.hevc` 4K30 硬解；Media3 纯 Java 无 ABI 问题 |
| 存储 | Room / DataStore（history、favorites、settings、device profile） | 全部本机，无账号 |
| 设计 | 依 `design/mockup.html`（白默认 / 灰可选 / 无黑；PandaTv 式首页；竖屏两侧剧照模糊底） | 所有者已确认设计稿 |
| 远端配置 | 启动拉一个 JSON（`api_hosts`、开关、`min_supported_version`），失败回退内置默认 | 接口变化不改 APK（见 §7） |
| 构建 | GitHub Actions：`ubuntu-latest` + JDK 17 + Android SDK（预装）+ Gradle；tag `v*` → Release | NAS 无 JDK/SDK；与既有仓库流程一致 |

## 3. 工程结构（本仓库）

```
app/                        Android 应用（Kotlin + Compose）
  src/main/java/…/           ui/（home, find, rank, new, mine, settings, detail, player）/ data/ / protocol/
third_party/openhongguo/     git submodule 或 CI 拉取的 fork（v0.4.1 + patches/pr30.diff）
scripts/                     本地辅助脚本（抓取、验证、构建）
docs/                        前置文档（本文件、PREMISE、FEASIBILITY、SIGNING、UI-NOTES）
design/mockup.html           设计稿（基准界面）
analysis/                    证据（manifest、build.prop、补丁等）
.github/workflows/           release.yml（构建+发布）、sdk-upstream.yml（上游 SDK 同步）
poc/probe/                   签名链路探针（已跑通）
```

## 4. 阶段与里程碑

| 阶段 | 内容 | 交付/验证 | 状态 |
|---|---|---|---|
| S0 | 逆向/可行性、签名 PoC、设计稿 | `FEASIBILITY.md`、`SIGNING.md`、`mockup.html` | ✅ 已完成 |
| **S1** | **工程骨架 + 协议接入 + CI 出包**：fork/patch openhongguo（`bobvane/openhongguo` 分支 `hongguo-tv-p30`，补丁 AAR 已入库 `app/libs/openhongguo-core.aar`）；Compose 主题 白/灰、D-pad 焦点、路由；首页/找剧/排行/新剧/详情/我的/设置 全部接真实数据；`release.yml`（tag→APK+Release）与 `probe.yml` | 模拟器（Android 9 x86_64）实测：首页真实封面/标题、详情 369 集、播放页自检 `resolvePlayback` 返回 5 档 360p–1080p bytevc1 + `cenc-aes-ctr` + contentKey；Release `v0.1.0` APK（arm64-v8a + armeabi-v7a）；截图 `analysis/s1-emulator-*.png` | ✅ 完成（真机待所有者装） |
| S2 | 详情 + 播放：`ResolvePlayback` → CENC 解密（自研 `CencDecryptor`：解析 moov/stsz/stsc/stco/senc，AES-CTR 按 sample 解密到本地缓存）→ Media3/ExoPlayer 播放 HEVC 1080p；竖屏 9:16 + 两侧剧照模糊底；选集面板、清晰度、倍速、±10s、上一集/下一集、自动连播、断点续播；收藏/评论/分享/下载/弹幕预留位；列表改多行网格 | 模拟器实测：1080p 真实剧集播放、选集、切换集数、首页「播放第1集」直达播放；`analysis/s2-emulator-*.png` | ✅ 完成（真机待装 v0.2.0） |
| S3 | 找剧/排行/新剧/我的/设置 + 详情 + 播放页 + 多行网格布局（原计划 S1–S3 已合并完成） | 对齐 `design/mockup.html`，真机 v0.1.1 反馈已修 | ✅ 完成 |
| S3.5 | v0.2.0 真机反馈 5 项：焦点改「方案B 琥珀黄反色块」（浅色页+播放器统一）；播放保持屏幕常亮（拦截屏保）；选集/清晰度/倍速改为 50% 透明弹窗；详情页与播放页选集接入多季（季切换条）；倍速加 0.75x | 真机 v0.3.0 | ✅ 完成 |
| S3.6 | v0.3.0 反馈：manifest versionName 去前导 v（修「VV」）；播放时后台预缓存下一集（同清晰度，下载+解密到缓存），切下一集秒播无下载进度 | 真机 v0.3.1 | ✅ 完成 |
| S4.0 | v0.3.x 反馈：弹窗贴底通栏（选集/清晰度/倍速）；控制栏自动隐藏 5/10/不隐藏（设置可选）+ 全屏按钮（只剩影片，任意键退出）；起播缓冲 15/30/60 秒（设置可选，ExoPlayer LoadControl + 缓冲够才播）；季标签「已完结/（未更新）」+ 空季显示「敬请期待！」；下载 Range 断点续传；网络/播放出错自动重试 2 次；返回键接管（全屏→控制栏→弹窗→错误框→退出）；新应用图标 + TV banner | 真机 v0.4.0 | ✅ 完成 |
| S4.1 | v0.4.0 反馈：切集无缝（预缓存下一集后记录解析结果，切集走本地快路径、跳过网络解析与起播缓冲）；选集/清晰度/倍速面板右对齐、按内容宽度、75% 透明、字号小两号；暂停扫码登录调研（扫码页关闭） | 真机 v0.4.1 | ✅ 完成 |
| S32 | v0.8.12：本季最后一集结束提示——自动判断当前集是否本季最后一集且存在下一季，弹出「本季已播完 / 是否跳转下一季？」浮层：默认焦点「下一季（5s）」，5 秒倒计时不操作自动跳下一季第 1 集（兼容按季 index 取下一季，防季列表乱序）；「取消」/返回键关闭留在当前页；左右切换、OK 确认由播放器根按键统一处理（避免 Dialog 窗口焦点漏键）；同时修掉播完时误显示「准备中…」加载卡片的问题（ended 状态不再当加载中）；加载下一季分集失败沿用自动退避重试 | 模拟器实测：用《万妖图录传第一季》第81集(共81集) 触发弹窗、5s 自动跳到第二季第1集并继续播放；右+OK 取消留在第一季第81集；标题季/集数更新正确 | 已发布 v0.8.12 |
| S33 | v0.8.13：芝杜 Realtek HEVC 暂停 11–12 秒报 0x80001001 后误走网络重连并自动续播——① `onPlayerError` 区分解码器/MediaCodec 错误（4001–4006、7000/7001 及 MediaCodec/OMX/Decoder failed cause）与网络/IO 错误；② 显式 `manualPaused`/`wantPlaying`（由 `playWhenReady` 驱动）、暂停保存精确位置、`load()`/`playLocal()` 同集重载保留暂停；③ 暂停中解码器错误静默用已解密本地缓存重建播放器并 seek 回暂停位置（不进网络解析、不显示重连卡片、不自动播），恢复上限 1 次后等待用户按播放；④ 播放中解码器错误本地恢复最多 2 次（恢复期间用户暂停则保持暂停），连续失败显示「播放失败/解码器异常」错误卡，按 OK 单键即从断点本地重试；⑤ 重试计数仅在稳定播放 10 秒后清零，不再每次 READY 清零；⑥ 网络错误保留原无限退避重连；⑦ Debug-only 广播注入解码器/网络错误用于本地验证（Release 不包含） | 模拟器（Debug）验证：暂停→注入解码器错误保持暂停无重连卡/无黑屏、恢复位置 19434；连续第 2 次错误封顶等待用户按播放；按播放从断点本地恢复播放；播放中错误本地恢复；连续 3 次错误显示解码器错误卡，按 OK 单键从 10628 恢复；网络错误仍走 load() 自动重连且暂停时 keepPaused=true；暂停 10 秒断网/恢复不复播；正常暂停/恢复位置 33301→33304；上一季末集弹窗/5 秒自动跳下一季正常；Release 未装 TV，待用户 App 内更新实测 Realtek 真机暂停 60 秒 | 本地验证通过，已发布 v0.8.13 |
| S34 | v0.8.14：播放中偶发卡顿优化（P0）——发现预取下一集/加载解密 `CencDecryptor.decrypt` 跑在主线程，电视日志每次解密 0.8–0.95s 并伴随 `Choreographer Skipped 50–57 frames` / `Davey 844–957ms`。① `load()` 与 `prefetchNext()` 的下载/解密整体移入 `Dispatchers.IO`，新增 `decryptMutex` 串行化解密与缓存清理（避免切集/预取争 CPU 与误删文件）；② `prunePlayCache` / 缓存目录扫描移到 IO；③ 预取阈值从剩余 90 秒调整为剩余 60 秒（短剧约播到 45 秒才开始预取，避开起播阶段）；④ 新增解密线程日志用于验证；不改暂停/解码错误恢复、不改网络重连、不改画面载体 | 模拟器验证：`load decrypt ... thread=DefaultDispatcher-worker-5`（654ms）、`prefetch decrypt ... thread=DefaultDispatcher-worker-3`（290ms），解密期间无主线程 Choreographer/Davey；下一集自动切集走本地预取无网络请求；暂停注入解码器错误仍保持暂停并从 19110 本地恢复 | 本地验证通过，已发布 v0.8.14 |
| S35 | **v0.9.0**：① 源文件/容器损坏修复：`onPlayerError` 识别 `ERROR_CODE_PARSING_CONTAINER_MALFORMED`（`Mp4Extractor` `Invalid NAL length` / `ParserException`）为 `corrupt=true`，不再走普通 2 次重试同一坏文件；同一集第一次损坏 → `player.stop()`、`Mutex` 下删除该集缓存（`${epId}_*`，含 mp4/enc）→ 重新解析地址、下载、解密并回到出错位置继续播放；同一集再次损坏 → 删缓存、显示「播放失败：源文件损坏（第 N 集解析失败）」错误卡等用户按 OK 手动重试（重置修复标记，再走重新解析/下载/解密）；`newEpisodeReset`/`resumePlayback` 重置修复标记；② Debug 注入新增 `am broadcast -a com.bobvane.hongguotv.DEBUG_CORRUPT_ERROR`；③ 版本号规则改为每段 0–9、逢 10 进 1（本版直接从 0.8.14 → **0.9.0**，versionCode 900），Release 工作流校验 tag 各段为单个数字 | 模拟器调试注入验证：第一次损坏 `corrupt=true` → 删当前集缓存、保留下一集预取、重新 POST player 接口、IO 线程解密（146–193ms）、从出错位置（13515 / 21993）继续播放；同一集第二次损坏 → 删缓存、`player.stop()`、显示「源文件损坏（第 4 集解析失败）」错误卡且不自动续播；按 OK 后重新解析/下载/解密并从 21993 播放；正常播放、切换、预取均正常 | 本地验证通过，发布 v0.9.0 |
| S36 | **v0.9.1**：SDK 上游同步链路修复 + 采用新 SDK 发版。① 修复 `.github/workflows/sdk-upstream.yml`：用 runner 预装的 `sdkmanager`（`$ANDROID_SDK_ROOT/cmdline-tools/*/bin`）安装 `platforms;android-35`、`build-tools;35.0.1`、`ndk;27.2.12479018` 并导出 `ANDROID_HOME/ANDROID_SDK_ROOT/ANDROID_NDK_HOME/JAVA_HOME`；同时装 `gomobile` + `gobind`（Go 固定 1.27.5）；失败条件覆盖全部步骤且不重复开 issue；② **修复补丁未生效的关键 bug**：原步骤 `(cd sdk/openhongguo && git apply …)` 在子目录里被静默跳过/路径错位，首次同步构建的是未打 fork 补丁的纯上游 AAR（丢登录/账号/sessionCookie/独立 HTTP1.1 连接池补丁，模拟器实测播放卡在「准备中」）；改为仓库根目录 `git apply --directory=sdk/openhongguo …`，删除上游 7df 已合并的 sign 补丁段（x-medusa 保留 + 设备 flags 清零），并加应用后断言（`sdk/account.go`、`douyinlogin.go`、`SessionCookie`、`dyQrStart`、`ForceAttemptHTTP2: false`）；新增 `workflow_dispatch` 的 `force` 输入用于强制重同步；③ 上游 `beilunyang/openhongguo` 从 `cac5dbc0` 更新到 `7df167c9`（v0.4.2 sign 改动），force 同步 run `51743896937` 全部成功并自动提交 `024378a` 到 main；本地 pull 验证 `sdk/UPSTREAM_SHA=7df167c9...`、新 AAR 14.1M、fork 文件与补丁标记齐全、`:app:compileDebugKotlin` 通过；关闭失败 issue #1/#2；④ 用新 SDK 发布 **v0.9.1**（versionCode 901，遵循逢 10 进 1） | ① workflow run `51743896937` 全步骤 success 且 Commit to main 成功；② 本地 `sdk/UPSTREAM_SHA=7df167c9...`、AAR 15:04 重建、补丁断言全部通过；③ 模拟器 release 验证：首页正常、新播放路径 `video_detail` + `multi_video_model/player/v1` 200、IO 线程解密 376ms、`load ready` 起播、暂停/恢复/切集/预取回归；④ CI release 成功、APK 版本/签名校验通过 | 本地+CI 验证通过，发布 v0.9.1 |
| S37 | **v0.9.2**：① 冷启动更新检测修复：冷启动不再只依赖 ON_RESUME 事件，改为 `AutoUpdateGate`（进程级冷启动只查一次、前台恢复 10 分钟节流）+ `AppState` 独立 `updateScope` 执行检查（避免 Compose `LaunchedEffect` 因重组取消/重复）；`Prefs.lastUpdateCheck` 仅在检查成功后写入（失败不占 10 分钟冷却，下次冷启动/前台重试）；新增 `update check start/ok/failed` 日志；② 播放器弹窗焦点：选集/清晰度/倍速打开后自动把遥控焦点定位到当前集（`e.id == epId`）/当前清晰度（`qualityIdx`）/当前倍速（`speedIdx`），选集弹窗先按 12 列行高滚动到当前集所在行（`epScroll`），确认焦点落点后停止重试，关闭弹窗仍回到播放/暂停按钮；③ 进度条缓冲层：新增 `bufferedMs`（500ms ticker 取 `max(bufferedPosition, posMs)` 并夹到时长），在底轨与白色播放进度之间绘制半透明缓冲进度层（`0x5CFFFFFF`），切集/加载清零 | 模拟器 Debug 验证：冷启动日志仅一次 `update check start/ok latest=0.9.1`，弹窗正常出现；选集弹窗自动聚焦白色第 1 集（先滚到当前集行）、清晰度落在 1080p、倍速落在 1X；切到 1.25X 后重开倍速弹窗焦点落在 1.25X；进度条显示淡色缓冲层；切集/返回焦点恢复 | 本地验证通过，发布 v0.9.2 |
| S38 | **v0.9.3**：播放器新增「追更」图标按钮（`FollowGlyph` 铃铛图标，未聚焦仅图标；聚焦时白色胶囊展开显示中文「追更/已追更」；选中态为半透明玻璃+边框，风格同现有 PvBtn；`focusContent(fg, focused)` 扩展）；点击切换本机追更（`Prefs.follows/isFollow/toggleFollow`，Toast「已追更（本机）/已取消追更」）；「我的」新增「追更 · N」本地列表 Tab（`LocalFollows`，可进入详情），云端追更预约保留为登录后 Tab | 模拟器验证：播放页导航到追更按钮显示白色胶囊+铃铛+「追更」；按 OK 后变「已追更」+ Toast「已追更（本机）」，本地 prefs 写入 follows；移开焦点仅显示铃铛图标；Mine 本地追更 Tab 可列出 | 本地验证通过，发布 v0.9.3 |
| S39 | **v0.9.4**：修复首页从下方海报按遥控「上」回到红果热播 Hero 三个按钮时标题/简介被滚出屏幕的问题。`HomeScreen` 持有 `homeScroll`；`tvFocusOn` 增加带 `onFocus` 回调的重载；`HeroCard`/`HeroButton` 透传 `onButtonFocused`，三个按钮任一获得焦点时 `homeScroll.scrollTo(0)`，保证 288dp Hero 整卡（标签/片名/简介/按钮）完整可见；仅焦点进入 Hero 按钮触发，不改变布局与下方浏览 | 模拟器验证：首页下滚到海报区（Hero 顶部被滚出）后按上，焦点回到「详情」按钮时首页自动滚回顶部，整张 Hero 卡片完整可见；再按上回到顶部「首页」标签仍完整显示 | 本地验证通过，发布 v0.9.4 |
| S40 | **v0.9.5**：① 追更升级为 `Follow`（稳定 `rootId=Album.id` + `checkSeriesId` + 季序号/季 seriesId/集号/epId/断点 + 新季快照 + 红点），兼容 v0.9.3 旧 `Fav` 追更格式；播放页追更按钮/进度 ticker/切集同步写入进度；「我的 → 追更」卡片显示「第 X 季第 Y 集」并点击直接续播；② 新季/新集检测 `FollowUpdates`：冷启动/进入追更页（10 分钟节流）/手动「刷新更新」用 `Repo.seasonsFresh` 绕过 24h 缓存比对季数/最新季集数，发现更新在追更 Tab 与卡片显示红点、顶部更新提示横幅与「全部已读」，Toast 提醒（无服务端推送，仅 App 内红点+提示）；③ 收藏/追更/历史三个本机列表统一「管理」模式（`ManageHeader`/`SelectableItem`/`DeleteConfirmDialog`）：勾选单条、删除选中、清空全部，删除前确认 | 模拟器验证：追更后 prefs 写入 `rootId`/`seasonIndex`/`epNumber`/`epId`/`posMs`/快照，追更卡片显示「第 1 季第 1 集」；模拟旧快照刷新出现红点+「上线第 10 季 · 共 10 季」提示；三列表管理勾选→删除选中→确认弹窗均删除成功且 prefs 清空 | 本地验证通过，发布 v0.9.5 |
| S41 | **v0.9.6**：① 续播逻辑重构（参考腾讯视频 TV 常规逻辑）：取消每集各存 `pos_<epId>` 尾巴，改为 `Prefs.resumes()` 每部剧只保留一条有效断点（`Resume(rootId, seasonSeriesId, seasonIndex, epId, epNumber, posMs, durationMs, title, ts)`，按 rootId/季ID/标题去重，接近片尾 ≤15s 或 ≥95% 视为看完即清除，读取时也按 durationMs 过滤近片尾断点）；`Route.Play` 新增 `resumeMs`，仅「继续播放」（详情主按钮/追更续播/历史续播/首页继续观看）在目标集起播时 seek；自动连播/手动选集/切季一律从 0 开始；② 详情页按整部剧合集（`Repo.seasons`）解析最后一次观看的季/集/断点（优先单剧断点、其次追更进度、最后历史），初始季自动定位到上次看的季，主按钮显示「▶ 继续播放 第 X 季第 Y 集」，点击直达该季该集续播；追更卡片点击同样直接续播（旧追更可从历史解析季集，不用重看） | 模拟器验证：多季剧第 2 季第 5 集播放到 17s → 返回详情，主按钮变「▶ 继续播放 第 2 季第 5 集」、第 2 季选中且第 5 集高亮；点击续播从 17147ms 起播；注入第 6 集中段断点 30000ms 后按下一集，第 6 集仍从 pos=0 起播；近片尾断点自动清除/不续播 | 本地验证通过，发布 v0.9.6 |
| S42 | **v0.9.7**：① 浅色（白色/灰色）皮肤海报焦点描边由灰色 1.5dp 改为淡淡大红色 3dp（`GrayColors.focusRing = Color(0xCCFF3B30)`，Components 四处焦点边框统一 3dp，与黑色皮肤白色焦点同宽）；② 找剧页分类筛选默认收起（`FindScreen.collapsed = true`），点「展开筛选 ▾」再展开，点「收起 ▴」折叠 | 模拟器验证：浅色皮肤首页/为你推荐海报聚焦显示淡红 3dp 宽边；找剧页默认无分类行、显示「展开筛选 ▾」，点击后展开全部分类并显示「收起 ▴」；深色皮肤白色焦点不变 | 本地验证通过，发布 v0.9.7 |
| S43 | **v1.0.0**：① 升级包下载自动判定：直连 GitHub 优先，4 秒/200KB/s 探测失败或过慢自动切 CF-OUG 加速网关（`b64u(tag)` + 精确 `asset:` 短期令牌 + Bearer + Range 续传 + 401/416/429/502/503 容错），沿用 `.part` 续传并校验大小与 SHA-256；② 升级弹窗分条展示更新说明：CI 从 `docs/PLAN.md` 自动生成 Release Notes，客户端解析 Markdown 为带圆点条目列表，过滤 Full Changelog 链接行 | 模拟器验证：Debug 冷启动弹窗出现「本次更新」分条列表；点立即升级先探测直连过慢自动切 CF-OUG 网关，令牌申请→206/200→SHA-256 校验通过；Release v1.0.0 CI 自动生成结构化 Release Notes | 本地验证通过，发布 v1.0.0 |
| S44 | **v1.0.1**：顶部共用 `TopBar` 的「我的」菜单同步显示追更更新红点。`Prefs.saveFollows()` 增加 Compose 可观察版本号 `followUpdateVersion`，`TopBar` 订阅该版本并读取 `Prefs.follows().any { it.hasUpdate }`，在「我的」标签右上角叠淡红小圆点；点「全部已读」/点进剧集/删除追更后红点同步消失 | 模拟器验证：注入带 `hasUpdate=true` 的追更记录后，首页顶部「我的」和追更页「追更 · 1」同时出现红点；点「全部已读」两处红点同时消失 | 本地验证通过，发布 v1.0.1 |
| S45 | **v1.0.2**：按 Apple TV 对照差异表补齐 8 项：① 浅色焦点描边改回白色 3dp + 28–30dp 柔光阴影（与黑主题一致）；② Hero 主按钮未聚焦改半透明白玻璃+白描边、聚焦仍纯白黑字；③ 海报聚焦分层视差（封面轻微上浮放大）+ 斜向高光扫过（纯 GPU 合成，Android 9 可跑）；④ Hero 标题 44sp + 题材/集数元数据胶囊行；⑤ 首页「热播精选 / 为你推荐」行尾加「查看全部 ›」进找剧页；⑥ 我的页改玻璃账号卡 + 4 个横向玻璃统计胶囊 + 玻璃分组列表；⑦ 排行榜前 3 名改 200×300 大卡叠 48sp 白色排名数字，新剧「上新日历」改日期标题 + 2:3 大卡横滑 Shelf；⑧ 详情主信息区、设置卡片（含左侧圆角图标块）、登录二维码外框全量玻璃化 | 模拟器 1920×1080 验证：白/黑主题海报白色 3dp 宽边与柔光、Hero 44sp 与「全 103 集」胶囊、玻璃主按钮、查看全部 ›；排行榜 1/2/3 大卡、上新日历「今天 · 15 部」大卡横滑、我的玻璃统计胶囊、设置与详情玻璃卡片均正常 | 本地验证通过，发布 v1.0.2 |
| S46 | **v1.0.3**：① 浅色皮肤改为 Apple TV 中灰影院感配色（#EAE9EE→#D9D8DF→#CECED5 渐变 + 红/蓝/橙环境光晕 + 58% 白玻璃 + 1dp 白高光描边 + 深投影，文字 #17181C；黑色皮肤不变），白 3dp 焦点环在中灰底上对比清晰；② 升级下载容错：CF-OUG 网关优先、直连兜底，按 Content-Range 推导长度并核对起点（网关 HTTP/2 206 无 Content-Length），静默提前 EOF / 大小 / SHA-256 不符均触发跨源重试与令牌刷新，短包保留 .part 供 Range 续传 | 模拟器验证：中灰渐变+光晕与白玻璃、白色焦点环清晰；复现网关 200 静默截断 15750029/20159462 后，注入 15750029 字节 .part 触发 206 续传（Content-Range bytes 15750029-20159461/20159462），完成 SHA-256 0a25a4bd22b4 校验 | 本地验证通过，发布 v1.0.3 |
| S47 | **v1.0.4**：浅色皮肤去掉红/蓝/橙三束环境光晕，只保留中性中灰纵向渐变 `#EAE9EE → #D9D8DF → #CECED5`（黑皮肤与白玻璃/白焦点环不变）；「我的」页移除 v1.0.2 新增的下方 4 个玻璃统计胶囊，恢复为原来一排分类 Tab | 模拟器 1920×1080 验证：首页中性中灰渐变无彩色光晕；我的页仅一排分类 Tab + 玻璃账号卡 | 本地验证通过，发布 v1.0.4 |
| S48 | **v1.0.5**：播放器按 Apple TV 参考，控制层显示时在整幅画面上叠 54% 黑遮罩（亮度压到约 46%，不遮满屏），5 秒后控制层自动隐藏、遮罩同步撤掉恢复全亮；其余播放/缓冲/焦点逻辑不变 | 模拟器 1920×1080 实拍：OSD 显示时画面明显压暗、玻璃坞与白色聚焦暂停钮清晰；OSD 隐藏后恢复全亮 | 本地验证通过，发布 v1.0.5 |
| S49 | **v1.0.6**：字体/字号/按钮形状/文字内边距全面对齐 Apple TV 规范：导航与胶囊按钮统一 16sp ExtraBold、顶栏标签 42dp/水平内边距 18dp、圆形按钮 42dp；TvButton 48dp/水平 26dp、TvChip 44dp/水平 20dp；货架行标题 25sp、标题到卡片 12dp；海报角标 10→12sp；所有未聚焦主按钮统一半透明白玻璃+白描边（聚焦纯白黑字，品牌红仅留 Logo/选中文字/角标/红点）；找剧搜索文字 15sp/搜索按钮 16sp | 模拟器 1920×1080 验证：首页 16sp 顶栏、25sp 行标题、12sp 角标、玻璃主按钮；更新弹窗「立即升级」玻璃白边；我的/设置 44dp/16sp 胶囊与玻璃卡片均正常 | 本地验证通过，发布 v1.0.6 |
| S50 | **v1.0.7**：播放器进度条按 Apple TV 交互补上遥控定位与拖动——聚焦后白色 3dp 外框 + 轨道加粗 5→7dp + 拖点 14→20dp + 拖点上方白色目标时间气泡；左右键按 5 秒步长快退/快进（长按连续、140ms 节流），焦点留在进度条不跳走；原有「« 10 秒 / 10 秒 »」按钮保留 | 模拟器 1920×1080 实拍：聚焦进度条显示 00:27，右按 3 次到 00:44，左按 2 次到 00:34，焦点始终在进度条 | 本地验证通过，发布 v1.0.7 |
| S51 | **v1.0.8**：进度条按 Apple TV 标准收敛——去掉聚焦时的白色 3dp 外框，仅以轨道加粗 5→7dp、拖点 14→20dp、拖点上方深色时间预览气泡提示焦点；左右键步长 5→10 秒（与 ±10 秒按钮一致，长按连续），焦点状态改用 `collectIsFocusedAsState` 保证实时刷新 | 模拟器 1920×1080 实拍：聚焦显示 00:13 预览气泡、无白外框；右按 2 次到 00:34，焦点始终留在进度条 | 本地验证通过，发布 v1.0.8 |
| S52 | **v1.0.9**：修复播放器进度条时间预览气泡文字下半被裁切——气泡改放在进度条上方独立 20dp 车道内（进度条容器高 48dp，轨道居下），深色圆角胶囊 10dp + 1dp 白描边 + 12sp/lineHeight 12sp SemiBold 白字，水平垂直居中且紧贴包裹数字，不与轨道重叠 | 模拟器 1920×1080 放大实拍：00:11 与 00:33 均完整居中显示、气泡紧贴数字且随拖点移动 | 本地验证通过，发布 v1.0.9 |
| S53 | **v1.1.0**：① 设置→播放→控制栏自动隐藏改为 `3 秒 / 5 秒 / 8 秒`，默认 3 秒，旧值自动迁移到 3；② 全项目遥控焦点重构（Apple TV / 腾讯视频规则）：`FocusBus` 增加来源焦点栈与当前 active key，点击瞬间同步记录来源；`AppState.go/back/tabTo` 返回时恢复到来源控件（Hero 播放按钮/海报/详情按钮/更新弹窗前控件）；播放器删掉 `ready`、OSD 显隐、弹窗关闭时的强制回播放暂停抢焦点，改为首次进入/首次就绪一次性默认焦点 + 隐藏时根节点承载 + 唤回恢复最后控件；播放器所有按钮与进度条补 focusKey；补 `FocusBus.clear()` 防跨页过期 pending | 模拟器 1920×1080 验证：设置 3/5/8（默认 3 秒选中）；首进播放页焦点在暂停钮；按左两次到「上一集」按 OK 后焦点留在「上一集」（不再跳播放暂停）；从播放页返回焦点回到首页 Hero「播放第 1 集」；更新弹窗关闭恢复原焦点 | 本地验证通过，发布 v1.1.0 |
| S31 | v0.8.11：修复 v0.8.10 启动即崩溃（SIGSYS/ARM syscall 422 futex_waitv 被 Android 9 seccomp 拦截）——本地重编 AAR 时 Go 按 go.mod 自动选了 1.26.0 运行时，而原可用 AAR 用 Go 1.27.5；`scripts/build-aar.sh` 固定 `GOTOOLCHAIN=go1.27.5` 并用 1.27.5 重建 AAR（armeabi-v7a libgojni.so 8,178,724B，对照原 8,177,476B），保留独立连接池/HTTP1.1 修复 | 已发布 v0.8.11 |
| S30 | v0.8.10：修复“进程内重连一直失败，必须后台清理重进”——根因是 Go SDK 共用全局 http.DefaultTransport（含 HTTP/2 连接池）与媒体下载共用 Java HttpURLConnection 进程级 keep-alive 池，断网/卡死后重建 SDK client 仍落在坏连接池上。① AAR `httptransport` 改为每个 SDK 客户端独立 http.Transport、强制 HTTP/1.1、Dial 8s / TLS 8s / ResponseHeader 12s / 总 20s；② downloadTo 设置 Connection: close + useCaches=false，每次重试全新 TCP；③ 参考腾讯视频 APK（20.7.0：主/备 `_bk` 域名、HTTPDNS+双栈域名表、NetworkCallback、RetryStrategy、TPPreloader）加 ConnectivityManager.NetworkCallback，网络恢复立刻结束退避重试，不等 6s 倒计时；④ 重试日志 `load retry #` 便于电视排查 | 模拟器实测：断网 retry #1~#3 transport failure → 网络恢复 1 秒内回调触发「正在重新连接」→ 200→解密→自动播放；在线/连播正常 | 已发布 v0.8.10 |
| S29 | v0.8.9：播放页断网/超时自动重连——① 网络失败无限退避自动重试（2s/4s/6s 循环），每次重置 SDK 客户端重建连接，网络恢复自动继续播放；② 加载中显示「解析/下载/缓冲/连接中断重试」卡片，错误卡片可按 OK 重试、返回退出；③ Repo.io 改用协程 withTimeout 取消 Go 请求（真正关掉卡死连接，替换原来不取消 Go 上下文的线程池 future）；④ 本地缓存直播清晰度显示兜底。不改连播/预取主逻辑 | 模拟器断网实测：离线进播放页显示「连接中断，4 秒后自动重试（第 3 次）」，恢复网络 14s 内自动 200→解密→播放成功；在线播放正常 | 已发布 v0.8.9 |
| S28 | v0.8.8：播放器界面按方案 A 调整——选集/清晰度(仅显示 1080P 等)/倍速(仅显示 1X、1.25X 等)/全屏(四角符号)全部移入底部悬浮玻璃坞：上行进度条+时间，下行居中「播放控制组 | 分隔线 | 功能组」；顶部只留返回+剧名胶囊（去掉右上按钮和标题里的清晰度）；本地缓存直播时从文件名推断清晰度显示。未改播放/连播/网络逻辑 | 模拟器实测：新底栏布局、1080P 显示、播放正常 | 已发布 v0.8.8 |
| S27 | v0.8.7：自动连播/下一集健壮性修复——①预取等待 join 后再检查 prefetched，成功就直接播本地文件（不再重新联网解析）；②缓存目录有当前集已解密 mp4 时直接本地播放；③分集列表为空/找不到当前集时重拉 listEpisodes 再找下一集；④增加片尾兜底检测（个别设备不回调 STATE_ENDED 时，播放头停在片尾且 playWhenReady=true 连续确认后也自动下一集）；⑤防重复触发 guard | 模拟器实测：第10集播完自动跳到第11集（预取+缓存路径）正常 | 已发布 v0.8.7 |
| S26 | v0.8.6：播放器弹窗关闭后焦点修复——倍速/清晰度/选集选项点击后弹窗关闭，原焦点节点离开组合导致遥控定位消失；新增 LaunchedEffect(popup) 在弹窗关闭且控制栏可见时把焦点还给暂停/播放按钮。同时升级弹窗默认「立即升级」焦点改为重复请求（防 Dialog 窗口刚获焦时首次 requestFocus 落空） | 模拟器实测：1.25x 倍速选择后弹窗关闭、倍速生效、暂停按钮获得焦点；升级弹窗默认焦点稳定在立即升级 | 已发布 v0.8.6 |
| S25 | v0.8.5：升级弹窗焦点修复——改为独立 Dialog 窗口（焦点/按键困在弹窗内，不再漏到主界面）；默认焦点在「立即升级」；左右键只在「立即升级/取消」间切换，上下键不移动；主窗口加全屏遮罩；按钮文案改为「立即升级」「取消」 | 模拟器实测：初始焦点立即升级、右→取消、右→回立即升级、上下不动、OK 取消关闭弹窗 | 已发布 v0.8.5 |
| S24 | v0.8.4：主题改为 Apple 系统色两套——灰色（systemGroupedBackground #F2F2F7 + 白色卡片 + label/系统灰文字 + systemRed #FF3B30）与黑色（systemBackground #000000 + #1C1C1E/#2C2C2E + systemRed #FF453A）；去彩色渐变改纯系统背景；焦点只有聚焦项纯白底黑字+放大+投影（灰色主题 1.5dp 细深灰 #636366 描边、黑色主题 3dp 白描边）；选中用 systemRed 强调色（红字/淡红底），未聚焦主按钮 systemRed 底白字，顶部页签选中红字、聚焦才白胶囊 | 模拟器截图验证灰/黑主题首页、详情焦点、播放与海报加载正常 | 已发布 v0.8.4 |
| S23 | v0.8.3：播放器遥控焦点清晰度修复——只有当前聚焦控件是纯白底黑字（放大 1.10×+投影），未聚焦的主按钮（暂停/播放）与已选项（当前集/清晰度/倍速/弹窗选中）改为半透明玻璃+白描边；解决之前暂停键永远是白底、焦点移上去只是「白色悬浮」分不清的问题（Apple TV 原版即只有聚焦项为白色实心） | 模拟器截图验证：焦点在暂停/下一集切换时仅一个白色控件；清晰度/选集等 PvBtn 同步生效 | 已发布 v0.8.3 |
| S22 | v0.8.2：修复详情/播放报错与 TV 绿屏噪点——①详情/列表页 LaunchedEffect 不再被每 10s 的 dataVersion 取消，所有 runCatching 不吞 CancellationException（消除「The coroutine scope left the composition」）；②Repo.io 加 20s 超时+超时重置 SDK 客户端，卡死连接可自愈（播放/详情无响应后重试可恢复）；③播放器 PlayerView 改用 TextureView（surface_type=texture_view），修复芝杜 Z1000 Pro 上视频画面绿屏/花屏（真机实测视频正常显示+截图正常） | 芝杜真机实测：详情正常、播放正常（新播放器玻璃控制层+视频画面正常）；模拟器复测同步通过 | 已发布 v0.8.2 |
| S21 | v0.8.1：播放器改版为 Apple TV/tvOS 26 式浮动液态玻璃控制层（按确认渲染图）——左上返回圆钮+剧名/集数/清晰度玻璃胶囊、右上选集/清晰度胶囊、底部居中 900dp 悬浮玻璃长条（细进度条+白色圆点+时间+上/下一集、±10秒、大圆播放/暂停）、右下倍速/全屏竖排玻璃胶囊；弹窗面板改玻璃圆角 24dp；焦点白胶囊+黑字+1.08×+阴影；功能逻辑不变 | 模拟器实测播放+控制层+弹窗，真机待自动更新 | 已发布 v0.8.1 |
| S20 | v0.8.0：Apple TV 风格界面（白色/黑色两套主题）+ 排行榜加载更多焦点修复——全站玻璃胶囊顶栏、Hero 大卡/竖版海报/继续观看宽卡、找剧玻璃面板、白胶囊/白描边焦点与阴影；浅色=白底白玻璃、深色=近黑底+彩色光晕+深色玻璃；设置主题改为 白色/黑色（旧灰主题迁移为白）；排行榜（含演员榜）加载更多后焦点回到上一批最后一个；顺带确认 v0.7.5 流式解密实测 24MB/331ms、10.8MB/188ms 正常 | 模拟器实测首页/找剧/排行榜/播放/双主题，真机待自动更新 | 已发布 v0.8.0 |
| S19 | v0.7.5：CENC 解密改流式（RandomAccessFile 按样本原地解密，仅读入 moov + 顺序拷贝 + 复用样本缓冲），内存峰值从整文件大小降到最大样本（几百 KB），避免 1GB 低内存电视 OOM；CPU/耗时与原实现同量级 | 编译通过，待电视播放验证 | 已发布 v0.7.5 |
| S18 | v0.7.4：找剧页改版（按用户确认的设计稿）——「找剧」标题 30→22sp，「收起/展开」并入标题行（15sp）；搜索框 330x40→310x32、搜索键 32 高、字号 13sp；筛选项芯片与行名 13→11sp、行高 13/14sp，选中项去掉红框改为纯红字加粗，行内间距 4dp/行距 1dp/分类行间 0dp/面板顶距 3dp；筛选项占屏约 28% 高，首屏可见两排海报 | 编译通过，待电视实测 | 已发布 v0.7.4 |
| S17 | v0.7.3：启动/回前台自动检查更新（每次 ON_RESUME 距上次 ≥10 分钟即查，不再 24h 节流）；有新版立即弹「发现新版本」窗口并可一键下载安装；设置页检查更新保留；上游 SDK 每 3 天自动同步 + Hermes 例行任务自动打 tag 发版 | 代码编译通过，待电视实测启动弹窗 | 已发布 v0.7.3 |
| S16 | v0.7.2：卡片网格自适应（按可用宽度算列数，每行 6 张，保持 168dp 原始尺寸不挤压，排不下换行；找剧/搜索/新剧/上新日历/我的/详情相关推荐统一用 CardGrid）；「加载更多」后焦点自动回到上一批最后一张卡片（找剧筛选、新剧推荐），不再跳到末尾 | 电视实测（6 张/行无挤压）；加载更多焦点待验证 | 已发布 v0.7.2 |
| S15 | v0.7.0：缓存机制升级（参考竞品逆向）——缓存目录升级 hgcache_v2 + 单条裁到 30 条 + 只缓存第一页；剩余空间<100MB 不写缓存/不预取；找剧筛选 48h、分集/季 6~24h TTL；冷启动预热首屏数据；播放预缓存改为剩余≤90s 才触发 + 登录态变化丢弃预取 + 退出取消；设置页新增 图片缓存统计/一键清理(普通+深度)；新增应用内更新：启动自动检查(24h)+设置页检查更新，弹窗显示版本/更新内容/下载进度，下载后拉起系统安装器（FileProvider+REQUEST_INSTALL_PACKAGES） | 模拟器验证（更新弹窗+下载+安装器已跑通） | 已发布 v0.7.0 |
| S14 | v0.6.4：图标留白加大——苹果图形缩到 74% 居中，外围底刷成纯白（无内框色差），保持 squircle 连续圆角 | 待发布 | ✅ |
| S13 | v0.6.3：应用图标四角改 iOS 风格连续圆角（squircle，超椭圆 n=5 抗锯齿蒙版，5 套 mipmap 同步处理，内容不变） | 待发布 | ✅ |
| S12 | v0.6.2 待发布：找剧页按参考图重做——标题+右上角搜索框/红底搜索按钮、右上「收起▴/展开筛选▾」、筛选面板平铺显示（体裁/画风/主题/设定/背景/推荐/受众/状态/时间，全部选项展开不折叠，选中=红框红字，焦点仍是黄框），全部体裁补一行「状态」(已完结/连载中) 实测可用；筛选结果网格在面板下方；搜索结果优先显示并带「退出搜索」；断网/刷新走缓存优先 | 模拟器通过（未发布） | ✅ |
| S11 | v0.6.2 待发布：播放器精简——去掉右侧竖排 收藏★/评论/分享/下载 四个预留按钮（TV 遥控越简单越好），保留底部控制栏（10s 快进退/播放暂停/上一集下一集/选集/清晰度/倍速/全屏） | 模拟器通过（未发布） | ✅ |
| S10 | v0.6.2 待发布：缓存改为「缓存优先 + 后台刷新(SWR)」；Cache 按菜单分目录（discover/rank/filterpanel/filter/new/series/eps/seasons/rec…）；Repo.dataVersion 每 10 秒 +1 让页面重读缓存目录、后台刷新成功后再 +1 自动刷新界面；各页面 LaunchedEffect 接入 dataVersion 且刷新不清屏、翻页后不跳回第一页；断网模拟器实测：首页/排行榜立即显示旧缓存（含过期陈旧缓存），不再卡「正在加载」 | 模拟器通过（未发布） | ✅ |
| S9 | v0.6.2 待发布：遥控焦点保持——FocusBus(name→FocusRequester) + onFocusChanged 焦点态；冷启动聚焦首页 tab；切 tab/进详情/设置/Settings 返回后焦点留在原 tab 或返回键；筛选「更多/收起」与清空历史等节点消失场景回落；实测：冷启动首页、找剧/排行榜/我的 tab 按 OK 焦点原地不动、详情返回键聚焦、返回回到原 tab、设置齿轮保持 | 模拟器通过（未发布） | ✅ 等待用户测试其他问题 |
| S8 | SDK 源码从 fork 迁入仓库 sdk/openhongguo（+ sdk/patches/hongguo-tv-sdk.patch、sdk/UPSTREAM_SHA）；scripts/build-aar.sh 改为从 sdk/ 构建；新增 .github/workflows/sdk-upstream.yml（每周一 03:00 UTC 查上游 beilunyang/openhongguo，有新提交自动同步源码→重放补丁→重建 AAR→Kotlin 编译校验→提交 main，失败自动开 issue） | CI | ⏳ 验证中 |
| S7 | v0.6.1：固定发布签名（keystore/ 入库 + gradle 兜底 + CI 兜底，之后每次发布同签名可覆盖安装）；缓存清理规则：播放缓存只留当前集+下一集、上限 1.5GB、72h 残留清理、设置页可清；页面缓存 TTL + 最多 400 条/8MB + 7 天过期清理 + 设置页可清 | 真机 v0.6.1 | ⏳ 发布中 |
| S6 | ① 页面缓存：内存+磁盘（filesDir/hgcache），发现的/热搜/榜单/筛选/新剧/详情/分集/季/相关推荐全部缓存（TTL 5~360 分钟），打开秒开、断网/失败用旧缓存兜底；② 找剧筛选按桌面客户端逆向重做：体裁 tabs(全部/真人剧/漫剧/AI剧) 切换即换筛选面板（漫剧多画风+状态行、设定87项等），每行「全部」+超过12项「更多N/收起」；③ 排行榜重做：顶部 全部/系列剧/漫剧/真人剧/AI剧/演员 tabs + 左侧榜单栏 + 右侧大图行(名次/封面/集数/热度) + 演员榜(头像/作品数/人气)；④ 抖音扫码登录落地：登录页(二维码/轮询/换会话/退出)、我的页账号区+云收藏/追更 tab、设置页入口；⑤ versionCode 改为语义化版本计算(严格递增，支持覆盖安装) | 真机 v0.6.0 | ⏳ 发布中 |
| S5 | 参考 PC 客户端（yangbin1322/hongguo-player 截图）细节美化：找剧=搜索/筛选双模式（ShortFilterPanel 9 组条件+自动重查+分页加载）；排行榜=内容分类 tabs+榜单 chips+名次徽章/热度/集数行+分页；新剧=新剧推荐/上新日历双 tab+集数/预约/热度角标卡片；我的=收藏/历史双 tab 卡片；设置=方案2 左分类+右卡片；详情=热度/播放/收藏/点赞+相关推荐；抖音扫码登录已确认可行（红果 web 扫码不可用） | 真机 v0.5.0 | ⏳ 发布中 |
| S4 | 拆包学习（HongguoTV 0.5.7）落地：清晰度上限四档 + 按解码器能力选流（HEVC 不可用选 avc）；播放页 0.75 倍速/快进退步长/画面比例/控制栏自动隐藏/单集循环/定时停止；应用内更新（GitHub Release 下载+校验+安装）；题材分类/换一批；公开 360p 预览兜底；低内存模式与封面/目录缓存 | 老盒子更稳、设置真正生效、更新不用手动下 APK | 待做（见 `docs/LEARNINGS-hongguotv-057.md`） |
| S3.5 | v0.2.0 真机反馈 5 项：焦点改「方案B 琥珀黄反色块」（浅色页+播放器统一）；播放保持屏幕常亮（拦截屏保）；选集/清晰度/倍速改为 50% 透明弹窗；详情页与播放页选集接入多季（季切换条）；倍速加 0.75x | 真机 v0.3.0 | ✅ 完成 |
| S3.6 | v0.3.0 反馈：manifest versionName 去前导 v（修「VV」）；播放时后台预缓存下一集（同清晰度，下载+解密到缓存），切下一集秒播无下载进度 | 真机 v0.3.1 | ✅ 完成 |
| S4.0 | v0.3.x 反馈：弹窗贴底通栏（选集/清晰度/倍速）；控制栏自动隐藏 5/10/不隐藏（设置可选）+ 全屏按钮（只剩影片，任意键退出）；起播缓冲 15/30/60 秒（设置可选，ExoPlayer LoadControl + 缓冲够才播）；季标签「已完结/（未更新）」+ 空季显示「敬请期待！」；下载 Range 断点续传；网络/播放出错自动重试 2 次；返回键接管（全屏→控制栏→弹窗→错误框→退出）；新应用图标 + TV banner | 真机 v0.4.0 | ✅ 完成 |
| S4.1 | v0.4.0 反馈：切集无缝（预缓存下一集后记录解析结果，切集走本地快路径、跳过网络解析与起播缓冲）；选集/清晰度/倍速面板右对齐、按内容宽度、75% 透明、字号小两号；暂停扫码登录调研（扫码页关闭） | 真机 v0.4.1 | ✅ 完成 |
| S15 | v0.7.0：缓存机制升级（参考竞品逆向）——缓存目录升级 hgcache_v2 + 单条裁到 30 条 + 只缓存第一页；剩余空间<100MB 不写缓存/不预取；找剧筛选 48h、分集/季 6~24h TTL；冷启动预热首屏数据；播放预缓存改为剩余≤90s 才触发 + 登录态变化丢弃预取 + 退出取消；设置页新增 图片缓存统计/一键清理(普通+深度)；新增应用内更新：启动自动检查(24h)+设置页检查更新，弹窗显示版本/更新内容/下载进度，下载后拉起系统安装器（FileProvider+REQUEST_INSTALL_PACKAGES） | 模拟器验证（更新弹窗+下载+安装器已跑通） | 已发布 v0.7.0 |
| S14 | v0.6.4：图标留白加大——苹果图形缩到 74% 居中，外围底刷成纯白（无内框色差），保持 squircle 连续圆角 | 待发布 | ✅ |
| S13 | v0.6.3：应用图标四角改 iOS 风格连续圆角（squircle，超椭圆 n=5 抗锯齿蒙版，5 套 mipmap 同步处理，内容不变） | 待发布 | ✅ |
| S12 | v0.6.2 待发布：找剧页按参考图重做——标题+右上角搜索框/红底搜索按钮、右上「收起▴/展开筛选▾」、筛选面板平铺显示（体裁/画风/主题/设定/背景/推荐/受众/状态/时间，全部选项展开不折叠，选中=红框红字，焦点仍是黄框），全部体裁补一行「状态」(已完结/连载中) 实测可用；筛选结果网格在面板下方；搜索结果优先显示并带「退出搜索」；断网/刷新走缓存优先 | 模拟器通过（未发布） | ✅ |
| S11 | v0.6.2 待发布：播放器精简——去掉右侧竖排 收藏★/评论/分享/下载 四个预留按钮（TV 遥控越简单越好），保留底部控制栏（10s 快进退/播放暂停/上一集下一集/选集/清晰度/倍速/全屏） | 模拟器通过（未发布） | ✅ |
| S10 | v0.6.2 待发布：缓存改为「缓存优先 + 后台刷新(SWR)」；Cache 按菜单分目录（discover/rank/filterpanel/filter/new/series/eps/seasons/rec…）；Repo.dataVersion 每 10 秒 +1 让页面重读缓存目录、后台刷新成功后再 +1 自动刷新界面；各页面 LaunchedEffect 接入 dataVersion 且刷新不清屏、翻页后不跳回第一页；断网模拟器实测：首页/排行榜立即显示旧缓存（含过期陈旧缓存），不再卡「正在加载」 | 模拟器通过（未发布） | ✅ |
| S9 | v0.6.2 待发布：遥控焦点保持——FocusBus(name→FocusRequester) + onFocusChanged 焦点态；冷启动聚焦首页 tab；切 tab/进详情/设置/Settings 返回后焦点留在原 tab 或返回键；筛选「更多/收起」与清空历史等节点消失场景回落；实测：冷启动首页、找剧/排行榜/我的 tab 按 OK 焦点原地不动、详情返回键聚焦、返回回到原 tab、设置齿轮保持 | 模拟器通过（未发布） | ✅ 等待用户测试其他问题 |
| S8 | SDK 源码从 fork 迁入仓库 sdk/openhongguo（+ sdk/patches/hongguo-tv-sdk.patch、sdk/UPSTREAM_SHA）；scripts/build-aar.sh 改为从 sdk/ 构建；新增 .github/workflows/sdk-upstream.yml（每周一 03:00 UTC 查上游 beilunyang/openhongguo，有新提交自动同步源码→重放补丁→重建 AAR→Kotlin 编译校验→提交 main，失败自动开 issue） | CI | ⏳ 验证中 |
| S7 | v0.6.1：固定发布签名（keystore/ 入库 + gradle 兜底 + CI 兜底，之后每次发布同签名可覆盖安装）；缓存清理规则：播放缓存只留当前集+下一集、上限 1.5GB、72h 残留清理、设置页可清；页面缓存 TTL + 最多 400 条/8MB + 7 天过期清理 + 设置页可清 | 真机 v0.6.1 | ⏳ 发布中 |
| S6 | ① 页面缓存：内存+磁盘（filesDir/hgcache），发现的/热搜/榜单/筛选/新剧/详情/分集/季/相关推荐全部缓存（TTL 5~360 分钟），打开秒开、断网/失败用旧缓存兜底；② 找剧筛选按桌面客户端逆向重做：体裁 tabs(全部/真人剧/漫剧/AI剧) 切换即换筛选面板（漫剧多画风+状态行、设定87项等），每行「全部」+超过12项「更多N/收起」；③ 排行榜重做：顶部 全部/系列剧/漫剧/真人剧/AI剧/演员 tabs + 左侧榜单栏 + 右侧大图行(名次/封面/集数/热度) + 演员榜(头像/作品数/人气)；④ 抖音扫码登录落地：登录页(二维码/轮询/换会话/退出)、我的页账号区+云收藏/追更 tab、设置页入口；⑤ versionCode 改为语义化版本计算(严格递增，支持覆盖安装) | 真机 v0.6.0 | ⏳ 发布中 |
| S5 | 参考 PC 客户端（yangbin1322/hongguo-player 截图）细节美化：找剧=搜索/筛选双模式（ShortFilterPanel 9 组条件+自动重查+分页加载）；排行榜=内容分类 tabs+榜单 chips+名次徽章/热度/集数行+分页；新剧=新剧推荐/上新日历双 tab+集数/预约/热度角标卡片；我的=收藏/历史双 tab 卡片；设置=方案2 左分类+右卡片；详情=热度/播放/收藏/点赞+相关推荐；抖音扫码登录已确认可行（红果 web 扫码不可用） | 真机 v0.5.0 | ⏳ 发布中 |
| S4 | 真机验收、修 bug、v1.0.0 tag → Release；应用内检查更新；探针 workflow + 远端配置 | 所有者在 Z1000 Pro 实测通过 | 待做 |
| 后续 | 扫码登录（Passport QR）、弹幕/评论、分享等（预留位转正）；备用 signer 服务 | 视接口状态与所有者需求 | 待定 |

## 5. 构建与发布

- `on: push tags v*` → job：① checkout；② JDK 17；③ 构建 openhongguo AAR（`gomobile bind`，需 Go + NDK — `ubuntu-latest` 自带 SDK，`sdkmanager "ndk;27.x"` 安装；或提前把 AAR 作为 `app/libs/openhongguo.aar` 入库避免每次编译）；④ `./gradlew assembleRelease`（`abiFilters += listOf("armeabi-v7a","arm64-v8a")`）；⑤ `softprops/action-gh-release` 上传 APK。
- 签名：首版 debug 签名可装；正式用 repo secret `KEYSTORE_BASE64`/`KS_PASS`/`KEY_ALIAS`/`KEY_PASS`；APK 同签名可覆盖升级（应用内更新用）。
- 版本：`versionName = tag`；`versionCode` 递增；`min_supported_version` 写进远端配置用于提示强更。
- 选做加速：把 AAR 产物按 release 资产缓存（`openhongguo-aar-v0.4.1-r30`），CI 优先下载，脚本回退到本地构建。
- 关键常量：`applicationId = com.bobvane.hongguotv`（避免与官方冲突），`ndk.abiFilters` 两个 ABI；不引入 arm64-only 依赖。

## 6. 真机验证流程

1. **首选 ADB**：请所有者在 Z1000 Pro 打开「设置 → 开发者选项 → USB 调试」（`persist.sys.usb.config=none` 默认关闭），告知盒子 IP；我们 `adb connect IP:5555` → `adb install -r app-debug.apk` → `adb logcat` / `adb shell screencap` 远程验证。（网络 ADB 是否可用待确认；不可用则）
2. **U 盘/文件管理器**：下载 Release 的 APK → 用 `zidoo_file` / `zidoo_apkinstaller` 安装。
3. 每阶段用真实截图/日志向所有者汇报；所有者遥控器实测签收。

## 7. 接口/签名变化的长期应对（写入工程）

1. **协议层隔离**：`protocol/` 只包 openhongguo AAR 的调用；UI 不感知接口；
2. **固定版本 + 补丁**：`third_party/openhongguo` 钉 commit（v0.4.1）+ `patches/pr30.diff`；升级走 PR；
3. **备用签名服务**：部署 `openhongguo-signer`（unidbg 跑官方 so，Docker）→ 在设置里可配 `SignerURL`（隐藏项/远端配置），内置签名失效时无需发版；
4. **远端配置**：`https://raw.githubusercontent.com/bobvane/hongguo-tv/main/config/remote.json`（`api_hosts`、开关、`min_supported_version`、`signer_url`），拉取失败用内置默认；
5. **定时探针**：原每日 `probe.yml` 已移除（fork 删除后 clone 失败；SDK 同步与发布 CI 已覆盖主链路），`poc/probe` 保留为本地手动探针，需要时按 README 用 `sdk/openhongguo` 运行；
6. **预警信号**：watch `yangbin1322/hongguo-player` 的 release、openhongguo 的 issue/PR（`gh` 每日检查，变化即提示）。

## 8. 风险

| 风险 | 影响 | 缓解 |
|---|---|---|
| 红果接口/签名再变（2026 年已变多次） | 播放空、列表空 | §7 全套；签名服务热切；快速发版（tag → APK < 1h） |
| 匿名设备被限（每设备一次/全空） | 播放失败 | 换设备重试（SDK 自带）；阶段 4 后做扫码登录 |
| CENC 加密播不了（ClearKey 兼容） | 有画面无声/黑屏 | S2 先本地 ffmpeg + ClearKey PoC；失败改本地代理解密 |
| 真机无法 ADB 调试 | 验证慢 | U 盘安装 + 截图；引导开 USB 调试 |
| 老系统 Android 9 + 32 位 | 兼容性问题 | minSdk 21 / targetSdk 34、纯 Kotlin/Compose、双 ABI；早装真机 |
| 灰色地带（非官方客户端） | 合规 | 仅自用；不绕过登录/付费/风控；不内置片段/内容 |

## 9. S1 立即执行清单（本文件批准即开工）

- [x] 建 GitHub 仓库 `bobvane/hongguo-tv`（public）+ 推送现有文档
- [x] fork `beilunyang/openhongguo` → `bobvane/openhongguo` 分支 `hongguo-tv-p30`（合入 PR#30）
- [x] 新建 Android 工程（Gradle 8.9 / AGP 8.7.3 / Kotlin 2.0.21 / Compose），白/灰主题 token、D-pad 焦点、路由
- [x] 补丁 AAR 入库（`app/libs/openhongguo-core.aar`，arm64-v8a + armeabi-v7a + x86_64）+ `scripts/build-aar.sh` 重建方法
- [x] CI：`.github/workflows/release.yml`（tag→assembleRelease→Release 资产）+ `sdk-upstream.yml`（上游 SDK 同步；早期 `probe.yml` 已移除）
- [x] 界面：首页（Hero + 热播精选 + 为你推荐）、找剧（热搜+搜索+结果网格）、排行、新剧、详情（选集/收藏/预约/下载预留）、我的（本机收藏/历史）、设置（白/灰主题）
- [x] 接协议：discover / search / hotSearch / shortRank / newReleases / getSeries / listEpisodes / resolvePlayback（真实数据）
- [x] 本地模拟器（Android 9 API 28 x86_64）实测通过；截图在 `analysis/s1-emulator-*.png`
- [ ] 所有者真机（Z1000 Pro）安装验证 v0.1.0（U 盘 / ADB）

## 10. 流程约定（沿用）

所有者在场确认制的动作（建仓库、装工具、对外发布）先做/后报在聊天里说明；每个里程碑提交 tag 并汇总「改了什么 / 验证了什么 / 剩什么」；文档同步更新。
