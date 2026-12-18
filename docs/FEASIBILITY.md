# 可行性与逆向评估：红果短剧 Android TV 版

> 阶段 0 调研产出（2026-12-18）。范围：① 逆向红果官方安卓客户端；② 解包芝杜 Z1000 Pro 最新固件看系统适配；③ 可行性结论 + GitHub Actions 出 APK 方案 + 红果接口变化的长期应对。
> 文中所有结论来自当日实际解包/读取的文件与线上探测；未验证项明确标注。

---

## 0. 结论摘要

**开发可行，但工作量的大头不在"TV 壳"，而在"协议"。**

| 模块 | 可行性 | 关键依据 |
|---|---|---|
| 官方 APK 业务接口 | ✅ 可行 | 与桌面版同源的 `novelread` 接口；纯 HTTP/JSON，端点都在 APK 字符串里；甚至部分只读接口**不签名也返回 SUCCESS**（已实测 `bookmall/tab/v1`） |
| 请求签名（metasec） | ⚠️ 唯一硬骨头 | 签名在 native `libmetasec_ml.so`（stripped、字符串加密）；桌面版作者用 Go 重写了 Gorgon/Medusa/Ladon/SDI（符号表可见，含一个 VM 解释器），是数月级逆向 |
| Z1000 Pro 系统适配 | ✅ 可行，有 3 个坑 | Android 9 / **只有 32 位 ABI** / 无 Leanback（tablet 系统）；HEVC 硬解齐全；WebView 66 太老；userdebug 可开 ADB |
| 播放（HEVC fMP4 分轨） | ✅ 可行 | 固件有 `OMX.realtek.video.dec.hevc`（4K30）、`hevc.secure`、Dolby Vision；TV 端用 Media3/ExoPlayer + 应用内本地代理即可 |
| GitHub Actions 出 APK | ✅ 常规做法 | `ubuntu-latest` + JDK 17 + Gradle，打 `armeabi-v7a` 单 ABI，Release 上传资产；打 tag 触发，和 SUB-Aggregation 一致 |

一句话：**协议验证做了，这条路就能走；建议先花 1~2 天做"签名路径 PoC"，再决定用哪条签名路线，然后才写 TV 壳。**

---

## 1. 逆向对象与方法

| 对象 | 版本 / 来源 | 完整性 |
|---|---|---|
| 红果官方 APK | `com.phoenix.read` **7.4.9.32**（versionCode 74932，2026-12-14 构建，161,714,504 字节），豌豆荚分发（与官网 applink 页面标注的 7.4.9.32 / 2026-12-15 一致） | `md5 956c9decd3abd69c47cc4cb867276a24`，与分发页 MD5 一致 |
| 芝杜固件 | Z1000 Pro 官网最新 **v6.4.42**（`Z1000-Pro_P_v6.4.42_202210181216_ota-package.zip`，768 MB，构建日期 2022-10-18） | `system.transfer.list` + `system.new.dat.br`（brotli）→ 自写 `sdat2img` 还原 1.5 GB `system.img`（ext4），`debugfs` 只读遍历 |

工具（全部临时装在 scratch，未动系统）：apktool 2.12.0、jadx 1.5.7、Temurin JRE 17（便携版）、自编译 brotli、自写 `sdat2img.py`、debugfs。

---

## 2. 官方 APK 逆向结果（7.4.9.32）

### 2.1 基本画像

- 包名 `com.phoenix.read`，应用名"红果免费短剧"；`minSdk 21`、`targetSdk 35`、`compileSdk 35`
- **单一 ABI：`armeabi-v7a`（32 位）**，125 个 native 库
- 28 个 dex（未压缩 ~280 MB）、**821 个 activity**、226 个权限声明
- 家族 SDK：TTNet/Cronet（`libsscronet.so`）、**metasec**（`libmetasec_ml.so`）、**bdturing**（风控验证码 `verify.snssdk.com` / `rmc.bytedance.com`）、Tinker 热修复、Mira/Pangle 插件化、Lynx 动态 UI、**ttmplayer / uniplayer / ByteVC1 解码器**、HMS/AGC 推送、微信/微博/QQ 登录、支付宝/财付通支付
- **无 Leanback**：不是 Android TV 应用；`ro.build.characteristics=tablet` 的系统也不认 Leanback 主题，纯粹普通 Android 应用

