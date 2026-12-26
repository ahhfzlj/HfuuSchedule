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
}
