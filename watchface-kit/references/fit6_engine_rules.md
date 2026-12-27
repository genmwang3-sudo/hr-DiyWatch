# 荣耀手表 Fit 6 表盘引擎规则与实测速查表

目标设备：**荣耀手表 Fit 6（`Rio-B19G` / `RioV2`）**  
屏型编码：`HNHD07` ｜ 分辨率：`410 × 502` ｜ 建议安全区：`x ∈ [18, 392]`，`y ∈ [18, 484]`（四角为大圆角）。

---

## 1. 硬性工程红线（违反会导致打包失败或真机异常）

1. **`com.honor.watchface` 体积**：建议严格控制在 **`< 1.6 MB`** 以内。
2. **`rhine_12` 指针贴图面积**：每张 `HAND_RES` PNG 的宽 × 高 **≤ 1/4 屏幕面积（`51,455 px²`）**。
3. **单一 `value_type="154"`**：同一表盘中**最多允许 1 个** `value_type="154"`（秒比例），不可同时出现两根秒针或秒针+秒弧；也不能和序列帧动画混用。
4. **`COMBINED_RES` 整数禁 `res_decimal_point`**：`float_data="0"` 时**绝对不要写 `res_decimal_point`**，否则真机可能误显示小数点。只有距离 `238` 等小数型数据才开启 `float_data="1"`。
5. **AOD 息屏安全**：`ambient_mode="1"` 图层**严禁包含任何秒类 `value_type`**（`63/64/154/244/245/246/247`）；非黑像素占比 **`< 10%`**（建议 `2%–6%`）；含 AOD 时必须输出 `preview/aod.jpg`（`820×1004`）。
6. **`DATA_WEEK`（`52`）顺序**：固定为 **`周一, 周二, 周三, 周四, 周五, 周六, 周日`**（7 帧）。
7. **对齐行为**：`COMBINED_RES` 的 `CENTER` 同时水平+垂直居中；`LEFT` / `RIGHT` 为左上/右上对齐。
8. **非同心多轴 `HAND_RES` 可用**：`150/153/154` 无需共用同一圆心，可在表盘不同位置独立旋转（如偏心齿轮、陀飞轮笼架、眼球转动）。

---

## 2. 已核实 `value_type` 常用枚举

| `value_type` | 含义 | 适用图层 | 帧数/说明 |
| ---: | :--- | :--- | :--- |
| `0` | 步数 | `COMBINED_RES` | 整数 |
| `1` | 卡路里 | `COMBINED_RES` | 整数 |
| `2` | 心率 | `COMBINED_RES` | 整数，建议配 `res_default` |
| `3` | 中高强度时间 | `COMBINED_RES` | 整数 |
| `4` | 当前温度 | `COMBINED_RES` | 整数，配 `res_sign`（负号）与 `res_default` |
| `7` | 气压 (hPa) | `COMBINED_RES` | 整数，配 `res_default` |
| `8` | 海拔 (m) | `COMBINED_RES` | 整数，配 `res_sign` 与 `res_default` |
| `9` | 电量 (%) | `COMBINED_RES` | 整数 |
| `15` | 站立次数 | `COMBINED_RES` | 整数 |
| `17` | 日期（日） | `COMBINED_RES` | 整数 |
| `18` / `19` | 当日最高 / 最低心率 | `COMBINED_RES` | 整数 |
| `20` / `21` | 当日最高 / 最低温度 | `COMBINED_RES` | 整数，配 `res_sign` |
| `26` | 压力值 | `COMBINED_RES` | 整数 |
| `51` | 月份（选图） | `SELECTED_RES` | 12 帧（`01..12`） |
| `52` | 星期 | `SELECTED_RES` | 7 帧（`周一..周日`） |
| `54` | 电量枚举 | `SELECTED_RES` | 分档选图 |
| `59` / `60` | 小时高位 / 低位 | `SELECTED_RES` | 10 帧（`0..9`） |
| `61` / `62` | 分钟高位 / 低位 | `SELECTED_RES` | 10 帧（`0..9`） |
| `63` / `64` | 秒钟高位 / 低位 | `SELECTED_RES` | 10 帧（`0..9`） |
| `70` / `71` | 日期高位 / 低位 | `SELECTED_RES` | 10 帧（`0..9`） |
| `72` | 未读消息提示 | `SELECTED_RES` | 2 帧（无 / 有） |
| `92` / `93` | 农历月 / 日 | `SELECTED_RES` | 选图 |
| `99` | 十二时辰 | `SELECTED_RES` | 12 帧（子..亥，可复用做昼夜切换） |
| `116` | 月相 | `SELECTED_RES` | 8 帧 |
| `117` | 压力等级类型 | `SELECTED_RES` | 5 帧（`0`=无效/平静..`4`=偏高） |
| `142` | 睡眠文本 | `TEXT` | 官方动态文本 |
| `150` / `153` / `154` | 时 / 分 / 秒比例 | `HAND_RES` / `ARC_RES` / `LINE_RES` | `150` 为 12h 制 |
| `157`..`163` | 心率 / 卡路里 / 站立 / 中高强度 / 步数 / VO2Max / 电量比例 | `ARC_RES` / `LINE_RES` | 0..100% 映射 |
| `169` / `170` / `172` | 气压 / 海拔 / 压力比例 | `ARC_RES` / `LINE_RES` | 动态进度 |
| `238` | 距离小数 | `COMBINED_RES` | `float_data="1"` + `res_decimal_point` |
| `244` / `245` | 前一秒高位 / 低位 | `SELECTED_RES` | 官方枚举表存在，待 Fit 6 实机首测 |
| `246` / `247` | 前两秒高位 / 低位 | `SELECTED_RES` | 官方枚举表存在，待 Fit 6 实机首测 |
| `248` | 天气类型（28 态） | `SELECTED_RES` | 28 帧 |

