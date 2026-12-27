package com.hfuu.schedule.data.remote

import com.hfuu.schedule.data.model.StudyTaskType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ChaoxingWorkParserTest {

    private val course = ChaoxingCourseInfo("100", "200", "高等数学（上）")
    private val now = LocalDateTime.of(2026, 12, 26, 22, 59)
        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test
    fun pendingWorkRowParsesTitleDeadlineAndId() {
        val html = """
            <div class="bottomList"><ul>
              <li data="https://mooc1.chaoxing.com/mooc-ans/mooc2/work/dowork?workId=123&amp;courseId=100">
                <p class="overHidden2">第一章作业</p>
                <span class="status">未交</span>
                <span class="time notOver">2026-12-29 19:00</span>
              </li>
            </ul></div>
        """.trimIndent()
        val tasks = ChaoxingApiClient.parseWorkListHtml(html, course, now)

        assertEquals(1, tasks.size)
        val task = tasks.single()
        assertEquals(StudyTaskType.HOMEWORK.name, task.type)
        assertEquals("第一章作业", task.title)
        assertEquals("hw_100_200_123", task.id)
        assertEquals(
            LocalDateTime.of(2026, 12, 29, 19, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            task.deadlineMillis
        )
    }

    @Test
    fun workRowWithoutActionLinkIsIgnored() {
        val html = """
            <div class="bottomList"><ul>
              <li>
                <p>第一章作业</p>
                <span class="status">未交</span>
                <span class="time notOver">2026-12-29 19:00</span>
              </li>
            </ul></div>
        """.trimIndent()
        assertTrue(ChaoxingApiClient.parseWorkListHtml(html, course, now).isEmpty())
    }

    @Test
    fun workRowWithNumericTitleIsIgnored() {
        val html = """
            <div class="bottomList"><ul>
              <li data="https://mooc1.chaoxing.com/mooc-ans/mooc2/work/dowork?workId=123">
                <p>2</p>
                <span class="status">未交</span>
                <span class="time notOver">2026-12-29 19:00</span>
              </li>
            </ul></div>
        """.trimIndent()
        assertTrue(ChaoxingApiClient.parseWorkListHtml(html, course, now).isEmpty())
    }
    @Test
    fun onlyActionableWorkWithMatchingCourseAndIdSurvives() {
        fun row(path: String, status: String = "未交") = """
            <li data="$path"><p class="overHidden2">课程论文</p><span class="status">$status</span>
            <span class="time">截止 12-30 11:59 剩余3天</span></li>
        """
        val html = """<div class="bottomList"><ul>
            ${row("/work/dowork?workId=45")}
            ${row("/work/dowork?workId=46", "已提交")}
            ${row("/work/dowork?workId=47&amp;courseId=333")}
            ${row("/work/list?workId=48")}
            ${row("/work/dowork?workId=")}
            ${row("https://example.org/work/dowork?workId=49")}
        </ul></div>"""
        val task = ChaoxingApiClient.parseWorkListHtml(html, course, now).single()
        assertEquals("hw_100_200_45", task.id)
        assertEquals(LocalDateTime.of(2026, 12, 30, 11, 59).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), task.deadlineMillis)
    }

    @Test
    fun signInsDoNotInventDeadlinesOrAcceptEmptyIds() {
        val json = kotlinx.serialization.json.Json.parseToJsonElement("""
            {"data":{"activeList":[
                {"id":7,"status":1,"activeType":2,"nameFour":"剩余时间未知"},
                {"id":8,"status":1,"activeType":2,"userStatus":1,"nameFour":"剩余5分钟"},
                {"id":"","status":1,"activeType":2,"nameFour":"剩余5分钟"}
            ]}}
        """) as kotlinx.serialization.json.JsonObject
        val task = ChaoxingApiClient().parseActiveSignIns(json, course, now).single()
        assertEquals("sign_100_7", task.id)
        assertEquals(0L, task.deadlineMillis)
    }

    @Test
    fun localCompletionOnlySurvivesForTheSameTaskUnlessRedoIsRequested() {
        val old = com.hfuu.schedule.data.model.StudyTaskEntity(
            "hw_100_200_1", "HOMEWORK", "课程论文", course.name, "100", "200", now, isCompleted = true
        )
        val fresh = old.copy(isCompleted = false, deadlineMillis = now + 1000)
        fun completed(task: com.hfuu.schedule.data.model.StudyTaskEntity) =
            com.hfuu.schedule.data.repository.mergeStudyProgress(listOf(task), listOf(old)).single().isCompleted
        assertTrue(completed(fresh))
        assertTrue(!completed(fresh.copy(extraInfo = "待重做")))
        assertTrue(!completed(fresh.copy(classId = "300")))
    }

    @Test(expected = IllegalStateException::class)
    fun failedRequestsCannotClearAllTasks() {
        ChaoxingApiClient.checkSyncResult(emptyList(), incomplete = true)
    }

    @Test
    fun partialFailureOnlyRetainsCurrentTasksFromAffectedPage() {
        val work = com.hfuu.schedule.data.model.StudyTaskEntity(
            "hw_100_200_1", "HOMEWORK", "课程论文", course.name, "100", "200", now + 60000
        )
        val cache = listOf(work, work.copy(id = "past", deadlineMillis = now), work.copy(id = "other", classId = "201"))
        val failed = setOf(FailedStudyPage(StudyTaskType.HOMEWORK, "100", "200"))
        assertEquals(listOf(work), com.hfuu.schedule.data.repository.mergeStudyProgress(emptyList(), cache, failed, now))
    }

}
