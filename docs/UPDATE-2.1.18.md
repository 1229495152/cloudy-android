# Cloudy 安卓版 v2.1.18 更新公告

> **特别鸣谢：B站用户 亚星纤维**

**两个版本一起更新：**

- **主力版**（Android 12+，`com.cloudy.music`）— v2.1.18（versionCode 39）
- **兼容版**（Android 6–11，`com.cloudy.music.compat`，Android 9 车机用这个）— v2.1.18-compat（versionCode 11）

直接覆盖安装即可，登录状态与设置保留。

---

## 主力版：液态玻璃卡片升级（Apple Liquid Glass 风格）

参考 Apple iOS 26 Liquid Glass 的设计思路，以及 GitHub 上的开源复刻（Kyant0/AndroidLiquidGlass、skydoves/Cloudy、rdev/liquid-glass-react）重新制作：

- **半透明白霜玻璃体**：自上而下的通透渐变 + 左上角柔光（sheen），深色 / 浅色主题各一套；
- **镜面边缘光**：AGSL RuntimeShader 按圆角矩形 SDF 法线计算受光，左上最亮、右下有较弱的反射光，内壁有一层指数衰减的折射内晕；
- **边缘色散**：R / G / B 三通道的折射带宽略有不同，边缘出现很淡的彩色彩边，中心区域保持通透；
- **Android 12（API 31/32）**：用渐变描边近似同一套边缘受光与内晕；
- **应用位置**：私人 FM 主卡片与歌曲卡片、「我的」账号卡片、迷你播放器、点歌果冻方块；
- 兼容版保持原来的渐变玻璃卡片（本次液态玻璃升级仅主力版生效）。

## 一并包含的前两版更新（v2.1.16 / v2.1.17）

- **私人 FM / 心动模式连续播放**：队列快播完自动续拉下一批追加到队尾、到队尾续播、FM 列表实时增长、拿不到播放地址自动跳过；
- **歌词放大**：车载 / 横屏完整播放页当前行 34sp，竖屏播放页 26sp；
- **1920×720 车机屏专项适配**：超宽低密度缩放、横屏布局重做、沉浸 + 状态栏 insets 兜底；
- **封面缓存**：内存 LRU（约 48MB）+ 磁盘 LRU（上限 160MB / 1200 张），播放时预取当前与下一首封面，取色复用缓存；
- **详情页切歌动画**：封面 / 歌名 / 歌词交叉淡入淡出 + 缩放 / 滑动过渡；
- **缓存清理**：设置 →「存储与缓存」显示内存张数与磁盘占用，一键清理。

## 下载

- 主力版：[`dist/cloudy-android12-v2.1.18.apk`](../dist/cloudy-android12-v2.1.18.apk)
- 兼容版：[`dist/cloudy-compat-android6-11-v2.1.18.apk`](../dist/cloudy-compat-android6-11-v2.1.18.apk)
