# 登录 / 扫码登录 调研（2026-12-19）

目标：TV 端支持红果账号登录（扫码为主，手机号验证码为备选），登录后同步收藏/观看历史/续播位置。
本文只记录**已验证的事实**与**待验证项**，未做任何账号操作。

## 1. 现状

- 我们用的 openhongguo AAR 是**纯匿名**的：`DeviceProfile` 只有游客字段（`TTReq`、`store-region`、`install_id` 等），没有 session / uid / Cookie 注入接口，`Client` 也没有 login 相关方法。
- 官方 APK 里的登录相关线索（`all_strings.txt`）：
  - 抖音开放平台 OAuth 扫码：`https://open.douyin.com/oauth/get_qrcode/`、`https://open.douyin.com/oauth/check_qrcode/`（还有 `open-client.douyin.com/passport/open/*`、`/passport/open/scan_qrcode/`、`/passport/mobile/confirm_qrcode/`）。
  - 开放平台 client_key：`awhrxjuqewhhyckk`（红果/番茄）、`awikua6yvbqai0ht`。
  - 设置项键：`scan_qr_login_config`、`scan_qr_code_login_title`、`WEB_LOGIN`、`novel_web_login`、`KEY_FORCE_QR_LOGIN`。
- 参考实现（开源，已读过源码）：
  - `N3urda/hongguoTV` → `kotlin-tv/core/.../WebLogin.kt`：**红果官网（hongguoduanju.com）Passport 网页版扫码登录**，完整可用流程（见下）。
  - `jycao2/hongguoTV` → `Passport.kt`：登录后 `cookies`（含 `sessionid`/`sessionid_ss`）直接作为 `Cookie` 头发给 `api5-normal-lq.fqnovel.com`，并带 `Passport-Sdk-Version: 5051452`（`/passport/` 路径）或 `6031190`。
  - `aston314/hongguo-tv` → `core/cmd/hongguotv/passport_client.go`、`account_qr.go`：App 版 passport（`api5-normal-lq.fqnovel.com` + 7.3.5.32 签名）+ 手机验证码登录（`/passport/mobile/send_code/v1/`、`/passport/mobile/sms_login/`，手机号/验证码做 XOR-5 十六进制 `mix` 编码）。
  - `N3urda/hongguoTV` 的 `docs/ACCOUNT_SYNC.md`（2026-09-22）当时结论是"没接通"：担心抖音 OAuth 的 scope 不含红果收藏/进度。现在他们已有 `WebLogin.kt`（官网扫码），说明走**官网网页登录拿 sessionid** 这条路是通的。

## 2. 已在本机实测（NAS，2026-12-19）

Base：`https://hongguoduanju.com`（红果官网，和公开 360p 预览同一个域）。

公共 query 参数：`aid=513755&passport_jssdk_version=3.4.10&passport_jssdk_type=normal&account_sdk_source=web&is_from_ttaccountsdk=1&language=zh`，头带 `Referer/Origin: https://hongguoduanju.com`、浏览器 UA。

1. **取二维码** `GET /passport/web/get_qrcode/?next=https%3A%2F%2Fhongguoduanju.com%2F`
   → `200 {"message":"success","data":{token, qrcode:"data:image/png;base64,...", expire_time, qrcode_index_url, copywriting}}`
   - 同时下发 cookie `passport_csrf_token` / `passport_csrf_token_default`（后续请求要带 `x-tt-passport-csrf-token: <passport_csrf_token>`）。
   - `copywriting` 文案：**"请使用已登录账号的设备扫码，为保障账号安全，请使用「抖音 APP」扫码验证"** → 手机用抖音 App 扫。
   - 实测：200，token `bbcaa6dc…_lf`，二维码 PNG base64 约 29 KB，`expire_time` 为 unix 秒。