### 2.2 与 TV 适配直接相关的 Manifest 发现

| 项 | 值 | 对 TV 的含义 |
|---|---|---|
| `uses-feature android.hardware.sensor.stepcounter` | **`required="true"`** | Play 商店会过滤无计步器设备；**侧载安装不受影响** |
| 屏幕方向 | `portrait` ×194，`behind` ×143，`locked` ×64，`landscape` 仅 5 | 官方 App 主竖屏，直接装到 TV 上体验会很差（这是做 TV 版的理由） |
| `usesCleartextTraffic` | `true` | 明文流量允许（对复刻客户端无影响） |
| deep link | `dragon8662://`、`snssdk1967://`、`dragon1967://` | 分享链接格式，桌面版也解析这套 |
| `QUERY_ALL_PACKAGES`、`REQUEST_INSTALL_PACKAGES` | 有 | 官方 App 能做应用内自更新/拉装其他包 |

### 2.3 网络协议（与桌面版 hongguo-player 同源）

**应用标识**（字符串里可见）：
```
aid=8662  app_name=novelread  version_code=74932  version_name=7.4.9.32
device_platform=android  os=android  host_abi=arm64-v8a  dragon_device_type=phone
```
**域名**：
- 业务：`api5-normal-sinfonlinea.fqnovel.com`、`api5-normal-sinfonlineb.fqnovel.com`、`api5-normal-sinfonlinec.fqnovel.com`、`api5-normal-lq/lf/hl.fqnovel.com`、`api3-normal-*.fqnovel.com`（同一组镜像，客户端随机/轮询）
- 设备注册：`https://log.snssdk.com/service/2/device_register/`
- 配置/设置：`is.snssdk.com/service/settings/v3/`、`rc.zijieapi.com/seclink/setting/v1`、`polaris.zijieapi.com`
- 风控/验证：`verify.snssdk.com`、`verify.zijieapi.com`、`rmc.bytedance.com/verifycenter/captcha`
- 登录（Passport）：`/passport/web/get_qrcode/`（扫码）、`/passport/web/auth/bind_with_mobile_login/`（手机号）

**主要业务接口**（APK 字符串中确认，节选）：
- 视频流相关：`/novel/player/multi_video_model/v1/`、`/novel/player/multi_video_model/{dr_scene}/v1/`、`/novel/player/multi_video_detail/v1/`、`/novel/player/multi_video_model/preload/v1/`、`/novel/player/multi_video_detail/preload/v1/`、`/reading/bookapi/video_tab/multi_video_model/v{version}/`、`/reading/bookapi/video_tab/multi_video_model/v1/`
- 剧集/书籍：`/reading/bookapi/bookmall/tab/v1/`、`/reading/bookapi/bookmall/cell/change/v1/`、`/reading/bookapi/bookmall/tab/v1/`、`/reading/bookapi/search/suggest/v/`、`/reading/bookapi/search/tab/v`、`/reading/distribution/category/landpage/v1/`、`/reading/distribution/book_pack_fields/v1/`、`/reading/bookapi/common_ab_result/v1/`
- 书架/历史/进度：`/reading/bookapi/bookshelf/video/list/v/`、`/reading/bookapi/bookshelf/video/update/v/`、`/reading/bookapi/read_progress/upload/v/`、`/reading/bookapi/read_progress/list/v/`、`/reading/bookapi/read_history/list/v/`、`/reading/bookapi/read_history/update/v/`
- 互动：`/novel/commentapi/comment/{list,add,del,do_action}/v1/`、`/novel/commentapi/reply/{list,add}/v1/`、`/reading/ugc/action/mget/v`、弹幕 `/novel/commentapi/...`
- 账号：`/novel/account/v1/info/`、`/novel/account/v1/vip/info/`、`/novel/account/v1/readtime/report/`
- 分享：`/reading/user/share/short_url/`、`/novel/articleapi/relation/get_user_action/v1/`

