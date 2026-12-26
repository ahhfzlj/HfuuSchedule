# 合大课表 · HfuuSchedule

为合肥大学学生设计的 Android 课表。导入教务课程后，可以查下一堂课、单独调整某一周、管理日程和学习通任务。

**[下载 2.0.1 Fluid 安装包](https://github.com/ahhfzlj/HfuuSchedule/releases/download/v2.0.1/HfuuSchedule-2.0.1-Fluid.apk)** · [本版变更及校验信息](CHANGELOG.md) · [历史版本](https://github.com/ahhfzlj/HfuuSchedule/releases)

支持 Android 8.0 及以上。发布附件为关闭调试开关的个人体验包，使用本地 Android Debug 证书签名。自行编译的版本可能签名不同，卸载旧版前请先备份。

## 第一次使用

1. 在「我的」设置学期起始日、总周数和上课时间。首次打开可能显示演示数据。
2. 在课表顶栏点教务导入，登录并打开课表页，解析当前页。**重新全量导入会替换课程，也会覆盖手动调课。**
3. 按需在「我的」开启上课提醒、添加桌面组件，或选择启动时直接进入日程。学习通可单独连接。

## 功能与入口

| 入口 | 可以做什么 |
| --- | --- |
| 课表 → 周次 | 横滑切周，查看每周日期和课程数，按课程、教师、教室组合查找，回到本周 |
| 课表 → 日期 | 查看全天安排、冲突课程及连续空节，复制当天课表。空节只扣除课程 |
| 课表 → 课程 | 查看教师、教室和时间，复制信息，编辑周次、仅调指定周或删除。冲突课程并排显示 |
| 课表 → 备忘 | 开启后点课程或空白时段添加备忘，支持单周、每周重复及完成标记。调课后时段备忘保留在原位置 |
| 日程 | 横拖选日、跨月跳转，查看课程和日程标记，按分类添加，设置全天、重复、倒计时及提前提醒 |
| 学习 | 查看学习通作业、考试和签到，搜索任务或课程，按类型、完成状态、未来 12 小时截止筛选，按紧急度或课程排序 |
| 我的 → 学期统计 | 查看整学期上课时长、第一节有课的天数、全天无课天数及各星期空节比例，重叠节次只计一次 |
| 我的 → 外观 | 在拾光极简与众生行迹两套风格下选择浅色、深色或跟随系统。课表可切换五天与七天 |
| 我的 → 桌面小组件 | 查看当前或下一堂课、教室和冲突。若桌面不支持应用内添加，可长按桌面手动添加。右上角可刷新 |

## 提醒与数据

- 课表显示当前节次、时间线和下一堂课。上课提醒默认关闭，可设置提前量，并按教学楼关键词额外提前。开启前请核实课程来源，演示课也会触发提醒。
- 请允许通知。系统省电策略和精确闹钟权限可能影响提醒及时性，桌面组件也可能延迟更新。
- 「导出日历」生成整学期 ICS 快照，包含周末、单双周、教师和教室。后续调课不会自动同步，重复导入可能产生重复事件。
- 「备份恢复」生成**明文 JSON**，包含姓名、学号、课程、作息、任务、日程、备忘与偏好。请保存在私人位置，切勿上传到公开仓库或 Issue。密码、登录凭证、任务跳转链接不导出。
- 恢复前会检查文件并预览条数，确认后替换本机数据与设置，保留设备上的登录状态。换机后需重新登录相关服务并授权通知。
- 课表和日程保存在本机。教务导入和学习通同步会连接对应服务，登录凭证通过 Android 加密存储保护。

## 构建与验证

项目采用 Kotlin、Jetpack Compose、Material 3、Navigation Compose、Room、DataStore、Coroutines / Flow、OkHttp、Jsoup 和 kotlinx.serialization。可使用 Android Studio 打开根目录，或配置 Android SDK 35、JDK 17 及以上与 Gradle 8.9 后执行以下命令。

```sh
gradle :app:testPreviewUnitTest :app:lintVitalPreview :app:assemblePreview
```

安装包位于 `app/build/outputs/apk/preview/app-preview.apk`。测试覆盖导航、开关、配色、周次、课时、截止边界、备份与日历格式。真机可使用 [Measure-UiFrames.ps1](tools/Measure-UiFrames.ps1) 通过 ADB 采集帧时间。

## 设计参考

[众生行迹](https://github.com/Funkierry/the-masses-travels) · [Lucian UX/UI #039](https://lucianlabs.dev/uxui-prompt/#039) · [Apple 动效设计](https://developer.apple.com/videos/play/wwdc2023/10158/) · [Compose 手势示例](https://developer.android.com/develop/ui/compose/animation/advanced)
