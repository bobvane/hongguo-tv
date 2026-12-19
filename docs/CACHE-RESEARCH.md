# 竞品缓存机制逆向笔记：云视听极光（腾讯视频TV） & 银河奇异果（爱奇艺TV）

用于对照 `hongguo-tv` 的页面缓存 / 播放预缓存 / 存储清理机制。
样本（2026-12 当贝市场分发版）：
- 云视听极光 `com.ktcp.video` v20.6.0.1011（30.9 MB）
- 银河奇异果 `com.gitvdemo.video` v17.0.0.224560（37.4 MB）

方法：apktool 解资源 + dex 字符串检索 + jadx 单类反编译（仅离线静态分析，未运行）。

---

## 一、云视听极光（腾讯）

### 1. 播放预缓存：交给播放器 SDK 的「预取任务」
- `VODPreloadManager` → `ITVKCacheMgr.preLoadVideoById(context, userInfo, videoInfo, definition, CacheParam)`。
- `ITVKCacheMgr.CacheParam` 字段：`bakUrl[]`、`starTimeMS/endTimeMS`（预取区间）、`fileDuration`、`fileMD5`、`fileSize`、
  `preloadDuration`、`preloadSize`（按秒数/字节数限制预取量，**不是整片下载**）、`savePath`、`needEncryptCache`（加密落盘）。
- 实际下载由 ThumbPlayer 数据通道层完成：`ITPDataTransportPreloadTaskMgr` / `TPDataTransportPreloadTaskMgrImpl`，
  同层带 P2P（`TPDataTransportEnum$P2PUploadState`、VODPreloadManager 里有 `setP2pAccountInfo`）。
- 约束与失效：
  - 同一时刻只保留一个预取任务：`addPreloadTask` 先 `clearPreloadTask()`；
  - 预取超时 1200 秒（`isPreloadTimeout`），过期视为无效；
  - 校验上下文是否变化：`isVidChange / isDefChange / isUserInfoChange`（VIP、kt 登录、openid/accessToken、vuserid/session），变了就重来；
  - 退出/停播 `clearPreload` → `stopPreloadById / cancelPreloadBatch`。
- `EpisodePreloadModule`（自动预取下一集）：
  - 判定 `leftTime = duration - position - EPISODE_PRELOAD_MAXIMUM_THRESHOLD(10 分钟) - buffered`，剩余播放时间降到阈值内才触发 `preloadNextVideo()`；
  - 另有 `isCgiPreloadEnabled`（先预取下一集的机会接口 getvinfo，再起媒体预取）；
  - 极长剩余时间（10 小时）视为无效数据不触发。
- `FeedsPreloadModule`：首页信息流卡片提前预取（一屏/下一屏）。
- `HippyPreloadManager / HippyPreloadHelper`：Hippy(H5 类) 页面与 CGI 预加载。

### 2. 页面/接口缓存
- 缓存分类枚举 `APPCacheType / TVAPPCacheType`：`SEARCH`、`SPLASH`、`CGI`、`IMAGES`、`PLAY_HISTORY`
  —— **按业务分开建缓存**（搜索、启动图、接口、图片、播放历史各一套）。
- 网络层：`com.ktcp.tencent.volley.toolbox.DiskCache` + `ClearCacheRequest`；图片 Glide `DiskCacheStrategy`。
- 启动预取：`com.tencent.qqlivetv.start.preload.*`（`IDvSource` 等），冷启动先预取首页数据。
- 缓存有效性：`jce.cache_list.CacheLevel(HIGH/MIDDLE/LOW)` 分级 + `tvVideoSuper.CacheDirtyFlag(CDF_VALID / CDF_DIRTY)` 脏标记。

### 3. 存储/清理（「我的 → 空间清理」）
- `FlashStorageUtils`：用 `StorageStatsManager.queryStatsForUid` 拿 `appBytes / dataBytes / cacheBytes`（低版本用 `PackageManager.getPackageSizeInfo`），展示三类占用。
- `TrimStorageLevel`：`Normal / Extreme` 两档清理强度（`com.ktcp.video.flashstorage.*` 实现）。
- 文案体现策略：
  - 启动/升级空间不足先弹「空间不足不能启动，是否进行空间清理？」→「自动清理后空间仍不足，请手动删除应用」；
  - 缓存高品质/无损视频前先算空间：「本片需 %1$s，剩余空间为 %2$s」；
  - 有下载中任务退出时提醒进度。

