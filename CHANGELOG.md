# Changelog

## 1.0.0 (versionCode 10000)

首个 OpenLocus 版本，基于 MIT 上游 [noobexon1/XposedFakeLocation](https://github.com/noobexon1/XposedFakeLocation) 派生。

- 独立应用标识：名称 OpenLocus，包名 / namespace `org.openlocus.app`，Xposed 入口 `org.openlocus.app.xposed.ModuleEntry`
- 补齐 LSPosed `module.prop` 元信息（name / version / versionCode / author / description，API 101）
- 新增运行模式页：Xposed/LSPosed Hook、系统 Hook、免 Root 的 Mock Provider
- 新增 WGS-84 / GCJ-02 / BD-09 坐标系转换，Hook 侧在构造 Location 前完成转换
- 新增 Mock Provider 引擎（`manager/mock/MockProviderEngine.kt`），使用 Android 公开测试位置提供者接口
- 新增可选隐藏模拟位置标记 Hook 集，默认关闭且不注入 `system_server`
- 移除指向旧社区 / 文档站点的失效链接，抽屉改为开源归属入口；关于页贡献者指向真实的上游仓库
- 明确无账号、无会员、无订阅、无激活、无授权校验、无云端许可服务

上游能力（地图选点/搜索、收藏、路径与摇杆模拟、GNSS/NMEA、按应用作用域、系统 Hook、备份还原、离线地图、多语言）完整保留。
