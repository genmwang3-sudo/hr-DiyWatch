# AGENTS.md — hr-DiyWatch 仓库 AI 协作指令

本仓库包含荣耀手表 Fit 6（`Rio-B19G` / `RioV2`、`410×502`、`HNHD07`）的自制表盘工程、可复用脚手架 `watchface-kit/` 以及适配后的离线表盘伴侣 App `companion-app/`。

## 制作或修改表盘时的强制流程

1. 先阅读 [watchface-kit/references/fit6_engine_rules.md](watchface-kit/references/fit6_engine_rules.md) 与 [.agents/skills/honor-fit6-watchface/SKILL.md](.agents/skills/honor-fit6-watchface/SKILL.md)。
2. 优先复用 [watchface-kit/java/Fit6WatchfaceKit.java](watchface-kit/java/Fit6WatchfaceKit.java)（含柔和字体加载、`GlyphVector` 圆润雕塑数字、常见图标、AOD 统计、XML 防呆护栏），参考 [watchface-kit/examples/StarterWatchfaceGenerator.java](watchface-kit/examples/StarterWatchfaceGenerator.java)。
3. 编译打包优先调用 [watchface-kit/scripts/build_watchface.ps1](watchface-kit/scripts/build_watchface.ps1)（由用户提供本地 `TemplateWatch.exe` 与 JDK 17 路径，严禁把任何 `.exe` 提交进仓库）。
4. 每次打包后必须通过 `python watchface-kit/scripts/verify_hnt.py <output.hnt> --aod-png <verify_aod.png>` 校验，确认 exit code `0`。
5. 交付前必须检查主动模式预览图、AOD 预览图以及 `A100_001.png` 静态底图（Fit 6 长按切换栏会直接展示 `A100_001.png`）。

## 仓库卫生与安全

- 不要提交个人用户名、设备序列号、本地绝对路径、签名私钥、`.apk` 或荣耀官方闭源 `.exe`。
- 生成器源码不得硬编码个人字体目录或工具目录，统一通过命令行参数传入。
- 回复与文档说明使用中文，代码标识符与品牌名保持原文。
