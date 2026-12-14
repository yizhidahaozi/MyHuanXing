<p align="center">
  <img src="art/icon-preview.png" width="120" alt="My轻路" />
</p>

# My轻路

开源、免费的 Android 定位调试模块（LSPosed / Xposed），用于**合法授权**场景下的应用调试与定位链路测试。基于 MIT 上游独立派生，无账号、无会员、无订阅、无授权校验，全部功能开箱即用。

- **下载安装包**：https://github.com/yizhidahaozi/MyQingLu/releases/latest
- **源码**：https://github.com/yizhidahaozi/MyQingLu

---

## 功能

- **作用域 LSP（核心）**：按应用勾选作用域；每个应用独立配置坐标系与随机偏移；注入时机三档可调（极速挂载 / 双阶重试 / 经典兼容）。
- **四种运行模式**：Hook（默认）、系统、开发者（Mock Provider）、ROOT。
- **定位链路 Hook**：`Location` / `LocationManager` / GNSS / NMEA / Wi-Fi 身份 / 基站；可选隐藏模拟位置标记（默认关闭）。
- **地图与路径**：选点、地点搜索、收藏、离线地图；多航点路径、OSRM 沿路贴合、摇杆、循环、速度控制、悬浮窗。
- **位置参数**：精度、海拔、速度、随机偏移；坐标系 WGS-84 / GCJ-02 / BD-09；逆地理地址卡与选点历史。
- **管理器**：备份还原、中/英/德三语、明暗主题、GitHub Releases 在线更新。

---

## 运行模式

| 模式 | 要求 | 说明 |
| --- | --- | --- |
| Hook（默认） | Root + LSPosed（API 101） | 在 LSPosed 中启用模块，只勾选目标应用 |
| 系统 | Root + LSPosed | 另需开启「系统级 Hook」并添加 `system` 作用域 |
| 开发者 | 免 Root，需授权 | 设为模拟位置应用，或 `adb shell appops set com.myqinglu.app android:mock_location allow` |
| ROOT | Root，免 LSPosed / 电脑 | 用 `su` 在本机授予 app-op，再启动测试位置提供者 |

同一时间只启用一种模式，切换后重启目标应用。要求 Android 10+（API 29），支持 `arm64-v8a` / `armeabi-v7a`。

---

## 安装与使用

1. 安装 APK。
2. 在 LSPosed 中启用模块，仅勾选需要调试的应用（最小作用域）。
3. 打开应用，在地图上选点或搜索地点，按需调整位置参数。
4. 抽屉 →「运行模式」选择模式，点击「开始模拟」。
5. 结束后停止模拟；必要时强制停止并重新打开目标应用。

> 隐藏模拟位置标记只在普通应用进程安装，绝不注入 `system_server`（会导致系统反复软重启）。

坐标系：地图瓦片为 WGS-84；若目标应用用国内地图 SDK（高德/腾讯 GCJ-02、百度 BD-09），在「运行模式」页选择对应坐标系，Hook 侧构造 `Location` 前自动转换（实现见 `data/CoordinateSystem.kt`）。

---

## 构建

JDK 21 + Android SDK 36 + Gradle Wrapper 8.9（Gradle 8.9 不支持 JDK 25）。Android Studio 直接打开项目根目录即可。

```bash
./gradlew assembleRelease
```

release 读取项目根 `keystore.properties`（已 gitignore）指向的正式密钥；没有密钥时自动回退 debug 签名，不影响编译。构建后自动校验 Gson 模型未被混淆，防止闪退回归。

安装包与校验文件在 `dist/`（按版本分目录），或用上面的 Release 链接获取最新版。正式包证书指纹见 `dist/CERT_FINGERPRINT.txt`，与历史版本一致，可直接覆盖升级。私钥保存在仓库外的 `openlocus-signing/`，**务必备份**，丢失后无法覆盖升级，用户只能卸载重装。

---

## 隐私与合规

不上传位置、账号或设备信息，无遥测、激活或许可校验请求。地图与搜索会使用可自行替换的公共服务（Photon 地址搜索、OSRM 路线规划、OpenFreeMap 瓦片、CelesTrak GNSS 轨道），默认地址见设置页。

本项目仅用于合法、已授权的测试、开发调试与学习研究。请勿用于绕过平台规则、虚假打卡签到、获取不当利益或侵犯他人权益，使用者自行承担后果。

---

## 许可证与归属

- 本项目采用 [MIT License](LICENSE)。
- 主要基座：[noobexon1/XposedFakeLocation](https://github.com/noobexon1/XposedFakeLocation)（MIT）；隐藏模拟位置标记的思路参考 [auag0/HideMockLocation](https://github.com/auag0/HideMockLocation)（已归档、无许可证），本项目未复制其代码，而是独立实现等价能力。
- 包名 `com.myqinglu.app`，LSPosed 列表显示为 `My轻路 (开源坐标)`；图标由 `art/generate_icons.py` 可复现生成。
