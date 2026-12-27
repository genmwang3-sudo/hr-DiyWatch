# 荣耀手表 Fit 6 自制表盘与 AI 生成脚手架（hr-DiyWatch）

专为 **荣耀手表 Fit 6（`Rio-B19G` / `RioV2`、`410×502`、屏型编码 `HNHD07`）** 打造的自制表盘集合、**AI Agent 表盘生成脚手架与 Skill（`watchface-kit/` + `AGENTS.md`）**、离线表盘推送伴侣 App 源码，以及从“手搓”到“AI 协作”的完整实战教程。

![荣耀手表 Fit 6 四款自制表盘合集](docs/images/%E5%9B%9B%E6%AC%BE%E8%A1%A8%E7%9B%98%E5%90%88%E9%9B%86.png)

---

## v1.2.0 重磅升级：AI 表盘生成脚手架 / Skill

拉下本仓库后，你可以直接把一张参考图或一句话需求丢给你的 AI Agent（支持 Codex / Claude Code / Antigravity / Cursor 等），它会自动读取 [AGENTS.md](AGENTS.md)、[.agents/skills/honor-fit6-watchface/SKILL.md](.agents/skills/honor-fit6-watchface/SKILL.md) 与 [fit6_engine_rules.md](watchface-kit/references/fit6_engine_rules.md)，基于纯 JDK 17 脚手架生成可安装到荣耀手表 Fit 6 的 `.hnt` 表盘包。

- **`watchface-kit/java/Fit6WatchfaceKit.java`**：无第三方依赖公共库（柔和字体加载、`GlyphVector` 圆润雕塑数字、28 态天气与常见矢量微图标、8 态月相、预览图导出、AOD 非黑像素统计、以及内置 XML 防呆护栏）。
- **`watchface-kit/examples/StarterWatchfaceGenerator.java`**：约 150 行最小可运行起步示例。
- **`watchface-kit/scripts/build_watchface.ps1`**：一键编译 Java 生成器 → 调用官方 `TemplateWatch.exe` 打包 → 自动执行 `verify_hnt.py` 验收。
- **`watchface-kit/scripts/verify_hnt.py`**：零依赖 Python `.hnt` 质检器（ZIP 结构、二进制头、`hdr[1]` 功耗等级、Protobuf 枚举、`rhine_12` 指针面积、AOD 安全校验，支持 `--set-power-level` 校准功耗标签）。

```powershell
# 一键生成并质检表盘（示例）
.\watchface-kit\scripts\build_watchface.ps1 `
  -Generator watchface-kit\examples\StarterWatchfaceGenerator.java `
  -OutHnt out\Starter_Fit6_v1.hnt `
  -TemplateWatchExe "<你的官方工具目录>\export\TemplateWatch.exe" `
  -JdkBin "<你的 JDK17 bin 目录>" `
  -FontDir "C:\Windows\Fonts" `
  -ExtraFontDir "<可选：HONORSansCN 静态 TTF 目录>" `
  -VerifyActivePng out\preview.png `
  -VerifyAodPng out\preview_aod.png

# 批量校验仓库内全部 .hnt
python watchface-kit/scripts/verify_hnt.py --all watchfaces
```

---

## v1.2.0 新增表盘预览（共 7 款）

| 寻路者 Ultra v2 | 苹果模块 Ultra v2 | Ultra Flux v2 | 极光跑秒数字 v1 |
| :---: | :---: | :---: | :---: |
| ![寻路者 Ultra v2](watchfaces/wayfinder_ultra/preview_v2.png) | ![苹果模块 Ultra v2](watchfaces/apple_modular_ultra/preview_v2.png) | ![Ultra Flux v2](watchfaces/ultra_flux/preview_v2.png) | ![极光跑秒数字 v1](watchfaces/aurora_seconds/preview_v1.png) |

| 情绪养生 v1 | 三轴镂空陀飞轮 v2 | 极简滚筒 · 徕卡读时 v2 |
| :---: | :---: | :---: |
| ![情绪养生 v1](watchfaces/mood_wellness/preview_v1.png) | ![三轴镂空陀飞轮 v2](watchfaces/skeleton_tourbillon/preview_v2.png) | ![极简滚筒 · 徕卡读时 v2](watchfaces/rolling_seconds/preview_v2.png) |

---

## 快速下载（GitHub / Gitee）