**请求签名（核心难点）**：
- 签名由 `com.bytedance.mobsec.metasec.ml.*`（`MSManager`/`MSConfig`/`MSB`/`MSC`）调用 native 库 `libmetasec_ml.so` 完成；该 so 3.3 MB、**ELF32 ARM、stripped、只有 `JNI_OnLoad` 一个导出符号（动态注册）**，字符串被加密/混淆，`strings` 拿不到表头名。
- 相关协议头在二进制里可见：`x-metasec`、`x-metasec-mode`、`x-metasec-bypass-*`、`X-Khronos`、`X-SS-Stub`、`X-HcT`、`x-tt-token`、`X-TT-LOGID`；桌面版 Go 二进制里另有 `X-Argus`、`X-Ladon`。
- 风控：`bdturing` 验证码（`verify.snssdk.com` / `rmc.bytedance.com`），触发时需要人机验证（页面会在"风控验证"时提示去手机端完成）。

**线上探测实测（2026-12-18，经代理）**：
- ✅ `GET /reading/bookapi/bookmall/tab/v1/?aid=8662&device_platform=android&app_name=novelread&version_code=74932...` **无签名直接返回 `{"code":0,"message":"SUCCESS",...}`**（含"小说/短剧"Tab 数据）。
- ↩️ `POST /novel/player/multi_video_model/v1/` 无签名 200 但空响应体（缺参数/缺签名/缺设备态）。
- ❌ `log.snssdk.com/service/2/device_register/` 经代理 SSL 握手失败（`SSL_ERROR_SYSCALL`）——该域名可能需国内直连或分域名处理；设备注册请求本身也需要签名参数。

### 2.4 登录

- Passport 扫码：`/passport/web/get_qrcode/`（二维码 → 手机红果扫码确认）。桌面版用的就是这条路；TV 端用"电视上显示二维码 + 手机扫"体验合适。
- 先做匿名设备（不登录）即可看剧；登录后才有书架/收藏/历史同步。与你在 **阶段判断** 一致：**先匿名跑通播放，登录以后加**。

### 2.5 播放链路

- 官方：`/novel/player/multi_video_model|multi_video_detail` → 清晰度列表 + 视频/音频**分离的 fMP4 分轨**（`init` 段 + `index.json` 分片索引 + `seg?start=&end=` 按需分段）；编码 **HEVC（ByteVC1）**，官方 App 自带 `libByteVC1_dec.so` / `libttmplayer.so` / `libuniplayer.so` / `libttffmpeg.so`。
- 桌面版（Go）：拉了清晰度列表 → 起本地 HTTP 服务 `/video/video/{quality}/...`、`/audio/...` → Vue 前端用 MSE 的 `SourceBuffer` 逐段 append（`init` + `seg` 分段），并用 `ffmpeg.exe` 或系统 HEVC 扩展兜底解码。
- TV 端对应做法：**ExoPlayer(Media3) 自定义 `DataSource`/本地代理**把 `init`+`seg` 转成可分片的 fMP4（或应用内起一个 localhost HTTP 服务做 HLS/分片中转），解码交给 `OMX.realtek.video.dec.hevc`。

### 2.6 逆向难度与"签名"怎么破（关键判断）

