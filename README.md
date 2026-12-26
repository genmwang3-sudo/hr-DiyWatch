# 荣耀手表 Fit 6 自制表盘与伴侣 App（hr-DiyWatch）

专为 **荣耀手表 Fit 6（`Rio-B19G` / `RioV2`、`410×502`、屏型编码 `HNHD07`）** 整理的自制表盘工程、Java 程序化生成器源码、适配后的离线表盘推送伴侣 App 源码，以及从“手搓”到“AI Agent 协作”的完整实战教程。

![荣耀手表 Fit 6 四款自制表盘合集](docs/images/%E5%9B%9B%E6%AC%BE%E8%A1%A8%E7%9B%98%E5%90%88%E9%9B%86.png)

### v1.1.0 新增表盘预览

| 健身记录数字 v2（`ActivityDigital_Fit6_v2.hnt`） | Nike 地球·动感红 v1（`NikeGlobe_Fit6_v1.hnt`） |
| :---: | :---: |
| ![健身记录数字 v2 预览](watchfaces/activity_digital/preview_v2.png) | ![Nike 地球·动感红 v1 预览](watchfaces/nike_globe/preview_v1.png) |

---

## 快速下载（GitHub / Gitee）

- **GitHub Releases**：**[v1.1.0](https://github.com/genmwang3-sudo/hr-DiyWatch/releases/tag/v1.1.0)**（含 APK 与 6 款 `.hnt` 直链）
- **Gitee 国内镜像**：**[gnakm/hr-DiyWatch](https://gitee.com/gnakm/hr-DiyWatch)** ｜ **[Releases v1.1.0](https://gitee.com/gnakm/hr-DiyWatch/releases/tag/v1.1.0)**（6 款 `.hnt` 也可直接进入 `watchfaces/` 目录下载）

| 文件名 | 类型 | 说明 |
| :--- | :--- | :--- |
| `HonorFit6Companion-v1.1.0-debug.apk` | Android 安装包 | 适配荣耀手表 Fit 6 的伴侣 App（基于 `1.0.3` 适配，Debug 构建，约 57.6 MB），支持离线推送并激活 `.hnt` 表盘 |
| `InfographRose_Fit6_v10.hnt` | 表盘包 | 图文暗红 v10：模拟指针 + 48 格逐格亮灯动态站立圈 + 3 槽位原生自定义组件 + 点击跳转 |
| `ModularUltra_Fit6_v2.hnt` | 表盘包 | 超级模块·精准 v2：超大窄体数字 + 左侧实时气压 / 右侧实时海拔与动态刻度条 + 昼夜图标 |
| `AllInOne_Fit6_v1.hnt` | 表盘包 | 实用超全功能 v1：睡眠/天气/农历/12 时辰/月相/距离小数 + 16 处跳转热区 + AOD 息屏显示（`3.73%`） |
| `MinimalTitanium_Fit6_v1.hnt` | 表盘包 | 极简钛金 v1（AI 原创）：双色几何大字 + 步数/心率/电量三微环 + 可切换快捷胶囊 + 细线 AOD（`3.58%`） |
| `ActivityDigital_Fit6_v2.hnt` | 表盘包 | 健身记录数字 v2：Apple Watch 健身三环 + 实时卡路里/中高强度/站立 + 实时心率 + 息屏 AOD（`3.55%`），v2 修复左上角星期/日期文字重叠 |
| `NikeGlobe_Fit6_v1.hnt` | 表盘包 | Nike 地球·动感红 v1：3D 倾角地球线框 + 单 `ARC_RES` 秒级旋转纹理 + 气温/电量弧条 + 昨日/今日/明日日期胶囊 + 线框 AOD（`2.16%`） |

> 离线推送并安装成功的表盘会保存在手表本地列表中，切回官方表盘后不会消失，随时可再切回来。

---

## 制作说明与经验分享

- **完整制作教程（推荐）**：[荣耀手表_Fit6_自制表盘与AI协作指南.md](docs/%E8%8D%A3%E8%80%80%E6%89%8B%E8%A1%A8_Fit6_%E8%87%AA%E5%88%B6%E8%A1%A8%E7%9B%98%E4%B8%8EAI%E5%8D%8F%E4%BD%9C%E6%8C%87%E5%8D%97.md)
  涵盖工具链、`.hnt` 目录结构、`value_type` 与点击跳转 `data_type` 实测速查表、编译 + Protobuf 质检 + ADB 推送命令流、9 条真机避坑铁律、4 套可复用 AI Agent 提示词模板。
- **酷安精简分享版**：[酷安发布稿_荣耀Fit6自制表盘与AI协作.md](docs/%E9%85%B7%E5%AE%89%E5%8F%91%E5%B8%83%E7%A8%BF_%E8%8D%A3%E8%80%80Fit6%E8%87%AA%E5%88%B6%E8%A1%A8%E7%9B%98%E4%B8%8EAI%E5%8D%8F%E4%BD%9C.md)

---

## 仓库目录结构

```text
hr-DiyWatch/
├── docs/
│   ├── 荣耀手表_Fit6_自制表盘与AI协作指南.md     # 完整图文制作指南
│   ├── 酷安发布稿_荣耀Fit6自制表盘与AI协作.md    # 酷安纯短段落分享稿
│   └── images/四款表盘合集.png                   # 1920×1080 封面合集图
├── watchfaces/
│   ├── infograph_rose/                           # 图文暗红 v10（.java + .hnt + 预览）
│   ├── modular_ultra/                            # 超级模块·精准 v2（.java + .hnt + 预览）
│   ├── all_in_one/                               # 实用超全功能 v1（.java + .hnt + 全亮/AOD 预览）
│   ├── minimal_titanium/                         # 极简钛金 v1（.java + .hnt + 全亮/AOD 预览）
│   ├── activity_digital/                         # 健身记录数字 v2（.java + .hnt + 全亮/AOD 预览）
│   ├── nike_globe/                               # Nike 地球·动感红 v1（.java + .hnt + 全亮/AOD 预览）
│   └── tools/CoolApkCollage.java                 # 合集封面图生成脚本
└── companion-app/                                # 适配 Fit 6 的伴侣 App 源码（源自 honor-band-companion）
```

---

## 自行编译说明

### 1. 编译伴侣 App（Android）
环境要求：JDK 17、Android SDK（`compileSdk = 35`、`minSdk = 33`）。

```bash
cd companion-app
./gradlew testDebugUnitTest assembleDebug
```
产物位于 `companion-app/app/build/outputs/apk/debug/app-debug.apk`。

### 2. 重新生成并编译表盘 `.hnt`
环境要求：JDK 17，以及自行从荣耀开发者服务平台下载的官方表盘工具（本仓库不包含闭源 `.exe`）。

```powershell
$jdk = "<你的 JDK17 bin 目录>"
& "$jdk\javac.exe" -encoding UTF-8 -d out watchfaces\minimal_titanium\MinimalTitaniumGenerator.java
& "$jdk\java.exe" "-Dfile.encoding=UTF-8" -cp out MinimalTitaniumGenerator "<工程输出目录>" "C:\Windows\Fonts" preview.png preview_aod.png
# 然后调用官方 export\TemplateWatch.exe <工程输出目录> 打包生成 .hnt
```

详细步骤、避坑点与 Python Protobuf 核验方法请见 `docs/` 中的完整指南。

---

## 实测状态说明

- **已真机验证通过**：伴侣 App 对荣耀手表 Fit 6 的 BR/EDR 连接与离线 `.hnt` 推送激活；「图文暗红」系列的指针/弧条显示、点击跳转、文字居中与原生自定义组件结构；`ActivityDigital_Fit6_v2.hnt`（已通过真机实拍确认健身三环/心率/时间显示，v2 修复了左上角星期与日期纵向重叠）。
- **已完成编译、Protobuf 解码与预览图核验（待进一步真机实拍微调）**：
  - `InfographRose_Fit6_v10.hnt` 的底部 48 格动态站立遮罩圈
  - `ModularUltra_Fit6_v2.hnt` 的实时气压/海拔与 `LINE_RES` 侧边动态条、昼夜图标
  - `AllInOne_Fit6_v1.hnt` 的睡眠 `TEXT(142)`、距离小数 `238`、农历/月相及 AOD 切换
  - `MinimalTitanium_Fit6_v1.hnt` 的实机观感与 AOD 效果
  - `NikeGlobe_Fit6_v1.hnt` 的秒级地球纹理扫掠与线框 AOD 效果

---

## 致谢与合规声明

- `companion-app/` 基于开源项目 **[Thrall12138/honor-band-companion](https://github.com/Thrall12138/honor-band-companion)**（v1.0.3）改造，扩展了荣耀手表 Fit 6（`Rio-B19G` / `RioV2`）的 BR/EDR RFCOMM 连接、无状态 `01 13`（`authVer=4`）鉴权与 `.hnt` 离线部署支持。
- 上游仓库 `Thrall12138/honor-band-companion` 根目录未附带 `LICENSE` 文件，本仓库仅用于个人学习与技术交流；如原作者或相关权益方有任何异议，请通过 Issue 联系，我会第一时间调整或移除相关内容。
- 本仓库**不包含**任何荣耀官方闭源软件（如 `HnWatchfaceMake.exe` / `TemplateWatch.exe`），亦不包含任何个人设备序列号、签名密钥或私钥文件。
