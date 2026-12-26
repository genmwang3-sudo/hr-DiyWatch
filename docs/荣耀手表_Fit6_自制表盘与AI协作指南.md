# 荣耀手表 Fit 6 自制表盘与 AI Agent 协作实战指南

这是一份基于真实开发与真机反复验证整理的经验分享，覆盖两条路径：**自己动手“手搓”表盘（工程结构、代码生成、编译打包、Protobuf 质检与推送）**，以及 **如何通过高质量提示词（Prompt）驱动 AI Coding Agent 高效出盘、修图、排坑**。

> [!NOTE]
> 本文所有实测结论、尺寸、枚举 ID 与避坑点均基于 **荣耀手表 Fit 6（硬件代号 `Rio-B19G` / 固件 `RioV2`、屏幕 `410×502`、屏型编码 `HNHD07`）** 验证。荣耀其他型号（如 Watch 5 / 手环系列）的屏幕尺寸、传感器能力、包体上限与固件渲染细节可能不同，迁移时请先核对对应 `export*.xml` 与实机表现。

---

## 一、这套方法已经落地了什么

按本文流程，我们已经完整做出了 4 类风格差异很大的表盘并验证了编译与 Protobuf 结构：

| 表盘形态 | 核心亮点 | 代表特性 |
| :--- | :--- | :--- |
| **复古指针 + 暗红图文** | 模拟指针、弧形进度条、多角标 | 原生 **长按自定义组件**（3 槽位 / 13 选项）、固定跳转热区、48 格逐格点亮动态站立圈 |
| **硬核数字功能复刻** | 超大窄体数字、左右垂直刻度栏 | 实时 **气压（`7`） / 海拔（`8`）** 与动态 `LINE_RES` 刻度条、时间驱动昼夜图标（`99`） |
| **全功能信息表盘（含屏保）** | 高密度数据排版 + 极简息屏 | 睡眠/天气/农历/12 时辰/月相/距离小数（`238`）、**16 个点击跳转热区**、独立 **AOD 息屏显示**（非黑像素 `3.73%`） |
| **原创极简钛金** | 纯黑 AMOLED 融入表框、几何大字 | 雪白/香槟金双色堆叠数字、底部三微环（步数/心率/电量）、可切换快捷胶囊、细线版 AOD（`3.58%`） |

```mermaid
flowchart LR
    A["需求 / 参考图 / 规格"] --> B["Java Graphics2D<br/>生成 PNG + XML"]
    B --> C["TemplateWatch.exe<br/>编译 .hnt / .bin"]
    C --> D["Python Protobuf<br/>结构与字段核验"]
    D --> E["视觉检查<br/>预览图 & AOD 占比"]
    E --> F["ADB 推送至手机<br/>/sdcard/Download/"]
    F --> G["伴侣 App 离线部署<br/>手表本地生效"]
```

---

## 二、工具链准备

| 工具 / 项目 | 作用 | 获取与使用说明 |
| :--- | :--- | :--- |
| **荣耀官方表盘制作工具**<br>`HnWatchfaceMake.exe` | 图形化参考、查阅组件属性与翻译键（`translate/zh-CN.json`、`skin/*.xml`） | 荣耀开发者服务平台下载；反查 `value_type` 与跳转 ID 的权威来源 |
| **官方打包器**<br>`TemplateWatch.exe` | 将工程目录编译成 `com.honor.watchface` 二进制并打成 `.hnt` 压缩包 | 位于工具目录 `export/TemplateWatch.exe`；命令行直接传工程目录即可批量无头编译 |
| **开源伴侣 App**<br>`honor-band-companion` | 离线把 `.hnt` 表盘推送到手表本地并激活 | 项目地址：https://github.com/Thrall12138/honor-band-companion<br>**注意**：原仓默认面向荣耀手环 11 Pro（BLE）；荣耀手表 Fit 6 需要在此基础上扩展 BR/EDR RFCOMM 与对应的鉴权协议 |
| **JDK 17** | 用 `Graphics2D` 程序化绘制高清抗锯齿表盘素材、图标、定制数字与预览图 | 相比 PS 手切，改字号、颜色、坐标只需改一行参数再跑 1 秒 |
| **Python 3** | 解码 `.hnt` 里的 `com.honor.watchface` Protobuf 做自动化质检 | 不开手表也能提前抓出浮点 `×100`、漏 AOD、ID 填错等致命问题 |
| **ADB** | 将编译好的 `.hnt` 快速推送到手机 `/sdcard/Download/` | 避免每次通过微信/文件传输助手倒腾 |
| **AI Coding Agent** | 负责写生成器代码、查官方枚举、跑编译、做 Protobuf 校验、看预览图并按反馈微调 | 建议配合能读写本地文件和执行命令的 Agent |