- **GitHub Releases**：**[v1.2.1](https://github.com/genmwang3-sudo/hr-DiyWatch/releases/tag/v1.2.1)**（含最新 13 款 `.hnt`）｜伴侣 App APK 沿用 **[v1.1.0](https://github.com/genmwang3-sudo/hr-DiyWatch/releases/tag/v1.1.0)**（无代码改动）
- **Gitee 国内镜像**：**[gnakm/hr-DiyWatch](https://gitee.com/gnakm/hr-DiyWatch)**（13 款 `.hnt` 可直接进入 `watchfaces/` 目录下载）

| 文件名 | 类型 | 说明 |
| :--- | :--- | :--- |
| `HonorFit6Companion-v1.1.0-debug.apk` | Android 安装包 | 适配荣耀手表 Fit 6 的伴侣 App（`v1.1.0` Release，Debug 构建，约 57.6 MB），支持离线推送并激活 `.hnt` 表盘 |
| `InfographRose_Fit6_v10.hnt` | 表盘包 | 图文暗红 v10：模拟指针 + 48 格逐格亮灯动态站立圈 + 3 槽位原生自定义组件 + 点击跳转 |
| `ModularUltra_Fit6_v2.hnt` | 表盘包 | 超级模块·精准 v2：超大窄体数字 + 左侧实时气压 / 右侧实时海拔与动态刻度条 + 昼夜图标 |
| `AllInOne_Fit6_v1.hnt` | 表盘包 | 实用超全功能 v1：睡眠/天气/农历/12 时辰/月相/距离小数 + 16 处跳转热区 + AOD 息屏显示 |
| `MinimalTitanium_Fit6_v1.hnt` | 表盘包 | 极简钛金 v1（AI 原创）：双色几何大字 + 步数/心率/电量三微环 + 可切换快捷胶囊 + 细线 AOD |
| `ActivityDigital_Fit6_v2.hnt` | 表盘包 | 健身记录数字 v2：健身三环 + 实时卡路里/中高强度/站立 + 实时心率 + AOD，修复左上角日期重叠 |
| `NikeGlobe_Fit6_v1.hnt` | 表盘包 | Nike 地球·动感红 v1：3D 倾角地球线框 + 单 `ARC_RES` 秒级旋转纹理 + 气温/电量弧条 + 线框 AOD |
| `WayfinderUltra_Fit6_v2.hnt` | 表盘包 | 寻路者 Ultra v2：圆润棒形指针 + 指南针刻度圈 + 暗夜红风格 + 柔和无衬线字体与 AOD |
| `AppleModularUltra_Fit6_v2.hnt` | 表盘包 | 苹果模块 Ultra v2：圆润雕塑数字 + 双边海拔/气压动态轨 + 原生 5 选项可自定义槽位 + 空心红 AOD |
| `UltraFlux_Fit6_v2.hnt` | 表盘包 | Ultra Flux v2：watchOS 11 Flux 风格 + `LINE_RES(154)` 上升秒位背景 + 双线空心橙 AOD |
| `AuroraSeconds_Fit6_v1.hnt` | 表盘包 | 极光跑秒数字 v1：`ARC_RES(154)` + 镂空跑道刻度遮罩 + 农历/天气/4 快捷入口 + AOD |
| `MoodWellness_Fit6_v1.hnt` | 表盘包 | 情绪养生 v1：双非同心旋转眼珠 `HAND_RES(150/153)` + 5 档压力表情文案 + 四色动态压力条 + 12 时辰宜忌 + 闭眼 AOD |
| `SkeletonTourbillon_Fit6_v2.hnt` | 表盘包 | 三轴镂空陀飞轮 v2：高级制表极简重绘，拉丝桥板 + 精钢/香槟金细齿齿轮 + 6 点位飞行陀飞轮与蓝钢游丝 + 午夜蓝纯滑月相 + 羽化暗晕悬浮数字与 AOD |
| `RollingSeconds_Fit6_v2.hnt` | 表盘包 | 极简滚筒 · 徕卡精密读时 v2：Braun / Leica 极简工业排版，纯黑无框 + 国际橙唯一点睛色 + 开放式三行滚动秒筒（实验性调用 `246/247`、`244/245`、`63/64`）与极简非对称 AOD |

> 离线推送并安装成功的表盘会保存在手表本地列表中，切回官方表盘后不会消失，随时可再切回来。

---

## 制作说明与经验分享

- **AI 表盘引擎速查表（最精炼）**：[watchface-kit/references/fit6_engine_rules.md](watchface-kit/references/fit6_engine_rules.md)
- **完整制作教程（推荐）**：[docs/荣耀手表_Fit6_自制表盘与AI协作指南.md](docs/%E8%8D%A3%E8%80%80%E6%89%8B%E8%A1%A8_Fit6_%E8%87%AA%E5%88%B6%E8%A1%A8%E7%9B%98%E4%B8%8EAI%E5%8D%8F%E4%BD%9C%E6%8C%87%E5%8D%97.md)
- **酷安精简分享版**：[docs/酷安发布稿_荣耀Fit6自制表盘与AI协作.md](docs/%E9%85%B7%E5%AE%89%E5%8F%91%E5%B8%83%E7%A8%BF_%E8%8D%A3%E8%80%80Fit6%E8%87%AA%E5%88%B6%E8%A1%A8%E7%9B%98%E4%B8%8EAI%E5%8D%8F%E4%BD%9C.md)

---

## 仓库目录结构

```text
hr-DiyWatch/
├── AGENTS.md                                     # 仓库级 AI Agent 协作指令
├── .agents/skills/honor-fit6-watchface/SKILL.md  # 标准 Agent Skill 定义
├── watchface-kit/                                # v1.2.0 新增：可复用表盘脚手架与质检工具
│   ├── java/Fit6WatchfaceKit.java                # 纯 JDK 17 公共库（字体/图标/XML 护栏）
│   ├── examples/StarterWatchfaceGenerator.java   # 最小起步示例生成器
│   ├── scripts/build_watchface.ps1               # 一键编译、打包并校验脚本
│   ├── scripts/verify_hnt.py                     # 零依赖 Protobuf 质检与功耗标签脚本
│   └── references/fit6_engine_rules.md           # Fit 6 引擎规则与枚举速查表
├── docs/                                         # 完整图文教程、酷安稿与合集图
├── watchfaces/                                   # 13 款表盘源码（.java）、成品（.hnt）与预览图
│   ├── infograph_rose/
│   ├── modular_ultra/
│   ├── all_in_one/
│   ├── minimal_titanium/
│   ├── activity_digital/
│   ├── nike_globe/
│   ├── wayfinder_ultra/
│   ├── apple_modular_ultra/
│   ├── ultra_flux/
│   ├── aurora_seconds/
│   ├── mood_wellness/
│   ├── skeleton_tourbillon/
│   ├── rolling_seconds/
│   └── tools/CoolApkCollage.java
└── companion-app/                                # 适配 Fit 6 的伴侣 App 源码
```

---

## 实测状态与已知机制说明

### 实机状态
- **已真机验证通过**：伴侣 App 对 Fit 6 的 BR/EDR 连接与离线 `.hnt` 推送激活；「图文暗红」系列、`ActivityDigital_Fit6_v2.hnt` 等真机显示与交互。
- **已完成编译、`verify_hnt.py` Protobuf 全量校验与视觉预览复检（待进一步真机实拍反馈）**：
  - `WayfinderUltra_Fit6_v2.hnt`、`AppleModularUltra_Fit6_v2.hnt`、`UltraFlux_Fit6_v2.hnt`
  - `AuroraSeconds_Fit6_v1.hnt`、`MoodWellness_Fit6_v1.hnt`
  - `SkeletonTourbillon_Fit6_v2.hnt`
  - `RollingSeconds_Fit6_v2.hnt`（其中 `244~247` 前一秒/前两秒枚举已确认存在于官方工具枚举表且成功编入 Protobuf，Fit 6 实机固件是否实时填充这 4 个枚举待首测确认）

### 两个已反汇编核实的 Fit 6 机制
1. **长按切换表盘时非当前表盘只显示底图**：开源 `0x28` 协议仅下发 `com.honor.watchface`，不包含 `preview/` 缩略图；手表切换栏对非当前表盘会回退渲染第 0 张图 `A100_001.png`，切进去后动态图层全部正常。
2. **「耗电等级」默认多显示绿圈 `1`**：`com.honor.watchface` 文件头第 2 字节（`hdr[1]`）存储功耗等级；官方打包器 `TemplateWatch.exe` 仅在含序列帧/视频时标 `3`，其余情况**只算 `A100_001.png` 的平均亮度 APL**（`< 150.0` 为 `1`），不统计秒针/齿轮/AOD。如需手动修改标签，可使用 `watchface-kit/scripts/verify_hnt.py --set-power-level 2 --out <new.hnt>`。

---

## 致谢与合规声明

- `companion-app/` 基于开源项目 **[Thrall12138/honor-band-companion](https://github.com/Thrall12138/honor-band-companion)**（v1.0.3）改造，扩展了荣耀手表 Fit 6（`Rio-B19G` / `RioV2`）的 BR/EDR RFCOMM 连接、无状态 `01 13`（`authVer=4`）鉴权与 `.hnt` 离线部署支持。
- 上游仓库 `Thrall12138/honor-band-companion` 根目录未附带 `LICENSE` 文件，本仓库仅用于个人学习与技术交流；如原作者或相关权益方有任何异议，请通过 Issue 联系，我会第一时间调整或移除相关内容。
- 本仓库**不包含**任何荣耀官方闭源软件（如 `HnWatchfaceMake.exe` / `TemplateWatch.exe`），亦不包含任何个人设备序列号、签名密钥或私钥文件。