**桌面版 hongguo-player 的 Go 符号表未剥离**（二进制完整保留函数名），直接暴露了它实现协议的全貌，这本身是这次逆向最有价值的发现：
```
hg-go/pkg/metasec  (*Client).Call/exchange/acquire/deviceProfile/sessionKey
hg-go/pkg/sign     (*Signer).Sign / buildGorgon / buildMedusa / AppProfile / TuneBranch / Values.Headers
hg-go/pkg/crypto   BuildMedusaV5 / BuildMedusaFor / AdvanceSessionLadon / EncodeSDI / DecodeSDI /
                   Field13Image / f13vm(alu/branch/immediate/runTable...) ← 一个虚拟机解释器
hg-go/pkg/register ComputeKhronosHeaders / Identity / PureSigner / BuildQuery / BuildPayload
hg-go/pkg/device   AppParams / Profile.Container / Header / UserAgent / GenerateProfile / HardwareTemplate
hg-go/pkg/hgapi    80+ 方法：Recommend/Feed/Category/Rank/Search/SeriesDetail/VideoModel/PlaySources/
                   DashVideoModel/PlayStruggle/PlayRace/sessionPlay/spareHosts/Comments/Danmaku/Favorites/
                   History/Bookshelf/Reserve/Follow/AccounInfo/...（完整 API 封装）
hg-go/pkg/netx / dohdial   多节点、DoH、代理、APINodes、AutoDNS
hg-go/pkg/remotecfg        远端配置（Bool/JSON/Set/Snapshot）← 接口变化应对机制
hg-go/pkg/updproto, store, media, service  更新协议/本地库/媒体/本地服务
```
含义：
1. **业务接口层**（列表、详情、播放源、评论、书架…）是纯 JSON HTTP，没有加密体，只是"要带正确的签名头和设备身份"。这一层复刻成本低。
2. **签名层**是真正的壁垒。桌面版作者把它**用 Go 重写**了一遍：Gorgon（X-Gorgon 系列）+ Medusa（X-Argus 系列）+ Ladon + SDI 设备身份 + 甚至实现了 `f13` 的**虚拟机解释器**（Field13Image / f13vm）。这不是几天能复刻的东西，且每换一次签名版本就要重来。
3. **三条可行路线**（按建议优先级）：
   - **路线甲：复用官方 `libmetasec_ml.so` 当黑盒**。因为只需要 32 位 ARM（Z1000 Pro 正是 32 位），我们可以在自己 APK 里放同名 Java 包类（`com.bytedance.mobsec.metasec.ml.*`）+ 官方 so，通过 JNI 调它生成签名。需验证：so 是否校验宿主包名/签名/APK 完整性（官方有 `AppProfile`/完整性校验，未验证）；多 dex 加载/同包名冲突如何处理。**这是最快的路，但属于"带官方闭源组件"，合规上更灰，需你认可。**
   - **路线乙：把协议层做成"侧车（sidecar）"**。在 NAS（或你局域网内某台常开设备）跑一个本机协议服务（可以是 Linux 版 hongguo-player 同款实现思路，或直接用你的 Mac/PC 上的桌面版当协议端），TV APK 只做 **Leanback 风格 UI + 播放器 + 遥控**，通过局域网 HTTP 拿 JSON + 播放源。优点：**红果接口一变，只改 sidecar，TV 壳不用重发**；缺点：依赖局域网里有一台常开设备，不是"单 APK 自足"。
   - **路线丙：自研签名（复刻 Gorgon/Medusa/Ladon）**。最体面、最自足，但按桌面版作者投入看是**数月级**且要持续对抗版本更新，我不建议作为第一步。
4. 另外：**`remotecfg` 思路值得抄**——桌面版已经做了"远端配置"，即接口域名/参数/开关放远端，客户端拉取。这正是你问的"红果源变化怎么解决"的一部分。

---

## 3. 芝杜 Z1000 Pro 固件（v6.4.42）逆向结果

### 3.1 系统画像（来自 `system/build.prop`、`vendor/build.prop`、OTA metadata）

| 项 | 值 |
|---|---|
| Android | **9**（PPR1.180610.011），**API 28**，`userdebug`，`test-keys` |
| 构建时间 / 安全补丁 | 2022-10-18 / **2018-08-05**（很旧） |
| CPU ABI | **`armeabi-v7a,armeabi`，`abilist64` 为空 → 纯 32 位用户态** |
| 机型 | `ro.product.model=Z1000 Pro`，board `mjolnir`，platform `thor`（Realtek RTD1619DR） |
| 系统特征 | `ro.build.characteristics=tablet`、`tablet_core_hardware.xml`、**无 Leanback**、Zidoo 自家桌面 `com.zidoo.cnc`（zidoo_ui.apk） |
| 显示 | `ro.sf.lcd_density=240`（hdpi），`vendor.display-size=3840x2160`，Dolby Vision 支持（`ro.vendor.rtk.dovi.support=1`） |
| 图形 | OpenGL ES 3.1（196610），`libzidoo*` 等自家库 |
| 预装 | zidoo_apkinstaller、zidoo_share、zidoo_file、zidoo_poster、zidoo_ota 等 40+ 自家 app；无 GMS |
| WebView | `com.android.webview` **66.0.3359.158**（Chrome 66，2018 年） |
| ADB | `ro.debuggable=1`、`ro.adb.secure=1`，`adbd --root_seclabel=u:r:su:s0`；但 `persist.sys.usb.config=none` → **默认关闭，需在开发者选项/USB 调试开关打开**（userdebug 理论上可 `adb root`） |
| 蓝牙/网络 | 有 WiFi/BT/以太网；有 `rtk_features.txt` 等 Realtek 特性 |
| 未知来源安装 | 有 `zidoo_apkinstaller`（`com.zidoo.usb.install`）+ 文件管理器，实际侧载可行性高（需真机确认开关） |