> [!TIP]
> **常见问题：离线推送的表盘切回官方表盘后会消失吗？**
> 不会。推送并安装成功后，表盘文件已写入手表本地列表，切回官方表盘后仍保留在手表本地表盘列表中，随时可以切回来。

---

## 三、手搓表盘实战

### 1. `.hnt` 工程目录结构与 Fit 6 规格约束

一个可被 `TemplateWatch.exe` 直接编译的工程目录长这样：

```text
my_watchface/
├── description.xml              # 表盘名称、版本、屏型 HNHD07、简介
├── preview/
│   ├── res.png                  # 226×276 px，PNG，< 200 KB
│   ├── cover.jpg                # 820×1004 px，JPG，< 200 KB
│   ├── icon.jpg                 # 328×402 px，JPG，< 200 KB
│   └── aod.jpg                  # 820×1004 px，JPG，< 200 KB（有 AOD 时提供）
└── watchface/
    ├── watch_face_info.xml      # 多语言标题与版本（<title> 放首个子节点）
    ├── watch_face_config.xml    # 全部图层、控件、数据源、跳转与自定义选项定义
    └── res/
        └── A100_001.png ...     # 按顺序编号的资源图
```

**荣耀手表 Fit 6（`HNHD07` / `Rio`）硬性规格：**
- 分辨率：**`410×502`**，四角为大圆角矩形，关键文字/图标建议留在 **`x ∈ [28, 382]`、`y ∈ [26, 476]`** 安全区内。
- 资源包体上限：`.bin` / 导出包需控制在 **`1.6 MB` 以内**（`zh-CN.json` 中 `rio_1` 提示“超过 1.6M”）。
- AOD 息屏显示约束：**非黑像素占比 `< 10%`**、**禁止放秒钟图层**、建议亮度克制且纯黑 `#000000` 打底。

### 2. 图形工具 vs 代码程序化生成

- **图形工具（`HnWatchfaceMake.exe`）**：适合初次认识控件结构、查看皮肤 XML（如 `skin/exportRio.xml`、`skin/textControl.xml`）和确认素材规范。
- **代码程序化生成（Java `Graphics2D` + 自动生成 XML）**：一旦你想要“像素级对称刻度、定制矢量数字、遮罩进度环、28 态天气图标、改一次配色出新盘”，代码生成碾压手搓——改完坐标 10 秒内就能完成“生成素材 → 写 XML → 编译 `.hnt` → Protobuf 校验”。

### 3. 核心 `value_type` 数据源速查表（从官方工具实测核对）