2. **轮询状态** `GET /passport/web/check_qrconnect/?next=…&token=<token>`（带 CSRF 头）
   → `{"message":"success","data":{"status":"new","error_code":0}}`
   - 状态：`new`（等待扫码）/ `scanned`（已扫待确认）/ `3`|`confirmed`（已确认，返回 `redirect_url`）/ `5`|`expired`（过期）。
3. **完成登录**：status=confirmed 时取 `data.redirect_url`，**在 hongguoduanju.com 域内跟随 302（≤5 次）**，服务端会 Set-Cookie 下发 `sessionid` / `sessionid_ss` 等登录态 cookie。
4. **取账号信息** `GET /passport/account/info/v2/`（带登录 cookie）→ 校验登录成功；把 hongguoduanju.com 域下所有有效 cookie 拼成 `Cookie: k=v; …` 字符串即"凭据"。
5. **手机号验证码登录（备选）**：`POST /passport/web/send_code/`（`mobile=mix("+86 1xx")`, `type=mix("24")`, `mix_mode=1`, `fixed_mix_mode=1`）→ `POST /passport/web/sms_login/`（`mobile/code` 同样 mix，`login_only=true`）；`mix` = 每个 UTF-8 字节 `^ 0x05` 后转十六进制。风险：可能触发滑块验证（错误码 1102，提示改用扫码）。

## 3. 登录后 API 怎么带身份（待实测确认）

- 参考实现做法：把登录得到的 cookies（去掉 `install_id`）放进 `Cookie` 头，连同匿名设备 cookie（`ttreq`、`store-region`、`odin_tt`）一起发给 `api5-normal-sinfonlinea.fqnovel.com`；部分接口带 `Passport-Sdk-Version` 头；请求体/query 里把 `user_is_login` 由 0 改 1（部分接口有该参数）。
- **我们 AAR 的现状**：`openhongguo` 的 `DeviceProfile` 只发游客 Cookie（`passport_csrf_token=; store-region=…; install_id=…; ttreq=…`），没有"已登录会话"概念；`sdk` 里也没有任何 user/书架/历史接口。
- 所以要接通，需要在 `bobvane/openhongguo` fork（`hongguo-tv-p30` 分支）里加：
  1. `DeviceProfile` 增加 `SessionCookies map[string]string` / `UID`，请求时合并进 Cookie（登录态优先，匿名游客字段保留）；
  2. 新接口（按实际探测结果取舍）：`userInfo`（`/reading/user/info/v…` 或 `/passport/account/info/v2/`）、书架/收藏列表与增删、观看历史与进度上报（读/写）；
  3. 绑定层 `Client` 暴露 `loginSession` / `setSession` / `logout`，Kotlin 侧用 `SharedPreferences` 持久化（不加密存放，退出即清）。
  - 重建 AAR 需要 NDK + gomobile（NAS 无 NDK → 走 GitHub Actions workflow 编 `openhongguo-core.aar`，再提交回仓库，和现在 `scripts/build-aar.sh` 一致）。

## 4. 建议的产品方案（TV 端）

- 入口：`我的` 页顶部「未登录 · 扫码登录」按钮 → 弹层（50% 透明，贴底/居中均可，照现有风格）：
  - 左侧二维码（由 `get_qrcode` 的 base64 PNG 直接显示，约 300×300），下方「请用手机 抖音 App 扫码 → 在手机上确认登录」，倒计时（`expire_time`，默认 180s），过期后「刷新二维码」；
  - 右侧三步提示 + 「手机号验证码登录」入口（备选，先做 UI 预留，协议已调研）；
  - 轮询 `check_qrconnect` 每 1.5~2s（`new` → 继续；`scanned` → 文案变「已扫码，请在手机上确认」；`confirmed` → 跟 redirect 拿 cookie → 保存 → 提示「登录成功：昵称」→ 关闭弹层）。
