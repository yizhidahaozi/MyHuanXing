# Changelog

## 1.4.0 (versionCode 10400)

界面整洁专项(延续 1.3.0 品牌视觉,重点解决「抽屉乱、设置更乱」):

- **设置页改为手风琴分组**:13 个分类默认只展开当前一组,点按分组头展开/收起,带数量角标与箭头指示;搜索时自动展开全部分类并只显示命中项,不再一屏塞满几十行。
- **导航抽屉精简**:移除「开源归属」外链分组,只保留导航入口 +「关于」,层级更清晰;修正相应注释与未用导入。
- 修复设置页折叠组件缺失的 `Surface` 导入导致的潜在编译问题。

仍完全免费:无账号、无会员、无订阅、无授权校验。

## 1.3.0 (versionCode 10300)

UI 改版:
- 默认使用墨绿品牌配色(不再跟随系统动态色),顶栏与抽屉头部改为品牌渐变,导航更有辨识度。
- 抽屉头部新增应用图标 + 名称 + 标语 banner。
- 关于页精简:描述压成一句;创建者头像内置为本地资源,离线也显示;贡献者列表始终显示创建者(修复 GitHub API 计入不到 owner 导致列表为空)。

## 1.2.1 (versionCode 10201)

完善「关于」页：创建者署名改为项目拥有者 yizhidahaozi，贡献者列表改为读取本项目仓库；新增「关于创建者」卡片介绍项目由来（仍基于 MIT 上游 noobexon1/XposedFakeLocation 派生，保留致谢）。仍完全免费、无账号无订阅。

## 1.2.0 (versionCode 10200)

参照 LocusMimic 2.5.0 的公开功能面补齐体验(仍完全免费、无账号无订阅):

- 新增**选点地址卡**:位置模式下点击地图选点后,自动逆地理编码显示可读地址(如「向阳南路」)而非经纬度,点击可一键复制坐标;地址解析失败时优雅回退显示坐标。
- 新增**选点历史记录**:自动记录最近 30 个选点(近距去重),从地图右上角菜单「选点历史」进入,点选即可回选,支持一键清空;本地存储,不上传。
- 新增**release 混淆守护**:每次 release 构建后自动校验 9 个 Gson 模型类未被 R8 改名,从构建层面杜绝 1.1.3 那种「进页面即闪退」的回归。

## 1.1.4 (versionCode 10104)

- 修复**进入路线编辑页闪退**：1.1.3 及更早的 release 包中，`proguard-rules.pro` 的 Gson 模型保留规则仍写旧包名 `org.openlocus.app.data.model.**`，改名 `com.myqinglu.app` 后失效；R8 混淆/擦除了 data class 字段与泛型签名，导致 `List<RoutePoint>` 反序列化成 `LinkedTreeMap`，在 `RouteEditorViewModel` 初始化时抛出 `ClassCastException`。现已按新包名保留全部 Gson 模型、泛型签名与 TypeToken，并把路线解析管线整体包进异常捕获，任何异常存储数据都不再能闪退。

## 1.1.3 (versionCode 10103)

- 默认地图源回滚为 OpenFreeMap（原始地图），「自动」模式不再因中文语言切到高德；如需高德可在设置里手动选择。

## 1.1.2 (versionCode 10102)

- 修复**高德地图源瓦片加载失败**：原 URL 模板误用 `{1-4}` 子域占位符，MapLibre 无法解析导致 DNS 报错、地图黑屏；改为单域 `webrd01.is.autonavi.com`，中文瓦片正常加载。

## 1.1.1 (versionCode 10101)

- 新增**在线更新**：设置 →「更新」一键查询 GitHub Releases 最新版本；有新版时弹窗显示发布说明，可下载 APK 并调起系统安装器（需授予「安装未知应用」权限）。检查只读元数据，不会静默下载。
- 新增**中文地图源**：设置 →「地图源」可选 自动 / OpenFreeMap / 高德。自动模式在系统语言为中文时切换到免 Key 的高德中文瓦片，解决国内 OpenFreeMap 显示拼音/英文且需科学上网的问题；海外仍用 OpenFreeMap。
- 优化**首次启动地图定位**：拿不到定位/未授权时，中文地区默认定位到中国城市级视图（而非缩放到全世界）。
- 新增 `MapSource` 模型、`amapRasterStyleJson` 栅格样式、`UpdateChecker` 及其单元测试。

## 1.1.0 (versionCode 10100)

以 **作用域 + LSPosed 模块能力** 为核心的一次对齐：参照 `com.locusmimic.app` 2.4.0 的公开功能说明与设备黑盒观察，补齐其相对共同 MIT 上游的关键增量。**没有反编译或从设备提取任何私有代码**。