---

## 二、银河奇异果（爱奇艺）

### 1. 找剧/筛选页缓存（和我们的「找剧」最贴近）
`com.gala.video.app.albumlist.filter.source.FilterProgramPageCacheManager`：
- **内存 + 磁盘双层 L2**：`l2MemoryCache` / `l2DiskCache`（`framework.storage.core.cache2`）。
- key 规则：`albumlist_filter_l2_v1_<apiType>_<pg>_<...>[_<第二参数>]`（带 schema 版本 `v1`）。
- 存储 payload：`{ saveTime, dataJson }`（JSON）。
- **只缓存第一页**：`shouldUseCache(request) = request.page == 1`。
- **裁剪体积**：缓存前把列表 `epg` 裁到前 **15 条**（`buildTrimmedDataJson`），控制每条 JSON 大小。
- **TTL = 48 小时**：`isExpired(saveTime) = now - saveTime > 172800000ms`，过期读时立即删除并记 `l2_read_miss_reason=expired`。
- **写盘门限**：`isDiskWritable` 要求 `filesDir.usableSpace >= 104857600 (100MB)`，不足直接跳过写盘。
- **LRU 索引**：`cacheIndex: LinkedHashMap<key, saveTime>` 持久化（`CACHE_INDEX_KEY`），每次 put 更新、超上限 `trimToMaxSizeLocked` 删最旧并 `removeCacheLocked(key, reason)`。
- 预取缓存（第 1.5 层，读优先级最高）：`preloadResultMap` + `preloadingKey`，`getPreloadCache()` 命中直接返回；`enablePreloadCache(reason)` 批量置空，`clearPreloadState(reason)` 失效。
- 命中日志带 `age_ms / epgSize`，便于观测新鲜度与命中率。
- **三级数据来源** `CacheResponseSource`：`PRELOAD`（预取）→ `L2`（缓存）→ `NETWORK`。
- `AlbumListPreloadManager`：进入找剧页**之前**就跑 `preload(intentModel, style)` 预取首屏筛选结果，回来后直接命中；筛选变化/失效原因触发 `clearCache(reason)`。

### 2. 播放预加载
- 原生播放器层预载：`SdkMediaPreloader / UniPlayerSdk`（`libcoreplayer.so`、`libgalauniplayersdk.so`），`PreloadParameter` 含 `PreloadLevel / PreloadType`。
- 关键配置键（说明做了哪些开关/参数）：`B_ENABLE_MEDIAPRELOAD`、`PLAYBACK_SCENE_PRELOAD`、`PLAY_VOD_PRELOAD`、`PLAY_VOD_PRELOAD_OVERALL`、
  `MAX_PRELOAD_CACHE_SIZE`、`PRELOAD_TIMEOUT`、`EPISODE_BOUNDARY_PRELOAD_THRESHOLD`（剧集边界前预载下一集）、
  `PLAYER_PRELOADED_TVID`（标记该集已预载，避免重复预取）、`ASYNC_PRELOAD_WEB / ONLY_WEB_PRELOAD_SCENE`。
- 离线缓存（「记录 → 我的离线」）：强制外部存储优先（「请插入U盘或SD卡, 再进行离线缓存」）；
  同一片只保留一种清晰度（「如需缓存其它清晰度，请先删除已缓存数据」）；有离线任务时提示「可能影响当前观看流畅度」。

### 3. 首页/接口/图片/WebView 缓存
- tvapi 响应缓存 `ApiDataCache(TimeDataCache, RegisterDataCache)`：存 `requestTime` 与 `expiredln`（分钟），
  **用服务器时间校准**（`service_time/device_time` 差值）判断过期；注册/密钥类缓存还校验 `publicKeyMd5/apkVersion/uuid`，防脏数据。
- 图片：`imageprovider` 内存 `LruCache` + 磁盘缓存策略 `DiskCacheUsageStrategy/DefaultUrlStrategy`（支持 webp 时跳过旧盘缓存）；
  `NetworkImageCache` 带 `CacheStats` 统计。
