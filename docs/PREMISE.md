# 项目前提（PREMISE）

> 本文件是本项目的前提与规矩，任何会话在本目录工作前先读它；`docs/PLAN.md`（唯一基准计划，批准后生效）与本文件冲突时，以 PLAN.md 为准。
> 说明：Hermes 对本目录的 `AGENTS.md` 有写保护（需所有者单独批准），所以前提文档先放在这里。

## 0. 一句话

做一个能在电视/电视盒子上用遥控器流畅刷红果短剧的 **Android TV 应用**。非官方、个人自用、不发布到应用商店。

## 1. 背景（已确认事实）

- 参考项目 `yangbin1322/hongguo-player`（Windows / macOS 电脑版，Go + Wails + Vue3）：**纯分发仓库，无源码**，只有 README/图标/截图和预编译二进制。不能"编译成 TV 版"，只能重写。
- 已对 `hongguo-v1.2.38-windows-amd64` 安装包做只读初查（2026-12-18），确认它走的是**红果短剧/番茄小说同源的 `novelread` 接口**：
  - 业务域 `api5-normal-*.fqnovel.com`，应用标识 `aid=8662`、`app_name=novelread`、版本号 `7.3.9.32`
  - 关键接口形如 `/novel/player/multi_video_model/v1/`、`/novel/player/video_detail/v1/`、`/reading/bookapi/...`、`/passport/web/get_qrcode/`（扫码登录）
  - 设备注册走 `log.snssdk.com`；请求签名与设备身份依赖 `metasec`
  - 播放：拉清晰度列表 → 视频/音频分离的 fMP4 分轨（`init` + `index.json` + `seg?start=&end=` 分段代理），HEVC 编码
  - 前端 Vue 代码完整内嵌在二进制里，可读
- 红果接口经常调整；任何实现都要按"会变"来设计。

## 2. 边界与底线

1. **非官方客户端**：不做任何绕过付费/广告/风控的破解，只使用普通用户身份能拿到的能力（匿名设备或本人账号扫码登录）。
2. 不收集、不上传用户数据；不内置第三方统计。
3. **不把任何红果账号凭证/签名密钥写进仓库**；运行时数据只存本机。
4. 所有需要所有者确认的动作（装工具链、建仓库、发布、改系统）先说明再做。
5. 这是一个**持续维护型**项目：接口一变就要修，不做"一锤子"预期。

## 3. 工作流程（所有会话遵守）

1. 分析评估（只读取证/调研）→
2. 写/更新 `docs/PLAN.md`（方案、阶段、验收标准、风险）→
3. **所有者批准后**才写代码 / 装环境 / 建仓库 / 发布 →
4. 每阶段必须用真实运行结果验证（真机/模拟器 + 日志/截图），不用"看起来能跑"下结论 →
5. 阶段结束更新 PLAN.md 的状态并按需打 tag。

## 4. 环境事实

- 开发机：fnOS NAS（无 JDK、无 Android SDK、无 adb）。外网需代理 `http://192.168.2.5:7893`。
- GitHub 账号 `bobvane`，token 在 `/vol1/hermes/.env`（`GITHUB_TOKEN`，同时含 `gh` 凭据）。
- 倾向的交付方式：GitHub Actions 构建 APK + Release 资产（与既有项目一致），NAS 本地不装重型 SDK；真机验证需所有者配合。

## 5. 已拍板（2026-12-18）

- **项目名**：`hongguo-tv`（目录 `/vol1/hermes/workspace/hongguo-tv`，Hermes 项目 `p_f19e6e35`）
- **目标设备**：芝杜 Zidoo Z1000 Pro（RTD1619DR；固件 v6.4.42 实测：Android 9 / API 28 / **仅 32 位 armeabi-v7a** / 无 Leanback / 240dpi / HEVC 硬解齐全 / WebView 66 / userdebug 可开 ADB）
- **账号**：先不做登录；匿名设备看剧，收藏/历史只存本机；登录（扫码）以后再加
- **阶段 0 调研报告**：`docs/FEASIBILITY.md`（官方 APK 逆向 + 固件逆向 + 可行性 + CI 构建 + 接口变化应对）
- **界面参考**：`docs/UI-NOTES.md`（参考 CupO-X / PandaTv 的 TV 交互；配色要**黑、白两套主题**，不要纯暗黑）；截图在 `analysis/ui-refs/`
- **现状观察（2026-12-18）**：GitHub 上多个红果 TV 客户端已停更、打开显示「源不可读取」；所有者确认目前还可用的只有 `yangbin1322/hongguo-player` 桌面版（2026-12-17 仍在更新）。→ **维护/跟进是本项目第一风险**：自己掌握签名与协议（openhongguo fork + 补丁）、备用签名服务（unidbg 官方 so，可热切）、远端配置、定时探针；不要把命脉绑在任何单一停更项目上。

## 6. 待定事项 / 进展

- [x] **签名路线（2026-12-18 定）**：用开源 `beilunyang/openhongguo`（纯 Go 签名，Apache-2.0）+ PR #30 补丁；NAS 实测跑通 匿名注册→搜索→分集→播放模型→内容密钥→取流；备用 `openhongguo-signer`（unidbg 跑官方 so，Docker）。详见 `docs/SIGNING.md`
- [x] **ABI**：要求 armeabi-v7a + arm64-v8a 同时支持；openhongguo Android AAR 两个 ABI 都有（纯 Go 签名，与官方 32 位 so 无关）
- [ ] 阶段 2：扫码登录（Passport QR）+ 播放解密（CENC AES-CTR）PoC —— 匿名播放在 2026-12 可用但官方反复收紧，稳定使用预计需要登录
- [ ] 真机通道：Z1000 Pro 是否可开 USB 调试（供 `adb connect` 验证）
- [ ] 界面参考（所有者后续提供）→ 写 `docs/PLAN.md` 并开始开发
- [ ] 参考的现成开源 TV 客户端（供 UI/交互参考）：N3urda/hongguoTV（Kotlin，GPL-3.0）、aston314/hongguo-tv（Go 核 + 多 ABI Actions）、tsukiyo-zero/hongguoTV（Kotlin 可登录）
