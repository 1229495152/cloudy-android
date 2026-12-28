# Cloudy 安卓版（CloudyAndroid）

> **你的下一个网易云，何必是网易云。**
>
> 按 [nya-owo/cloudy](https://github.com/nya-owo/cloudy)（AGPL-3.0）的公开源码与设计，用 Kotlin + Jetpack Compose 重写的 Android 原生音乐客户端。
>
> 作者：**白菜不是Cabbage** · GitHub：[@1229495152](https://github.com/1229495152)
>
> 许可证：[AGPL-3.0](LICENSE) · 使用前请阅读 [声明与免责（DISCLAIMER）](DISCLAIMER.md)

---

## 最新更新：v2.1.28

> **特别鸣谢：B站用户 亚星纤维**

- **墨水屏版专项升级**：恢复专辑封面并新增 `EInkCover` 图像算法（Rec.709 灰度 → 2%–98% 自动色阶 → 对比度增强/暗部提亮 → 蛇形 Floyd–Steinberg 误差扩散量化 16 级灰度、扩散系数 0.85，参考 harperreed/eink-image、YingLuoNou/EInk-Image-Toolkit 等电子纸图像项目）；设置 →「墨水屏显示」可选 关闭 / 灰度增强 / 灰度抖动（默认抖动）。
- **墨水屏版补齐深色模式**：新增 EInkDarkPalette（纯黑底白字高对比），设置里可正常切换并持久化；不再强制覆盖用户设置：浅色/静态/关高刷仅作首次默认值，动效、音质、桌面歌词、界面大小、缓存等改过都会保存；隐藏不适用的播放页背景/高刷新率/液态玻璃选项；启动不再强制覆盖。
- v2.1.27：**修复 GitHub Issue #1 / 宫城姬野反馈（播放页控件贴边）**：竖屏正在播放页底部控制区留白 14→28dp（并叠加载体的导航栏安全区），播放控件不再贴底；关闭「全面屏沉浸」时顶部加 `statusBarsPadding()`，「收起 / 更多」不再紧贴状态栏；车载 / 横屏完整播放页同款避让（退出按钮与舞台上下内边距加大）。包含 v2.1.26 全部更新（日推修复、墨水屏版、设置持久化、导航栏重叠修复、界面大小调节与 1280×720 自动放大）。
- v2.1.26：**修复「每日推荐」显示成新歌榜**：首页与车载「每日推荐」改用 `/api/v3/discovery/recommend/songs`（`NetEase.dailyRecommendSongs()`）的个性化日推；未登录提示登录，登录 / 切号自动重拉。
- **墨水屏单独立项：全新「墨水屏版」（独立模块 `eink`，包名 `com.cloudy.music.eink`）**：高对比浅色配色（纯白底 / 纯黑字 / 深灰次级字 / 实黑描边）；不加载专辑封面图片（浅灰占位块 + ♪）；固定静态界面、静态背景、关高刷新 / 沉浸、不启用液态玻璃；设置深色模式替换为「墨水屏优化」说明。
- **修复设置退出后失效**：深色模式 / 动效 / 播放页背景 / 音质 / 桌面歌词全部持久化到 Prefs 并在启动时恢复。
- **修复非全面屏底部导航重叠**：Root 统一 `navigationBarsPadding()`。
- **车机 1280×720 等低密度屏自动放大**（横屏高度 ≥420dp 且 density ≤1.5：`maxHeight / 420dp`，1–2 倍）；设置新增「界面大小」：整体缩放 85%–150% + 首页 / 私人 FM / 我的 / 播放页·车载 / 设置页分页面细调（标准 / 大 / 特大 / 超大），全部持久化。
- **车载 / 横屏完整播放页边距**：退出按钮与舞台上下内边距加大；关闭沉浸模式时加状态栏避让，控件不再贴边。
- v2.1.25：**移除液态玻璃律动，恢复干净的静态液态玻璃**：迷你播放器与竖屏详情页封面的液态玻璃不再有随音律起伏/流动的波形或光带，恢复为半透明白霜玻璃体 + 左上柔光 + AGSL 镜面边缘光/折射内晕/轻微色散；删除律动相关驱动循环、波形与羽化着色器代码（播放时不再逐帧重绘，更省电）；设置里移除「律动档位」；「高级液态玻璃」开关与竖屏封面静态玻璃边框保留。
- v2.1.24：**车载模式切歌 = 兼容版同款过渡**：不走果冻入仓动画，直接按兼容版方式切换（`CarStage` 交叉淡入淡出 + 横向滑入 + 缩放，歌词淡入上滑）。
- **歌单详情页改为从顶部向下拉出**（420ms + 淡入，退出向上收回）；**迷你播放器提升为 Root 全局唯一实例**，普通页面与歌单页共用同一个，打开/关闭歌单页时平滑移动位置与宽度（竖屏 58dp 上下、横屏 84dp 左右，440ms）。
- **律动只保留一层**：律动可见时不再绘制任何静态边缘光/描边，玻璃体改用 AGSL 把外缘 3.2dp 羽化到透明，没有硬轮廓；唯一清晰的边是随音律流动的水波（迷你播放器上边缘中间一段 / 竖屏封面四周整圈）；暂停或档位关闭恢复静态玻璃。
- v2.1.23：**横竖屏切换动画**：新方向布局以轻微缩放 + 从方向倾斜回正 + 淡入出现（约 460ms；「动效：关」直接切换）。
- **歌单详情页进入动画 + 迷你播放器位置切换动画**：歌单 / 我喜欢的音乐 / 最近播放曲目页从右滑入淡入、退出反向滑出；底部迷你播放器从进入前普通页面的位置平移到歌单页底部位置，横竖屏都生效。
- **律动升级**：竖屏封面液态玻璃边框改为四周整圈水波；迷你播放器保持上边缘中间一小段；振幅整体加大；新增 5 档「律动档位」（关闭 / 轻柔 / 标准 / 强 / 超强，默认「强」，保存在本地）。
- **车载模式切歌去掉果冻入仓动画**：车载下点击歌曲直接切换；普通界面保留果冻动画。
- v2.1.22：**竖屏详情页歌词恢复 5 行**：从 3 行恢复为「当前行 + 上下各两行」（远端两行小字号淡色）。
- **竖屏封面液态玻璃边框恢复律动**：播放时上边缘中间一小段随音律流动成水波波形（与迷你播放器同款）；暂停 /「动效：关」恢复静态。
- **迷你播放器律动只剩一层**：去掉顶边下波的倒影水纹；静态顶边高光在波形段自动让位，波形基线落在顶边发丝高光高度、两端与静态顶边无缝相接，不再有「一层波动一层静止」。
- v2.1.21：**律动重做（只在迷你播放器上边界中间一小段）**：去掉 v2.1.20 的整圈水波边框，玻璃恢复干净静态；参考 GitHub 音频波形可视化做法，在迷你播放器上边界中间约 44% 宽度画一条随音律流动的水波波形（行波叠加、包络收束两端、波幅随节拍起伏、下方淡倒影水纹、冷色水光+细亮线）；暂停 /「动效：关」时回到平直并消失。竖屏详情页封面液态玻璃边框保持静态。
- **修复歌单详情页迷你播放器消失**：竖屏、横屏打开歌单 / 我喜欢的音乐 / 最近播放曲目页时底部迷你播放器保留可用，列表底部自动留位；点迷你播放器可在歌单页上方展开正在播放页。
- **高级液态玻璃开关**：设置 →「外观与动效」→「高级液态玻璃」（默认开启；关闭回到经典渐变玻璃；仅主力版显示）。
- **竖屏详情页**：封面 / 歌名 / 歌手整体下移（顶部间距 2→18dp）；封面外加一圈液态玻璃边框（主力版）。
- **修复迷你播放器英文歌词扫光偏差**：改用 TextMeasurer 实测每个字符像素位置 + 按逐字/逐词时间戳定位，横竖屏迷你播放器都已修复。
- v2.1.18：**主力版液态玻璃卡片升级（Apple Liquid Glass 风格）**：参考 Apple iOS 26 Liquid Glass 思路与 GitHub 开源复刻（Kyant0/AndroidLiquidGlass、skydoves/Cloudy、rdev/liquid-glass-react）重做 —— 半透明白霜玻璃体 + 左上柔光；AGSL RuntimeShader 按圆角矩形 SDF 法线计算镜面边缘光（左上最亮、右下弱反射、指数衰减的折射内晕）；R/G/B 三通道折射带宽不同的轻微色散；API 31/32 用渐变描边近似。已应用到私人 FM 主卡片/歌曲卡片、「我的」账号卡片、迷你播放器、点歌果冻方块；兼容版保持原渐变玻璃。
- **设置 → 关于** 新增「特别鸣谢：B站用户 亚星纤维」。
- **封面缓存（内存 + 磁盘）**：`CoverCache` 内存 LRU（约 48MB）+ 磁盘 LRU（`cacheDir/covers`，上限 160MB / 1200 张，降采样到 ≤512px 的 JPEG）。列表、迷你播放器、播放页、车载页共用同一份缓存；播放时自动预取当前歌与下一首的封面；同一封面并发请求合并为一次下载；取色也复用封面缓存，不再单独下载。
- **详情页切歌动画**：竖屏播放页与车载 / 横屏完整播放页切换歌曲时，封面做交叉淡入淡出 + 缩放/横向滑入，歌名歌手淡入上滑，歌词区域淡入上滑切换（旧歌词淡出、新歌词淡入），不再瞬间硬切。
- **缓存清理**：设置 →「存储与缓存」→「封面缓存」显示内存张数与磁盘占用，点「清理缓存」清空内存 + 磁盘封面缓存与取色缓存（按钮变为「已清理 ✓」）。
- v2.1.16：**私人FM / 心动模式改为连续电台**：队列快播完时自动续拉下一批追加到队尾，列表随之增长，不再只播 3 首；遇到拿不到播放地址的歌自动跳过（连续失败 3 次才停）；普通歌单的循环 / 单曲 / 随机逻辑不变。
- **歌词放大**：车载 / 横屏完整播放页当前行 26→34sp（邻近 17→21、远端 13→15）；竖屏播放页 22→26sp（邻近 14→16、远端 11→12）。
- **匿名取流兜底**：web 匿名接口被风控（-462）时退回 EAPI 协议取流，未登录也能播放非 VIP 歌曲。
- v2.1.15：横屏 / 车载布局重做、媒体键 / MediaSession、超宽车机屏幕（1920×720）缩放、车载「我喜欢的音乐」排序修复、**主力版专属**点歌「果冻入仓」动画。
- 完整说明：[`docs/UPDATE-2.1.28.md`](docs/UPDATE-2.1.28.md)（历史：[`docs/UPDATE-2.1.27.md`](docs/UPDATE-2.1.27.md)、[`docs/UPDATE-2.1.26.md`](docs/UPDATE-2.1.26.md)、[`docs/UPDATE-2.1.25.md`](docs/UPDATE-2.1.25.md)、[`docs/UPDATE-2.1.24.md`](docs/UPDATE-2.1.24.md)、[`docs/UPDATE-2.1.23.md`](docs/UPDATE-2.1.23.md)、[`docs/UPDATE-2.1.22.md`](docs/UPDATE-2.1.22.md)、[`docs/UPDATE-2.1.21.md`](docs/UPDATE-2.1.21.md)、[`docs/UPDATE-2.1.16.md`](docs/UPDATE-2.1.16.md)、[`docs/UPDATE-2.1.15.md`](docs/UPDATE-2.1.15.md)）

---

## 先看动态（实机录屏 + 宣传片）

本仓库里的演示都是**真机操作录屏和动态宣传片**，不是静态截图。

### 实机录屏（手机竖屏）

> 真机录屏：私人FM 尝新 / 熟悉 / 心动模式切换 → 设置 → 我的歌单 → 热评 → 评论页。

[![手机竖屏实机录屏预览](media/demo-portrait.gif)](media/demo-portrait.mp4)

▶ 完整视频：[`media/demo-portrait.mp4`](media/demo-portrait.mp4)（48.8s，原录屏 720×1760）

### 实机录屏（横屏车载模式）

> 真机录屏：横屏车载模式下的私人FM 歌单常驻、尝新 / 熟悉模式切换、歌单详情展开。

[![横屏车载实机录屏预览](media/demo-landscape.gif)](media/demo-landscape.mp4)

▶ 完整视频：[`media/demo-landscape.mp4`](media/demo-landscape.mp4)（22.7s，原录屏 1760×720）

### 宣传片（60s · 1080P60 · 实机录屏版）

> 《你的下一个网易云，何必是网易云》——8 个镜头，**每一个产品镜头里播放的都是真机操作录屏（OffthreadVideo 视频），不是静态截图**：
> 标题（实时正在播放）→ 首页滚动 → 私人FM 三模式切换 → 正在播放（点开播放 / 液态玻璃 / 逐字歌词）→ 设置（120Hz / 背景 / 歌词）→ 横屏车载 → 手机 · 平板 · 车机（多路录屏）→ 结尾。

[![16:9 宣传片预览](media/promo-16x9-preview.gif)](media/promo-16x9-1080p.mp4)

- 16:9：预览 GIF · [1080p60 版本（仓库内）](media/promo-16x9-1080p.mp4) · [1080P60 原始版（GitHub Releases）](https://github.com/1229495152/cloudy-android/releases/latest)
- 9:16 竖屏版：[预览 GIF](media/promo-9x16-preview.gif) · [1080p60 版本（仓库内）](media/promo-9x16-1080p.mp4) · [1080P60 原始版（GitHub Releases）](https://github.com/1229495152/cloudy-android/releases/latest)
- 分镜拼图：[`docs/screenshots/storyboard.png`](docs/screenshots/storyboard.png)
- 录屏素材全部取自三星 SM-W7024 真机（1080×2640 竖屏与 1760×720 横屏），开启 DND 屏蔽通知图标。

> 说明：宣传片以 DrawAI 1080p30 工程渲染，再用 FFmpeg 混合插帧输出 1080p60（1920×1080 / 1080×1920 @60fps）。GitHub 单文件限制 100MB，仓库内保留压缩版，Release 里放原始 1080P60 成片。

---

## 界面截图（实机）

| 首页 | 私人FM | 正在播放 |
|---|---|---|
| ![首页](docs/screenshots/home.png) | ![私人FM](docs/screenshots/fm.png) | ![正在播放](docs/screenshots/np.png) |

| 我的 | 设置 | 横屏车载（展开） |
|---|---|---|
| ![我的](docs/screenshots/mine.png) | ![设置](docs/screenshots/settings.png) | ![车载模式](docs/screenshots/car_exp.png) |

> 截图均来自三星 SM-W7024 实机（1080×2640），已裁掉系统状态栏，避免混入其他应用的通知图标。

---

## 这个软件是什么

Cloudy 安卓版是一个把桌面端 Cloudy 的界面语言、动效与着色器背景「搬进手机」的 Android 原生音乐客户端：深空蓝黑底 + 液态玻璃 + 极光动态背景 + 逐字歌词 + 横屏车载沉浸模式，同时尽可能保持轻量、原生、开源。

它不是网易云音乐官方客户端，与网易公司无任何关联；详见 [DISCLAIMER.md](DISCLAIMER.md)。

## 核心特性

- **三栏，刚好**：首页 / 私人FM / 我的。去掉开屏广告、直播、商城、社交模块，只留下听歌相关的东西。
- **首页**：每日推荐、新歌榜、热歌榜、飙升榜、搜索（歌曲 / 歌手）、可翻页的台历组件、迷你播放条。
- **私人FM**：尝新 / 熟悉 / 心动三种模式，液态玻璃卡片 + 列表，横屏时私人 FM 歌单常驻、详情宽度动画推拉。
- **正在播放页**：Cloudy 同款 8 种着色器动态背景（AGSL 逐行移植）、液态玻璃展开 / 收起（从迷你播放条长出来）、逐字歌词柔边扫光、红心收藏、顺序 / 循环 / 单曲 / 随机四种播放模式、评论与热评。
- **横屏车载模式**：固定三区布局 + 歌单抽屉 + 曲目详情；插进车机 / 中控屏也能横屏用。
- **账号登录**：支持网易云扫码登录与 Cookie 登录；登录后可用音质取决于账号自身权益。
- **外观与动效**：深色 / 浅色主题（圆形扩散切换）、三档动效、多种背景可选。
- **高刷与沉浸**：申请系统高刷新率（最高 120Hz），全面屏沉浸，隐藏状态栏与手势条。
- **后台播放**：前台服务 + 播放通知（上一首 / 播放暂停 / 下一首），锁屏联网播放（`WAKE_MODE_NETWORK` + `WAKE_LOCK`），拔耳机自动暂停。
- **桌面歌词**：系统桌面悬浮歌词（前台服务，Android 14+ 使用 `specialUse` 类型），停用后自动降级。
- **跨 ROM 适配**：设置里给出小米 / OPPO / vivo / 荣耀·华为等 ROM 的后台保活路径与快捷入口。
- **体积小**：R8 精简后的 release 包约 26MB。

## 四个安装包，一次给全（源码 + APK）

| 版本 | 适用系统 | 包名 | minSdk | 安装包 |
|---|---|---|---|---|
| **主力版**（Compose 完整版） | Android 12+ | `com.cloudy.music` | 31 | [`dist/cloudy-android12-v2.1.28.apk`](dist/cloudy-android12-v2.1.28.apk) |
| **兼容版**（Compose，API 降级保护） | Android 6.0–11 | `com.cloudy.music.compat` | 23 | [`dist/cloudy-compat-android6-11-v2.1.28.apk`](dist/cloudy-compat-android6-11-v2.1.28.apk) |
| **墨水屏版**（独立包，可与上面版本共存） | Android 6.0+ | `com.cloudy.music.eink` | 23 | [`dist/cloudy-eink-v2.1.28-eink.apk`](dist/cloudy-eink-v2.1.28-eink.apk) |
| **经典版**（原生 View，无 Compose） | Android 4.4–5.x（4.4+） | `com.cloudy.music.classic` | 19 | [`dist/cloudy-classic-android4.4-v1.0.apk`](dist/cloudy-classic-android4.4-v1.0.apk) |

- 三个包使用不同包名（`com.cloudy.music` / `.compat` / `.classic`），可以**同时安装**在同一台设备上。
- 兼容版与经典版使用独立的 legacy 签名（`cloudy-legacy.jks`，测试签名不随仓库分发），主力版使用 debug 签名构建的 release 包。
- 安装：手机打开 APK 即可；或 `adb install -r dist/cloudy-android12-v2.1.28.apk`。
- 兼容版 vs 经典版：兼容版保留完整功能（着色器、液态玻璃、私人FM、评论、桌面歌词）；经典版为 Android 4.4 老设备准备，只保留每日推荐、搜索、播放控制、逐行歌词与 Cookie 登录。

### 安装后能做什么（快速上手）

1. 首次启动会请求通知权限（播放通知与桌面歌词需要），允许即可。
2. 底部三栏：**首页**（推荐 / 榜单 / 搜索）、**私人FM**（尝新 / 熟悉 / 心动）、**我的**（登录、我喜欢的音乐、歌单、设置）。
3. 点任意列表卡片 / 行即可播放；迷你播放条会出现在底部。
4. 点迷你播放条进入正在播放页：封面、逐字歌词、红心、播放模式、评论。
5. 车载模式：点首页右上角「车载模式」手动进入（横竖屏都有这个按钮），左上角 × 或返回键退出；设置 → 横屏与车载里可开启「横屏自动打开车载模式」（默认关闭，横屏默认是普通界面，可以正常登录）。车机的上一首 / 下一首 / 播放暂停键通过 MediaSession + 媒体键广播生效。
6. 登录：我的 → 登录（扫码或 Cookie）；登录后可用音质以账号权益为准。

## 界面与风格

- **配色**：深空蓝黑底（`#05060c`）+ 青 / 紫 / 粉极光与液态玻璃。
- **字体**：Noto Sans SC（主字体）与 Noto Serif SC（宣传物料标题）。
- **动效令牌**：从 Cloudy 源码逐项移植（`motionEase`、`pressPose`、`growOpen`、`themeReveal`、`npOpening` 等；详见下方版本历史）。
- **动态背景**：`backdrop*.go` 逐行翻译为 Android RuntimeShader（AGSL）。

## 从源码构建

环境要求：JDK 17+（本仓库的 Gradle 配置默认查找 JDK 25，可自行调整）、Android SDK（compileSdk / targetSdk 37，build-tools 37.0.0）、Gradle 9.3.1（仓库自带 wrapper）。

```bash
# 1. 根目录创建 local.properties（已在 .gitignore 中，不会提交）
#    sdk.dir=/path/to/Android/sdk

# 2. 构建三个版本
./gradlew :app:assembleRelease        # 主力版（Android 12+）
./gradlew :compat:assembleRelease     # 兼容版（Android 6–11）
./gradlew :classic:assembleRelease    # 经典版（Android 4.4+）

# 产物
# app/build/outputs/apk/release/app-release.apk
# compat/build/outputs/apk/release/compat-release.apk
# classic/build/outputs/apk/release/classic-release.apk
```

- 兼容版通过 `compat/build.gradle.kts` 的 `sourceSets` 复用 `app/src/main` 源码与资源，并叠加自己的 `AndroidManifest.xml`。
- 兼容版 / 经典版使用独立的 legacy 签名（`cloudy-legacy.jks` 不进仓库），你可以替换成自己的签名：
  `signingConfigs.create("legacy") { storeFile = file("../your-key.jks") ... }`
- 主力版 release 默认用 debug 签名（方便直接装）；正式分发前请换成你自己的 release keystore。
- `gradle.properties` 配了 jvmargs 与 AndroidX；`gradle/gradle-daemon-jvm.properties` 指向 JDK 25，如本机没有可删除或改成自己的路径。

## 测试情况与已知限制（如实说明）

- 主力版实测：红米 K60 Pro（HyperOS / Android 15，1440×3200，120Hz）——正在播放与车载模式约 122fps、导航栏隐藏、后台播放前台服务存活；三星 SM-W7024（Android 14，1080×2640）——安装、启动、首页、播放、私人FM、正在播放、设置、横屏车载均正常。
- 兼容版、经典版：在三星 SM-W7024（Android 14）上完成安装 / 启动 / 首页加载 / 点歌播放的冒烟测试。
- **Android 4.4–11 真机尚未实测**；兼容版（minSdk 23）与经典版（minSdk 19）是根据 API 级别与依赖最低版本做的兼容构建，老设备上可能遇到厂商 ROM 差异、TLS（经典版内置 TLS 1.2 兼容助手）或 MediaPlayer 行为差异。
- 已知限制：宣传片以 DrawAI 1080p30 工程渲染（工程规格上限 1920 宽 / 30fps），再用 FFmpeg 混合插帧输出 1080p60；如需 4K 可自行再放大。Android 5.x 只能使用经典版（兼容版 minSdk 23）。
- 登录使用网易云公开接口，接口随平台策略调整可能失效；登录后可用音质取决于你账号的权益，本项目不做任何绕过或破解。

## 目录结构

```
CloudyAndroid/
├── app/                     主力版：Android 12+，Kotlin + Jetpack Compose，着色器/液态玻璃/私人FM/桌面歌词等完整功能
├── compat/                  兼容版：Android 6–11，复用 app 源码与资源，独立清单与 legacy 签名
├── classic/                 经典版：Android 4.4+，原生 View + MediaPlayer，无 Compose
├── dist/                    三个可直接安装的 APK
├── media/                   实机录屏、宣传片（1080p60 压缩版 + 动图预览）
├── docs/
│   ├── screenshots/         实机截图与分镜图
│   ├── OWNERSHIP.md         作者标识与知识产权指纹清单
│   └── VERSION_HISTORY.md   历史版本说明（v1.2 – v2.1.8 存档）
├── app/.../java/com/cloudy/music/   核心源码（NetEase.kt / Player.kt / MainActivity.kt / ui/…）
├── cloudy-legacy.jks        (本地) legacy 测试签名，不随仓库分发
├── LICENSE                  AGPL-3.0 全文
├── DISCLAIMER.md            非官方声明 / 禁止商用 / 免责 / 打赏说明
├── NOTICE                   版权与上游署名
└── README.md
```

## 声明、许可与打赏

- **非官方**：本项目与网易公司、网易云音乐无任何关联、合作或授权；「网易云音乐」等商标与内容版权归其权利人所有。详见 [DISCLAIMER.md](DISCLAIMER.md)。
- **禁止商用**：本项目仅供学习、研究、技术交流与个人非商业使用；**禁止任何商业用途**（售卖、付费分发、广告变现、企业部署、商业产品集成等）。
- **打赏作者**：欢迎对作者本人（白菜不是Cabbage）自愿打赏；App 内「设置 → 打赏作者」可扫码（支付宝 / 微信），或通过 GitHub [@1229495152](https://github.com/1229495152) 联系。打赏属于自愿赠与，不构成商业授权、购买或服务承诺。
- **开源许可**：[AGPL-3.0](LICENSE)。本工程是 [nya-owo/cloudy](https://github.com/nya-owo/cloudy) 的非官方衍生作品，原项目版权归 nya-owo 所有；按 AGPL-3.0 再分发时请保留版权声明、许可文本与原件获取方式，并注明修改。
- **第三方**：Noto Sans SC / Noto Serif SC 字体（SIL Open Font License 1.1）、Jetpack Compose、AndroidX Media3 / ExoPlayer、OkHttp 等，版权归各自作者所有。

## 作者标识与指纹

本仓库在源码、构建脚本与 AndroidManifest 中嵌入了只属于作者（白菜不是Cabbage / @1229495152）的随机标识，例如：

`CLOUDY-FP-2026-c5f07b0ac441a425-CABBAGE`

完整清单与验证方法见 [`docs/OWNERSHIP.md`](docs/OWNERSHIP.md)。这些标识随 APK 的 `meta-data` 一起打包，是作者知识产权归属的指纹；再分发时请保留，不得删除或篡改。

---

*把复杂收起来，把听歌留下来。*