- 登录后：`我的` 页显示 头像/昵称（`/passport/account/info/v2/` 返回）+ 「退出登录」；收藏/历史改为"本机 + 云端合并"（先只读云端，写回要等接口验证后灰度）。
- 风控/合规：只做用户本人账号；不存密码；退出即清 cookie；本机游客历史保留不丢（账号与游客两套记录按 uid 隔离）。
- 风险：官网登录接口/风控可能变（协议在 `WebLogin.kt` 里用 `aid=513755` 网页端参数，属于公开网页登录流）；若接口变动，登录失败不影响现有匿名看剧功能。

## 5. 分步计划

| 阶段 | 内容 | 验收 |
|---|---|---|
| L0（待所有者确认） | 用 NAS 脚本走一遍真实扫码（我出二维码 → 你手机抖音扫 → 确认），把拿到的 cookie 打到 `api5-normal-sinfonlinea.fqnovel.com` 的 `/reading/user/info` 等接口，确认哪些接口认这套登录态、返回什么字段 | 能列出"登录后可用接口清单" |
| L1 | fork 里加 Session 支持 + 用户接口，GitHub Actions 重建 AAR | 新 AAR 在模拟器/真机返回用户信息 |
| L2 | App：扫码登录弹层、账号状态、退出登录；收藏/历史读云端（只读） | 真机扫码登录成功并显示昵称 |
| L3 | 收藏/历史/进度写回云端 + 冲突规则（按时间、不覆盖重新观看意图） | 手机红果 App 能看到 TV 端新增收藏 |

## 6. 设置页重排（另附设计稿）

`design/settings-redesign.html`（PNG：`design/settings-v1.png` / `design/settings-v2.png`）两版：
- v1：单列分组卡片（账号 / 播放 / 内容与推荐 / 外观 / 关于）；
- v2：左分类 + 右选项双栏（更像电视系统设置）。
等所有者选一版后再改代码。

## 2026-12-19 实测结论（真机/手机）

- **官网 web 扫码（`/passport/web/get_qrcode/`，aid=513755）不行**：手机红果 App 扫了提示「未识别正确二维码，请重试」；把二维码内容包成 `dragon8662://webview?url=...` 深链二维码，同样提示未识别。
- **抖音授权扫码可行**（用户用 Windows 客户端实测成功）：手机抖音扫 `open.douyin.com/oauth/get_qrcode` 的码 → 抖音里出现「红果短剧官网 申请获得你的抖音头像、昵称」授权页 → 同意后客户端登录成功。
- 客户端（yangbin1322/hongguo-player）仓库**无源码**，只有 README/docs/编译产物；Windows 版 `短剧播放器.exe` 字符串确认它同时带：
  - 抖音 OAuth 扫码：`open.douyin.com/oauth/get_qrcode/`、`check_qrcode`（client_key 在二进制里，红果/番茄系）
  - 红果 web 扫码：`/passport/web/get_qrcode/`、`/passport/web/check_qrconnect/`（≈我们已实现的，现已确认不能用）
  - 手机号登录：`/passport/web/send_code/`、`/passport/web/sms_login/`（XOR-5 编码）
- **下一步（明天做）**：走抖音 OAuth 扫码 —— 复用桌面客户端同样的 client_key 拿二维码 → 轮询 `check_qrcode` 拿 code → 找出「抖音 code 换红果账号会话」的那一步（桌面客户端扫码成功后的网络请求；候选：`api5-normal-lq.fqnovel.com/passport/...` 或 hongguoduanju.com 的 `/passport/web/auth/*`），拿到 sessionid 后只读验证收藏/历史接口。

## 2026-12-19 23:xx 抖音扫码登录全流程打通（只读验证成功）

反汇编桌面客户端（Go 1.25，符号表用 pclntab 手动解析恢复）得到完整流程，并实测成功：

