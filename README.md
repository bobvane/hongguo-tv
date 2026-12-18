# hongguo-tv

红果短剧的 **Android TV 原生客户端**（非官方，个人自用）：支持遥控器操作（方向键/确定/返回/菜单）、竖屏短剧全屏播放、自动连播、搜索与排行、追剧与历史。

> 本项目与红果官方无关。目标平台：芝杜 Zidoo Z1000 Pro（Android 9 / 仅 32 位 ABI）。

## 文档

- [`docs/PREMISE.md`](docs/PREMISE.md) — 项目前提：定位、边界、流程、已确认事实与待定事项。
- [`docs/FEASIBILITY.md`](docs/FEASIBILITY.md) — **阶段 0 调研报告**：官方 APK 逆向、Z1000 Pro 固件逆向、可行性结论、GitHub Actions 构建方案、红果接口变化的长期应对。
- `docs/PLAN.md` — 开发计划（待所有者拍板路线后编写，批准后为唯一基准文档）。

## 证据（`analysis/`）

- `analysis/apk/` — 官方 APK 7.4.9.32 解码后的 AndroidManifest、apktool.yml
- `analysis/firmware/` — 固件 v6.4.42 的 build.prop、prop.default、tablet_core_hardware.xml、media_codecs_rtk_video.xml
- `analysis/desktop-client-go-symbols.txt` — 桌面版 hongguo-player 二进制中保留的 Go 符号（协议实现的全貌）

## 状态

阶段 0（逆向与可行性评估）完成，待所有者确认签名路线后进入阶段 1（协议 PoC）。
