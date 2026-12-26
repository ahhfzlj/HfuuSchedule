package com.hfuu.schedule.data.remote

import com.hfuu.schedule.data.model.StudyTaskType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ChaoxingExamParserTest {

    private val courseA = ChaoxingCourseInfo("100", "200", "高等数学（上）")
    private val courseB = ChaoxingCourseInfo("300", "400", "面向过程的程序设计")

    private fun millisOf(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long =
        LocalDateTime.of(y, mo, d, h, mi).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun nowOf(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long = millisOf(y, mo, d, h, mi)

    private val schoolTableHtml = """
        <html><body>
        <table class="dataTable">
          <thead><tr>
            <th>序号</th><th>名称</th><th>剩余时间</th><th>时长</th>
            <th>考试状态</th><th>作答状态</th><th>分数</th><th>方式</th><th>操作</th>
          </tr></thead>
          <tbody>
            <tr class="dataTr">
              <td>2</td>
              <td>高等数学（上）期末考试</td>
              <td>2026-12-29 19:00~2026-12-29 21:00</td>
              <td>120分钟</td>
              <td>未开始</td>
              <td>未交</td>
              <td></td>
              <td>闭卷</td>
              <td><a onclick="go('/exam-ans/exam/test/reVersionTestStartNew?enc=abc&amp;refer=%2Fexam-ans%2Fexam%2Ftest%2FreVersionTestStartNew%3FcourseId%3D100%26classId%3D200%26examId%3D999')">进入考试</a></td>
            </tr>
            <tr class="dataTr">
              <td>3</td>
              <td>面向过程的程序设计期末考试</td>
              <td>2026-12-29 19:00~2026-12-29 21:00</td>
              <td>120分钟</td>
              <td>已结束</td>
              <td>已交</td>
              <td>95</td>
              <td>闭卷</td>
              <td></td>
            </tr>
            <tr class="dataTr">
              <td>4</td>
              <td>往年已过期考试</td>
              <td>2025-12-29 19:00~2025-12-29 21:00</td>
              <td>120分钟</td>
              <td>未开始</td>
              <td>未交</td>
              <td></td>
              <td>闭卷</td>
              <td></td>
            </tr>
          </tbody>
        </table>
        </body></html>
    """.trimIndent()

    @Test
    fun schoolExamTableUsesNameColumnNotSequenceNumber() {
        val now = nowOf(2026, 12, 26, 22, 59)
        val rows = ChaoxingApiClient.parseSchoolExamTableHtml(schoolTableHtml, "https://fallback", now)

        assertEquals(1, rows.size)
        val row = rows.single()
        assertEquals("高等数学（上）期末考试", row.title)
        assertEquals("100", row.courseId)
        assertEquals("200", row.classId)
        assertEquals("999", row.examId)
        assertEquals("未开始", row.stateLabel)
        assertEquals(millisOf(2026, 12, 29, 19, 0), row.deadlineMillis)
        assertTrue(row.actionUrl.startsWith("https://mooc1.chaoxing.com/exam-ans/exam/test/reVersionTestStartNew"))
    }

    @Test
    fun schoolExamRowIsAttributedOnlyToMatchingCourse() {
        val now = nowOf(2026, 12, 26, 22, 59)
        val rows = ChaoxingApiClient.parseSchoolExamTableHtml(schoolTableHtml, "https://fallback", now)
        val tasks = rows.mapNotNull { it.toStudyTask(listOf(courseA, courseB)) }

        assertEquals(1, tasks.size)
        val task = tasks.single()
        assertEquals(StudyTaskType.EXAM.name, task.type)
        assertEquals("高等数学（上）", task.courseName)
        assertEquals("100", task.courseId)
        assertEquals("200", task.classId)
        assertEquals("exam_100_200_999", task.id)
    }

    @Test
    fun schoolExamWithoutCourseIdIsDroppedInsteadOfGuessed() {
        val html = """
            <table class="dataTable"><thead><tr>
              <th>序号</th><th>名称</th><th>剩余时间</th><th>时长</th>
              <th>考试状态</th><th>作答状态</th><th>分数</th><th>方式</th><th>操作</th>
            </tr></thead><tbody>
            <tr class="dataTr">
              <td>2</td><td>无归属考试</td><td>2026-12-29 19:00</td><td>120分钟</td>
              <td>未开始</td><td>未交</td><td></td><td>闭卷</td><td></td>
            </tr>
            </tbody></table>
        """.trimIndent()
        val now = nowOf(2026, 12, 26, 22, 59)
        val rows = ChaoxingApiClient.parseSchoolExamTableHtml(html, "https://fallback", now)

        assertEquals(1, rows.size)
        assertTrue(rows.mapNotNull { it.toStudyTask(listOf(courseA, courseB)) }.isEmpty())
    }

    @Test
    fun courseExamParserRejectsSchoolTableRows() {
        val now = nowOf(2026, 12, 26, 22, 59)
        val tasks = ChaoxingApiClient.parseExamListHtml(schoolTableHtml, courseA, now)
        assertTrue(tasks.isEmpty())
    }

    @Test
    fun courseExamParserReadsTitleStatusAndStartTime() {
        val html = """
            <div class="bottomList"><ul>
              <li data="https://mooc1.chaoxing.com/exam-ans/exam/test/reVersionTestStartNew?courseId=100&amp;classId=200&amp;examId=999">
                <p class="overHidden2">期末考试</p>
                <span class="status">未开始</span>
                <span class="time notOver">2026-12-29 19:00~2026-12-29 21:00</span>
              </li>
            </ul></div>
        """.trimIndent()
        val now = nowOf(2026, 12, 26, 22, 59)
        val tasks = ChaoxingApiClient.parseExamListHtml(html, courseA, now)

        assertEquals(1, tasks.size)
        val task = tasks.single()
        assertEquals("期末考试", task.title)
        assertEquals("未开始", task.extraInfo)
        assertEquals(millisOf(2026, 12, 29, 19, 0), task.deadlineMillis)
        assertEquals("exam_100_200_999", task.id)
    }

    @Test
    fun courseExamParserRejectsNumericTitle() {
        val html = """
            <div class="bottomList"><ul>
              <li data="https://mooc1.chaoxing.com/exam-ans/exam/test/reVersionTestStartNew?examId=1">
                <p>2</p>
                <span class="status">未开始</span>
                <span class="time">2026-12-29 19:00</span>
              </li>
            </ul></div>
        """.trimIndent()
        val now = nowOf(2026, 12, 26, 22, 59)
        assertTrue(ChaoxingApiClient.parseExamListHtml(html, courseA, now).isEmpty())
    }

    @Test
    fun shortDateWithoutYearPicksNearestYearAcrossNewYear() {
        val now = nowOf(2026, 12, 26, 22, 59)

        val sameYear = ChaoxingApiClient.extractAllDateTimesMillis("12-29 19:00", now)
        assertEquals(listOf(millisOf(2026, 12, 29, 19, 0)), sameYear)

        val nextYear = ChaoxingApiClient.extractAllDateTimesMillis("01-05 09:00", now)
        assertEquals(listOf(millisOf(2027, 1, 5, 9, 0)), nextYear)
    }

    @Test
    fun loginPageProducesNoTasks() {
        val html = """<html><head><title>用户登录</title></head><body><form><input type="password" name="pwd"></form></body></html>"""
        val now = nowOf(2026, 12, 26, 22, 59)
        assertTrue(ChaoxingApiClient.parseExamListHtml(html, courseA, now).isEmpty())
        assertTrue(ChaoxingApiClient.parseSchoolExamTableHtml(html, "https://fallback", now).isEmpty())
    }
}

