# 作者标识与知识产权指纹

**作者**：白菜不是Cabbage（GitHub [@1229495152](https://github.com/1229495152)）
**项目**：Cloudy 安卓版（CloudyAndroid）· 2026

本仓库在源码、构建配置与 Android 清单中嵌入了只属于作者的随机指纹（格式 `CLOUDY-FP-2026-<16位随机十六进制>-CABBAGE`）。这些指纹随安装包一起编译进 AndroidManifest 的 `meta-data`，可通过 `aapt dump xmltree` / `apkanalyzer` / `dumpsys package` 等方式验证，用来证明本工程与安装包的来源归属。

## 指纹清单

| 位置 | 指纹 | 形式 |
|---|---|---|
| `app/src/main/java/com/cloudy/music/MainActivity.kt` | `CLOUDY-FP-2026-b3a844a4c5fdecba-CABBAGE` | 源码注释 |
| `app/src/main/java/com/cloudy/music/NetEase.kt` | `CLOUDY-FP-2026-457c8436f88a38cb-CABBAGE` | 源码注释 |
| `app/src/main/java/com/cloudy/music/Player.kt` | `CLOUDY-FP-2026-a4cbe20cb83dfe18-CABBAGE` | 源码注释 |
| `app/src/main/AndroidManifest.xml` `meta-data: com.cloudy.music.OWNER_FINGERPRINT` | `CLOUDY-FP-2026-2acd98553ec2ad9a-CABBAGE` | 清单（编进 APK） |
| `compat/src/main/AndroidManifest.xml` `meta-data: com.cloudy.music.compat.OWNER_FINGERPRINT` | `CLOUDY-FP-2026-f8b48c416c895f3d-CABBAGE` | 清单（编进 APK） |
| `classic/src/main/AndroidManifest.xml` `meta-data: com.cloudy.music.classic.OWNER_FINGERPRINT` | `CLOUDY-FP-2026-88eb8c44597dcd9b-CABBAGE` | 清单（编进 APK） |
| `classic/src/main/java/com/cloudy/music/classic/MainActivity.kt` | `CLOUDY-FP-2026-38e4367c15877ad5-CABBAGE` | 源码注释 |
| `classic/src/main/java/com/cloudy/music/classic/LegacyPlayer.kt` | `CLOUDY-FP-2026-fb65c5fa215d3400-CABBAGE` | 源码注释 |
| `app/build.gradle.kts` | `CLOUDY-FP-2026-8d51b289ca8101e4-CABBAGE` | 构建脚本注释 |
| `README.md` | `CLOUDY-FP-2026-c5f07b0ac441a425-CABBAGE` | 文档水印 |

## 验证方法

```powershell
# 查看 APK 中编入的指纹（需要 Android build-tools 里的 aapt2）
aapt2 dump xmltree dist/cloudy-android12-v2.1.8.apk --file AndroidManifest.xml | Select-String "OWNER_FINGERPRINT"

# 或安装后查看
adb shell dumpsys package com.cloudy.music | Select-String "OWNER_FINGERPRINT"
```

## 使用要求

- 保留本文件与源码中的指纹标识，不得删除、篡改或伪装成本人作品。
- 再分发衍生作品时必须保留原作者署名与 AGPL-3.0 许可，并注明修改。
- 禁止商业使用（详见仓库根目录 [`DISCLAIMER.md`](../DISCLAIMER.md)）。