### 3.2 编解码（决定能不能播红果的 HEVC 分轨）

`vendor/etc/media_codecs_rtk_video.xml` + `media_codecs_rtk_video_dv_secure.xml`：
- `OMX.realtek.video.dec.hevc`（`video/hevc`）：最大 `4096x2208`，`4K30 / 1080p120 / 720p240`，`adaptive-playback`、`tunneled-playback`，并发 2
- `OMX.realtek.video.dec.hevc.secure`（secure 版）、`OMX.dolby.vision.dvhe.{stn,dtr,st}.secure`
- 音频：AAC/Opus/FLAC/MP3 等 Google+RTK 解码器齐全；`media_codecs_rtk_audio*.xml`
- 结论：**硬解 HEVC 没问题**（1080p 竖屏短剧绰绰有余）。风险在 ExoPlayer/Media3 对 Android 9 + OMX 的兼容（一般 OK，需要在真机验证 fMP4 分片 seek/切换清晰度）。

### 3.3 遥控器按键（`vendor/usr/keylayout/venus_IR_input.kl`）

- `DPAD_UP/DOWN/LEFT/RIGHT`、`DPAD_CENTER`(352)、`BACK`、`HOME`、`MENU`(357)、`SEARCH`(372)、`INFO`(358)
- 媒体键：`MEDIA_PLAY_PAUSE`、`MEDIA_STOP`、`MEDIA_REWIND`、`MEDIA_FAST_FORWARD`、`MEDIA_PREVIOUS`、`MEDIA_NEXT`
- 数字键 0-9、`PAGE_UP/PAGE_DOWN`、`VOLUME_*`、`APP_SWITCH`
- 另有 `Vendor_005d_Product_0002.kl`（含 `MENU`、`TV_INPUT`、`INFO` 等）和 BT 遥控 kl（`BTRCU2.kl`、`ruwido_BLE.kl`）
- 结论：**遥控器能提供完整的 D-pad + 播放/暂停/快进快退 + 菜单/信息键**，TV 版交互（上下切集、OK 暂停、长按快进、菜单呼出剧集列表、返回退出）**都能用标准 KeyEvent 实现，不需要 Leanback**。

### 3.4 对开发的具体约束与坑（重点）

| 坑 | 事实 | 影响 / 对策 |
|---|---|---|
| **① 只有 32 位** | 系统 `abilist64` 为空；官方 APK 也只有 `armeabi-v7a` | 我们的 APK 必须打 `armeabi-v7a`（`abiFilters "armeabi-v7a"`）；不能引入 arm64-only 的 native 库；Kotlin/Java 无影响；Media3 纯 Java OK |
| **② 不是 Android TV 系统** | `characteristics=tablet`，无 `android.software.leanback`，桌面是 Zidoo 自家 `com.zidoo.cnc` | 不能用 `LEANBACK_LAUNCHER` 入口（Zidoo 桌面不显示）；用普通 `LAUNCHER` + 自己实现焦点/按键（`onKeyDown` + 焦点高亮）；`minSdk 21 / targetSdk ≤ 28` 最稳（`targetSdk 35` 在 API 28 可装可跑，但避免使用 API 29+ 行为） |
| **③ WebView 只有 66** | `webview.apk` 66.0.3359.158 | **不能做 H5 壳**（现代前端在 Chrome 66 上会挂）；原生 View/Compose 都不依赖 WebView（用 Compose 要注意 minSdk 与字节码） |
| **④ 老系统/老补丁** | Android 9、补丁 2018-08、`test-keys`、`userdebug` | TLS 1.2 可用、1.3 不支持；证书库老；对"现代 HTTPS"没问题（fqnovel 是 TLS1.2）；但要小心 `CONMON` 等新算法；系统本身安全风险高（仅自用无妨，别存重要账号） |
| **⑤ 没有 GMS** | 无 Play Services/商店 | 自更新走 GitHub Release（`REQUEST_INSTALL_PACKAGES` 或让用户手动下 APK）；不要用 Firebase/Push |
| **⑥ ADB 默认关** | `persist.sys.usb.config=none`，`ro.adb.secure=1` | 真机验证需要你开一次"USB 调试"；之后我可以 `adb connect <ip>`（网络 ADB 需确认是否有 `adb tcpip` 能力）— 待真机测试 |
| **⑦ 横竖屏** | 系统 `ro.sf.lcd_density=240`、`config.override_forced_orient=true` | TV 是横屏 16:9，红果短剧是竖屏 9:16。两种呈现：竖屏内容居中 + 两侧跑马灯/黑边（推荐），或做成"横屏剧场"（如果红果有横屏版本/漫剧）。需要在 UI 上做选择 |

