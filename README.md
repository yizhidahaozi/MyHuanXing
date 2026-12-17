<p align="center">
  <img src="art/icon-preview.png" width="120" alt="My幻行" />
</p>

# My幻行

开源、免费的 Android 定位调试模块（LSPosed / Xposed），用于合法授权场景下的应用调试与定位链路测试。基于 MIT 上游独立派生，开箱即用。

- 安装包：https://github.com/yizhidahaozi/MyHuanXing/releases/latest
- 源码：https://github.com/yizhidahaozi/MyHuanXing

---

## 功能

- **作用域 LSP（核心）**：按应用勾选作用域；每个应用独立配置坐标系与随机偏移；注入时机三档可调（极速挂载 / 双阶重试 / 经典兼容）。
- **四种运行模式**：Hook（默认）、系统、开发者（Mock Provider）、ROOT。
- **定位链路 Hook**：`Location` / `LocationManager` / GNSS / NMEA / Wi-Fi 身份 / 基站；可选隐藏模拟位置标记（默认关闭）。
- **地图与路径**：选点、地点搜索、收藏、离线地图；多航点路径、OSRM 沿路贴合、摇杆、循环、速度控制、悬浮窗。
- **位置参数**：精度、海拔、速度、随机偏移；WGS-84 / GCJ-02 / BD-09；逆地理地址卡与选点历史。
- **定位自动校准**：按选点底图记录坐标系，统一换算后注入，消除切换图源后的大幅偏移（见下）。
- **管理器**：备份还原、中/英/德三语、明暗主题、GitHub Releases 在线更新。

---

## 运行模式

| 模式 | 要求 | 说明 |
| --- | --- | --- |
| Hook（默认） | Root + LSPosed（API 101） | 在 LSPosed 中启用模块，只勾选目标应用 |
| 系统 | Root + LSPosed | 另需开启「系统级 Hook」并添加 `system` 作用域 |
| 开发者 | 免 Root，需授权 | 设为模拟位置应用，或 `adb shell appops set com.myhuanxing.app android:mock_location allow` |
| ROOT | Root，免 LSPosed / 电脑 | 用 `su` 在本机授予 app-op，再启动测试位置提供者 |

同一时间只启用一种模式，切换后重启目标应用。要求 Android 10+（API 29），支持 `arm64-v8a` / `armeabi-v7a`。

---

## 坐标系与自动校准

- 选点坐标按当时底图的坐标系记录：OpenFreeMap = WGS-84，高德 = GCJ-02（中文环境 `AUTO` 自动选高德）。
- Android 系统 Location API 的经纬度契约是 **WGS-84**，地图 SDK（高德/百度/腾讯）拿到后会自行转换成自己的底图坐标系再绘制。
- 因此默认「自动」模式下，App 先把选点换回 WGS-84 再注入，四种运行模式共用同一基准。这样避免了把 GCJ-02 直接喂给系统 API、被地图 SDK 二次偏移约 500 米——表现为模拟线路「穿小区、乱跑」，而本 App 底图沿线正常。
- 少数绕过系统契约、直接消费裸坐标的应用，可在「运行模式」页手动指定 GCJ-02 / BD-09 / WGS-84。实现见 `data/CoordinateSystem.kt`、`xposed/utils/LocationUtil.kt`、`manager/mock/MockProviderEngine.kt`。

---

## 安装与使用

1. 安装 APK。
2. 在 LSPosed 中启用模块，仅勾选需要调试的应用（最小作用域）。
3. 打开应用，在地图上选点或搜索地点，按需调整位置参数。
4. 抽屉 →「运行模式」选择模式，点击「开始模拟」。
5. 结束后停止模拟；必要时强制停止并重新打开目标应用。

> 隐藏模拟位置标记只注入普通应用进程，绝不注入 `system_server`（会导致系统反复软重启）。

---

## 构建

JDK 21 + Android SDK 36 + Gradle Wrapper 8.9（Gradle 8.9 不支持 JDK 25）。Android Studio 直接打开项目根目录即可。

```bash
./gradlew assembleRelease
```

release 读取项目根 `keystore.properties`（已 gitignore）指向的正式密钥；无密钥时回退 debug 签名，不影响编译。构建后自动校验 Gson 模型未被混淆，防止闪退回归。

安装包与校验文件在 `dist/`（按版本分目录），证书指纹见 `dist/CERT_FINGERPRINT.txt`。私钥保存在仓库外的 `openlocus-signing/`，**务必备份**。

> 从 2.0.0 起应用更名为 My幻行、包名改为 `com.myhuanxing.app`，这是一个全新应用：旧版 `My轻路`（`com.myqinglu.app`）需先卸载再安装，数据不迁移；LSPosed 中需重新启用模块并勾选作用域。

---

## 隐私与合规

不上传位置、账号或设备信息，无遥测、激活或许可校验请求。地图与搜索使用可自行替换的公共服务（Photon 地址搜索、高德逆地理、OSRM 路线规划、OpenFreeMap / 高德瓦片、CelesTrak GNSS 轨道），默认地址见设置页。

本项目仅用于合法、已授权的测试、开发调试与学习研究。请勿用于绕过平台规则、虚假打卡签到、获取不当利益或侵犯他人权益，使用者自行承担后果。

---

## 许可证与归属

- 本项目采用 [MIT License](LICENSE)。
- 主要基座：[noobexon1/XposedFakeLocation](https://github.com/noobexon1/XposedFakeLocation)（MIT）；隐藏模拟位置标记的思路参考 [auag0/HideMockLocation](https://github.com/auag0/HideMockLocation)（已归档、无许可证），本项目未复制其代码，而是独立实现等价能力。
- 包名 `com.myhuanxing.app`，LSPosed 列表显示为 `My幻行`；图标由 `art/generate_icons.py` 可复现生成。关于页分别列出了两个上游项目及其贡献者，以致谢代码来源。