| 分类 | `value_type` | 含义 | 适用图层 / 备注 |
| :--- | :---: | :--- | :--- |
| **运动健康** | `0` | 步数 | `COMBINED_RES`（整数） |
| | `1` | 卡路里 | `COMBINED_RES`（整数） |
| | `2` / `18` / `19` | 心率 / 最大心率 / 最小心率 | `COMBINED_RES` |
| | `3` | 中高强度时间 | `COMBINED_RES` |
| | `15` | 站立次数 | `COMBINED_RES` |
| | `26` | **压力（Stress）** | `COMBINED_RES`（注意别和 `7` 搞混！） |
| | `142` | 睡眠文本 | `TEXT` 图层 |
| | `238` | 距离数据（小数，如 `4.12`） | `COMBINED_RES`（需配合 `res_decimal_point` + `float_data="1"`） |
| **环境与电量** | `4` / `20` / `21` | 当前气温 / 最高温 / 最低温 | `COMBINED_RES`（记得给负号 `res_sign`） |
| | `7` | **气压（hPa / 百帕）** | `COMBINED_RES`（Fit 6 内置气压计 `300~1100 hPa`） |
| | `8` | **海拔（m / 米）** | `COMBINED_RES`（范围 `-800~8800 m`，记得配负号） |
| | `9` | 电量百分比 | `COMBINED_RES` |
| | `248` | 天气类型（28 种，`s_w0..s_w27`） | `SELECTED_RES`（28 帧） |
| **时间与历法** | `51` / `52` | 月份 / 星期 | `SELECTED_RES`（`52` 必须按 `周一..周日` 传入） |
| | `59`/`60` `61`/`62` `63`/`64` | 时高低 / 分高低 / 秒高低 | `SELECTED_RES`（10 帧 `0..9`） |
| | `70` / `71` | 日期高位 / 低位 | `SELECTED_RES`（10 帧） |
| | `72` | 未读消息状态 | `SELECTED_RES`（2 帧：无 / 有） |
| | `92` / `93` / `94` | 农历月 / 农历日高位 / 低位 | `SELECTED_RES` |
| | `99` | 12 时辰（`子..亥`） | `SELECTED_RES`（12 帧，可用于昼夜图标或时段标签） |
| | `116` | 月相（新月 → 残月） | `SELECTED_RES`（8 帧） |
| **比例（`ARC_RES` / `LINE_RES`）** | `150` / `153` / `154` | 12h 时针 / 分针 / 秒针比例 | `HAND_RES` |
| | `157` / `158` / `159` | 心率 / 卡路里 / 站立次数比例 | `ARC_RES` |
| | `160` / `161` / `162` | 中高强度 / 步数达成度 / 最大摄氧量比例 | `ARC_RES` |
| | `163` | 电量比例 | `ARC_RES` |
| | `169` / `170` | 气压比例 / 高度比例 | `LINE_RES`（`line_direction="3"` 下到上） |

> [!WARNING]
> **暂时无法直接从旧版工具中获取的指标**：例如荣耀 Fit 6 的 **“身体能量（Body Energy）”** 是较新固件指标，旧版 `HnWatchfaceMake.exe` 未收录它的 `value_type`。如果需要用到新指标，需从自带该指标的官方 Fit 6 表盘包中解包提取真实编号（`TemplateWatch.exe` 会通过 `%d` 透传整数编号）。

### 4. 点击跳转 `data_type` 速查表（`WIDGET` 容器 `f8`）

| `data_type` | 跳转应用 | `data_type` | 跳转应用 | `data_type` | 跳转应用 |
| :---: | :--- | :---: | :--- | :---: | :--- |
| `10` | 步数 | `21` | 天气 | `30` | 计时器 |
| `11` | 心率 | `22` | 海拔高度 | `31` | 锻炼记录 |
| `12` | 卡路里 | `23` | 大气压 | `32` | 训练状态 |
| `13` | 中高强度 | `24` | 距离 | `33` | 活动记录 |
| `15` | 站立 | `25` | 睡眠 | `34` | 呼吸训练 |
| `16` | 压力 | `26` | 锻炼 | `35` | 联系人 |
| `18` | 未读消息 | `27` | 支付宝 | `36` | 音乐 |
| `20` | AQI | `28` | 闹钟 | `37` | 指南针 |
| | | `29` | 秒表 | `38` | 通话记录 |
| | | | | `40` | 血氧 |

> **不支持的跳转**：官方跳转表中**没有**微信、高德地图、电量详情、日历的 `data_type`，不要强行编造编号。

### 5. 一键编译 → Protobuf 质检 → ADB 推送