### 3.5 固件层面的其它观察

- 系统分区 `system.img` 1.5 GB、可读 ext4；OTA 用 Realtek `write_raw_rtkimage_emmc` + `block_image_update`，`secure_boot=0`（config.txt）→ 系统层不设防，**理论上可 root/改系统**（不建议动，风险大且没必要）。
- `ro.vendor.nrdp.modelgroup=SHIELDANDROIDTV`（Realtek 的 NRDP 设备特征，说明底层有 "Android TV 兼容" 的痕迹），但 **framework 仍是 tablet 形态**（无 leanback feature）——以实测为准：真机上 `pm list features` 是否含 `android.software.leanback` 待确认（我没在系统里看到该 permission xml，判定为无）。
- 系统里有 `libzd_airplay_play.so`、`sambaserver`、`raat_server` 等 Zidoo 媒体功能；与我们的 TV 应用不冲突。

---

## 4. 可行性判定（综合）

### 4.1 能做的部分

1. **TV 原生壳（2–3 周量级）**：普通 Android 应用 + D-pad 焦点 + 竖屏全屏播放器（Media3/ExoPlayer + 本地代理转分片）+ 列表（推荐/分类/搜索/排行/详情/选集）+ 历史/收藏本地库（Room/SQLite）。**没有技术不确定性**（除了 32 位约束与 API 28）。
2. **播放（1–2 周）**：`multi_video_model` → 清晰度 → 视频/音频 fMP4 分轨 → 应用内 localhost 代理（`init`+`seg` 转 `index` 可寻址）→ Media3；HEVC 硬解。桌面版逻辑（Vue `jR` 类 MediaSource 管线）可以直接照抄思路。
3. **接口层 + 设备注册（3–5 天，待 PoC）**：设备注册接口（`device_register`）+ 签名头 + 设备/参数（`device_id`/`iid`/`cdid`/`openudid`/`user_agent` 等）；剩下就是普通 HTTP 调用。

### 4.2 不确定的部分（必须在阶段 1 用 PoC 定论）

| 问题 | 验证方式 | 失败后的退路 |
|---|---|---|
| 匿名设备注册在 2026-12 是否仍可用（不登录能否播） | 用桌面版同一套参数签名发 `device_register`，看返回码 | 用"手机号/扫码登录"；或用桌面版已注册的 `device.json` 结构 |
| `libmetasec_ml.so` 能否被第三方 APK 直接加载并产出有效签名 | 32 位测试 APK 内嵌该 so + 同名 Java 壳，线上打一次真实接口 | 路线乙（sidecar）或路线丙（自研签名） |
| 签名版本（Gorgon/Medusa/Ladon）哪一个当前生效 | 用 A 方案生成 -> 看是否 200/校验失败 | 从桌面版二进制/官方 APK 提取当前算法族参数 |
| `log.snssdk.com` 经代理能否访问（实测 SSL 握手失败） | 在国内直连网络（你的 Mac/路由器）测试 | 换域名/加白名单/DNS 处理（桌面版 `dohdial` 有全套） |
| Z1000 Pro 真机：开 ADB、安装第三方 APK、HEVC 分片播放 | 你开 USB 调试后我 `adb connect` 检查 | 靠 U 盘 + zidoo_apkinstaller 安装 |