1. 取码：`GET https://open.douyin.com/oauth/get_qrcode/`
   - 参数：`client_key=awq615vmv7onbdx9`（客户端硬编码，抖音开放平台"红果短剧"网页应用）、`response_type=code`、`scope=user_info`、`jump_type=native`、`need_logo=true`、`need_short_url=true`、`customize_params={"comment_id":"","source":"pc_auth","not_skip_confirm":"true","enter_from":""}`、`redirect_uri=https://hongguoduanju.com#next=%2F`、`next=https://hongguoduanju.com#next=%2F`、`state=<随机>`、`account_sdk_source=web`、`aid=513755`、`language=zh`、`passport_jssdk_version=3.4.10`、`passport_jssdk_type=normal`
   - 返回 `token` + `qrcode`（base64 PNG）；开 `need_short_url` 时二维码内容是 `https://open.douyin.com/z/xxxx/` 短链
   - **关键坑**：`redirect_uri` 必须是 `https://hongguoduanju.com#next=%2F`（客户端用 `https://hongguoduanju.com` + `#next=%2F` 拼的）；写成 `https://hongguoduanju.com/` 等，扫码后点同意授权时 `check_qrcode` 返回 `10006 非法重定向链接`
2. 轮询：`GET https://open.douyin.com/oauth/check_qrcode/?client_key=…&token=…&scope=user_info&next=<同上>&state=…&redirect_uri=<同上>&response_type=code&jump_type=native&customize_params=…&timestamp=<ms>` → `data.status`: `new` → `scanned` → `confirmed`（同时返回 `data.code`，以及 `redirect_url=https://hongguoduanju.com?code=…&state=…#next=%2F`）
3. 换红果登录态（桌面端 `hgapi.(*QRSession).dyBind`）：
   - 先 `GET https://hongguoduanju.com/passport/web/get_qrcode/?aid=513755&passport_jssdk_version=3.4.10&passport_jssdk_type=normal&account_sdk_source=web&is_from_ttaccountsdk=1&language=zh&next=/` 拿 `passport_csrf_token` cookie
   - `POST https://hongguoduanju.com/passport/web/auth/bind_with_mobile_login/?<同上公共参数>`，表单 body：`code=<抖音返回的 code>&platform=aweme&platform_app_id=23377&change_bind=0&need_mobile=0`，带 `X-Tt-Passport-Csrf-Token: <passport_csrf_token>`
   - 返回用户信息（user_id 674432503516235、`user_name=乐哈哈`、抖音昵称/头像、`connects` 含 aweme_v2 23377/19069），并 Set-Cookie 下发 `sessionid`、`sessionid_ss`、`sid_tt`、`sid_guard`、`uid_tt`、`uid_tt_ss`、`passport_auth_status(_ss)`、`session_tlb_tag`、`n_mh` 等
4. **App 接口认这套 cookie（只读实测）**：把上述 cookies 作为 `Cookie` 头（加 `Passport-Sdk-Version: 6031190`）+ 原有 X-Gorgon/X-Argus 等签名，发给 `https://api5-normal-lq.fqnovel.com`（或 sinfonlinea）：
   - `GET /reading/user/info/v1/` → `code 0`，`user_name=乐哈哈`、`req_id=674432503516235`
   - `GET /reading/bookapi/bookshelf/video/list/v1/?count=20&offset=0` → `code 0`，`video_shelf_info` 多部（云收藏可读）
   - `GET /reading/user/subscribe/list/v1/` → `code 0`，`subscribe_items`（追更/预约可读，例：全球终考第四季）
   - `GET /reading/msgapi/getnewmsggroupcount/v1/` → `code 0`，`total=7`（消息数可读）
   - `GET /reading/bookapi/read_progress/list/v1/` 与 `/reading/bookapi/read_history/list/v1/` → `code 0`（空：该账号 App 端暂无进度/历史）
   - `/reading/user/profile/get/v1/` 返回 100107 network err（参数不对，非鉴权失败）
5. 待做（需用户批准后再做写操作验证）：收藏增删 `/reading/bookapi/bookshelf/video/update/v1/`、进度上报 `/reading/bookapi/read_progress/upload/v1/`、书架分组 `/reading/distribution/bookshelf_folder/*`；以及把会话注入 openhongguo SDK（AuthProvider）+ AAR 暴露登录接口。
