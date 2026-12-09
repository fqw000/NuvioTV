# 自动流选择（Auto Play）说明

本文面向 MiTV4A 移植分支（`feat/smart-autoplay`），说明「设置 → 播放 → 播放设置 → Stream Selection」下四种自动流选择模式的行为、Smart 模式的评分规则、与用户自定义正则表达式的关系，以及 API 23 适配与验证方式。

---

## 1. 四种模式总览

入口：**设置 → 播放 → 播放设置 → Stream Selection → Auto Stream Selection**。同一时间只有一种模式生效，不存在彼此叠加的独立开关。

| 模式 | 取值时机 | 选择规则 | 适用场景 |
|---|---|---|---|
| 手动（选择流）`MANUAL` | 始终 | 不自动选流，打开流列表让用户选 | 需要逐条比对来源 |
| 自动播放第一个来源 `FIRST_STREAM` | 来源返回后 | 取范围内第一个可播流 | 来源可信、只求最快起播 |
| 自动播放正则匹配 `REGEX_MATCH` | 来源返回后 | 用用户正则做**硬过滤**，取第一个匹配的可播流 | 用户明确知道要哪类流 |
| 智能自动播放（最佳匹配）`SMART_MATCH` | 等来源返回或超时后 | 对可播流逐条打分，取最高分 | 来源混杂、设备能力有限 |

与模式配套的既有设置（四种模式共用）：

- **Stream source / 允许的插件与源**：限定参与选择的来源范围，由 `StreamAutoPlaySelector.scopedStreams()` 统一执行；Smart 模式同样复用该范围，不会绕过它。
- **Stream Selection Timeout**：等待来源的最长时间（默认 10 秒）。Smart 模式在该窗口内等来源，超时后用已返回的流决策。
- **Preferred audio language**：语言偏好，参与 Smart 评分。
- **自动播放失败后切换来源**：失败换源开关，其可见性与实际行为一致（仅在非 MANUAL 模式下生效）。
- **下一集沿用 release group**：连续剧场景下参与 Smart 评分的加分项。

---

## 2. Smart 模式：数据流

```
来源返回 → 范围过滤(scopedStreams) → 可播性过滤 → 事实解析(SmartStreamQuality)
        → 设备画像(SmartDeviceProfileReader) → 逐流打分 → 排序取首
```

1. **范围过滤**：与旧选择器共用 `scopedStreams()`，遵守 Stream source / 插件勾选。
2. **可播性过滤**：排除外链；要求直链、server target、种子、debrid 直链或 Usenet 之一可用。
3. **即时性分层**：`debridCacheStatus = CACHED` 或直链 → `YES`；明确 `NOT_CACHED` / 需本地解析 → `NO`；其余 `UNKNOWN`。有非 `NO` 候选时，`NO` 流被剔除；全是 `NO` 时才保留。
4. **事实解析**：把 `addonName`、`name`、`title`、`description`、徽标文本拼成字符串（上限 2048 字符），先把中文标签归一为 ASCII token，再交给 `StreamRankingFacts.parse()` 解析分辨率、编码、HDR、片源质量、语言、音频特性。`behaviorHints.videoSize` 作为结构化数据单独保留。
5. **设备画像**：探测 HEVC/AV1 硬解、4K Main10、Dolby Vision、显示行数、总内存、是否计费网络。
6. **打分排序**：纯 JVM 计算，结果按分数降序，取第一名。

---

## 3. 事实解析：来源与标签归一化

### 3.1 解析文本来源

Smart 模式拼接收集以下字段（与 REGEX_MATCH 搜索的文本词汇一致）：

- `stream.addonName`（插件名，可能含「官方源」等标签）
- `stream.name`、`stream.title`、`stream.description`
- `stream.badges[].name`（徽标文本）

它本质是对字符串做正则关键词匹配，**不读取视频容器的真实元数据**。唯一的结构化输入是 `behaviorHints.videoSize`（字节数），用于反推码率。

### 3.2 中文标签归一化

归一化在解析前进行，长词先替换，避免子串冲突：

| 中文标签 | 归一为 | 作用 |
|---|---|---|
| 蓝光原盘 | `BLURAY REMUX` | 片源 = Remux |
| 杜比视界 | `DV` | HDR = Dolby Vision |
| 主线路 / 主线 | `PRIMARYLINE` | 主线路加分 |
| 原盘 | `REMUX` | 片源 = Remux |
| 蓝光 | `BLURAY` | 片源 = BluRay |
| 高清 | `HD` | 无明确分辨率时的弱提示 |
| 超清 | `1080P` | 分辨率 = 1080p |
| 官方 | `OFFICIAL` | 官方源加分 |