- WebView/HTML：`WebCache/WebCacheHelper/TvWebViewCoreCache/PreheatData`，缓存 key 用 url + **cookie 参数白名单**（authorization/cookie/uid/...）生成唯一 token，避免不同登录态串缓存；支持预热（preheat）。
- 历史：`HistoryCacheManager / HistoryMemoryCache`（内存+磁盘）。
- 列表：`PreloadLayoutManager` 预取后几屏 item；`ImmersiveVideoPreloadMgr` 首页沉浸视频预取；`HistoryMemoryCache`。

---

## 三、对照我们现状 & 可吸收清单

| 项 | 腾讯/爱奇艺做法 | 我们现状 | 可吸收 |
|---|---|---|---|
| 页面缓存读优先级 | 预取 > 内存/磁盘 > 网络；先展示缓存 | 缓存优先 + 后台刷新（SWR）✅ | 进入页面前预取首屏（找剧面板+首屏结果） |
| 缓存粒度 | 只缓存第一页；爱奇艺 EPG 只留前 15 条；key 带版本 `v1` | 所有页都缓存 JSON；无版本前缀；无条数裁剪 | key 加 schema 版本；限制单条大小（裁剪到前 ~30 条）；只落盘第一页 |
| TTL | 找剧列表 48h；首页/接口较短；服务器时间校准过期 | 5min~6h，按本机时间 | 找剧/筛选/分集 TTL 拉到 24~48h；首页保持 10~30min |
| 空间门限 | 写盘前要求剩余 ≥100MB | 无 | 剩余 <100MB 停写缓存并跳过预取；界面提示 |
| LRU/索引 | 独立 cacheIndex（LinkedHashMap 持久化），超限删最旧 | 按文件 mtime 删最旧 ✅ | 可在设置页显示占用分类（页面/播放/图片）与两档清理（普通/深度） |
| 图片缓存 | Glide/自研磁盘 LRU + `CacheStats`；弱网降级不写盘 | Coil 默认盘缓存，未纳入统计/清理 | 统计并纳入「清除缓存」；弱网不落盘 |
| 缓存失效 | `CacheDirtyFlag` 脏标记、`clearPreloadState(reason)`、登录态变化丢弃预取 | 仅 TTL；登录/退出未清云端相关 key | 缓存 key 带账号 id；登录/退出/画质切换清相关 key；版本变更 dirty flag 整目录失效 |
| 播放预缓存触发 | 剩余播放时间 ≤ 阈值（10min 可配）才预取；预取时长/大小有上限（`preloadDuration/preloadSize`）；只 1 个任务；超时 1200s；vid/清晰度/账号变化重来；退出取消 | 起播立即预缓存整集下一集；切集/退出只删文件未取消任务；无账号失效判断 | ① 预取按剩余 ~60s 触发（或延后 10s）；② 只取前 20~30s/preloadSize 上限（不整集）；③ 保留 1 个任务，退出播放页取消；④ 记录 session/清晰度/剧 id，变化丢弃 `Prefetched` |
| 离线下载 | 爱奇艺强制外置存储、单片单清晰度；腾讯有下载代理+P2P | 不做（在线短剧） | 不做 |
| 历史/搜索缓存 | 搜索、播放历史单独缓存类别（APPCacheType） | 搜索走统一缓存 key；历史 Prefs | 搜索缓存 TTL 已 5min ✅；历史保持本地 |

### 建议优先做的 5 条
1. **缓存 schema 版本 + 数据裁剪单条上限 + 只落盘第一页**（防缓存膨胀）。
2. **写盘/预取加 100MB 剩余空间门限**（空间紧时不写、不预取，并提示）。
3. **播放预取按阈值触发 + 限制预取量（约 20~30s）+ 退出取消 + 上下文校验（集/清晰度/账号变化丢弃）**。
4. **进入找剧页前预取筛选面板 + 首屏结果**（预取层，进页即显）。
5. **设置页展示分类占用（页面缓存/播放缓存/图片缓存）+ 普通清理/深度清理两档**；图片缓存纳入统计清理。