```powershell
# 1. 先清空旧 PNG，避免残留资源膨胀包体
Remove-Item "D:\watchface_work\my_face\project\watchface\res\*.png" -Force -ErrorAction SilentlyContinue

# 2. 编译并运行 Java 生成器（务必检查退出码，防止报错后继续复用旧 .class）
$jdk = "D:\watchface_work\jdk17\bin"
& "$jdk\javac.exe" -encoding UTF-8 -d "D:\watchface_work\my_face\out" "D:\watchface_work\my_face\MyFaceGenerator.java"
if ($LASTEXITCODE -ne 0) { throw "javac failed" }
& "$jdk\java.exe" "-Dfile.encoding=UTF-8" -cp "D:\watchface_work\my_face\out" MyFaceGenerator "D:\watchface_work\my_face\project" "C:\Windows\Fonts" "D:\watchface_work\my_face\preview.png"
if ($LASTEXITCODE -ne 0) { throw "java failed" }

# 3. 调用 TemplateWatch.exe 打包 .hnt
Push-Location "D:\watchface_work\hn-watchface-tool\x\export"
.\TemplateWatch.exe "D:\watchface_work\my_face\project" | Out-Null
Pop-Location

# 4. 推送到手机 /sdcard/Download/
adb -s <设备序列号> push "D:\watchface_work\hn-watchface-tool\x\export\output\My_Face_1.0.0.hnt" /sdcard/Download/My_Face_1.0.0.hnt
adb -s <设备序列号> shell ls -l /sdcard/Download/My_Face_1.0.0.hnt
```

**Protobuf 自动化质检思路（Python）：**
`.hnt` 是标准 ZIP 包，核心二进制是 `com.honor.watchface`。它的头部格式为：
- `raw[0:2]`：魔数 `02 01`
- `raw[2:4]`：uint16 小端整数 `pb_len`
- `raw[0x10 : 0x10 + pb_len]`：Protobuf 载荷

每次编完用几十行 Python varint 解码器检查 4 件事，能拦住 90% 的低级错误：
1. **元素完整**：`BACKGROUND (0)`、`TIME (1)`、`DATE (2)`、`WIDGET (3)` 都在。
2. **无浮点 `×100` 隐患**：逐个检查 `COMBINED_RES`（`f6`）里的 `f11`——只有真正的小数（如距离 `238`）才允许 `f11=1`，所有整数图层必须为 `0` 或缺省。
3. **AOD 干净**：`ambient_mode=1` 图层存在且 `TIME` 下**没有**秒钟（`63`/`64`）。
4. **跳转/选项完整**：每个固定 `WIDGET` 容器都有 `f8`（`data_type`）且含 1 个子图层。

---

## 四、荣耀手表 Fit 6 真机避坑 9 条铁律

这些全是在真机反复试错后验证过的坑：

1. **`COMBINED_RES` 绝不能写 `res_decimal_point=""`**
   哪怕是空字符串，编译器也会置位 Protobuf `f11=1`（`is_float`），导致手表把整数乘 100 显示。整数图层直接省略 `res_decimal_point`，并设 `float_data="0"`。
2. **`WIDGET` 下不能直接放裸视觉 `<layer>`**
   Fit 6 引擎会跳过直接挂在 `WIDGET` 下的普通图层。视觉元素放到 `BACKGROUND` / `DATE` / `TIME`，或者放到 `WIDGET` 的 `<option>` 里。
3. **点击跳转必须用 `data_type` + 透明 `SINGLE_RES` 子图**
   不要用旧教程/臆造的 `is_view_operation` / `capability_type`（实机完全无响应）。正确写法是在 `WIDGET` 的 `<container is_support_option="false" rect="..." data_type="21">` 下放 1 张透明 `SINGLE_RES` 热区图。
4. **长按自定义组件（`WIDGET is_support_option="true"`）要同时写绝对和相对坐标**
   自定义 `<container>` 设置 `is_support_option="true" is_move_layer="true" available_option="0,1,2" selected_option="0"`；对应的 `<option index="..." data_type="..." res_preview="...">` 内每个子 `<layer>` 都必须同时提供屏幕绝对坐标（`res_position` / `rect`）与相对容器坐标（`res_position_relative` / `rect_relative`）。
