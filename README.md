<div align="center">

  <img src="assets/brand/app_logo_wordmark.png" alt="Nuvio" width="300" />

  <p>
    A free, open-source media app for your phone, your desktop, and the TV you already own.
    <br />
    Bring your own sources. Nuvio turns them into a library with artwork, ratings, subtitles, and your place saved on every screen.
  </p>

  [Website](https://nuvio.tv) · [GitHub releases](https://github.com/NuvioMedia/NuvioTV/releases/latest) · [Support Nuvio](https://nuvio.tv/support)

</div>

## Get Nuvio TV

- [Android TV on Google Play](https://play.google.com/store/apps/details?id=com.nuvio.app)
- [Android TV APK](https://github.com/NuvioMedia/NuvioTV/releases/latest)

## Build from source

```bash
git clone https://github.com/NuvioMedia/NuvioTV.git
cd NuvioTV
./gradlew :app:assembleFullDebug
```

Nuvio TV is built with Kotlin, Jetpack Compose, TV Material 3, and Media3. Development requires Android Studio, a JDK, and the Android SDK.

## MiTV4A 移植分支（mitv4a-porting）

本仓库当前检出的是面向 **小米电视 4A / Android 6.0.1（API 23）** 的移植分支，在官方 NuvioTV 基础上做了降级适配与本地功能增强。核心变更：

- minSdk 24 → 23，含默认方法脱糖（R8 桥），构建务必使用 `assembleFullRelease`
- TLS 信任链、插件运行时（QuickJS）、TMDB 连通性与代理适配
- 内置 Usenet、CCTV h5e 原生解密、TVBox 式搜索增强
- 智能自动播放（`SMART_MATCH`）：按设备能力、即时可用、语言与中文流标签选最优来源

构建（本机需 JDK 21 + Android SDK；也可直接用 GitHub Actions）：

```bash
./gradlew :app:assembleFullRelease
```

产物为 `app-full-universal-release.apk` 与 `app-full-armeabi-v7a-release.apk`。MiTV4A 为 32 位设备，安装 `armeabi-v7a` 版本。

## 文档

详细技术说明与操作手册均为本地文件，按主题查阅：

| 文档 | 内容 |
|---|---|
| [NuvioTV_MiTV4A_移植报告.md](./NuvioTV_MiTV4A_移植报告.md) | API 23 降级全部改动、构建与验证证据链 |
| [AUTO_PLAY.md](./AUTO_PLAY.md) | 四种自动流选择模式、Smart 评分权重、正则联动、API 23 适配与真机验证清单 |
| [BUILT_IN_USENET.md](./BUILT_IN_USENET.md) | 内置 Usenet 与发布选择 |
| [STREAM_FALLBACK.md](./STREAM_FALLBACK.md) | Usenet 失败自动换源 |
| [docs/USENET_SORTING.md](./docs/USENET_SORTING.md) | 发布标题解析与排序配置 |
| [H5E_NATIVE_PORT_REVIEW.md](./H5E_NATIVE_PORT_REVIEW.md) | CCTV h5e 原生解密移植评审 |
| [ACCESSIBILITY_HANDOVER.md](./ACCESSIBILITY_HANDOVER.md) | 无障碍适配 |

## License

[GNU General Public License v3.0](./LICENSE)
