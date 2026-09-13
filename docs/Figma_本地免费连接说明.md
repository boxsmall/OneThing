# Figma 本地连接

选择：[Figwright](https://github.com/awdr74100/figwright)，MIT 开源协议。已安装固定版本 0.5.0，避免每次启动联网更新。

这是 Figma 插件与本地服务的连接，不调用现有官方连接器、不消耗其调用额度。Codex 模型使用量照常计入账户；Figma 自身的文件数量、编辑权限等限制不因此改变。

## 已安装位置

- 两项技能：`C:\Users\顾磊\.codex\skills\figma-build`、`figma-codegen`（下一轮对话可自动发现）。
- 本地服务：`E:\OneThingTools\figwright-runtime`，注册到 Codex 的 `figwright` MCP。
- 插件：`E:\OneThingTools\figwright-plugin\manifest.json`。
- 参考源码：`E:\OneThingTools\figwright`，审阅版本 `83d0a2c776bd2f947927b4cfe74ad007c77d799f`。

已验证服务能启动、完成 MCP 握手并列出 112 项工具。这个检查不等于已连接 Figma 文件。

此前自动审批拦截了桌面版安装命令；用户现已自行安装。2026-09-13 已检测到 Figma 126.9.7 正在运行，窗口含“一件_完整交互原型_V1”标签。现有技能和服务配置已完成，不重复安装。

## 首次连接

1. 在 Figma 桌面应用打开有编辑权限的 OneThing 设计文件。
2. 菜单 → Plugins → Development → Import plugin from manifest，选择上述 `manifest.json`。
3. 运行 Figwright 插件，保持开启。Codex 重新加载连接器后它会自动连接本机 127.0.0.1:3055。
4. 用 `ping` 验证连接；确认文件名再读写。多文件时用 `list_files`、`use_file` 明确选择目标。

用户已安装插件，并在新建的可编辑文件 Untitled 中运行。已验证 `plugins: 1`，实际回读确认空白页面后完成重建：[重建交付说明](figma/重建交付说明.md)。原文件“一件_完整交互原型_V1”为只读，未修改；新文件已有三页设计及真实完成动效时间轴。

桌面操作工具可读菜单文字，但之前截图报 `SetIsBorderRequired failed (0x80004002)`，点击报 `coordinate input geometry is unavailable`，编辑控件报 UIA 缓存属性错误；无法可靠代为点击运行菜单。

## 使用边界

设计读写通过 Figma 公开 Plugin API 在已打开的文件内执行。服务仅监听本机，保留默认 Host／Origin 校验；未放开外网访问。插件的网络权限还支持用户明确指定的图片导入；本项目动效不使用外部图片。

以后修改设计先读取组件、变量、样式，复用已有资源；写入后截图复核。离线动画源和交付文档保存在 OneThing 项目中，不依赖此连接才能继续 Android 开发。