英文同义词一并识别：`PRIMARY / MAINLINE / MAIN LINE`、`OFFICIAL`、`HD`，以及解析器原有的 `4k / uhd / 2160p / 1080p / WEB-DL / WEBRip / Remux / HEVC / x265 / AV1 / HDR / DV / Atmos / 语言代码` 等。

### 3.3 噪声与缺失的处理

- **词边界保护**：所有标签用 `(?:^|[^a-z0-9])…(?:\z|[^a-z0-9])` 包裹，避免把 `1080px`、`x264abc` 误判为关键词。
- **长度上限**：解析文本截断到 2048 字符，防止超长垃圾输入拖慢匹配。
- **关键词冲突**：片源按固定优先级取值 `CAM > REMUX > BLURAY > WEBRIP > WEB_DL > HDTV > DVD > WEB`；分辨率取文本中**先出现**的 `2160/1440/1080/720/576/480/360`，`4k/uhd` 作为兜底。因此 `1080p … 2160p` 这类混写以先出现者为准。
- **不校验真实性**：解析器信任文本，标题标注 `4K` 但实际 720p 会被当作 4K；这是所有基于标题的解析方案的共同边界。
- **缺失降级**：未识别到的维度退化为中性分，不会剔除候选或抛异常。分辨率未知 +15，片源未知 +2，编码未知 0，语言无信息 0（区别于不匹配 −25）。若所有候选都缺标签，排序退化为主要依赖即时性与来源范围，区分度下降。

---

## 4. 设备画像与目标档位

`SmartDeviceProfileReader` 探测项及保守兜底（任一能力读取失败均退化为保守值，不崩溃）：

- HEVC / AV1 硬件解码、4K Main10、Dolby Vision 硬解
- 显示行数（`Display.Mode`，API 23 起可用）
- 总内存：`< 3000 MB → LOW`、`< 5500 MB → LIMITED`、其余 `AMPLE`
- 是否计费网络（`ConnectivityManager`）

派生目标：

- 舒适分辨率：无 4K 硬解或低内存 → 1080p，否则 2160p
- 目标行数：`min(显示行数, 舒适分辨率)`，最低 480
- 码率甜区（按行数）：`≤800 → 1.5–5 Mbps`；`≤1300 → 4–12`；`≤1700 → 6–25`；其余 `12–40`
- 计费网络：甜区上限压到 `2.5 / 6 Mbps`，超码率惩罚加倍

---

## 5. Smart 评分权重

| 维度 | 规则 |
|---|---|
| 即时可用 | `YES +40`，`UNKNOWN +15`，`NO 0`（有非 NO 候选时剔除 NO） |
| 分辨率 | 未知 `+15`；否则 `30 × min(流分辨率, 目标行数) / 目标行数`；超舒适分辨率 `−60` |
| 码率 | 缺失 `+4`；低于甜区按比例至 `+10`；甜区内 `+10`；超出 `10 − min(40, 系数×log2(倍数))`（计费系数 20，否则 10） |
| 编码 | AV1：有硬解 `+6`，4K 无硬解 `−50`，其他无硬解 `−30`；HEVC：有硬解 `+6` 无 `−30`；H264 `+4`；OTHER `−5`；未知 `0` |
| HDR | 设备支持且匹配 `10 + 4×等级`（HDR10=1 / HDR10+=2 / DV=3，计费减半）；DV 不支持 `−10`；其他 HDR 不支持 `+4` |
| 内存 | 非 AMPLE 且 ≥2160p 且为 Remux 或码率 >40 Mbps：`−20` |
| 片源 | Remux / BluRay / WEB-DL `+6`；WEBRip `+3`；HDTV `+1`；未知 `+2`；CAM `−100` |
| 音频 | ATMOS / DDP `+3`；其他音频标签 `+1`；无 `0` |
| 语言 | 首选 `+30`；次选 `+20`；有语言信息但不匹配 `−25`；无信息 `0` |
| 中文标签 | 官方 `+10`；主线路 `+12`；高清（`HD` 且无明确分辨率）`+3` |
| 正则偏好 | 用户正则匹配到该流 `+18`（软加分，不排除任何流） |
| 连续剧 | 与上一集 release group 相同 `+25` |

码率由 `videoSize × 8 ÷ 时长 ÷ 1e6` 估算，剧集按 45 分钟、电影按 120 分钟近似。

设计原则：**事实字段（即时性、分辨率、编码、HDR）主导，标签与偏好只做小幅修正**。中文标签与正则的最大加分（18）低于一次分辨率命中的 30，不会让脏标签压过真实能力匹配。

---

## 6. 与 REGEX_MATCH 的关系

两者共用**同一个** `streamAutoPlayRegex` 字段和同一个正则输入对话框，但在两种模式下语义不同：

