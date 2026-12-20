# 一件（OneThing）

「一件」是一款极简的单目标坚持工具：用户只设置一件每天要做的事，完成后轻点一次，产品负责记录、提醒，并展示坚持进度。

当前开发版为 **1.3.0（5）**，数据库版本 4。从 [1.3.0 版本方案](docs/一件_APP_1.3.0_版本方案.md) 开始阅读，构建与验收见 [1.3.0 开发说明](docs/1.3.0_开发与验收.md)。下方原型和历史材料以 1.2.0 为基线。

上一版的[发布前检查报告](docs/release-1.2.0/发布前检查报告.md)和[发布说明](docs/release-1.2.0/发布说明.md)保留供升级测试比对。

## 交互原型与 UI 设计

- 2026-09-13 在用户新建可编辑文件中重建：[设计与动效预览](docs/figma/index.html) · [重建交付说明](docs/figma/重建交付说明.md)。包含三页设计、33 个界面与状态、五种真实完成动效。
- [Figma：一件 完整交互原型 V1](https://www.figma.com/design/XEHhVWEe14BACPoGeKYD76/%E4%B8%80%E4%BB%B6_%E5%AE%8C%E6%95%B4%E4%BA%A4%E4%BA%92%E5%8E%9F%E5%9E%8B_V1?node-id=0-1&p=f&t=2BpdK8rB5ew8IMc2-0)
- UI 设计图导出与命名说明：[design/README.md](design/README.md)

> Figma 是当前 UI 与交互的设计源。开发实现以已确认的产品文档、交互清单和 Figma 原型共同为准；发生冲突时，应先完成产品确认并同步更新文档。

## 项目文档

2026-09-13 本地补齐：完成反馈采用已确认的 Logo 点亮方案；新增首次及 3／7／30 天动效、可编辑关键帧与离线预览。详见[完成动效规范](docs/一件_APP_完成动效规范.md)、[本轮交付与验收](docs/一件_APP_补齐交付与验收_2026-09-13.md)和[Figma 本地免费连接说明](docs/Figma_本地免费连接说明.md)。

Windows 本地工具已配置时可运行 `tools/android.ps1 -PonethingAudit=true assembleDebug`，生成独立“一件 验收”。该包不覆盖已有正式版或 Debug 版；未传该选项时仍使用原 Debug 包名。离线动效预览位于 `docs/motion/preview.html`。

| 文档 | 用途 |
| --- | --- |
| [V1 开发决策基线](docs/一件_APP_V1_开发决策基线.md) | 已锁定的工程、产品、设计、隐私与本地发布口径 |
| [产品需求文档 PRD V1.0](docs/一件_APP_产品需求文档_PRD_V1.0.md) | 产品范围、业务规则、页面与状态定义 |
| [开发任务拆解与验收用例 V1.0](docs/一件_APP_开发任务拆解与验收用例_V1.0.md) | 研发任务分解和功能级验收条件 |
| [前端调整与交互实现清单 V1.0](docs/一件_APP_前端调整与交互实现清单_V1.0.md) | 前端页面、组件、状态和交互实现依据 |
| [开发执行路径 V1.0](docs/一件_APP_开发执行路径_V1.0.md) | 从准备、开发到发布的执行顺序与交付物 |
| [验收测试方案 V1.0](docs/一件_APP_验收测试方案_V1.0.md) | 测试范围、环境、用例执行及准出标准 |
| [开发进度记录](docs/一件_APP_开发进度记录.md) | 当前已实现范围、构建版本、验证结果和后续工作 |

## 1.3.0 产品边界

- 同时只进行一个目标
- 每天完成一次，记录完成或未完成
- 每天最多一次提醒
- 完全不支持文字记录、备注、日记、图片或附件
- 可撤销当天记录。昨天漏记可在今天中午前补记，每个目标滚动七天最多一次。
- 桌面和通知快捷完成，支持本地备份与分享卡。暂不包含登录、云同步、多目标或计时。

## 1.3.0 开发基线

- 应用 ID：`com.boxsmall.onething`
- Android：`minSdk 26`、`compileSdk 36`、`targetSdk 36`
- 技术栈：Kotlin、Jetpack Compose、Room、DataStore
- 发布方式：优先本地验收与小范围内测，公开分发另行决定
- 数据策略：核心数据保存在本地，关闭云备份，仅允许设备到设备迁移
- 网络策略：默认构建不含统计 SDK 或 INTERNET 权限。只有显式配置的 Release 可包含友盟统计，运行时仍需用户主动同意。
- 开源协议：[Apache License 2.0](LICENSE)

## 本地开发

当前仓库已经是可构建的 Android 工程。使用 Android Studio 打开根目录，或在已配置 JDK 17+ 与 Android SDK 36 的终端执行：

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:lintDebug
```

Debug APK 输出到 `app/build/outputs/apk/debug/app-debug.apk`。本地开发进度和设备测试结果见[开发进度记录](docs/一件_APP_开发进度记录.md)。

本地 Release 使用仓库外固定密钥签名。首次在发布电脑上执行：

```powershell
.\scripts\Initialize-OneThingReleaseSigning.ps1
.\gradlew.bat :app:assembleRelease
.\scripts\Verify-OneThingRelease.ps1
```

密钥默认保存在当前 Windows 用户目录的 `.onething-signing` 中，不会写入仓库；必须把 `onething-release.jks` 与 `keystore.properties` 一起做离线备份。正式签名产物输出到 `app/build/outputs/apk/release/app-release.apk`。

## 建议阅读顺序

1. 1.3.0 版本方案和开发说明
2. 产品需求文档
3. `design/screens/` 静态 UI 图与 Figma 完整交互原型
4. 前端调整与交互实现清单
5. 开发任务拆解与验收用例
6. 开发执行路径
7. 验收测试方案