5. **`DATA_WEEK=52` 必须按 `周一..周日` 顺序传入**
   `TemplateWatch.exe` 编译时会自动把第 7 帧（周日）前置复制为第 0 帧（最终变成 8 帧）。如果按周日开头传，星期会整体错位一天。
6. **`ARC_RES` 巧用黑色镂空遮罩做“缺口 / 分段 / 逐格亮灯”**
   `ARC_RES` 自身是连续圆弧且 `center_point` 是**相对于自身 `rect` 的局部坐标**。想要做 5 段心率环、开口马蹄铁温度环、或者 48 格逐格亮起的站立进度圈，只需在 `ARC_RES` 上层叠一张 `SINGLE_RES` 纯黑镂空遮罩 PNG——效果比纯圆弧高级得多。
7. **千万别把气压（`7`）和压力（`26`）填反**
   荣耀官方表盘工具里 `7` 是 `DATA_PRESSURE`（**气压 hPa**），`26` 才是 **压力（Stress）**。
8. **每次重新生成前必须清空 `watchface/res/*.png`**
   否则上次多出来的废弃 PNG（比如从 28 帧天气改成 2 帧昼夜后）会留在目录里被一起打进 `.bin`，白白吃掉包体体积。
9. **AOD 息屏显示合规三要素**
   ① 在 `BACKGROUND`/`DATE`/`TIME` 中显式写 `ambient_mode="1"`；② **不要**在 `ambient_mode="1"` 里放秒钟（`63`/`64`）；③ 控制非黑像素 `< 10%` 并同步生成 `preview/aod.jpg`（`820×1004`）。

---

## 五、如何用提示词驱动 AI Agent 做表盘（经验分享）

### 1. 4 条核心协作原则

1. **开局就把“硬件规格 + 工具路径 + 禁止臆造”说死**
   AI 最容易犯的错，是在没查证前“合理猜测”某款手表有没有气压计、某个 `value_type` 是几号。开局就明确要求它：**所有编号必须从官方工具或实机表盘包里查证，不确定的先停下来说明。**
2. **小步迭代，不要一口气全塞进去**
   推荐顺序：`底盘 + 静态时间骨架跑通真机` → `动态数据与配色` → `真机实拍微调对齐` → `点击跳转 / 长按自定义 / AOD 息屏`。每一步都能快速定位问题。
3. **用“真机实拍图 + 期望图对比”来驱动精修**
   比起用文字形容“往右移一点、好像没居中”，直接拍手表照片告诉 Agent 哪个数偏了、哪根条短了，它能直接算出像素偏移并精准改好。
4. **强制要求“三道出包自检”**
   在提示词里写明：每次打包后必须依次完成 **① 检查编译器退出码 + ② Python 解码 Protobuf 核验关键字段 + ③ 打开预览图自查无遮挡/溢色**，不能只说“代码写完了”。

### 2. 4 套可直接复制使用的 Prompt 模板

#### 模板 A：复刻参考图开局模板
```text
我要为【荣耀手表 Fit 6（410×502，屏型 HNHD07，RioV2）】复刻一张表盘。
附件是参考图，请帮我设计适配方屏的合理布局并直接生成可安装的 .hnt 包。

工具与路径：
- 表盘工具：D:\watchface_work\hn-watchface-tool\x\（打包器 export\TemplateWatch.exe）
- 工程输出：D:\watchface_work\faces\my_face\
- JDK 17 与 Python 3 已就绪，ADB 已连接手机。

要求：
1. 先从官方工具中核对所有用到的 value_type 和跳转 data_type，严禁猜测传感器能力或编号；
2. 用 Java Graphics2D 程序化生成高清 PNG 和 XML，不要用空 res_decimal_point=""；
3. 打包前清空旧 res/*.png，编译后必须检查退出码、用 Python 解码 Protobuf 核验字段、并查看预览图确认无重叠；
4. 完成后推送到手机 /sdcard/Download/ 并核对远端文件大小；真机未测部分请如实列出。
```

