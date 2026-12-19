# 开源项目与授权 / Projects and licensing

[简体中文](README.md) · [English](README.en.md) · [LICENSE](LICENSE) · [NOTICE](NOTICE)

## 项目来源 / Origin

2026-12-18，PeanutStation 在 [Peanuts Native 0.2.2.1](https://github.com/igawa6/peanuts-native/tree/f96bf82a465bbf9f93af7d937a2ceaf6753ae175) 上修改 Android 界面、语言、主题、资料同步、桌面和外屏交互。原生运行时、转译器与兼容性工作归上游及各组件贡献者。感谢 igawa6、davdxpx 和[所有贡献者](peanuts/contributors.tsv)。

PeanutStation modifies the Android interface, localization, themes, metadata sync, launcher and display behavior as of 2026-12-18. Credit for the native runtime, translator and compatibility work belongs to the upstream authors and component contributors.

## 主要组件 / Major components

以下是主要来源与用途。具体版本、修改和版权条款以 [Android 声明](android/NOTICE.md)、[第三方目录](dm/third_party/README.md) 和各文件声明为准。
See the linked notices and per-file headers for exact revisions, modifications and terms. The table also covers inherited components and build tools.

| 来源 / Source | 用途 / Role | 许可或依据 / Terms or record |
| --- | --- | --- |
| [Peanuts Native](https://github.com/igawa6/peanuts-native) | 直接上游、Android 应用及运行时 / Direct upstream, Android app and runtime | [GPL-3.0-or-later](NOTICE) |
| [Banana Native](https://git.eden-emu.dev/moceure/BananaNative), [nxnative](https://github.com/seedds/nxnative), Swap2-Native, [Anka Native](https://github.com/EddizEge/AnkaNative) | 上游基础及移植代码 / Ancestry and ports | [MIT portions](NOTICE), [Android combined build](android/NOTICE.md) GPL-3.0-or-later |
| [Eden Duo](https://github.com/igawa6/eden-duo) | 副屏伴侣运行时及包格式 / Companion runtime and package format | [Upstream credits](README.md#credits-and-license), [NOTICE](NOTICE) for this fork |
| [Ryujinx](dm/third_party/ryujinx/README.md), [switch2mac](https://github.com/azmasm/switch2mac), [Eglantine](https://github.com/djihads80/eglantine) | 着色器转译 / Shader translation | Ryujinx MIT, task/mesh port GPL-3.0-or-later, combined translator GPL-3.0-or-later |
| [Hokkaido](https://github.com/pavelgajdo/Hokkaido), [Eden](https://git.eden-emu.dev/eden-emu/eden), [lsfg-vk](https://github.com/PancakeTAS/lsfg-vk) | 网格着色器模拟和补帧 / Mesh emulation and frame generation | [GPL-3.0-or-later](android/NOTICE.md) |
| [ooz](dm/third_party/ooz/README.md) | 解压 / Decompression | GPL-3.0-or-later per upstream notices |
| [CPython](https://www.python.org/), [Capstone](https://www.capstone-engine.org/), [python-lz4](https://github.com/python-lz4/python-lz4), LZ4 | 设备端打包 / On-device packer | PSF, BSD-3-Clause, BSD-3-Clause, BSD-2-Clause |
| [SPIRV-Tools](https://github.com/KhronosGroup/SPIRV-Tools), [Vulkan-Headers](dm/third_party/vulkan-headers/LICENSE.md) | 校验工具及图形头文件 / Validation and graphics headers | Apache-2.0, Vulkan headers Apache-2.0 or MIT per file |
| [FSR 1](dm/third_party/fidelityfx-fsr1/LICENSE.txt), FSR 3.1, [Snapdragon GSR](https://github.com/SnapdragonStudios/snapdragon-gsr) | 图像放大 / Upscaling | AMD MIT, Qualcomm BSD-3-Clause per [Android notices](android/NOTICE.md) |
| [libadrenotools](dm/third_party/libadrenotools/LICENSE), [libvpx](dm/third_party/libvpx/LICENSE), [Zstandard](dm/third_party/zstd/LICENSE), [ZBIC](dm/third_party/zstd-zbic/README.md) | 驱动加载、视频和解压 / Driver loading, video and compression | BSD-2-Clause, BSD-3-Clause + [PATENTS](dm/third_party/libvpx/PATENTS), BSD, ZBIC reader MIT |
| [Mbed TLS](dm/peanuts/third_party/mbedtls/LICENSE) | 加密组件 / Cryptography | Apache-2.0 OR GPL-2.0-or-later |
| [Noto Sans](dm/third_party/fonts/OFL.txt) | 字体子集 / Font subset | SIL OFL 1.1 |
| [nx2android](https://github.com/shirai91/nx2android), [Mistel format](dm/third_party/mistel/README.md), [vee](https://github.com/j0lol/vee), [bcdec](https://github.com/iOrange/bcdec), [AmiiboAPI](https://github.com/N3evin/AmiiboAPI) | 修复、格式库、Mii 绘制、amiibo 目录 / Fixes, format library, Mii rendering and amiibo catalog | MIT for the portions used, see [notices](android/NOTICE.md) |
| [ACNH 60 FPS + SpeedFix v1.4.5](https://github.com/tmouh/acnh-60fps) by tmouh | 转换后的补丁数据 / [Converted patch data](dm/games/01006F8002326000/speedfix60/NOTICE.md) | [CC BY-NC 4.0](https://creativecommons.org/licenses/by-nc/4.0/), 仅限非商业使用 / noncommercial only |

## 数据与音频 / Data and audio

- [TitleDB](https://github.com/blawar/titledb)（Blake Warner，[MIT 许可](android/app/src/main/assets/licenses/TitleDB-MIT.txt)）提供内置的港区和美区[目录快照](android/app/src/peanuts/titledb)。图片按需下载。分发前请另行核实商店文案及图片的权利。The APK bundles the HK.zh and US.en catalogs. Artwork downloads on demand. Check rights to third-party store descriptions and artwork separately before redistribution.
- [baunov/ps5-ui](https://github.com/baunov/ps5-ui/tree/main/public/sounds)、[TOM-BadEN](https://github.com/TOM-BadEN/Nintendo-Switch-Sounds-Effect) 和 [Mipaichik](https://github.com/Mipaichik/Nintendo-Switch-UI-Steam-Deck-Sound-Pack-) 是可选音频参考来源。第三方录音未提交。GitHub 可下载不代表可再分发。The third-party recordings are excluded. Local audio enters the APK when present. Verify permission before sharing it. See [file mapping](android/app/src/themes/README.md).
- 游戏、NUP、密钥、固件、个人存档和 Lossless.dll 需自行准备，不随源码提供。Game files, NUP packages, keys, firmware, saves and Lossless.dll are external to this source distribution.

## 分发要求 / Distribution

**整体采用 GPL-3.0-or-later。** 仅自行修改和使用无需公开仓库。向他人提供修改过的源码时，请保留版权和许可、标明修改与日期，并按 GPL 授权整体。分发 APK 或原生库时，按 GPL 第 6 条向接收者提供完整的对应源码，包含修改和必要的构建脚本。接收者无权访问的私有仓库链接无法满足此要求。不得对 GPL 覆盖部分附加限制。另行保留组件声明，核实补丁、素材及商标权利，尤其需要单独处理限制商业用途的内容。

**GPL-3.0-or-later applies to the combined work.** Private modification and use do not require public posting. When conveying modified source, retain notices and license text, identify changes and dates, and license the whole under the GPL. For APKs or native binaries, follow GPL section 6 and make the complete corresponding source, including modifications and required build scripts, available to recipients. An inaccessible private link is insufficient. Do not impose further restrictions on GPL-covered code. Preserve component notices and review separate rights to patches, assets and trademarks, particularly noncommercial material.
