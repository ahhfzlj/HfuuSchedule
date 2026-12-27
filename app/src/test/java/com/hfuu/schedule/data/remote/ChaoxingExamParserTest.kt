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
        val rows = ChaoxingApiClient.parseSchoolExamTableHtml(schoolTableHtml, now)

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
        val rows = ChaoxingApiClient.parseSchoolExamTableHtml(schoolTableHtml, now)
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
        val rows = ChaoxingApiClient.parseSchoolExamTableHtml(html, now)

        assertTrue(rows.isEmpty())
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
        assertTrue(ChaoxingApiClient.parseSchoolExamTableHtml(html, now).isEmpty())
    }
    private val december = nowOf(2026, 12, 26, 11, 6)

    @Test
    fun entryCourseCannotClaimUnrelatedSemesterExamsEvenInOldCache() {
        val anchor = ChaoxingCourseInfo("100", "200", "数据结构与算法")
        for (subject in listOf("毛泽东思想和中国特色社会主义理论体系概论", "习近平新时代中国特色社会主义思想概论")) {
            val title = "2026-2027学年第一学期《$subject》考试"
            val html = schoolTableHtml.replace("高等数学（上）期末考试", title)
                .replace("2026-12-29 19:00~2026-12-29 21:00", "01-08 12:30")
            val exam = ChaoxingApiClient.parseSchoolExamTableHtml(html, december).single()
            assertEquals(millisOf(2027, 1, 8, 12, 30), exam.deadlineMillis)
            assertTrue(exam.toStudyTask(listOf(anchor)) == null)
            assertTrue(!examTitleMatchesCourse(title, anchor.name))
            assertEquals(subject, exam.toStudyTask(listOf(anchor.copy(name = subject)))?.courseName)
        }
    }

    @Test
    fun schoolExamRequiresConsistentCourseClassAndAction() {
        val row = ChaoxingApiClient.parseSchoolExamTableHtml(schoolTableHtml, december).single()
        assertTrue(row.toStudyTask(listOf(courseA.copy(classId = "201"))) == null)
        for ((before, after) in listOf(
            "enc=abc" to "courseId=300&amp;classId=400",
            "classId%3D200" to "classId%3D",
            "examId%3D999" to "examId%3D",
            "reVersionTestStartNew%3F" to "examcode%2Fexamlist%3F",
            "<th>名称</th>" to "<th></th>",
            "<td></td>" to "<td>0</td>"
        )) {
            assertTrue(after, ChaoxingApiClient.parseSchoolExamTableHtml(
                schoolTableHtml.replace(before, after), december
            ).isEmpty())
        }
        val emptyHeader = schoolTableHtml.replace("<th>序号</th>", "<th></th>")
        assertEquals(row, ChaoxingApiClient.parseSchoolExamTableHtml(emptyHeader, december).single())
    }

    @Test
    fun courseRowsRejectWrongContextAndKeepDistinctIdsAndMixedYearWindow() {
        fun row(params: String, status: String = "未开始", title: String = "期末考试") = """
            <li data="/exam-ans/exam/test/reVersionTestStartNew?$params">
            <p class="overHidden2">$title</p><span class="status">$status</span>
            <span class="time">2026-12-26 10:00 ~ 12-26 12:00</span></li>
        """
        val html = """<div class="bottomList"><ul>
            ${row("courseid=100&amp;clazzid=200&amp;examId=8")}
            ${row("courseid=100&amp;clazzid=200&amp;examId=9")}
            ${row("courseid=100&amp;clazzid=201&amp;examId=10")}
            ${row("courseid=300&amp;examId=11")}
            ${row("courseid=100")}
            ${row("examId=12", "已交卷")}
            ${row("examId=13", title = "第一学期《数据结构》考试")}
            </ul></div>"""
        val tasks = ChaoxingApiClient.parseExamListHtml(html, courseA, december)
        assertEquals(listOf("exam_100_200_8", "exam_100_200_9"), tasks.map { it.id })
        assertTrue(tasks.all { it.extraInfo == "进行中" && it.deadlineMillis == millisOf(2026, 12, 26, 12, 0) })
    }

    @Test(expected = ChaoxingAuthException::class)
    fun loginBodyOnSuccessfulResponseAbortsSync() {
        ChaoxingApiClient.checkLoginHtml("""<html><form action="/login"><input type="password"></form></html>""")
    }

}

