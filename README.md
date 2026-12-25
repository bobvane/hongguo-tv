# hongguo-tv

红果短剧的 **Android TV 原生客户端**（非官方，个人自用）：支持遥控器操作（方向键/确定/返回/菜单）、竖屏短剧全屏播放、自动连播、搜索与排行、追剧与历史。

> 本项目与红果官方无关。目标平台：芝杜 Zidoo Z1000 Pro（Android 9 / 仅 32 位 ABI）。

## 文档

- [`docs/PREMISE.md`](docs/PREMISE.md) — 项目前提：定位、边界、流程、已确认事实与待定事项。
- [`docs/FEASIBILITY.md`](docs/FEASIBILITY.md) — **阶段 0 调研报告**：官方 APK 逆向、Z1000 Pro 固件逆向、可行性结论、GitHub Actions 构建方案、红果接口变化的长期应对。
- [`docs/SIGNING.md`](docs/SIGNING.md) — **签名方案与 PoC**：开源 openhongguo（纯 Go 签名）+ PR #30 补丁；NAS 实测匿名注册/搜索/分集/播放/内容密钥/取流全通；备用 unidbg 签名服务；双 ABI 结论。
- [`docs/UI-NOTES.md`](docs/UI-NOTES.md) — **界面参考与主题方向**：CupO-X / PandaTv 交互拆解、竖屏短剧适配、**黑白两套主题 token**、页面地图与遥控键位。
- [`docs/PLAN.md`](docs/PLAN.md) — **开发计划（v1.0，唯一基准文档）**：范围与验收、技术方案、阶段 S1–S4、CI/发布、真机验证、接口变化应对。

## 开发（Android）

- 构建（本地）：`./gradlew :app:assembleDebug`（需 JDK 17 + Android SDK 35；模拟器自测加 `-PallAbis`）
- 协议 AAR：`app/libs/openhongguo-core.aar`（openhongguo v0.4.1 + PR#30 补丁，见 `scripts/build-aar.sh`、`docs/SIGNING.md`）
- 发布：打 tag `v*` → GitHub Actions 构建 `hongguo-tv-vX.Y.Z.apk` 并建 Release；`sdk-upstream.yml` 每 3 天检测上游 SDK 并自动重建 AAR/提交（`poc/probe` 仅本地手动运行）

## 证据（`analysis/`）

- `analysis/apk/` — 官方 APK 7.4.9.32 解码后的 AndroidManifest、apktool.yml
- `analysis/firmware/` — 固件 v6.4.42 的 build.prop、prop.default、tablet_core_hardware.xml、media_codecs_rtk_video.xml
- `analysis/desktop-client-go-symbols.txt` — 桌面版 hongguo-player 二进制中保留的 Go 符号（协议实现的全貌）

## 状态

阶段 0 完成（逆向/可行性、签名 PoC、界面设计稿获批）；**S2 完成**（CENC 解密 + ExoPlayer 播放页、多行网格布局，Release `v0.2.0`；模拟器实测见 `analysis/s2-emulator-*.png`）；下一步 S3：真机验证 + 播放体验打磨（进度条拖动、OSD 自动隐藏、预加载下一集）。