- 运行模式由三种扩为四种：Hook 模式（默认）、系统模式、开发者模式（Mock Provider）、**ROOT 模式**。ROOT 模式用 `su` 在设备本机授予 `android:mock_location` app-op，再启动公开的测试位置提供者引擎，无需 LSPosed / 电脑 adb
- 新增**每应用作用域独立配置**：`ScopeProfile`（坐标系、随机偏移）写入 LSPosed 远程偏好，Hook 侧按当前进程包名解析，未设置的字段自动跟随全局
- 新增**Hook 注入时机**三档：极速挂载（进程类加载器就绪即挂）／双阶重试（进程启动 + onCreate 后补挂，幂等）／经典兼容（仅 onCreate 后），由 `ModuleEntry` 的 `onPackageLoaded` / `onPackageReady` 控制
- 新增「作用域配置」页与抽屉入口，运行模式页可一键跳转；抽屉图标按入口区分
- 新增 `.manager.LsposedSettingsAlias`，Xposed/LSPosed 管理器可直接打开模块设置
- 新增 `ScopeProfiles` 纯 Kotlin 编解码与回退工具，以及对应 JVM 单元测试
- README 新增「功能对照（公开资料 + 设备黑盒观察）」表，逐项标注已有／新增／未覆盖／明确不做

仍然完全免费：无账号、无会员、无订阅、无试用、无激活码、无授权校验、无云端许可服务。订阅墙后的蓝牙/NFC 模拟、依赖私有服务端的权益与自动化体系不在本次范围。

## 1.0.1 (versionCode 10001)

品牌定稿与上游残留清理，功能与授权模型不变（依旧无账号、无订阅、无授权校验）。

- 名称定稿：`My轻路` / 中文名「开源坐标」/ 短名 `OL` / 标语「开源定位调试 · 无账号 无订阅」
- 全新图标：开放坐标环 + 四方位刻度 + 虚线内环 + 琥珀靶心，配墨青坐标网格底；由 `art/generate_icons.py` 可复现生成
- 提供 adaptive 三层（含 Android 13+ monochrome 主题图标）与各密度旧版圆形图标，前景收缩至 66dp 安全区避免遮罩裁切
- Compose / XML 主题色改为品牌墨青 + 信号青 + 琥珀，替换上游默认的 Material 紫色；Android 12+ 仍支持动态色
- 清理上游残留：短名 `XFL` → `OL`、中文 `description` 未翻译、MapLibre 图层 `xfl-` 前缀 → `ol-`
- 关于页与应用描述统一为「已授权调试 / 全功能免费 / 合规使用」口径（中、英、德三语）
- LSPosed `module.prop` 名称与描述同步定稿
- release 包改用独立正式 keystore 签名（RSA 3072 / 10000 天 / v2 方案），替换原先的 debug 签名；密钥放在仓库之外、由 gitignore 的 `keystore.properties` 指向，克隆后无密钥时自动回退 debug 签名
- `dist/` 增加 `CERT_FINGERPRINT.txt`（证书 SHA-256 指纹与校验命令），`SHA256SUMS.txt` 同步更新

## 1.0.0 (versionCode 10000)

首个 My轻路 版本，基于 MIT 上游 [noobexon1/XposedFakeLocation](https://github.com/noobexon1/XposedFakeLocation) 派生。

- 独立应用标识：名称 My轻路，包名 / namespace `com.myqinglu.app`，Xposed 入口 `com.myqinglu.app.xposed.ModuleEntry`
- 补齐 LSPosed `module.prop` 元信息（name / version / versionCode / author / description，API 101）
- 新增运行模式页：Xposed/LSPosed Hook、系统 Hook、免 Root 的 Mock Provider
- 新增 WGS-84 / GCJ-02 / BD-09 坐标系转换，Hook 侧在构造 Location 前完成转换
- 新增 Mock Provider 引擎（`manager/mock/MockProviderEngine.kt`），使用 Android 公开测试位置提供者接口
- 新增可选隐藏模拟位置标记 Hook 集，默认关闭且不注入 `system_server`
- 移除指向旧社区 / 文档站点的失效链接，抽屉改为开源归属入口；关于页贡献者指向真实的上游仓库
- 明确无账号、无会员、无订阅、无激活、无授权校验、无云端许可服务

上游能力（地图选点/搜索、收藏、路径与摇杆模拟、GNSS/NMEA、按应用作用域、系统 Hook、备份还原、离线地图、多语言）完整保留。
