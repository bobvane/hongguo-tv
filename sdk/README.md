# sdk/ —— openhongguo SDK（含 TV 端补丁）

- `openhongguo/`：上游 [beilunyang/openhongguo](https://github.com/beilunyang/openhongguo) 源码快照（提交号见 `UPSTREAM_SHA`）+ 本地补丁。
- `patches/hongguo-tv-sdk.patch`：相对上游的补丁（`git apply` 可重放到上游源码上）。
  - 抖音扫码登录（`sdk/douyinlogin.go`、`bindings/...` Go 方法与 Kotlin 绑定）
  - 账号接口（`sdk/account.go`：UserInfo / FavoriteSeries / SubscribeList / MsgCount）
  - 会话 Cookie（`sdk/options.go`、`sdk/client.go`、`adapters/httptransport/transport.go`）
  - 通用 GET 签名 `SignGETPath` 及 PR #30 相关签名/设备 flags 修正
- 构建：`ANDROID_HOME=… ANDROID_NDK_HOME=… JAVA_HOME=/path/jdk17 scripts/build-aar.sh`
  → 产出 `app/libs/openhongguo-core.aar`（仓库内已提交预编译产物，CI 不需要 Go/NDK）。
- 自动更新：`.github/workflows/sdk-upstream.yml` 每周一检查上游 `main`，有更新则：同步源码 → 应用补丁 →
  重建 AAR → 编译校验 → 通过后自动提交到 main；冲突或编译失败会自动开 issue 报告。
