# Cloudy 安卓版 v2.1.27 更新公告

> **特别鸣谢：B站用户 亚星纤维**

**本次更新三个安装包：**

- **主力版**（Android 12+，`com.cloudy.music`）— v2.1.27（versionCode 48）
- **兼容版**（Android 6–11，`com.cloudy.music.compat`）— v2.1.27-compat（versionCode 20）
- **墨水屏版**（`com.cloudy.music.eink`，Android 6+）— v2.1.27-eink（versionCode 20）

直接覆盖安装即可，登录与设置保留。

---

## 修复 GitHub Issue #1 / 宫城姬野反馈：播放详情页控件太靠下、关闭沉浸后顶部按钮太靠上

- **竖屏正在播放页**（Issue #1 截图场景）：
  - 底部控制区留白 14dp → **28dp**（再叠加 Root 统一的导航栏安全区 `navigationBarsPadding`），进度条 / 播放控制不再贴着屏幕底边；
  - 关闭「全面屏沉浸」时页面自动加 `statusBarsPadding()`，并把顶栏额外上边距从 24dp 调整为 10dp（合计在状态栏下方留出合理间距），「收起 / 更多」按钮不再紧贴状态栏；
  - 开启沉浸模式（状态栏隐藏）时保持原来的 24dp 顶栏间距，不受影响。
- **车载 / 横屏完整播放页**（v2.1.26 已改，本次一并保留）：退出按钮顶部 6→10dp，中央舞台顶部 12→16dp、底部 10→18dp；关闭沉浸模式时 `statusBarsPadding()` 避让状态栏，底部导航栏安全区由 Root 统一处理。

## 同时包含 v2.1.26 的全部内容

- 修复「每日推荐」显示成新歌榜（首页与车载改用 `/api/v3/discovery/recommend/songs` 的 `dailySongs`，未登录提示登录，登录/切号自动重拉）；
- 全新独立「墨水屏版」（高对比浅色、不加载封面图、静态界面与背景）；
- 设置持久化修复（深色模式 / 动效 / 播放页背景 / 音质 / 桌面歌词）；
- 非全面屏底部导航栏重叠修复（Root 统一 `navigationBarsPadding()`）；
- 车机 1280×720 等低密度屏自动放大 + 设置「界面大小」（整体 85%–150% + 首页 / 私人 FM / 我的 / 播放页·车载 / 设置页分页面细调，全部保存）；
- 车载边距与关闭沉浸时的状态栏避让。

## 下载

- 主力版：[`dist/cloudy-android12-v2.1.27.apk`](../dist/cloudy-android12-v2.1.27.apk)
- 兼容版：[`dist/cloudy-compat-android6-11-v2.1.27.apk`](../dist/cloudy-compat-android6-11-v2.1.27.apk)
- 墨水屏版：[`dist/cloudy-eink-v2.1.27-eink.apk`](../dist/cloudy-eink-v2.1.27-eink.apk)
