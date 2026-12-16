# Changelog

## 2.1.1 (versionCode 20101)
- **地图首屏直达街道/小区**：进入应用不再显示市级概览，savedZoom 低于街道级时自动抬升到 `DEFAULT_MAP_ZOOM`；点击定位按钮与搜索跳转同样缩放到街道/小区级，不再只平移。
- **中文环境正确显示小区**：修复「自动」图源注释与实现不一致的 bug——中文系统下 `AUTO` 现在真正选用高德栅格瓦片，可显示小区名与中文 POI；选点底图坐标系同步按中文 `AUTO`→GCJ-02 记录。
- **定位偏移修正**：高德瓦片为 GCJ-02，设备 GPS 为 WGS-84，直接绘制蓝点会产生数百米偏移。现在蓝点与初始定位都会先做 WGS-84→GCJ-02 转换再绘制/居中（OpenFreeMap 底图保持原样），定位不再「飘」到隔壁街道。
- **更新页文案精简**：检查更新弹窗移除「无账号/无订阅/无授权校验」与 GitHub 相关字样，只保留必要说明。

## 2.1.0 (versionCode 20100)
- **按钮文字化**：模拟位置页的开始/停止按钮从纯图标改为「开始」/「停止」文字（含图标），点击即时切换；模拟线路页播放按钮同样文字化。
- **点击坐标提示**：在地图上点选坐标后弹出提示「已选定模拟位置，点开始即可生效」。
- **命名更清晰**：模式切换「位置」→「模拟位置」、「路线」→「模拟线路」；Toast 文案统一为「模拟位置已开启/已停止」。
- **路线速度浮动**：路线速度设置新增全局「速度浮动」（±%，步长 5%，0~50%），对所有路段生效，让模拟移动更自然；单个路段仍可单独覆盖。速度芯片直接显示浮动值。
- **模式胶囊美化**：顶部「模拟位置 / 模拟线路」切换胶囊加宽，恢复定位/线路图标，长文案单行显示不再换行。

## 2.0.0 (versionCode 20000)
- **品牌焕新**：应用更名 `My幻行`（短名 `MH`），包名 `com.myqinglu.app` → `com.myhuanxing.app`，LSPosed 模块同步更名。这是全新应用，旧版用户需卸载重装并在 LSPosed 重新启用、勾选作用域。
- **定位自动校准**：新增「自动」坐标系（默认）。App 记录选点底图的坐标系（OpenFreeMap=WGS-84 / 高德=GCJ-02），并按目标应用包名推断其期望坐标系（百度=BD-09、国内地图 SDK=GCJ-02、其余跟随底图），在构造 Location 前用通用 convert 换算，消除切换图源后的数百米偏移。仍可在「运行模式」页手动指定。
- **关于页上游鸣谢**：新增「站在开源之上」分区，分别列出 XposedFakeLocation 与 HideMockLocation 的项目链接和各自贡献者。
- **界面美化**：地图选点卡片与位置/路线切换胶囊改为品牌玻璃拟态（柔和阴影+品牌描边）并加入场动效；启动/权限引导页品牌化（渐变背景+应用图标+卡片）。
- 沿用 1.4.0 的设置手风琴分组与精简抽屉。

## 1.4.0 (versionCode 10400)

界面整洁专项(延续 1.3.0 品牌视觉,重点解决「抽屉乱、设置更乱」):

- **设置页改为手风琴分组**:13 个分类默认只展开当前一组,点按分组头展开/收起,带数量角标与箭头指示;搜索时自动展开全部分类并只显示命中项,不再一屏塞满几十行。
- **导航抽屉精简**:移除「开源归属」外链分组,只保留导航入口 +「关于」,层级更清晰;修正相应注释与未用导入。
- 修复设置页折叠组件缺失的 `Surface` 导入导致的潜在编译问题。





## 1.0.1 (versionCode 10001)

品牌定稿与上游残留清理。

- 名称定稿：`My幻行` / 中文名「开源坐标」/ 短名 `OL` / 标语「开源定位调试 」
- 全新图标：开放坐标环 + 四方位刻度 + 虚线内环 + 琥珀靶心，配墨青坐标网格底；由 `art/generate_icons.py` 可复现生成
- 提供 adaptive 三层（含 Android 13+ monochrome 主题图标）与各密度旧版圆形图标，前景收缩至 66dp 安全区避免遮罩裁切
- Compose / XML 主题色改为品牌墨青 + 信号青 + 琥珀，替换上游默认的 Material 紫色；Android 12+ 仍支持动态色
- 清理上游残留：短名 `XFL` → `OL`、中文 `description` 未翻译、MapLibre 图层 `xfl-` 前缀 → `ol-`
- 关于页与应用描述统一为「已授权调试  / 合规使用」口径（中、英、德三语）
- LSPosed `module.prop` 名称与描述同步定稿
- release 包改用独立正式 keystore 签名（RSA 3072 / 10000 天 / v2 方案），替换原先的 debug 签名；密钥放在仓库之外、由 gitignore 的 `keystore.properties` 指向，克隆后无密钥时自动回退 debug 签名
- `dist/` 增加 `CERT_FINGERPRINT.txt`（证书 SHA-256 指纹与校验命令），`SHA256SUMS.txt` 同步更新

## 1.0.0 (versionCode 10000)

首个 My幻行 版本，基于 MIT 上游 [noobexon1/XposedFakeLocation](https://github.com/noobexon1/XposedFakeLocation) 派生。

- 独立应用标识：名称 My幻行，包名 / namespace `com.myhuanxing.app`，Xposed 入口 `com.myhuanxing.app.xposed.ModuleEntry`
- 补齐 LSPosed `module.prop` 元信息（name / version / versionCode / author / description，API 101）
- 新增运行模式页：Xposed/LSPosed Hook、系统 Hook、免 Root 的 Mock Provider
- 新增 WGS-84 / GCJ-02 / BD-09 坐标系转换，Hook 侧在构造 Location 前完成转换
- 新增 Mock Provider 引擎（`manager/mock/MockProviderEngine.kt`），使用 Android 公开测试位置提供者接口
- 新增可选隐藏模拟位置标记 Hook 集，默认关闭且不注入 `system_server`
- 移除指向旧社区 / 文档站点的失效链接，抽屉改为开源归属入口；关于页贡献者指向真实的上游仓库


上游能力（地图选点/搜索、收藏、路径与摇杆模拟、GNSS/NMEA、按应用作用域、系统 Hook、备份还原、离线地图、多语言）完整保留。
