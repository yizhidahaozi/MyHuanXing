<p align="center">
  <img src="art/icon-preview.png" width="132" alt="My轻路 icon" />
</p>

# My轻路

**开源坐标 · 免费的、无账号的 Android 定位调试模块（LSPosed / Xposed）。**

My轻路 是一个从 MIT 开源上游独立派生出来的新项目，用于**合法授权**的应用调试与定位链路测试。

> **完全免费 · 无账号 · 无会员 · 无订阅 · 无试用 · 无激活码 · 无授权校验 · 无云端许可服务**
> 全部功能开箱即用，代码里不存在登录、激活、订阅或 entitlement 检查，也没有任何功能被付费墙挡住。

**仓库**：https://github.com/yizhidahaozi/My轻路 　·　**下载已签名 APK**：https://github.com/yizhidahaozi/My轻路/releases/latest

---

## 品牌与标识

| 项目 | 定稿 |
| --- | --- |
| 应用名 / 模块名 | `My轻路`（LSPosed 列表显示为 `My轻路 (开源坐标)`） |
| 中文名 | 开源坐标 |
| 短名（工具栏） | `OL` |
| 标语 | 开源定位调试 · 无账号 无订阅 / *Open location testing. No account, no subscription.* |
| 包名 / namespace | `com.myqinglu.app` |
| 主色 | 墨青 `#0B2F3A`、信号青 `#1FD1B0`、信标琥珀 `#FFC24B` |

图标是**开放坐标环 + 四方位刻度 + 虚线内环 + 琥珀靶心**，落在淡坐标网格上：分别对应开源、坐标系、可控定位点，与上游「实拍地图 + 粉色图钉」明确区分。全套资源由 `art/generate_icons.py` 可复现生成，包含 adaptive icon 的 background / foreground / monochrome 三层（Android 13+ 主题图标）、各密度旧版圆形图标与品牌预览图：

```bash
python -m pip install Pillow
python art/generate_icons.py
```

前景图形整体收在 66dp 安全区之内，因此圆形、方圆形等不同启动器遮罩下都不会裁掉刻度。Compose 主题色同步为品牌色（Android 12+ 仍优先 Material You 动态色）。

---

## 与 LocusMimic 的关系

本项目**不是** LocusMimic 的破解版、去广告版或修改版，也没有反编译、patch 或移除过它的任何授权逻辑。

LocusMimic 自 1.2.1 起源码私有维护，公开仓库只有发布资料与签名 APK，并带有 V2 授权（试用、订阅、邮箱绑定、设备恢复）和受管理地图服务。它的上游是两个开源项目：

