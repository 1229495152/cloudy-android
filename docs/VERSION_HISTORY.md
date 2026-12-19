# 版本历史（v2.1.8 及以前 · 旧 README 存档）

> 当前版本的说明见仓库根 [README.md](../README.md)。本文件保留开发记录与旧版说明，部分早期条目描述的「未做功能」已被后续版本实现。

# Cloudy 安卓版（CloudyAndroid）

**作者：白菜不是Cabbage** · v2.1.8

按 [nya-owo/cloudy](https://github.com/nya-owo/cloudy)（AGPL-3.0，`main` @ `6bda1e17`）的源码
重写的 Android 原生客户端。原项目是 Go + MyGo 自绘界面的桌面客户端，本工程用 Kotlin +
Jetpack Compose 复刻它的核心功能、公开接口和那套动效令牌，并把原项目的播放页背景着色器
（`backdrop*.go`）逐行翻译成 AGSL 跑在 Android RuntimeShader 上。

> 本工程是 Cloudy 的**非官方衍生作品**，遵循 AGPL-3.0。原项目版权归 nya-owo 所有。
> 图标来自原仓库 `resources/icon.png`（AGPL-3.0）。本工程与网易云音乐官方无关，
> 音乐版权归各权利人所有。

## 老安卓兼容版本（Android 4.4–11）

同一份代码拆成两个额外的安装包，使用新的应用 ID + 新的签名（`cloudy-legacy.jks`），可与主版本同时安装：

| 版本 | Android 范围 | 包名 | minSdk | 说明 |
|---|---|---|---|---|
| 主版本 `app` | Android 12+ | `com.cloudy.music` | 31 | Compose 完整版（现有构建） |
| 兼容版 `compat` | Android 6.0–11 | `com.cloudy.music.compat` | 23 | 共用 `app/src/main` 源码与资源，`NotificationChannel` / `TYPE_APPLICATION_OVERLAY` 等按 API 23 降级，保留完整功能 |
| 经典版 `classic` | Android 4.4–5.x | `com.cloudy.music.classic` | 19 | 纯原生 View（无 Compose / 无着色器），保留每日推荐、搜索、播放控制、逐行歌词、Cookie 登录；去掉动态背景、液态玻璃、私人FM、评论、桌面歌词 |

构建命令：

```bash
gradle :compat:assembleRelease    # compat/build/outputs/apk/release/compat-release.apk
gradle :classic:assembleRelease   # classic/build/outputs/apk/release/classic-release.apk
gradle :app:assembleRelease       # 主版本
```

- 兼容版复用 `app` 的源码：`compat/build.gradle.kts` 里把 `app/src/main/java` 同时加入 `java` 与 `kotlin` 源集，并使用 `compat/src/main/AndroidManifest.xml`（应用名「Cloudy 兼容版」、minSdk 23、applicationId 不同）。
- 兼容版/经典版都使用 `cloudy-legacy.jks`（storePass/keyPass `cloudy123`，alias `cloudy-legacy`），这是测试签名，正式分发时请替换。
- 兼容性处理：`NotificationChannel` 创建加 `SDK_INT >= O` 保护；桌面歌词悬浮窗在 API < 26 使用 `TYPE_PHONE`；`NetEase.kt` 增加 `AndroidTls12`（API < 21 时给 HttpsURLConnection 启用 TLS 1.2）。
- 说明：经典版在 Android 4.4 使用 `MediaPlayer`（API < 21 时优先使用返回的 http 音频地址，API 请求走 `AndroidTls12`）；仅在三星 SM-W7024（Android 14）上验证过安装/首页/播放，旧系统真机未测。Android 5.x 用户既可用经典版，也可在部分机型用兼容版（minSdk 23 不支持 Android 5）。

## v2.1.8 新增（跨 ROM 兼容性增强）

- **播放前台服务**：新增 `PlaybackService`（`foregroundServiceType="mediaPlayback"`），播放时显示常驻通知（上一首 / 播放暂停 / 下一首），暂停/切歌/结束同步更新；回到桌面或锁屏后进程不再被系统当后台服务回收
- **锁屏联网播放**：ExoPlayer 开启 `setWakeMode(C.WAKE_MODE_NETWORK)` 并声明 `WAKE_LOCK` 权限
- **拔耳机自动暂停**：注册 `ACTION_AUDIO_BECOMING_NOISY` 广播接收器
- **桌面歌词前台化**：`DeskLyricService` 改为前台服务（`specialUse` + 常驻通知），Android 14+ 后台不被停；悬浮窗权限请求失败时回退到应用详情页
- **通知权限**：Android 13+ 首次启动申请 `POST_NOTIFICATIONS`（播放通知 / 桌面歌词通知需要）
- **设置 → 后台与兼容**：列出各 ROM 的后台保活路径（小米省电策略、ColorOS 应用耗电管理、OriginOS 后台耗电管理、荣耀/华为应用启动管理）并附「应用设置」快捷入口
- 红米 K60 Pro 实测：播放后 `PlaybackService` 为前台服务（foregroundId=1001，type mediaPlayback，通知 3 个按钮）；按 HOME 12 秒后进程存活、服务仍在前台；开启桌面歌词后 `DeskLyricService` 运行并出现 `TYPE_APPLICATION_OVERLAY` 窗口

### 跨 ROM 兼容性说明（未实机部分为 API / ROM 行为脑测）

- **高刷新率**：`preferredDisplayModeId + preferredRefreshRate` 为 Android 标准 API，ColorOS / OriginOS / MagicOS 一般不拦截；若系统开了「省电模式」「智能刷新率」或「应用刷新率」白名单，系统会把应用压回 60Hz，这是 ROM 设置层行为，应用侧只能申请
- **全面屏 / 手势小白条**：`WindowInsetsControllerCompat.hide(systemBars/navigationBars/statusBars)` + 旧版 `IMMERSIVE_STICKY` 标志 + 500/1500ms 延迟再隐藏 + 窗口重获焦点时再应用，覆盖 ColorOS / OriginOS / MagicOS 常见的「下拉通知后弹回」「触摸边缘后弹回」；部分 ROM 强制常显手势条时需系统设置里关闭「手势指示条」
- **后台播放**：ColorOS 电池→应用耗电管理→允许后台活动；OriginOS 电池→后台耗电管理→允许后台高耗电；MagicOS/HarmonyOS 应用启动管理→手动管理；Flyme/One UI 类似。前台服务 + 通知是跨 ROM 最通用的保活方式
- **桌面歌词悬浮窗**：需要「显示在其他应用上层 / 悬浮窗」权限；小米系还需打开「后台弹出界面」，ColorOS/OriginOS 部分版本有同样的后台弹出限制
- **HarmonyOS NEXT（5.x）不兼容 Android APK**；鸿蒙 2/3/4 及荣耀 MagicOS 为 Android 兼容层，可安装
- 当前 `minSdk 31`（Android 12+），更老的 Android 版本无法安装

## v2.1.7 新增

- **红米 K60 Pro 实机复测（HyperOS V816 / Android 15 / 1440×3200 @120Hz，release 构建）**：
  - 竖屏播放页：4 秒 489 帧（约 122fps），Janky 0.20%，50th 10ms / 90th 11ms / 99th 12ms
  - 横屏车载 CarMode：4 秒 488 帧（约 122fps），Janky 0%，50th 10ms / 90th 10ms / 99th 11ms
  - 横屏点歌单 → 详情推拉：约 0.5–0.75 秒窗口 110 帧（120fps 级），99th 13ms
  - 竖屏播放页与横屏车载内系统导航栏 `visible=false`，截图底部 56px 无白色手势条
  - 竖屏 → 横屏 → 竖屏切换后自动回到竖屏播放页，仍为 120fps
- **迷你条玻璃底与内容分层**（v2.1.6 起）：Haze 模糊/渐变底单独一层，歌词逐帧重绘不会连带重画背景层
- **迷你条移除 Haze 实时模糊**（v2.1.7）：保留 95% 不透明的渐变玻璃底 + 高光描边，去掉每帧 GPU 模糊开销；首页 + 迷你条歌词（约 52fps）与播放页/横屏（122fps）均已实测

## v2.1.5 新增

- **正式 release 构建（R8 混淆 + 资源压缩）**：APK 从约 95MB 降到约 26MB，运行性能比 debug 构建明显更好；release 用与 debug 相同的签名，可直接覆盖安装，登录状态和设置保留
- **播放页展开完成后跳过底层绘制**：`UI.npSettled` 在展开动画结束后为 true，首页 / 迷你条 / Haze 模糊 / 底部导航都不再绘制（保留组合与滚动状态），把 GPU 留给播放页动态背景与逐字歌词；开始收起时立即恢复底层绘制
- 在红米 K60 Pro（HyperOS V816 / Android 15 / 1440×3200 120Hz）上验证：v2.1.4 播放页实测 4 秒 486 帧（约 121fps，50th 8ms / 90th 9ms / 99th 13ms）；播放页内系统导航栏 `visible=false`，截图底部 56px 无白色手势条

## v2.1.4 新增

- **高刷新率申请**（红米/小米等国产 ROM 兼容）：新增 `HighRefresh`，在 onCreate/onResume/窗口重新获得焦点时按屏幕当前分辨率挑最高刷新率的 DisplayMode，写入 `preferredDisplayModeId` + `preferredRefreshRate`，并反射调用 `View.setFrameRate`；设置里新增「高刷新率」开关与当前/最高 Hz 显示
- **全面屏沉浸 / 手势小白条**（MIUI/HyperOS 兼容）：新增 `Immersive`，同时使用 `WindowInsetsControllerCompat.hide(systemBars/navigationBars/statusBars)` 与旧版 `SYSTEM_UI_FLAG_IMMERSIVE_STICKY | HIDE_NAVIGATION | FULLSCREEN | LAYOUT_*`，透明状态/导航栏、关闭对比度、允许刘海区域；横屏车载模式和竖屏播放页自动隐藏系统栏，窗口重新获得焦点时再次应用；设置里新增「全面屏沉浸」开关

## v2.1.3 新增

- **横屏常驻「私人FM」歌单**：横屏左侧歌单条最上方固定加入私人FM（`CAR_FM_LIST_ID = -6L`），封面跟随当前歌曲；设置 → 横屏歌单栏里可以单独勾选显示/隐藏（`car_fm_show`，默认显示，独立于用户歌单勾选）
- 横屏点私人FM → 歌单详情面板显示「私人FM · 模式」标题和三个模式分段（尝新模式 / 熟悉模式 / 心动模式）；切换模式后清空 FM 缓存按 `NetEase.fmSongs(mode)` 重新拉 3 首；点歌即播放并收起详情
- 设置歌单挑选页始终包含「私人FM · 常驻歌单」一行；用户歌单的筛选逻辑不变

## v2.1.2 新增

- 私人FM 模式名称更正：**尝新模式** / 熟悉模式 / 心动模式（原「常青模式」是听错）；尝新描述改为「换换口味，尝点新的」
- 私人FM 卡片后面的 3 首推荐列表也改成液态玻璃卡片（与主卡片同款渐变底 + 高光描边，卡片间距 8dp）

## v2.1.1 新增

- **私人FM 重新设计**：去掉顶部「私人FM」大标题和「换一批」按钮；顶部改为模式分段：常青模式 / 熟悉模式 / 心动模式，对应网易云 `/api/v1/radio/get?mode=DEFAULT|FAMILIAR|aidj&limit=3`；点当前模式可重新取一批
- **液态玻璃主卡片**：FM 主卡片改成与「我的」账号卡同款半透明白色渐变 + 渐变高光描边（液态玻璃材质），卡片下面是当前歌曲封面/歌名/歌手与「播放全部」
- 卡片后面直接跟推荐列表（当前模式 · 为你推荐 + 3 首），不再放换一批类按钮

## v2.1.0 新增

- **底部导航改版**：首页 / 私人FM / 我的；设置从底部导航移除，集成到「我的」右上角齿轮，作为独立二级页面（返回键/左上角返回关闭）
- **私人FM**：新增 `FmScreen` 与 `NetEase.fmSongs()`（`/api/v1/radio/get?csrf_token=`，旧格式 `artists/album/duration` 解析）；登录后加载 3 首推荐，大封面 + 播放全部 + 换一批 + 列表点播；未登录显示登录引导
- **设置页重排**：分为 账号 / 播放与歌词 / 外观与动效 / 横屏 / 支持与关于 五个分区卡片；说明文案精简（动效改为说明关/精简/完整与 120Hz 背景）；顶部返回按钮
- **性能与低端机适配**：
  - 横屏歌单详情宽度动画隔离到 `CarStage`：只有该子树随动画重组；`CarSongPanel`（370 首 LazyColumn）、`CarCenterBlock`、`CenteredLyrics` 用 remember 的稳定 Modifier 与稳定回调，由 Compose 跳过重组；封面尺寸改用屏幕高度计算，去掉 `BoxWithConstraints` 子组合每帧重建
  - 低端机（低内存或 ≤4GB）歌词扫光 60fps→30fps；横屏详情动画 280ms→200ms；迷你条跳过 Haze 模糊，用近不透明玻璃底；背景仍按低端机 30fps / 320px 渲染
  - 高端机保持动态背景原生刷新率（120Hz 屏 120Hz）与歌词 60fps 封顶

## v2.0.5 新增

- **修复收起时封面/歌名/歌词“缩进迷你条后突然闪出”**：根因是这些飞行元素原本画在 `verticalScroll` 歌词滚动区内，向底部迷你条移动时被滚动视口裁掉；现在把整页静态层（带揭示窗口裁切）与**飞行层**分开，封面、歌名+歌手、歌词快照、播放键的飞行副本画在根层（不经过滚动裁剪和揭示窗口裁剪），从详情页最终位置平滑平移到迷你条
- **首尾交接**：飞行层在行程两端各 3.5% 交叉淡入淡出；整页层在最后 3% 淡出，下面的真实迷你条接管；静态元素与飞行副本用同一权重互补，不再重复显示
- 歌词飞行使用轻量快照（当前/上下句），不和整页扫光同时跑两套逐帧循环

## v2.0.4 新增

- **竖屏播放页展开/收起按 Cloudy `nowPlayingLayer` 重做**：整页内容保持最终尺寸不动，用从迷你播放条圆角矩形（20dp 圆角）平滑生长到整屏的揭示窗口 `clipPath` 裁切，不再缩放/拉伸背景或内容；背景始终全尺寸渲染；玻璃层只在揭示窗口内淡入淡出；封面/歌名/歌词/播放键仍按迷你条矩形飞到位，热评左右滑入；收起时揭示窗口缩回迷你条矩形
- **消除收起结束时的残留闪烁**：迷你播放条不再在打开播放页时从底层移除，始终留在下面；播放页收起动画把窗口缩回迷你条矩形后以 `ExitTransition.None` 立即移除，不再有 200ms 淡出覆盖层与真实迷你条重叠；横屏→竖屏旋转仍走淡入
- **动画不再整页重组**：`NowPlayingPortrait` 的 `progress.value` 改为只在 `graphicsLayer` / `drawWithContent` / Canvas 绘制阶段通过 lambda 读取；展开/收起 520ms 内不再每帧重组整页（封面、歌词、热评都不重组）
- 根容器加全屏空点击拦截，迷你条保留在底层时不会误触

## v2.0.3 新增

- **动态背景恢复原生刷新率**：动效「完整」且非低端机时，`Backdrop` 用 `withFrameNanos` 每个 vsync 推进一步，120Hz 屏就是 120Hz，不再人为限制到 30fps；也不再因横竖屏切换/详情推拉暂停背景。动效「精简」60fps、低端机 30fps，暂停/动效关仍不跑循环。歌词扫光保持 60fps 封顶。

## v2.0.2 新增

- **逐字歌词**：`NetEase.lyric` 在 LRC 之外请求 EAPI `/api/song/lyric/v1` 的 `yrc`（逐字时间），`parseYrc` 解析 `(start,dur,0)字`，按时间戳挂到 LRC 行；没有 YRC 的歌用 Cloudy `lyrics.SpreadWords` 移植算法按字数把整行 85% 时长均摊到每个 CJK 字 / 拉丁词，普通 LRC 也能逐字亮；`SweepLine` 按当前字 + 字内进度计算渐变边界，长句自动单行缩放；实测《成全》59/59 行都有逐字时间
- **性能**：歌词扫光封顶 60fps（120Hz 屏不再每帧刷）；动态背景 FULL 60→30fps、LITE 30→24、lowEnd 24→20；`Player.startTick` 50ms；歌单详情推拉/横竖屏切换的 340ms 内暂停动态背景与歌词刷新；旋转过渡由缩放淡入改成纯 280ms 交叉淡入，避免两个全屏层同时缩放
- **横竖屏切换不再闪热评**：新增 `CommentCache`（按 songId 缓存热评列表与加载状态），竖屏播放页重建时同步取缓存；头像用封面内存缓存同步命中，旋转回竖屏不再空/黑闪

## v2.0.1 新增

- **歌词扫光改为单次原生绘制**：去掉原先叠加两层 BasicText + `CompositingStrategy.Offscreen` + `BlendMode.DstIn` 的离屏合成（每帧一次离屏层混合导致卡顿）；改成与 Cloudy `paintSweep` 相同的思路：一整行只调用一次 `Canvas.drawText`，`TextPaint` 挂 `LinearGradient`（亮 → 柔边 → 暗，feather = 0.30em），边界由 `LyricClock` 每帧平滑推进；长句自动缩放适配单行居中；`Player.positionNow()` 提供实时位置
- 真机截图验证当前行有纯白 255 像素、上下句保持暗色；不再有离屏层

## v2.0.0 新增

- **消除封面黑闪**：`CoverImage` 用内存缓存同步初始化（`cachedCover`），共享元素动画/重组首帧直接有图；`CoverImageFade` 命中缓存时 alpha 直接 1；横屏封面块只保留一个调用点，不再随 `detailOpen` 分支销毁重建
- **歌词扫光按 Cloudy `lyric_sweep.go` 重写**：新增 `LyricClock`（按真实经过时间外推 + 指数平滑追 ExoPlayer 位置，偏差 >60ms 或暂停/切歌直接跳）；`SweepLine` 双层文字，上层在 `CompositingStrategy.Offscreen` 图层里用 `LinearGradient + BlendMode.DstIn` 做约 0.3em 柔边遮罩，逐帧更新，只重绘当前行
- **横屏歌单详情真正宽度动画**：`animateDpAsState` 0↔276dp，收起 `[歌单条+封面块 0.45 / 歌词 0.55]`，展开时封面块与歌词共享剩余宽度连续收缩，封面块被推向右到中栏、歌词在右栏；详情与返回都连续
- **设置 → 横屏歌单栏**：新增 `CarPlaylistPickerScreen`，勾选歌单存入 `car_playlist_ids`；横屏左侧只显示勾选的歌单（不勾 = 全部显示）
- **横竖屏切换过渡**：`CloudyApp` 的 orientation `AnimatedContent` 改 280ms 交叉淡入 + 0.95 缩放；横屏转回竖屏时若正在播放自动进入竖屏播放详情（`skipIntro` 走淡入，不重播迷你条展开动画），竖屏播放页转横屏时淡出交给 CarMode
- **播放栏**：红心喜欢/取消（`/api/song/like` + `Account.likedIds` 同步）与四模式（顺序/循环/单曲/随机）在竖屏和横屏封面栏下都可用；顺序到末尾停止、列表循环、单曲重播、随机换歌

## v1.9.0 新增

- **迷你条 → 竖屏播放页的完整共享动画**：迷你播放条的液态玻璃卡片按 `MiniGeom.bar` 的四边矩形从原位置放大到整屏（背景图层同步缩放，玻璃层渐隐露出动态背景）；封面、歌名/歌手、歌词按 `fromMini` 平移缩放就位；两条热评分别从屏幕左右两侧滑入（340dp 位移）；播放键从迷你条播放键位置移到下方正中；收起时按 440ms 反向还原
- **歌词真正逐帧扫光**：`SweepLine` 每帧用 `withFrameNanos` 读取 ExoPlayer 当前位置更新 `mutableFloatStateOf`，进度在 `drawWithContent` 以 `clipRect` 连续覆盖，只重绘当前行；迷你播放条歌词也改成同样的双层裁切；`Player.positionNow()` 取实时位置
- **竖屏封面/歌词自适应重排**：按屏幕长宽比选择封面占比（≥2.0 → 0.22，≥1.7 → 0.25，否则 0.28，且不超过 280dp），歌词区固定为屏高 30%（最低 200dp），长屏/普通屏/平板均保持均匀分配
- **播放模式 + 红心**：新增 `PlayMode`（顺序 / 循环 / 单曲 / 随机），`Player.cyclePlayMode()` 点一下按顺序轮换；`onTrackEnded` 按模式处理（单曲重播、随机换歌、列表循环、顺序到末尾停止）；竖屏播放栏左侧为红心（点按调用 `/api/song/like` 加入/移出「我喜欢的音乐」，登录账号同步、失败回滚），右侧为播放模式按钮；横屏 `CarCenterBlock` 同样加入红心与播放模式按钮
- **横屏歌单详情丝滑推拉**：详情面板宽度用 `animateDpAsState` 0↔276dp 动画；收起时 `[歌单条 + 封面块 0.45 / 歌词 0.55]`，展开时详情宽度增长把封面块平滑推向中间、歌词保持在右半；返回/再点封面都会沿宽度动画收回
- **「我喜欢的音乐」完整加载**：去掉 `take(200)` / `take(100)`（上版已改，本版重新确认 370 首）；红心切换后清空横屏 liked 缓存

## v1.8.0 新增

- **收起播放页反向动画**：点左上角收起或系统返回时，封面 / 歌名歌手 / 歌词按 440ms 平滑移回迷你播放条对应位置后再移除覆盖层，与展开的 520ms 动画对称
- **歌词逐字覆盖改为 draw 阶段裁剪**：双层同一文本（半透明底 + 纯白上层），按播放进度在 Canvas 上连续裁切右侧，不再按“字”跳动；`Player.startTick` 采样提升到 16ms，进度状态在 `drawWithContent` 中读取，只重绘当前歌词行，不触发整页重组
- **系统返回键/全面屏手势**：`BackHandler` 接入顶层状态栈：评论页 → 播放页（带反向动画）→ 歌单曲目页 → 登录框 → 打赏页 → 搜索抽屉 → 从我的/设置回首页；横屏歌单详情使用内部 `BackHandler` 收起；根页面才退回系统
- **横屏布局修正**：收起时 [歌单条 + 封面/歌名/进度/控制] 作为一个整体占左半区（封面在左半区偏中间靠右，权重 0.45），歌词占右半区（0.55）居中；展开时三栏为 [歌单条 + 详情] | [封面/歌名/控制]（居中） | [歌词（右半）]
- **毛玻璃迷你条真正遮住底层内容**：Haze 18dp 模糊之上叠接近不透明的液态玻璃渐变（深色 0xF2/0xEB/0xF0，浅色 0xF2/0xED/0xF4），底下的歌曲列表不再透出重叠；「我的」账号卡片同步改为液态玻璃渐变底 + 高光描边
- **歌单不再截断**：去掉我喜欢的音乐 `take(200)` / `take(100)`，横屏与竖屏都加载完整列表（实测 370 首）

## v1.7.0 新增

- **竖屏播放页自适应**：封面 `min(宽-72dp, 高*0.26, 300dp)`、歌词区 `高*0.27`（最低 190dp），中部内容整体可上下滚动，长屏/异形屏都能给歌词足够空间；最下面放热评预览
- **全部评论二级页**：点「网易云热评 / 查看全部 / 任意热评」进入 `CommentsScreen`，最热 + 最新评论可上下滑动；登录账号可点赞/取消点赞（乐观更新，失败回滚）、底部输入框发评论（`/api/resource/comments/add`，140 字上限，登录后才可发送）
- 设置新增「网易云热评」开关（持久化 `show_comments`），关闭后竖屏播放页不再请求/显示热评
- **歌词同步修复**：`Player.startTick` 进度采样从 200ms 改为 60ms；`CenteredLyrics` 去掉 `AnimatedContent` 的进出场延迟，直接按当前时间对应的歌词行绘制；进度条抽成 `LiveProgressBar`，避免整个播放页跟着每帧重组；横屏/竖屏共用同一套同步歌词舞台
- **迷你播放条真毛玻璃**：引入 Haze 2.3.0（`haze` + `haze-blur`），`PageHost` 作为 `hazeSource`，迷你条用 `hazeBlur(HazeInput.Sources(state), HazeBlurStyle { blurRadius(18.dp) })` 做背景模糊，再叠半透明渐变与描边，滑动时文字不再和底下歌曲列表重叠发花
- **我的页账号卡片**：昵称/UID 单独一行；下方会员徽章 + Lv + 到期日期 + 「退出登录」排在同一行，到期日期 `weight(1f)` 自动截断，徽章不再溢出；`vipInfo` 用本机时间校验到期，过期的 SVIP 不再错误显示
- **横屏布局改成共享三栏**：歌单收起时两栏——[歌单封面条 + 封面/歌名/进度/控制] 共占左区，歌词占右区并水平垂直居中；展开时三栏——[歌单条 + 歌单详情] | 歌词 | [封面/歌名/进度/控制]，封面贴近歌单条不再悬在中间

## v1.6.0 新增

- **竖屏播放页重做**：封面缩小一档居中放在上方；封面下居中显示歌名 + 歌手；歌词改为共享的居中歌词舞台（`LyricsStage.kt`，当前句逐字点亮、上下句变小变淡，上下左右都居中且带留白）
- **网易云热评**：竖屏播放页下方新增「网易云热评」横向滑动卡片（头像 / 昵称 / 点赞数 / 热评内容），接口 `/api/v1/resource/comments/R_SO_4_{id}` 取 `hotComments`
- **迷你播放条液态玻璃**：半透明渐变底 + 高光 + 渐变描边，和首页不透明台历卡片明显区分；歌名歌手与播放键之间的空隙显示当前动态歌词（逐字点亮）
- **展开共享元素动画**：点迷你条展开播放页时，封面从迷你条封面位置平滑移到居中封面位；歌名+歌手从迷你条标题列移到居中位置；歌词从迷你条歌词位置放大移动到歌词区（`MiniGeom` 记录迷你条根坐标，`fromMini` 做位移/缩放/透明过渡，520ms）
- **首页四个胶囊等宽居中**：每日推荐 / 新歌榜 / 热歌榜 / 飙升榜用 `weight(1f)` 等宽、整行居中、固定 34dp 高

## v1.5.0 新增

- **沉浸模式性能重构**：动态背景不再以 2640×1080 全屏每个 vsync（120Hz）重绘 —— 现在先画进长边约 480px 的离屏层再放大铺满（片元数降到 1/20~1/40），普通设备 60fps、低动效 30fps、低内存/车机（`isLowRamDevice` 或 RAM ≤4GB）24fps 且长边 320px；暂停或动效关时完全停止背景帧循环（静态渐变）。在骁龙 888 平板上 SurfaceFlinger 主图层帧间隔中位数从约 96ms（≈10fps）降到 8.34ms / p90 10.55ms（120Hz 刷新节奏）
- 背景帧循环由 `withFrameNanos` 每帧驱动改为 `delay` 定时更新，不再占用 Recomposer 每一帧，手指滑动与按钮动画仍可按高刷新率走
- **沉浸模式歌单条去除黑色蒙版**：最左歌单缩略图直接透出动态背景，选中改为封面放大（46→54dp）+ 提亮，不再画白色圆角边框；歌单详情改成统一 20dp 圆角、四周留边的浅黑半透明浮层（`0xB3101115`），不再出现「直角边 + 圆角边」拼在一起的神秘感

## v1.4.4 新增

- 确认账号为黑胶 VIP（redVipLevel 7），修正取流协议：账号播放地址改走 Cloudy 同款 **EAPI** `/eapi/song/enhance/player/url/v1`（带 `encodeType`：无损以上 flac，其余 mp3），可拿到完整码率流（实测 exhigh MP3 约 13MB、时长完整 5:30；lossless / hires 为 FLAC，均 206 可播）
- 之前用 Cookie 调 web 接口 `/api/song/enhance/player/url` 得到的 exhigh 地址是 CDN 403 的假地址，被误判成“非会员只能试听”；现在 EAPI 不可用或地址探测失败时才退回匿名 standard 地址

## v1.4.3 新增

- **修复播放/暂停无效**：根因有两层 —— ①带账号 Cookie 要到的 exhigh 流地址对非会员返回 CDN 403（假地址），改为先用 Range 探测，403 就回退匿名 standard 地址；②`android.media.MediaPlayer` 在平板上对网易 CDN 报 `(1,-1005)/(-38,0)`，换成 Media3 ExoPlayer（`androidx.media3:media3-exoplayer:1.11.1`），自定义 HTTP UA/Referer，状态回调正常，暂停/继续/上一首/下一首/进度都能工作
- **车载歌词重做**：改成屏幕居中的 5 行滚动舞台（当前句 26sp Bold 逐字点亮、上下句 17sp/13sp 逐渐变淡，±1 0.30、±2 0.13），靠 `AnimatedContent` 上下淡入滑出，不再是一列左对齐的列表
- **车载歌单改成封面平铺条**：最左 78dp 一列纯封面缩略图（上下滚动、不显示名字），点封面才在旁边滑出歌单名 + 曲目列表；点歌即播并自动收起详情，再点同一个封面可收起；去掉原来的「打开歌单」按钮和整体抽屉
- 播放失败/VIP 受限时屏幕底部显示黑色胶囊提示 3 秒（之前 toast 没有任何地方显示）

## v1.4.2 新增

- 字体收细：去掉 ExtraBold（800），只保留 Noto Sans SC 的 Regular / Medium / Bold 三档，SemiBold 映射到 Medium；标题最大 700，列表/按钮回到 500，整体不再“吼”
- 车载页重排：歌名 + 歌手改成一行（歌名 24sp Bold -0.4 字距，歌手 13sp Medium 缩小跟在后面）；下面依次是进度条（可点进度、显示已播/总时长）和「上一首 / 播放暂停 / 下一首」；歌词 27sp，非当前行改 Regular
- 车载歌单面板：收起后在主区域向右滑可拉出、向左滑可收起，左侧把手也可点；歌单标题 19sp Bold、歌单名 14sp Medium、二级歌名 14sp，当前播放曲目用强调色 Bold
- 首页台历标题改回 24sp Bold -0.4，我的/设置页标题 30sp Bold -0.5，播放页标题 24sp Bold -0.4

## v1.4.1 新增

- **字体对齐电脑版 Cloudy**：打包 Noto Sans SC（Regular / Medium / Bold），全局替换默认字体（`Fonts.kt` + `LocalTextStyle`），中文、英文、数字都走这套字形
- 排版层级：页面标题、列表、歌词、车载页统一到 Cloudy 的 400/500/700 三档字重
- 搜索框、登录 Cookie 输入框也切到同一字体

## v1.4.0 新增

- 横屏自动进入**车载沉浸模式**（`CarMode.kt`）：左侧「我的歌单」可上下滚动，点歌单进二级曲目列表，点歌即播并自动收起面板；中间大封面 + 歌名/歌手；右侧逐字歌词。底部导航 / 迷你播放条 / 进度条 / 控制按钮全部隐藏，横屏状态栏和导航栏也自动隐藏（边缘滑动可临时呼出）
- 歌单面板可折叠：收起后左边留一个小把手重新展开；横竖屏切换用淡入 + 轻微缩放过渡
- 竖屏仍是普通手机流媒体界面：首页（搜索小组件 + 台历）、我的、设置、底部导航和竖屏播放页

## v1.3.0 新增

- 首页顶部改成**搜索小组件**：点一下抽屉式下滑，展开搜索历史 / 热搜榜 / 猜你喜欢；键盘输入回车出歌曲结果，点结果直接播放。原独立「搜索」页签移除
- 首页台历重排：竖屏页签横排、卡片整宽铺满（修掉原来右侧一块空框）；横屏保留右侧竖排书签
- 账号系统：扫码登录（网易云 App 扫二维码）或 Cookie 登录，登录 Cookie 只存本机；「我的」页展示头像 / 昵称 / 会员标 / 我的歌单 / 收藏的歌单 / 我喜欢的音乐
- 会员与音质：设置页读取黑胶 VIP / SVIP / 音乐包到期信息；音质 6 档（标准 / 较高 / 极高 / 无损 / Hi-Res / 超清母带），播放取流时带上所选档位
- 桌面歌词：设置里加开关，申请悬浮窗权限后显示悬浮歌词（当前句 + 下一句、逐字点亮、拖拽上下吸附、× 关闭）

## v1.2.0 新增

- 播放页背景：原版 8 个动态背景场景（烟雾 / 丝绸 / 光斑 / 极光 / 星空 / 深海 / 波纹 / 月夜）+ 静态，
  直接移植 Cloudy 的 GLSL 着色器（`Shaders.kt` 为逐行 AGSL 翻译，`Backdrop.kt` 是驱动）
- 正在播放页两套布局：竖屏手机播放器（大封面 / 歌名 / 逐字歌词 / 进度 / 控制），
  横屏宽窗（左封面 + 右歌词）；横屏导航改左侧栏
- 动效铺满全 App：页面切换滑入、底部导航滑块、迷你播放条进出、播放页展开、分段控件变色、
  封面淡入等（见下表）

## 打赏

如果觉得好用，可在 App 里 设置 → 打赏作者 扫支付宝 / 微信收款码，请作者喝杯咖啡。
（收款码见 `app/src/main/res/drawable-nodpi/qr_*.png`，已隐去原图头像信息）

## 目录

```
CloudyAndroid/
├── app/src/main/java/com/cloudy/music/
│   ├── Motion.kt          动效令牌（对应 internal/app/ui_expand.go、motion_kit.go）
│   ├── Fonts.kt           Cloudy 默认字体族 Noto Sans SC（Regular/Medium/Bold/ExtraBold）
│   ├── Theme.kt           Cloudy 的深浅两套调色板（对应 ui_kit.go paletteFor）与圆角规则
│   ├── NetEase.kt         网易云公开接口：搜索 / 每日新歌 / 排行榜 / 歌单 / 歌词 / 播放地址
│   ├── Player.kt          MediaPlayer 流式播放 + 进度 + 歌词对时
│   ├── AppState.kt        根状态：tab / 深色 / 动效档位 / 背景风格 / themeReveal 起点
│   ├── MainActivity.kt    Activity + 正在播放页覆盖层
│   └── ui/
│       ├── AppRoot.kt     CloudyApp：主题、页面切换（AnimatedContent 滑入）、底部/侧边导航、迷你播放条
│       ├── Reveal.kt      themeReveal：换主题从控件处圆形扩散（theme_reveal.go）
│       ├── CarMode.kt     横屏车载沉浸页：左侧歌单抽屉（二级曲目列表）+ 中间封面 + 右侧歌词
│       ├── HomeScreen.kt  首页：搜索小组件 + 可翻页台历（竖屏整宽 / 横屏侧书签）
│       ├── HomeSearch.kt  首页搜索小组件与抽屉（历史 / 热搜榜 / 猜你喜欢 / 结果）
│       ├── MineScreen.kt  我的：登录入口 / 头像 / 会员 / 我的歌单 / 收藏 / 我喜欢 / 歌单曲目页
│       ├── LoginDialog.kt 扫码登录（zxing 生成二维码、轮询 800/801/802/803）与 Cookie 登录
│       ├── NowPlayingScreen.kt 正在播放页：竖屏手机布局 + 横屏宽窗布局
│       ├── Backdrop.kt    播放页动态背景：8 场景调度、统一变量、场景配色（sceneColors/silkColors/poolColors）
│       ├── Shaders.kt     Cloudy backdrop*.go 的 AGSL 逐行翻译（10 个 RuntimeShader）
│       ├── SettingsScreen.kt 设置：账号 / 音质 / 桌面歌词 / 深色模式（圆形扩散）/ 动效档位 / 9 种背景 / 打赏入口
│       ├── DonateScreen.kt 打赏页：深紫渐变 + 游走光晕 + 支付宝/微信二维码卡片
│       ├── Components.kt  pressPose 按压回弹、胶囊按钮
│       ├── Cover.kt       封面图加载（内存缓存 + 降采样）
│       └── CoverColors.kt 从封面取色
└── app/build.gradle.kts   AGP 9.1.1 / Kotlin 2.3.21 / Compose BOM 2026.08.00 / minSdk 31
```

## 从 Cloudy 源码搬过来的动效（逐项对应）

| 动效 | 原项目（Go） | 安卓实现 | 取值 |
|---|---|---|---|
| 动效曲线 | `motionEase = CubicBezier(0.22, 0.8, 0.24, 1)` | `MotionTokens.ease` | 同值 |
| hover 变色 | `motionHover = 150ms` | `MotionTokens.HOVER` | 150 |
| 按下去回弹 | `pressPose(el, scale)` 0.88/0.96/0.97/0.99 | `rememberPressScale` / `PressableCapsule` | 0.96 胶囊、0.99 行 |
| 面板出现 | `motionPane = 280ms` | `MotionTokens.PANE` | 280 |
| 页面切换 | `motionPage = 340ms` | `MotionTokens.PAGE` | 340 |
| 离开 | `motionLeave = 120ms` | `MotionTokens.LEAVE` | 120 |
| 生长/关回 | `growOpen` 360ms bounce 0.12 / `growClose` 260ms | `MotionTokens.GROW_OPEN/CLOSE` | 360/260 |
| 分段控件滑块 | `lensSlide` 340ms | `SegmentedControl` | 340（常量已布） |
| 换主题圆形扩散 | `themeReveal` 460ms，`grow = 1-(1-t)^3`，`revealFade` 180ms | `Reveal.kt` `ThemeRevealHost` | 460 / 180，同曲线 |
| 台历翻页 | `ui_deck.go` 绕顶部活页孔翻起 | `HomeScreen.kt` rotationX + cameraDistance | 绕上边 |
| 播放页背景 | `backdrop.go` / `backdrop_scenes.go` / `backdrop_silk.go` / `backdrop_moon.go` / `backdrop_pool.go` | `Shaders.kt`（AGSL 逐行翻译）+ `Backdrop.kt` | 8 场景，同算式同常量 |
| 逐字歌词 | `lyric_sweep.go` 唱到哪亮到哪 | `SweepLyricLine` 按字数进度点亮 | — |
| 页面切换 | `pageMotion`：新页从侧边滑入 34、无 Exit | `PageHost` AnimatedContent：slideInHorizontally | 340ms，无 Exit |
| 导航滑块 | `lensSlide` 340ms | `BottomNav` 胶囊滑块 `animateDpAsState(tween(340))` | 340 |
| 播放页展开 | `npOpening` 580ms / `npClosing` 500ms，从播放条长出来 | `AnimatedVisibility` fade+scale+slide | 580 / 500 |
| 分段控件 | 选中胶囊变色（lensSlide 340） | `SegmentedControl` animateColorAsState | 170 |
| 迷你播放条 | `npFold` 折叠 / 展开 | `AnimatedVisibility` slideInVertically + fade | 280 / 120 |
| 封面加载 | `loadedIn` 内容淡入 | `CoverImageFade` | 240 |

三个动效档位也照原样：`motionOff`（不动）/ `motionLite`（只淡入淡出）/ `motionFull`（全动效），
设置页的「动效」分段可以直接切。

## 核心功能（已实现，可联网实测）

- 首页台历：每日推荐（`/api/personalized/newsong`）、新歌榜、热歌榜、飙升榜；点右侧书签或上拉翻页
- 搜索：`/api/cloudsearch/pc`，结果带封面、歌手、专辑、时长
- 正在播放页：竖屏手机布局 / 横屏宽窗布局 + Cloudy 动态背景 8 场景 + 逐字歌词 + 进度条（点击可跳）+ 播放/上一首/下一首
- 迷你播放条 + 底部导航（首页/搜索/设置），横屏改左侧栏
- 设置：深色模式切换（带圆形扩散）、动效三档、播放页背景 9 种（静态 · 烟雾 · 丝绸 · 光斑 · 极光 · 星空 · 深海 · 波纹 · 月夜）、打赏作者入口
- 打赏作者：设置 → 打赏作者，支付宝 / 微信收款码（已隐去原图头像），优雅渐变背景
- 异步封面加载（内存缓存、512 边降采样）

## 没做的（原项目桌面端特有）

- 登录/私人歌单、云盘、下载、本地音乐、播客、听歌识曲、音效/均衡器、桌面歌词、迷你窗口、
  插件系统、AI 设置等——这些依赖账号与桌面平台能力，本安卓版不做
- 原项目的 Go 自绘控件库 MyGo 无法直接用于 Android，界面用 Compose 重写

## 构建

环境：JDK 17+、Android SDK（compileSdk 37 / build-tools 37.0.0）、Gradle 9.3.1（仓库自带 wrapper）。

```bash
# 1) 在根目录新建 local.properties，写你的 SDK 路径
#    sdk.dir=/path/to/Android/sdk
# 2) 构建
./gradlew :app:assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

`local.properties` 是机器相关文件，已在 `.gitignore` 里，不要提交。
`gradle/gradle-daemon-jvm.properties` 会让 Gradle 自动取 JDK 25 跑构建；本机没有的话
删掉这个文件、用自己装的 JDK 17+ 也能编（AGP 9.1.1 要求 JDK 17+）。

## 许可

AGPL-3.0（同 Cloudy 原仓库）。见仓库根 `LICENSE`。

本工程是 [nya-owo/cloudy](https://github.com/nya-owo/cloudy) 的非官方衍生作品：
- 原项目：Copyright © nya-owo，AGPL-3.0
- 本工程：基于原项目的界面设计、动效令牌与交互逻辑改写，同样以 AGPL-3.0 发布
- 图标：原仓库 `resources/icon.png`（AGPL-3.0）
- 未使用任何原项目的 Go 代码（仅按其设计重写成 Kotlin）

按 AGPL-3.0 第 5 条：发布时须保留版权声明与许可证文本、注明修改、并同样以 AGPL-3.0
公开完整源码（含对源码的修改）。通过网络提供服务时，还须向用户提供获取源码的方式。
本工程与网易云音乐官方无关，音乐版权归各权利人所有。
