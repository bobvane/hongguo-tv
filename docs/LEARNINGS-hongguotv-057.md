# 拆包笔记：HongguoTV 0.5.7（渠道有数，cn.hongguo.tv）— 2026-12-18

来源：用户提供的 `HongguoTV-0.5.7-arm32.apk` / `arm64.apk`（拆完已按用户要求删除，本文件只留结论）。
包体：arm32 1.2 MB / arm64 3.9 MB，minSdk 21 / target 35，label「红果电视端」，单 Activity（`cn.hongguo.tv.MainActivity`，3774 行 Java + 手写 View，无 Compose/AndroidX/ExoPlayer），原生库 `libhongguo_signer.so`（Go 编译，arm64 3.4 MB）+ `libhongguo_jnidispatch.so`（JNA 5.10 调用 signer），`assets/signer-cert.bin`。
协议：同 `api5-normal-sinfonlinea.fqnovel.com`（aid=8662、app_name=novelread、version_code=72232），`/novel/player/multi_video_detail/v1/`、`/novel/player/video_model/v1/`、`/novel/player/multi_video_model/player/v1`；请求头 `x-ss-stub=MD5(body)` + `X-Argus` / `X-Gorgon` 由本机 signer 生成；原生库/APK 签名做 SHA-256 自校验（`AppOrigin`：证书指纹 `c996ebad…a5ac`）。

## 值得学 / 可以抄的点

### 1. 播放管线（直接可抄）
- **不依赖 ExoPlayer**：系统 `MediaPlayer` + 本地文件（`DirectMediaSource`：下载 `current.enc.partial` → `current.enc` → 解密 `current.mp4`，固定文件名循环复用，省空间）。APK 只有 1–4 MB。我们保持 Compose+Media3 也可以，但说明「本地文件 + 系统播放器」路线是可行的瘦身选项。
- **解密后 patch boxes**（`Mp4SampleTransform.patchedBoxes`）：除了按 sample 解密，还把 `tenc/senc` 等加密标记改掉，让播放器当明文播——比只解密数据更稳（避免播放器再尝试解密）。我们目前只解密数据（ExoPlayer progressive 忽略 senc），可在换 MediaPlayer/其它播放器时补上。
- **码流选择策略**（`MediaTrackPolicy.choose` + `DeviceDecoders`）：
  - 用 `MediaCodecList` 查解码器能力（跳过要求 secure/tunneled 的），按 `mime+宽高+fps` 判断能否解；
  - 单文件上限 32 MB；清晰度上限 480/720/1080；
  - **优先 H.264（avc）**，HEVC 加惩罚（老盒子软解/兼容性考虑）；
  - 「自动」档在低内存设备默认压到 480p。
  → 我们可以：`清晰度上限` 设置（自动/省流480/高清720/超清1080）真正生效 + 不支持 HEVC 时自动选 avc。
- **公开兜底源**：`https://hongguoduanju.com/player/<seriesId>/<itemId>` 页面内嵌 `publicVideoSeo` JSON，视频在 `https://hongguoduanju.com/video/public/<itemId>/360p.mp4`（**明文 H.264+AAC，无需签名**）。实测该文件只有约 10 秒（842 KB，h264 360×640，内容时长 10.07s），是**预览片段**，不是完整正片；可当「签名/密钥失败时的兜底试看」，不能替代主链路。

### 2. TV 体验细节（S3 可直接加）
- 倍速：0.75 / 1.0 / 1.25 / 1.5 / 2.0（我们少了 0.75）
- 快进退步长可选：3 / 5 / 8 / 10 / 30 秒（我们现在固定 10s）
- 定时停止：30 / 60 / 90 分钟
- 单集循环 / 从头播放本集 / 重播
- 画面比例：原始比例 / 铺满屏幕（裁切）/ 拉伸铺满
- 控制栏自动隐藏（可关）
- 观看历史开关（关闭后不再记录进度）+ 管理收藏 / 管理观看历史（可单条移除、清空）
- 低内存模式 / 标准内存模式（`MemoryProfile`：低内存→封面 192×288、缓存 ≤2MB、1 个下载线程）
- 设备兼容信息页（解码器/内存/ABI 一览）
- 首页结构：推荐 / 短剧 / AI剧 / 漫剧 分类 tab + 「换一批 / 上一页 / 下一页 / 随便看看」翻页 + 按题材找剧（`PublicCategories` 25 个题材：剧情/动作冒险/古装/喜剧/奇幻/家庭/家族/年代/志怪/恐怖/悬疑/惊悚/成长/战争/灾难/爱情/玄幻/科幻/综艺/萌宝/逆袭/都市/青春…）
- 推荐偏好：按题材关键词（仙侠/修仙/古装/家庭/总裁/悬疑/校园/玄幻/甜宠/萌宝/逆袭/都市/重生…）打标推荐 + 可重置

### 3. 健壮性 / 工程
- `ReadRetry`：最多 2 次尝试、1200ms 退避，只重试可恢复错误（超时/Socket/UnknownHost/EOF/临时响应）。
- `LegacyTls`：强制 TLS 1.2（老设备兼容）。
- `CatalogCache`：目录磁盘缓存 + 「目录暂不可用，显示上次结果」离线兜底。
- `AppOrigin`：安装签名证书 SHA-256 自校验 + 原生库 SHA-256 校验（防篡改/防重打包）。
- `TvUpdater` + `UpdateRelease` + `UpdateClient`：应用内更新完整流程——查 GitHub Release 资料 → 下载 APK → 校验签名/哈希 → 调系统安装器；支持「忽略此版本 / 稍后提醒」。（我们「检查更新」目前只是 toast，可照此实现。）
- `PosterImages`：手动解码封面，限制边长 ≤12000、编码字节上限，`inSampleSize` 降采样，防 OOM。
- `FocusGraph`：网格焦点移动的纯函数（左/右/上/下，边缘不越界）——我们用 Compose 原生焦点已够用，可作参考。

## 不打算跟的
- 单一 3774 行 Activity + 手写 View 的架构（我们用 Compose 已成型，用户反馈遥控体验好）。
- 自研 signer .so + JNA + 证书内置（我们已有 openhongguo AAR 可用）。
- 其「电脑伴随服务 / ADB 端口转发」配对模式（他们部分版本依赖外部播放服务；我们完全独立）。

## 结论（建议进 S3）
1. 清晰度上限四档 + 自动按解码器能力选流（HEVC 不可用选 avc）——收益最大。
2. 播放页加：0.75 倍速、快进退步长、画面比例、控制栏自动隐藏、单集循环、定时停止。
3. 「检查更新」做成真的（GitHub Release 下载 + 校验 + 安装器）。
4. 目录/首页加题材分类（按题材找剧）+ 换一批。
5. 公开 360p 预览作为密钥失败时的兜底试看（10 秒片段，标注「预览」）。
6. 低内存模式 + 封面解码保护 + 目录缓存兜底（老盒子更稳）。