#### 模板 B：真机拍照精修微调模板
```text
我把刚才的表盘装到真机上了（见附图）。请帮我修复以下问题：
1. [例如：左下角电量条太短，而且应该是根据电量动态变化的，不是写死]
2. [例如：右上角气温和弧条不够居中，请参考原图微调坐标与角度]
3. [例如：中间心率数字偏左]

先说明你从照片里看到的偏移原因和准备改的坐标/图层，再直接重新出包（升版本号，保留上一版 .hnt 不覆盖）、核验 Protobuf 和预览图并推送。
```

#### 模板 C：进阶加功能（点击跳转 / 长按自定义 / AOD 息屏）模板
```text
基于当前的 [表盘名_vX] 继续迭代：
1. 增加点击跳转：在 WIDGET 下用 is_support_option="false" + data_type + 透明 SINGLE_RES 子图，把[心率/步数/天气/闹钟...]设为可点击跳转（不存在的跳转 ID 请直接告诉我，不要编造）；
2. [可选] 增加长按自定义组件：把[左侧/右侧/底部]设为 is_support_option="true"，每个 option 同时写屏幕绝对坐标和容器相对坐标；
3. [可选] 补上 AOD 息屏显示（ambient_mode="1"）：纯黑底、去掉秒钟、计算并保证非黑像素占比 < 10%，同步生成 preview/aod.jpg。

出包后逐项核验 Protobuf（确认无多余 f11=1、AOD 无秒钟、所有跳转 ID 与预期一致），并推送新版本到手机。
```

#### 模板 D：让 AI 原创简约表盘模板
```text
请你为【荣耀手表 Fit 6（410×502，纯黑 OLED 屏）】原创设计一款简约高级、带少量实用功能的表盘（含 AOD 息屏显示）：
- 风格：[例如：纯黑底 + 白/香槟金双色几何大字，删掉多余文字标签]
- 必留功能：[例如：日期/星期/未读红点、天气+温度、步数/心率/电量三微环、1 个长按可切换快捷胶囊（支付宝/锻炼/计时/音乐/压力）]
- 约束：全部使用已在 Fit 6 验证过的图层类型与 value_type，AOD 非黑像素 < 10% 且无秒钟。

完成后依次执行：编译检查、Protobuf 校验、打开全亮与 AOD 预览图自查，通过后推送至手机 /sdcard/Download/。
```

### 3. 常见反模式（尽量避免）

- **盲信 AI 对硬件能力的判断**：AI 说“这款手表没有某传感器”时，如果跟你印象不符，直接让它查官网参数或官方工具字符串表。
- **一次要求塞进十几个未测新特性**：一旦真机白屏/不显示，很难定位是哪一层的问题。
- **不检查编译器日志就打包**：尤其是 `javac` 报错后脚本没设退出码检查，会悄悄复用旧 `.class` 出包，让人白测一轮。
- **只看代码不看预览图和 Protobuf**：代码写得再漂亮，没打开预览图看一眼，很容易漏掉文字贴边、图标纹理像马赛克、小数点多乘 100 等肉眼一眼能看出的问题。

---

## 六、发布 / 推送前 Checklist

- [ ] `description.xml` 与 `watch_face_info.xml` 版本号已同步递增，屏型为 `HNHD07`
- [ ] 生成前已清空旧 `watchface/res/*.png`
- [ ] `javac` / `java` / `TemplateWatch.exe` 退出码均为 `0`
- [ ] Protobuf 解码确认：无意外的 `COMBINED_RES f11=1`、跳转 `data_type` 全匹配、AOD `ambient_mode=1` 无秒钟
- [ ] 已检查全亮预览图（与 AOD 预览图），无遮挡、无裁切、AOD 非黑像素 `< 10%`
- [ ] `.hnt` 体积远低于 `1.6 MB` 上限，ADB 推送后远端字节数与本地完全一致