- [noobexon1/XposedFakeLocation](https://github.com/noobexon1/XposedFakeLocation) — MIT，完整 Android 工程，本身就是本项目的主要基座
- [auag0/HideMockLocation](https://github.com/auag0/HideMockLocation) — 隐藏模拟位置标记的思路来源

My轻路 选择从**明确授权可修改、可再分发的 MIT 上游**重新构建，因此不存在绕过任何商业授权的问题，也不需要任何账号。功能覆盖与 LocusMimic 公开描述的能力高度重叠，但实现、包名、界面与配置体系都是独立的。

---

## 功能对照（公开资料 + 设备黑盒观察）

参照对象：`com.locusmimic.app` **2.4.0 (20400)**，minSdk 30 / target 36，OnePlus 8T (KB2000)。资料来源为公开 [README](https://github.com/wchunlin1006/LocusMimic)、[更新日志](https://github.com/wchunlin1006/LocusMimic/blob/main/更新日志.md)、`docs/FORK_CHANGES.md`、`docs/EXTERNAL_CONTROL.md`，以及在已连接设备上用 `screencap` / `uiautomator dump` 做的界面观察。**没有 pull 或反编译 APK，没有接触授权逻辑**；1.2.1 之后的实现源码由作者私有维护，公开仓库明确不含 Android/Web/服务端源码与构建工程。

| 能力 | My轻路 |
| --- | --- |
| 按应用作用域（搜索、系统应用、强制重开使新进程生效） | ✅ 已有 |
| 每应用独立坐标系 / 随机偏移 | ✅ 1.1.0 新增 |
| 注入时机：极速挂载 / 双阶重试 / 经典兼容 | ✅ 1.1.0 新增 |
| 四种运行模式：Hook / 系统 / 开发者(Mock Provider) / ROOT | ✅ 1.1.0 对齐 |
| 系统级 Hook、`com.android.phone` 与系统服务链路 | ✅ 已有 |
| 外部广播控制（默认关闭，需用户主动开启） | ✅ 已有 |
| `Location` / `LocationManager` / GNSS / NMEA / Wi-Fi 身份 / 三态 Mock 标记 | ✅ 已有（掩码可选） |
| 4G/5G 基站模拟（telephony Hook） | ✅ 已有；环境扫描、地图匹配、数据库导入与模板管理 🔜 |
| 地图选点、地点搜索、收藏、坐标跳转、离线地图、样式与服务器可配 | ✅ 已有 |
| 路径模拟（多航点、OSRM、摇杆、循环、速度、悬浮控制） | ✅ 已有 |
| 位置参数（精度/海拔/速度/随机偏移）、坐标系 WGS-84/GCJ-02/BD-09 | ✅ 已有 |
| 蓝牙模拟、NFC 模拟、WIFI/基站高级配置 | 🔜 2.4.0 中属订阅墙能力，未纳入本次 |
| 地址解析（逆地理编码）、选点历史记录 | ✅ 1.2.0 新增（选点地址卡 + 最近 30 条历史） |
| 自动启停（按应用/Activity + 每日时间范围）、真实路径跟随与采集、自然速度变化、跑道不规则度、地图方向跟随 | 🔜 |

> 未纳入的自动化/画中画类功能需要改动前台服务与 Activity 生命周期；在刚修复混淆闪退后，优先保证稳定性，暂不以未当面验证的大改引入新风险。
| 收藏夹搜索/重命名、2D/3D 与图层切换、在线更新、加速度步频适配、运行日志导出 | 🔜（部分已有等价能力） |
| 权益状态、试用、订阅、邮箱绑定、多设备、设备恢复、受管理地图服务、通知留言 | ⛔ 明确不做：需要账号与私有服务端，与本项目「无账号无订阅」的目标冲突 |

结论：核心的 **作用域 + LSPosed 模块能力**（按应用作用域、每应用独立配置、注入时机、四种运行模式、Hook 链路、外部控制）已完整对齐；地图与路径这两大块本来就是共同 MIT 上游的能力。订阅墙后的环境与工具、以及依赖私有服务的自动化/权益体系不在本次范围。

---

## 功能

### 地图与选点
- MapLibre / osmdroid 双渲染器，OpenFreeMap 明暗样式，自定义样式 URL
- 离线地图区域下载与管理
- 地图选点、坐标跳转、地点搜索（Photon 兼容服务）、当前位置定位
- 收藏地点；路径收藏与模板

### 位置参数
- 精度、海拔、垂直精度、平均海平面高度及其精度、速度、速度精度
- 随机偏移半径（在设定半径内均匀随机取点）
- 坐标系：WGS-84 / GCJ-02 / BD-09（新增）

### 路径与移动模拟
- 多航点路径编辑，OSRM 沿道路贴合
- 自动播放、暂停、循环、速度档位、悬浮播放控制
- 摇杆手动移动、速度预设、悬浮摇杆窗
- 路径/摇杆状态与 Hook 侧实时同步

### 定位链路
- 按应用作用域 Hook（`Location` / `LocationManager` / GNSS / NMEA / Wi-Fi 身份）
- GNSS 卫星天空、NMEA 语句、轨道数据与芯片配置模拟
- `com.android.phone` 基站/telephony Hook；可选系统级 Hook
- 可选隐藏模拟位置标记（默认关闭，见下）

### 管理器
- 备份与还原、多语言（中/英/德）、明暗主题
- 外部广播控制**默认关闭**，需用户主动开启
- 关于页展示上游贡献者，抽屉内保留开源归属入口

### 本项目新增
1. **运行模式页**：Hook 模式、系统模式、开发者模式、ROOT 模式四选一
2. **作用域配置页**：每应用独立坐标系 / 随机偏移，以及 LSPosed Hook 注入时机三档
3. **坐标系转换**：纯 Kotlin 实现 WGS-84 ↔ GCJ-02 ↔ BD-09，Hook 侧在构造 `Location` 前完成转换
4. **开发者 / ROOT 模式**：用 Android 公开的测试位置提供者接口注入位置，ROOT 模式可在本机自行授权 app-op
5. **隐藏模拟位置标记**：独立实现的开关式 Hook 集，默认关闭

---

## 运行模式与要求

| 模式 | 要求 | 说明 |
| --- | --- | --- |
| Hook 模式（默认） | Root + LSPosed（API 101） | 在 LSPosed 中启用模块，只勾选需要测试的应用 |
| 系统模式 | Root + LSPosed | 需同时在设置中开启「系统级 Hook」并添加 `system` 作用域 |
| 开发者模式 | 无 Root，需设备所有者授权 | 开发者选项设为模拟位置应用，或 `adb shell appops set com.myqinglu.app android:mock_location allow`；系统仍会标记为模拟位置 |
| ROOT 模式 | Root（无需 LSPosed / 电脑） | 用 `su` 在设备本机授予 `android:mock_location` app-op，再运行公开测试位置提供者引擎 |

同一时间只启用一种模式。切换后建议重启目标应用或设备。Android 10（API 29）及以上，支持 `arm64-v8a` / `armeabi-v7a`。

### 作用域与注入时机

「作用应用」页管理 LSPosed 作用域（搜索、系统应用、强制重开使新进程生效）；「作用域配置」页为作用域内**每个应用单独**设置坐标系与随机偏移，并选择 Hook 注入时机：

| 注入时机 | 行为 |
| --- | --- |
| 极速挂载 | 进程类加载器就绪即挂载，早于 `Application.onCreate`，开销最低且避免首帧泄露真实位置 |
| 双阶重试 | 进程启动时挂载 + `onCreate` 后补挂（幂等），适合厂商定位 SDK / 自定义类加载器 |
| 经典兼容（默认） | 仅 `onCreate` 完成后挂载，对启动敏感应用最稳妥，但首帧可能是真实位置 |

每应用配置由 `data/ScopeProfile.kt` 编解码后写入 LSPosed 远程偏好，`ModuleEntry` 把进程包名注入 `LocationUtil`，Hook 侧据此解析各自的坐标系与随机偏移；未单独设置的字段自动跟随全局。切换注入时机后请重启目标应用。

> 隐藏模拟位置标记只在普通应用进程安装，**绝不注入 `system_server`**：在 `system_server` 中 Hook `android.location.Location` 会导致 `LocationProviderManager` 请求计数失配并触发反复软重启（HideMockLocation issue #29）。

---

## 构建

已验证的本地工具链：

- JDK 21（Gradle 8.9 不支持 JDK 25；AGP 8.7.0 / Kotlin 2.2.10）
- Android SDK Platform 36、Build Tools 36
- Gradle Wrapper 8.9

```bash
# Windows (Git Bash)
export JAVA_HOME=/f/AndroidDev/jdk21/jdk-21.0.13.1+2
export ANDROID_HOME=/f/AndroidDev/Sdk
./gradlew :app:assembleDebug

# 或在 Android Studio 里直接打开项目根目录
```

产物：`app/build/outputs/apk/debug/app-debug.apk`（约 32 MB，含 MapLibre native 库）。
release 构建读取项目根 `keystore.properties`（已 gitignore）指向的正式密钥，签出 v2 签名的分发包；克隆仓库但没有该密钥时自动回退 debug 签名，不影响编译。详见下节。
现成安装包在 `dist/`：`My轻路-1.1.0-release.apk`（推荐）、`My轻路-1.1.0-debug.apk`、`SHA256SUMS.txt`、`CERT_FINGERPRINT.txt`。

不需要任何 API Key、账号、私有服务端或 `local.properties`。

---

## 分发与签名

`dist/My轻路-1.1.0-release.apk` 用独立的正式 keystore 签名（RSA 3072、有效期 10000 天、APK Signature Scheme v2），可以直接发给别人安装。证书指纹与校验命令见 `dist/CERT_FINGERPRINT.txt`：

```bash
apksigner verify --print-certs My轻路-1.1.0-release.apk
sha256sum -c SHA256SUMS.txt
```

密钥与密码**不在 git 仓库内**：keystore 放在项目目录之外的 `openlocus-signing/`（`openlocus-release.p12` + `credentials.txt`），项目根的 `keystore.properties` 只是指向它且已被 `.gitignore` 排除。**务必备份这个目录**——私钥丢失后，后续版本无法覆盖安装在此版本之上，用户只能卸载重装。没有密钥的克隆仍可正常编译，只是 release 会回退到 debug 签名。

> 若设备上已装过此前 debug 签名的同版本包，需先卸载再安装正式签名包；两者证书不同，Android 不允许覆盖安装。

---

## 安装与使用

1. 安装 APK。
2. 在 LSPosed 中启用 My轻路，仅勾选需要调试的目标应用（最小作用域原则）。
3. 打开应用，在地图上选点或搜索地点，按需调整位置参数。
4. 抽屉 →「运行模式」选择模式、坐标系；点击「开始模拟」。
5. 结束测试后停止模拟；必要时强制停止并重新打开目标应用。

免 Root 用法：抽屉 →「运行模式」→ 选 Mock Provider → 启动，按页面提示先授权 app-op。

外部广播控制（Intent 开始/停止/设置坐标）默认关闭，仅在明确需要本地自动化时开启。

---

## 坐标系说明

地图瓦片是 WGS-84。目标应用若使用国内地图 SDK（高德/腾讯用 GCJ-02，百度用 BD-09），直接喂 WGS-84 会出现数百米偏移。运行模式页选择目标坐标系后，Hook 侧在 `LocationUtil.updateLocation()` 中把选点坐标转换后再构造 `Location`。转换实现见 `data/CoordinateSystem.kt`，为纯 Kotlin、无 Android 依赖。

---

## 隐私、网络与外部服务

应用不会上传位置、账号或设备信息，也没有遥测、激活或许可校验请求。地图与搜索能力会产生以下**可自行替换**的网络请求：

| 用途 | 默认服务 | 可配置 |
| --- | --- | --- |
| 地址搜索 | `https://photon.komoot.io` | 设置 → 搜索服务器 |
| 沿路规划 | `https://routing.openstreetmap.de/routed-{profile}` | 设置 → 路线服务器 |
| 地图样式/瓦片 | `https://tiles.openfreemap.org/styles/liberty`、`/dark` | 设置 → 地图样式 URL |
| GNSS 轨道数据 | `https://celestrak.org` | 上游实现，可选 |
| 关于页贡献者 | GitHub API（上游仓库） | 无 |

请遵守相应服务的使用规则，避免提交不必要的个人信息。

---

## 合规边界

本项目仅用于**合法、已授权**的测试、开发调试与学习研究：你应对目标设备、账号、应用和使用场景拥有合法授权。请勿用于绕过平台规则、虚假打卡签到、获取不当利益、干扰服务或侵犯他人权益。使用者自行承担使用后果。

---

## 许可证与归属

- 本项目采用 **MIT License**，见 [LICENSE](LICENSE)。
- 主要基座：[noobexon1/XposedFakeLocation](https://github.com/noobexon1/XposedFakeLocation)，MIT，`Copyright (c) 2024 noobexon1`。原版权声明与许可全文已保留。
- 抽屉中的「开源归属」、关于页贡献者列表均指向上游项目。

**许可状态提示（Licensing note）**：[auag0/HideMockLocation](https://github.com/auag0/HideMockLocation) 已归档并公开源码，但仓库**未附许可证文件**，GitHub 也未识别到许可证。因此本项目未复制其代码文件；`xposed/hooks/MockLocationMaskHooks.kt` 是依据公开的 Android 框架行为独立编写的等价能力，Hook 方法清单参考了该项目的公开实现思路并已在文件头注明。若你打算将这部分用于商业分发，请先向上游作者确认授权，或自行替换为 MIT 上游已有的 `LocationUtil.attemptHideMockProvider()` 方案。

---

## 主要目录

```
app/src/main/
├── java/org/openlocus/app/
│   ├── data/                  常量、坐标转换、模型、偏好仓库、备份
│   ├── gnss/                  GNSS 轨道、NMEA、卫星天空
│   ├── manager/               管理器 UI、地图、路径、摇杆、Mock Provider 引擎
│   └── xposed/                LSPosed 模块入口与全部 Hook
├── res/                       字符串（中/英/德）、主题、图标
└── resources/META-INF/xposed/ java_init.list / module.prop / scope.list
```

新增于 My轻路 的关键文件：`data/CoordinateSystem.kt`、`manager/mock/MockProviderEngine.kt`、`manager/ui/mode/ModeScreen.kt`、`xposed/hooks/MockLocationMaskHooks.kt`，品牌资源见 `art/`。