---

## 3. 常用 `WIDGET` 点击跳转 `data_type`

| `data_type` | 跳转目标 |
| ---: | :--- |
| `10` | 步数 / 活动记录 |
| `11` | 心率详情 |
| `12` | 卡路里 / 锻炼记录 |
| `13` | 中高强度时间 |
| `15` | 站立次数 |
| `16` | 压力监测 |
| `18` | 消息通知 |
| `21` | 天气详情 |
| `22` | 海拔计 |
| `23` | 气压计 |
| `24` | 睡眠 |
| `26` | 锻炼 |
| `27` | 支付宝 |
| `28` | 闹钟 |
| `29` | 秒表 |
| `30` | 计时器 |
| `38` | 通话记录 |

---

## 4. `LINE_RES` 方向参数

- `line_direction="0"`：从左到右（L → R）
- `line_direction="1"`：从右到左（R → L）
- `line_direction="2"`：从上到下（T → B）
- `line_direction="3"`：从下到上（B → T）
- 端点：`cap_type="round" has_cap_type="1"` 或 `cap_type="square" has_cap_type="0"`。

---

## 5. 两个已反汇编核实的 Fit 6 实机机制

1. **长按切换表盘时非当前表盘只显示底图 `A100_001.png`**：
   - 蓝牙 `0x28` 通道只下发 `com.honor.watchface`，`preview/` 目录仅在手机 App 中显示；
   - `com.honor.watchface` 内只打包 `A100_*.png`，第 0 张图就是静态底图 `A100_001.png`；
   - 设计新表盘时应让 `A100_001.png` 具备完整清晰的骨架、表框与静态图标（切勿画死动态数字以免重影）。
2. **`hdr[1]`（`com.honor.watchface` 文件头第 2 字节）决定手表显示的功耗等级（`1` / `2` / `3`）**：
   - 官方打包器 `TemplateWatch.exe` 只在含序列帧/视频时强制标 `3`，其余情况**只算 `A100_001.png` 的平均亮度 APL**（`< 150.0` 为 `1`、`150.0~255.0` 为 `2`、`>= 255.0` 为 `3`）；
   - 深色 OLED 表盘即便有秒针/旋转齿轮/AOD，默认也都会被标为 `1`。如需手动校准标签，可用 `verify_hnt.py <in.hnt> --set-power-level 2 --out <out.hnt>`。

---

## 6. 字体与视觉建议

- **避免硬线条手绘折线数字**：优先使用静态无衬线圆润字体（如 `HONORSansCN-{Light,Regular,Medium}.ttf` + `calibrib.ttf` 配合 `GlyphVector` 圆角描边），见 `Fit6WatchfaceKit.renderRoundedDigit`。
- **注意可变字体（Variable Font）**：Java 17 `Font.createFont()` 加载可变 TTF 默认落在最细字重（如 ExtraLight），务必使用静态 TTF。