| 模式 | 正则的作用 | 不匹配的结果 |
|---|---|---|
| `REGEX_MATCH` | 硬过滤：只有匹配的流进入候选 | 该流被排除；全部不匹配则不自动播放 |
| `SMART_MATCH` | 软偏好：匹配的流 `+18` | 该流仍参与选择，只是不加分 |

设计取舍与理由：

- **不采用硬过滤联动**。若 Smart 模式也把正则当过滤器，用户填写的排除式（如负向前瞻 `(?!CAM)`）会与 Smart 的 CAM `−100` 逻辑重复，且一条写错的正则会让所有流被过滤、 Smart 失效。改用软加分后，正则即使写错也只影响排序，不会导致无流可选。
- **复用一个字段避免双份配置**。切换模式时正则保持不变，用户不需要维护两条规则。
- **无效正则被忽略**。无法编译或为空的正则在 Smart 模式下不产生任何加分，选择照常进行；在 REGEX_MATCH 模式下返回 `null`（不自动播放），与既有行为一致。
- **搜索文本一致**。Smart 的偏好匹配使用与 REGEX_MATCH 相同的文本集合（插件名、名称、标题、描述、URL、种子 infoHash），两者看到同一套标签词汇。

设置界面中，正则输入框在 `REGEX_MATCH` 与 `SMART_MATCH` 两种模式下都会出现；在 Smart 模式下用单独的说明文案强调「只加分、不排除」。

---

## 7. 失败换源与下一集

- **失败换源**：`nextSourceFallbackCandidate()` 在 Smart 模式下，对未尝试过的流按同一评分逻辑重排，取次优者；仍受来源范围与正则偏好约束。
- **下一集**：`PlayerRuntimeControllerStreams` 在 Smart 模式下按同一评分逻辑选流，并继承上一集的 release group 加分。
- 三条选择路径（首播、下一集、失败换源）使用同一套 `SmartAutoPlaySelector`，评分口径一致。

---

## 8. API 23 适配

- 评分、排序、标签归一化、正则匹配均为纯 JVM / Kotlin 代码，无 native 依赖。
- `Display.Mode` 访问由 `SDK_INT >= M`（23）守卫；HDR 能力读取由 `>= O`（26）守卫；`MediaCodecInfo.isSoftwareOnly` 由 `>= Q`（29）守卫；缺失能力走保守兜底。
- `ConnectivityManager.activeNetwork`、`getNetworkCapabilities`、`MediaCodecList` 均为 API 23 可用。
- 构建仍需 `assembleFullRelease`（R8 注入默认方法桥），debug 包会触发 `AbstractMethodError`。CI 已同时验证 fullDebug 与 fullRelease。

---

## 9. 验证

### 9.1 自动化测试

`SmartAutoPlaySelectorTest` 覆盖：即时缓存优先、低配设备降 4K、语言偏好、binge group、排除外链、中文标签识别（官方/主线路/高清）、中文片源归一化（蓝光原盘/杜比视界）、插件名标签、正则偏好翻转选择、无效正则忽略、模式与失败换源开关联动。CI 的测试命令含 `--tests '*SmartAutoPlaySelector*'`，确保这些测试在 Actions 上执行。

### 9.2 真机验证清单（MiTV4A / Android 6.0.1）

1. 安装 `app-full-armeabi-v7a-release.apk`，进入 Stream Selection，确认模式对话框有四项。
2. 选 `SMART_MATCH`，确认正则输入框出现且提示文案为「加分偏好」。
3. 在混合来源（缓存种子 / 未缓存种子 / 直链 / 外链）下自动播放，确认优先选中缓存或直链、不会选中外链。
4. 用「高清」「主线路」「官方」标签流与无标签流对比，确认标签流在评分接近时胜出。
5. 设置正则 `webrip`，确认 WEBRip 流能被优先选中，但 WEB-DL 等流仍留在候选中。
6. 断网/慢网下确认超时（默认 10 秒）后用已返回流决策，不会无限等待。
7. 播放中失败，确认按评分切换到次优流；下一集确认沿用 release group。

### 9.3 已知边界

- 标题解析不校验真实性，假标签会影响评分。
- 全部来源缺标签时，Smart 退化为近似按即时性/来源顺序选择。
- 计费网络与低内存档位会主动压低码率与分辨率上限，属预期保守策略。

---

## 10. 相关文档

- `NuvioTV_MiTV4A_移植报告.md`：API 23 降级总体说明
- `STREAM_FALLBACK.md`：Usenet 失败换源
- `BUILT_IN_USENET.md`：内置 Usenet 与发布排序
- `docs/USENET_SORTING.md`：发布标题解析与排序配置