### 4.3 风险（非技术）

- **灰色地带**：非官方客户端，不含盗版内容、不绕过付费/广告/风控——只做"带签名的普通客户端"。但二次分发官方 `.so`（路线甲）在著作权上更有争议（建议只用于个人自用，不发布）。
- **长期维护**：红果接口/签名会变；一次变更可能几小时到几天（若签名换代，可能要等社区/桌面版更新后才能跟进）。

---

## 5. GitHub Actions 构建 APK 方案

**背景**：NAS 上没有 JDK/Android SDK（也不建议装）；本地只用于逆向与验证。APK 全部在 GitHub Actions 上构建。

### 5.1 流程（和 SUB-Aggregation 同样的习惯）

```
bump version → git tag vX.Y.Z → push tag
  → GitHub Actions: ubuntu-latest (自带 Android SDK) + JDK 17 (temurin)
  → ./gradlew :app:assembleRelease (或 assembleDebug 首版)
  → gh release create / softprops/action-gh-release 上传 APK
  → 用户在 Z1000 Pro 上下载/安装 APK
```

`.github/workflows/release.yml` 关键点：
```yaml
on:
  push:
    tags: ['v*']
jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with: { distribution: temurin, java-version: 17 }
      - uses: gradle/actions/setup-gradle@v4
      - run: chmod +x gradlew && ./gradlew assembleRelease --no-daemon
        env: { SIGNING_KEYSTORE_B64: ${{ secrets.SIGNING_KEYSTORE_B64 }}, ... }
      - uses: softprops/action-gh-release@v2
        with: { files: app/build/outputs/apk/release/*.apk }
```

- `ubuntu-latest` 预装 Android SDK（build-tools / platform 34/35）；若缺 platform 用 `sdkmanager "platforms;android-34"` 补
- **`defaultConfig.ndk.abiFilters += "armeabi-v7a"`**（或不开 NDK，纯 Java/Kotlin）。minSdk 21（或 23/28），compileSdk 34/35
- 签名：首版可用 debug keystore；正式版用 repo secret 存 base64 keystore（`KEYSTORE_PASSWORD`/`KEY_ALIAS`/`KEY_PASSWORD`）
- 缓存 Gradle 依赖缩短构建（`gradle/actions/setup-gradle` 自带）
- 首版建议 `assembleDebug` 快速验证链路，再切 release
- 依赖库注意 **不要引入需要 arm64 的 AAR**（Media3 纯 Java；若用 `exoplayer-ffmpeg` 等 native 扩展则不行）

### 5.2 真机安装/验证

- 首选：你在 Z1000 Pro 上打开开发者选项 → USB 调试 → 我 `adb connect <盒子IP>:5555`（若 Zidoo 支持网络 ADB）→ `adb install -r`、`adb logcat`、`adb shell screencap`
- 备选：盒子装 GitHub Release 的 APK（浏览器/文件管理器 `zidoo_file` → 安装），或 U 盘
- 版本更新：APK 拉 GitHub Release 最新 tag（应用内"检查更新"→ 下载 → `ACTION_VIEW` 触发安装），先不做自动静默安装

---

## 6. 红果"源"变化怎么应对（长期维护策略）

把变化面拆成 6 种，各自有对策（部分已由桌面版验证过）：

| 变化类型 | 典型表现 | 对策 |
|---|---|---|
| ① 域名/入口变更 | `api5-normal-*.fqnovel.com` 换前缀、加的域名 | **多域名列表 + 轮询/竞赛**（桌面版 `netx.APINodes`/`callPlayRace`/`callSpareHosts`）；域名列表做成**远端配置** |
| ② 接口路径/参数变更 | 路径加版本号、参数改名、加必填项 | **把接口封装集中在一层**（类似 `hgapi` 的 80 个方法）；字段级容错（未知字段忽略、缺失字段降级）；**远端配置里放路径模板与默认参数**（`remotecfg` 思路） |
| ③ 签名换代（metasec） | 头名/算法版本变（Gorgon→Medusa→Ladon…） | 最痛。按路线选择：甲（复用 .so）→ 只需换新 so；乙（sidecar）→ 改 sidecar 更新；丙（自研）→ 需要跟进新算法。**监控：一旦 200 但空/报码，立即定位签名问题** |
| ④ 风控/验证码 | 触发 `bdturing`（"风控验证"提示） | 降低请求频率、模拟真实设备参数（设备档案见桌面版 `device` 包）、出现验证时引导用户手机端完成；不要做绕过 |
| ⑤ 内容结构变（字段/枚举） | 剧集/清晰度/分集数据结构变 | 解析层强容错；UI 只依赖稳定子集；升级可发版（CI 1 小时内） |
| ⑥ App 强制升级/接口版本参数 | `version_code` 太老被拒 | 版本参数（`version_code/version_name/host_abi/...`）**配置化+可热更**（桌面版 `custom_device`），甚至允许"伪装成最新版"的参数覆盖 |

