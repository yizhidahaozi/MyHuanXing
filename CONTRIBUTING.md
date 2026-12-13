# Contributing to OpenLocus

OpenLocus 是 [noobexon1/XposedFakeLocation](https://github.com/noobexon1/XposedFakeLocation) 的 MIT 派生项目。提交改动前：

- 用 `./gradlew :app:assembleDebug`（Windows 可用 `gradlew.bat`）确认能编译通过；需要 JDK 21 与 Android SDK Platform 36。
- 保留 `LICENSE` 中的上游版权声明与许可全文，不要在源码里删除署名注释。
- 不要引入账号、登录、激活、订阅、授权校验、云端许可或付费墙；本项目承诺全部功能免费可用。
- 改动包名、Xposed 入口或广播 action 时，需同步更新 Gradle 的 `namespace` / `applicationId`、`AndroidManifest.xml`、资源以及 `META-INF/xposed/java_init.list`。
- 涉及 Hook 的改动请遵守最小作用域原则，避免默认注入 `system_server`。
- 外部广播控制默认关闭的状态不应被改变。
- 修改图标或品牌配色时，改 `art/generate_icons.py` 后运行 `python art/generate_icons.py` 重新生成全套资源与 `art/icon-preview.png`，并同步 `ui/theme/Color.kt`、`res/values/colors.xml`。

提交 Issue 时请提供设备/ROM、Android 版本、Root 方案、LSPosed 版本、模块版本、作用域与复现步骤，并移除账号、地址等敏感信息。
