<p align="center">
  <img src="art/icon-preview.png" width="120" alt="My幻行" />
</p>

# My幻行

[![License](https://img.shields.io/github/license/yizhidahaozi/MyHuanXing?style=flat-square&color=red)](LICENSE)
[![Release](https://img.shields.io/github/v/release/yizhidahaozi/MyHuanXing?style=flat-square&color=teal)](https://github.com/yizhidahaozi/MyHuanXing/releases/latest)
[![Platform](https://img.shields.io/badge/platform-Android-green?style=flat-square)](#安装与使用)

开源、免费的 Android 定位调试模块（LSPosed / Xposed），基于 MIT 项目 [XposedFakeLocation](https://github.com/noobexon1/XposedFakeLocation) 独立派生。用于**合法授权**场景下的应用调试与定位链路测试：在地图上选点、用摇杆走动、沿真实道路回放线路，可只作用于指定应用，也可注入系统级。

- 安装包：https://github.com/yizhidahaozi/MyHuanXing/releases/latest
- 源码：https://github.com/yizhidahaozi/MyHuanXing

> [!IMPORTANT]
> 本模块面向现代 **Xposed API 101+**，需较新的 LSPosed 才能加载；旧版 Xposed / EdXposed 不支持。
> 应用本身完全免费、无账号、无订阅、无授权校验；这仅是功能说明，不构成对目标应用或第三方平台的使用授权。

---

## 目录

- [功能](#功能)
- [运行模式](#运行模式)
- [兼容性指南](#兼容性指南)
- [坐标系与自动校准](#坐标系与自动校准)
- [安装与使用](#安装与使用)
- [常见问题排查](#常见问题排查)
- [设置项](#设置项)
- [构建](#构建)
- [隐私与合规](#隐私与合规)
- [许可证与归属](#许可证与归属)

---

## 功能

以下均来自当前代码中的真实实现。

### 模拟与作用域
- **目标应用管理**：在「目标应用」页勾选应用，作用域自动同步到 LSPosed，无需在 LSPosed 里手动编辑；支持按名称/包名搜索，按用户/系统/工作应用筛选；Root 下可一键强制停止并重启目标应用使模拟立即生效。
- **按应用独立配置**：在「作用域配置」页为每个作用域内应用单独设置坐标系、随机偏移与 Hook 注入时机；未单独设置的应用沿用全局配置。配置写入 LSPosed 远程偏好，由目标应用进程内的 Hook 读取。
- **注入时机三档**：极速挂载（类加载器就绪即挂，早于 `Application.onCreate`，避免首帧泄露真实位置）、双阶重试（进程启动与 `onCreate` 后各挂一次，幂等，适合自定义类加载器）、经典兼容（仅 `onCreate` 后挂载，最稳妥）。
- **定位链路 Hook**（普通目标应用进程）：`Location`、`LocationManager` 的 API 与回调，GNSS API、`GnssStatus`、NMEA 监听；Wi-Fi 身份 Hook 可伪造 SSID / BSSID / RSSI 并隐藏真实扫描结果。
- **系统级 Hook**（可选）：将 `system_server`（`system`）与电话进程（`com.android.phone`）加入作用域——前者拦截系统定位链路，后者伪造基站 / Wi-Fi 信息；需 Root + LSPosed 且重启生效。
- **隐藏模拟位置标记**（可选，默认关闭）：改编自 HideMockLocation 思路的 Hook 集，隐藏 `isFromMockProvider` 等标记；**绝不注入 `system_server`**（会导致系统反复软重启）。
- **激活提示**：模块在目标应用中激活时显示 toast，可在设置中关闭。

### 地图
- **双渲染器**：MapLibre（矢量地图，跟随明暗主题、支持旋转与离线区域）与 osmdroid（经典 OpenStreetMap 瓦片）；MapLibre 样式 URL 可自定义，留空用 OpenFreeMap。
- **地图源**：自动 / OpenFreeMap / 高德（中文）；「自动」在系统语言为中文时选高德，可显示中文街道与小区名。
- **选点与逆地理**：点击地图落点或搜索地址；选点后解析并显示小区 / 地标名，附带紧凑地址卡；可复制坐标、加入收藏或模板、清除位置；保留选点历史。
- **地址搜索**：默认用 Photon；在设置中填入自己的高德 Web 服务 Key 后，优先用高德 inputtips 搜索（中文小区 / 地标覆盖更好），无结果或异常自动回退 Photon。Key 仅保存在本机，不写入 APK。逆地理在中文环境优先用高德 regeo。
- **离线地图**（MapLibre）：下载当前视野区域，支持命名、续传、重命名、删除，无网络时可用。

### 移动
- **摇杆**：悬浮摇杆在目标应用之上实时移动位置，需「显示在其他应用上层」权限；支持恒定速度（步行 / 跑步 / 骑行 / 驾车预设）与动态速度（由推动幅度决定，上限可调）两种模式，可最小化、展开、关闭，带通知栏控制。
- **自定义线路**：地图多点成线，逐段设置速度与终点等待时间；全局速度浮动（±%，让移动更自然，单段可覆盖）；支持循环、反向、播放倍速；点可拖动排序、前移 / 后移 / 指定序号；显示总距离与预计时长。
- **沿道路**：路段可选直线或沿真实道路（汽车 / 自行车 / 步行三种 OSRM 出行方式），路径随线路保存、离线可播；服务器不可用时提示并可选择按直线播放。
- **播放控制**：通知栏与悬浮层提供开始 / 暂停 / 继续 / 停止、进度与倍速控制；悬浮窗权限非必需，可仅用通知控制。摇杆与线路互斥，不能同时运行。
- **GNSS 模拟**：基于 CelesTrak 轨道数据推算卫星天空图与 NMEA 报文，配合首次定位策略生成模拟 GNSS 状态、星历与定位数据。

### 应用
- **收藏**：分别收藏位置与线路，可编辑、重命名、删除，线路显示点数。
- **模板**：把当前位置与配置保存为模板，供快速套用与更新。
- **备份还原**：导出 / 导入全部设置、收藏、外观与线路；导入时若模块未激活会给出部分导入提示。
- **外部控制**（默认关闭）：允许其他应用或 `adb shell` 通过广播开始 / 停止模拟与设置坐标，无权限校验，仅在可信设备启用。
- **在线更新**：检查 GitHub Releases，发现新版本后下载安装；下载显示进度 / 百分比、可取消与重试，国内走加速节点并校验 APK 文件头。
- **状态诊断**：抽屉 →「状态诊断」一页汇总模块是否激活、定位 / 悬浮窗 / 通知 / 电池权限、当前目标坐标与注入坐标系、运行模式与作用域应用数、设备信息，并按状态给出针对性的排查建议，可一键跳转开发者选项。另有「位置质量自检」，以 0–7 分展示水平 / 垂直精度、海拔、速度精度、自然抖动、模拟标记隐藏、GNSS 模拟这几项的覆盖情况——这些字段不改变坐标，只是把「模拟特征」可视化，便于排查被目标应用识别的原因。所有数据仅来自本机，不上传。
- **位置质量预设**：设置 → 位置新增一键「省电 / 均衡 / 拟真」三档。省电只注入经纬度（兼容性最高）；均衡上报适度的水平 / 垂直精度，避开「海拔 0 / 垂直精度 -1」的典型模拟特征；拟真额外上报平均海平面与速度精度并加入约 1.5 米自然抖动。手动改任一项后会变成「自定义」。
- **界面**：中 / 英 / 德三语、明暗 / 跟随系统主题、手风琴分组的设置页（支持搜索与重置），关于页展示创建者 `yizhidahaozi`、贡献者头像列表与上游项目致谢。可拖动的圆形开始 / 停止按钮（空闲琥珀色、运行青绿色，带颜色过渡动画）。

---

## 运行模式

| 模式 | 要求 | 说明 |
| --- | --- | --- |
| Hook（默认） | Root + LSPosed（API 101） | 在 LSPosed 中启用模块，勾选目标应用；标准定位链路 Hook |
| 系统 | Root + LSPosed | 开启「系统级 Hook」并将 `system`、`com.android.phone` 加入作用域，作用于系统 / 电话进程 |
| 开发者 | 免 Root，需授权 | 用 Android 公开测试位置提供者接口；需在开发者选项中设为模拟位置应用，或 `adb shell appops set com.myhuanxing.app android:mock_location allow`；系统仍标记模拟位置 |
| ROOT | Root，免 LSPosed / 电脑 | 通过 `su` 在本机授予模拟位置 app-op，再启动测试位置提供者引擎；系统仍标记模拟位置，建议保持前台 |

同一时间只启用一种模式，切换后建议重启目标应用或设备。要求 Android 10+（API 29），支持 `arm64-v8a` / `armeabi-v7a`。

> [!NOTE]
> 遵循最小作用域原则：只勾选真正需要调试的应用。Hook / 系统模式运行在 LSPosed；开发者 / ROOT 模式走系统测试位置提供者。隐藏模拟位置标记绝不注入 `system_server`。

---

## 兼容性指南

My幻行只做**开发调试 / 功能测试 / 个人研究**用途的定位模拟，不内置任何针对特定商业应用的作弊功能（如消息防撤回、步数 / 余额修改、游戏作弊等）。不同目标应用对模拟位置的接受程度差异很大，下面按类型给出可落地的建议。

| 应用类型 | 建议模式 | 说明 |
| --- | --- | --- |
| 普通地图 / 天气 / 生活类 | Hook（默认） | 标准定位链路 Hook 即可生效，勾选目标应用后重启它 |
| 使用自带定位 SDK 的国内 App | Hook + 自动坐标系 | 保持「自动」坐标基准，SDK 会把 WGS-84 转成自己的底图，避免偏移 |
| 对模拟标记敏感的应用 | Hook + 模拟标记隐藏 + 均衡/拟真预设 | 隐藏 `isFromMockProvider` 并上报完整元数据；**不要勾选 `system` 作用域来用隐藏标记** |
| 无 Root / 无 LSPosed 的环境 | 开发者 / ROOT | 走系统测试位置提供者，会被系统标记为模拟位置 |
| 需要基站 / Wi-Fi 一起模拟 | 系统 Hook | 将 `system`、`com.android.phone` 加入作用域，重启生效 |

**容易出现的问题与处理：**
- **地图类应用显示真实位置**：多为应用进程内还有融合定位（GMS / 厂商 fused location）缓存，强制停止并重新打开；必要时在「注入时机」选双阶重试。
- **判断为模拟位置**：先用「均衡」或「拟真」预设补齐精度 / 海拔 / 抖动元数据，再按需开启模拟标记隐藏；部分应用还会校验定位来源，这类无法保证。
- **OEM Rom 差异**：小米 /  OPPO / vivo 等自带定位服务可能在「系统级 Hook」下才完全生效；遵循最小作用域，优先只勾目标 App。

> [!NOTE]
> 不使用本工具违反任何平台规则或法律（例如虚假考勤、刷单、游戏作弊）。因违规使用导致的账号限制或法律责任由使用者自行承担。

---

## 坐标系与自动校准

- 选点坐标按当时底图的坐标系记录：OpenFreeMap = WGS-84，高德 = GCJ-02（中文环境 `AUTO` 自动选高德）。
- Android 系统 Location API 的经纬度契约是 **WGS-84**；高德 / 百度 / 腾讯等 SDK 拿到后会自行转换成自己的底图坐标系再绘制。
- 因此默认「自动」模式下，App 先把选点换回 WGS-84 再注入，四种运行模式（Hook / 系统 / 开发者 / ROOT）共用同一基准。这样避免了把 GCJ-02 直接喂给系统 API、被 SDK 二次偏移约 500 米——表现为模拟线路「穿小区、乱跑」，而本 App 底图沿线正常。
- 少数绕过系统契约、直接消费裸坐标的应用，可在「运行模式」或「作用域配置」页手动指定 GCJ-02 / BD-09 / WGS-84。实现见 `data/CoordinateSystem.kt`、`xposed/utils/LocationUtil.kt`、`manager/mock/MockProviderEngine.kt`。

---

## 安装与使用

1. 安装 APK（可从上面的 Release 链接获取，或自行构建）。
2. 在较新的 LSPosed 中启用模块。
3. 打开应用，在「目标应用」中勾选要生效的应用（**作用域在应用内管理，无需在 LSPosed 手动编辑**）。若使用 Hook / 系统模式，首次添加应用需强制停止并重新打开一次，之后改动即时生效。
4. 在地图上选点或搜索地点，按需调整位置参数、坐标系与随机偏移。
5. 抽屉 →「运行模式」选择模式（Hook / 系统 / 开发者 / ROOT），点击「开始模拟」。
6. 需要走动时用地图上的摇杆；需要按路线移动时切到「模拟线路」模式加点并播放。
7. 结束后停止模拟；必要时强制停止并重新打开目标应用。

> 系统级 Hook 与外部广播控制均为可选、默认关闭，开启它们会带来额外的系统影响与安全风险，请仅在理解后果时启用。

遇到问题时先看抽屉 →「状态诊断」，它会显示哪一环节还没就绪。以下是常见情况：

### 模块未激活 / 模拟不生效
- 确认 LSPosed 中已启用 My幻行、作用域勾选了目标应用，且 LSPosed 版本支持 Xposed API 101+；旧版 Xposed / EdXposed 无法加载。
- 首次添加应用、或改动作用域后，需**强制停止并重新打开目标应用**；系统 / 电话进程作用域需重启设备。
- 「状态诊断」中「模块激活」显示「已开启」才说明 Hook 服务已连接。

### 目标 App 显示真实位置
- 高德等 App 可能先读自身定位缓存，再融合 GPS / 网络 / Wi-Fi / 基站与 SDK 定位，目标点离真实位置很远时会有几秒到十几秒延迟。请等待约 5–15 秒、清除目标 App 缓存后重开，或先近距离验证。
- 微信、美团等若同时参考 IP / 网络区域，跨地区测试时出口地区与目标差异过大会影响定位；VPN 只改变网络出口，不修改模拟坐标。
- 目标 App 若做 anti-mock 检测、服务端校验或账号风控，可能拒绝模拟位置——本项目不承诺绕过任何 App 的检测。

### 定位偏移约 500 米 / 线路穿小区乱跑
- 这是坐标系被二次转换的典型症状。保持「运行模式 → 坐标模式」为**自动**：选点坐标先换回 WGS-84 再注入，系统 Location API 契约就是 WGS-84，地图 SDK 会自行转换。
- 「状态诊断」的「注入坐标系」应为 `WGS84`；若不是，按提示改回自动。仅当目标 App 明确消费裸坐标时才手动指定 GCJ-02 / BD-09。

### 后台运行被中断
- 在系统设置中把 My幻行设为不受电池优化限制，并允许后台运行 / 自启动（不同厂商路径不同）。
- 需要摇杆时常驻通知栏；悬浮窗权限只在使用悬浮控制时必需，可仅用通知控制。

### 搜索不到中文地址
- 默认 Photon 对中文小区 / 地标覆盖有限。到设置中填入自己的**高德 Web 服务 Key**（inputtips 类型）后可显著改善，无结果会自动回退 Photon。Key 只存本机。
- 搜索需要联网；地图瓦片、逆地理、路线规划均依赖对应公共服务，不能视为完全离线。

### 更新下载慢或没反应
- 下载走国内加速节点，失败会自动切换备用线路并显示百分比、可取消 / 重试；请确认已授予安装未知来源应用权限，并留足存储空间。

> 以上排查不改变任何目标 App 的检测逻辑；若模拟被对方风控识别，属于目标 App 自身策略，本项目不提供绕过能力。

---

## 设置项

设置页按分类手风琴分组（默认展开当前组，支持搜索、单项重置与全部重置）：

- **语言**：应用语言（跟随系统 / 中文 / 英文 / 德语）。
- **更新**：检查更新（需确认后才下载）。
- **外观**：应用主题（跟随系统 / 浅色 / 深色）。
- **通知**：隐藏「虚拟位置已启用」toast。
- **外部控制**：允许外部广播控制（默认关闭）。
- **搜索与路线**：高德搜索 Key（可选，填自己的 Web 服务 Key 增强中文搜索）、搜索服务器（Photon 兼容，默认 `photon.komoot.io`）、路线服务器（OSRM，`{profile}` 替换为 car / bike / foot）。
- **地图**：渲染器（osmdroid / MapLibre）、MapLibre 样式 URL、离线区域管理、地图源（自动 / OpenFreeMap / 高德）。
- **系统级 Hook**：启用系统级 Hook（需重启）。
- **Wi-Fi 身份**：启用 Wi-Fi 身份 Hook、SSID、BSSID、RSSI（-127~0 dBm）。
- **位置**：随机附近位置与半径、GPS 噪声（低 / 正常 / 高）、水平 / 垂直精度、速度及速度精度。
- **海拔**：自定义海拔、平均海平面及其精度。
- **移动**：自定义速度。
- **摇杆**：恒定 / 动态模式、速度预设（步行 / 跑步 / 骑行 / 驾车）、最大速度。

---

## 构建

JDK 21 + Android SDK 36 + Gradle Wrapper 8.9（Gradle 8.9 不支持 JDK 25）。Android Studio 打开项目根目录即可，或用命令行：

```bash
./gradlew assembleRelease
```

- 产物：`app/build/outputs/apk/release/app-release.apk`；调试包用 `assembleDebug`。
- release 读取项目根 `keystore.properties`（已 gitignore）指向的正式密钥；无密钥时回退 debug 签名，不影响编译。构建后自动校验 Gson 模型未被混淆，防止闪退回归。
- 安装包与校验文件在 `dist/`（按版本分目录），证书指纹见 `dist/CERT_FINGERPRINT.txt`。私钥在仓库外的 `openlocus-signing/`，**务必备份**。

> 从 2.0.0 起应用更名为 My幻行、包名改为 `com.myhuanxing.app`，这是一个全新应用：旧版 My轻路（`com.myqinglu.app`）需先卸载再安装，数据不迁移；LSPosed 中需重新启用模块并勾选作用域。

---

## 隐私与合规

不上传位置、账号或设备信息，无遥测、激活或许可校验请求。地图与搜索使用可自行替换的公共服务（Photon 地址搜索、高德逆地理、OSRM 路线规划、OpenFreeMap / 高德瓦片、CelesTrak GNSS 轨道），默认地址见设置页。

本项目仅用于合法、已授权的测试、开发调试与学习研究。请勿用于绕过平台规则、虚假打卡签到、获取不当利益或侵犯他人权益，使用者自行承担后果；作者对设备损坏或滥用不负责任。

---

## 许可证与归属

- 本项目采用 [MIT License](LICENSE)。
- **代码基座**：[noobexon1/XposedFakeLocation](https://github.com/noobexon1/XposedFakeLocation)（MIT）；隐藏模拟位置标记的思路参考 [auag0/HideMockLocation](https://github.com/auag0/HideMockLocation)（已归档、无许可证），本项目未复制其代码，而是独立实现等价能力。
- **依赖与公共服务**：[libxposed API](https://github.com/libxposed/api)、[LSPosed](https://github.com/LSPosed/LSPosed)、[MapLibre Native](https://github.com/maplibre/maplibre-native) 与 [OpenFreeMap](https://openfreemap.org/)、[OSMDroid](https://github.com/osmdroid/osmdroid) 与 [OpenStreetMap](https://www.openstreetmap.org/copyright) 贡献者、高德地图、[Photon](https://photon.komoot.io/) 地址搜索、[OSRM](https://project-osrm.org/) 路径规划、[CelesTrak](https://celestrak.org/) GNSS 轨道、[Jetpack Compose](https://developer.android.com/jetpack/compose) 与 [Material Design 3](https://m3.material.io/)、[Line Awesome Icons](https://icons8.com/line-awesome)。
- 包名 `com.myhuanxing.app`，LSPosed 列表显示为 `My幻行`；图标由 `art/generate_icons.py` 可复现生成。关于页展示创建者 `yizhidahaozi`、通过 GitHub API 加载的贡献者，以及两个上游 Hook 项目的链接与贡献者。
