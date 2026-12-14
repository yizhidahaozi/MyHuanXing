# Changelog

## 1.4.0 (versionCode 10400)

界面整洁专项(延续 1.3.0 品牌视觉,重点解决「抽屉乱、设置更乱」):

- **设置页改为手风琴分组**:13 个分类默认只展开当前一组,点按分组头展开/收起,带数量角标与箭头指示;搜索时自动展开全部分类并只显示命中项,不再一屏塞满几十行。
- **导航抽屉精简**:移除「开源归属」外链分组,只保留导航入口 +「关于」,层级更清晰;修正相应注释与未用导入。
- 修复设置页折叠组件缺失的 `Surface` 导入导致的潜在编译问题。





## 1.0.1 (versionCode 10001)

品牌定稿与上游残留清理。

- 名称定稿：`My轻路` / 中文名「开源坐标」/ 短名 `OL` / 标语「开源定位调试 」
- 全新图标：开放坐标环 + 四方位刻度 + 虚线内环 + 琥珀靶心，配墨青坐标网格底；由 `art/generate_icons.py` 可复现生成
- 提供 adaptive 三层（含 Android 13+ monochrome 主题图标）与各密度旧版圆形图标，前景收缩至 66dp 安全区避免遮罩裁切
- Compose / XML 主题色改为品牌墨青 + 信号青 + 琥珀，替换上游默认的 Material 紫色；Android 12+ 仍支持动态色
- 清理上游残留：短名 `XFL` → `OL`、中文 `description` 未翻译、MapLibre 图层 `xfl-` 前缀 → `ol-`
- 关于页与应用描述统一为「已授权调试  / 合规使用」口径（中、英、德三语）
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


上游能力（地图选点/搜索、收藏、路径与摇杆模拟、GNSS/NMEA、按应用作用域、系统 Hook、备份还原、离线地图、多语言）完整保留。