**系统工程手段（这是答案的核心）**：
1. **分层**：`协议层`（域名/签名/设备/接口）与 `UI/播放层` 完全解耦，协议层做成独立模块（Kotlin 库或 sidecar 服务）。
2. **远端配置（可热修）**：App 启动拉一个 JSON（放 GitHub Release/raw 文件或你自己的静态托管），字段：`api_hosts`、`paths`、`default_params`、`ua`、`version_code`、`feature_flags`、`min_supported_version`。只改配置、不发 APK 就能应对 ① ② ⑥ 的大部分变化。配置带 `rev`、签名/校验、失败回退内置默认值（桌面版 `remotecfg` 同款）。
3. **监测**：GitHub Actions **cron 定时探测**（每天/每小时）打几个关键只读接口 + 一次"取播放源"流程；失败 → 开 issue/通知（可接你的微信推送/邮件）。探针复用 App 的协议层（同一份代码），失败能尽早发现。
4. **快速发布通道**：改协议层 → 打 tag → CI 出 APK（<1 小时）；`min_supported_version` 在远端配置里，可强制升级。
5. **多版本并存/回滚**：Release 保留历史版本；APK 内自带上一版 fallback 配置。
6. **设备身份资产**：注册好的 `device.json`/`iid`/`device_id`/cookie 持久化在应用私有目录（`Context.filesDir`），不要每次重注册（降低风控）。
7. **不要做**：抓取/缓存整片、绕广告/绕登录、批量注册设备——那会让风控升级、也改变项目性质。

---

## 7. 下一步（待你拍板）

1. **签名路线**：甲（复用官方 `libmetasec_ml.so`，单 APK 自足、最灰）／乙（NAS/局域网 sidecar，TV 壳干净、协议变化不改 APK）／丙（自研签名，最久）。我建议 **先做 1-2 天的 PoC 验证甲 是否可行**，不行再落乙——丙作为长期选项。
2. **真机通道**：能否在 Z1000 Pro 上打开 USB 调试（或告诉我盒子的 IP，我试 `adb connect`）；不能的话就用 U 盘/文件管理器安装。
3. **首版范围**（建议）：竖屏全屏播放 + 自动连播 + 推荐/分类/搜索 + 本地历史；先不做登录/弹幕/评论。
4. 后续：你批准后我写 `docs/PLAN.md`（阶段、验收、工期），然后开始 PoC。

---

## 附：本次逆向的证据文件（scratch，临时）

- `/vol1/hermes/cache/scratch/hg-apk/` — `hongguo.apk`（官方 7.4.9.32）、`apktool_out/AndroidManifest.xml`（解码 manifest）、`dex/`、`all_strings.txt`（dex 字符串全表）、`libs/lib/armeabi-v7a/`（含 `libmetasec_ml.so`）、`jadx_out/`（jadx 反编译，可选）
- `/vol1/hermes/cache/scratch/zfw/` — `z1000pro_v6.4.42.zip`、`system.img`/`vendor.img`、`sdat2img.py`、`rtk_video.xml`、`system/build.prop`
- `/vol1/hermes/cache/scratch/hg-probe/` — `hongguo-player` v1.2.38 桌面版二进制及 `all.txt`（Go 符号/字符串）
- scratch 目录按策略 24 小时无访问会清理；需要长期留存的证据（manifest、build.prop、符号表摘要）请让我拷到项目 `analysis/` 下。
