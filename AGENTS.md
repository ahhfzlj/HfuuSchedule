# AGENTS.md

## 项目速览

- Android Kotlin 应用（合大课表 / HfuuSchedule），包名 `com.hfuu.schedule`，minSdk 26 / targetSdk 35。
- 技术栈：Jetpack Compose + Material 3、Room、DataStore、OkHttp、Jsoup、kotlinx.serialization、Coroutines/Flow。
- 关键目录：
  - `app/src/main/java/com/hfuu/schedule/data/remote/`：教务/学习通网络与 HTML 解析（`ChaoxingApiClient.kt`、`JwxtCourseParser.kt`）
  - `app/src/main/java/com/hfuu/schedule/data/model/`：实体与纯业务规则（`StudyModels.kt`、`AgendaEvent.kt`、`TimeSlot.kt`、`Personal.kt`）
  - `app/src/main/java/com/hfuu/schedule/data/repository/`：Room/DataStore 编排
  - `app/src/main/java/com/hfuu/schedule/reminder/`：闹钟与通知
  - `app/src/test/java/`：JVM 单元测试（JUnit4）
- 界面文案统一使用中文；不要引入新依赖，除非确有必要。

## 构建与验证

使用仓库自带工具链（Windows PowerShell）：

```powershell
.\.toolchain\gradle-8.9\bin\gradle.bat :app:testPreviewUnitTest --offline --console=plain
.\.toolchain\gradle-8.9\bin\gradle.bat :app:lintVitalPreview --offline --console=plain
```

- 修改解析器、模型或时间逻辑后，必须至少跑通 `:app:testPreviewUnitTest` 与 `:app:lintVitalPreview`。
- 新增/修复解析逻辑必须补 JVM 单元测试；测试应使用贴近真实页面的 HTML 片段（含正常行、已完成行、异常行）。

## 防错规则（ShiftLeft）

### 外部 HTML / JSON 解析

1. **一种页面结构一个解析函数**：不同接口、不同页面布局使用独立解析函数和独立测试；不要用同一个解析器“兼容”多种 DOM，也不要让宽泛 fallback 跨页面兜底。
2. **禁止猜测列/字段**：不要用 `td:first-child` 这类位置兜底猜标题，不要把 `tr.dataTr` 当作通用列表行。字段必须来自明确的表头映射或专属选择器。
3. **全校数据必须显式归属**：跨课程接口（如 `exam-ans/exam/test/examcode/examlist` 全校考试表）只能请求一次；每行必须解析出 `courseId/classId` 并匹配到已同步课程，匹配不到就丢弃，禁止按当前循环课程贴 `courseName/courseId`。
4. **占位/无效值拦截**：解析出的标题、ID 必须校验；纯数字标题、空链接、空 ID 直接跳过。不要用列表页 URL 充当任务 `actionUrl`。
5. **登录页不是空数据**：请求被重定向到 `passport*/login` 或返回登录页时，必须作为认证失败处理（`ChaoxingAuthException`），禁止当作“0 条任务”成功返回并覆盖本地数据。
6. **时间解析规则**：无年份日期按距离 `now` 最近的年份补全（处理 12 月→次年 1 月）；未知时间用 `0L` 或显式文案表示，禁止伪造 `now + 24h` 之类的截止时间。
7. **解析器签名保持窄**：只接收该页面真正需要的参数；如果某个参数不再使用就删除，避免误导后续维护者。

### 学习通归属与缓存回归

- 全校请求不得携带入口课程号。行内操作链接与考试详情 refer 冲突时拒绝该行，返回列表的 refer 不能证明归属。课程、班级必须成对精确匹配，禁止使用标题哈希或 URL 子串代替任务编号。
- 以“不同科目的学期考试被挂到同一门课”为反例，同时覆盖正确归属、错误班级、跨年区间、旧缓存。标题只能否决明显冲突，不能用来改派课程。
- 登录失效、凭据为空、部分请求失败与正常空列表分开测试。刷新时校验会话仍有效，保留同一任务的本地完成标记，待重做例外。

### 模型与校验

- 时间范围、周次、备份内容等约束放在模型层（如 `TimeSlot.isValidRange`、`Archive.checked()`），UI、导入、恢复共用同一校验，不在界面里重复手写正则。
- 偏好/备份 JSON 解码必须容错（`runCatching` + 默认值），避免单条脏数据导致启动崩溃。
- 重复日程的下一次发生时间必须从原始开始日期按步长计算（避免月末日期漂移）；提醒触发必须携带本次 occurrence 的明确开始时间，触发后为重复日程预约下一次。
- 修改提醒/闹钟相关逻辑时，至少为纯函数（`nextOccurrenceStartMillis`、`reminderTriggerFor` 等）补 JVM 测试，并检查接收器重排逻辑。

### 测试与回归

- 新 bug 修复 = 修复 + 回归测试 + 规则沉淀；回归测试应能复现原 bug（例如“全校考试表不能解析出标题为序号 2 的考试”“12 月不能把次年 1 月考试判为过期”）。
- 测试不要依赖真实网络或登录 Cookie；把真实页面片段固化成 HTML 字符串。
- 不要用 `@Ignore` 或放宽断言来让测试变绿。
