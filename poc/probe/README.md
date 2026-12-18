# poc/probe — 签名/播放链路探针

验证目标（2026-12-18 已通过）：匿名设备注册 → 搜索 → 分集 → 播放模型 → 内容密钥 → 视频取流（HTTP 206）。

```sh
# 需要 openhongguo v0.4.1 + PR #30 补丁（见 docs/SIGNING.md），Go ≥ 1.22
HTTPS_PROXY=http://192.168.2.5:7893 go run .
# 可选环境变量：PROFILE=anonymous.json QUERY=重生
```

go.mod 里的 `replace` 指向本地 openhongguo 源码路径；按你的机器改即可。
