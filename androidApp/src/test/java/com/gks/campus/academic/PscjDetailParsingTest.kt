package com.gks.campus.academic

import com.gks.campus.core.GradeItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PscjDetailParsingTest {
    @Test
    fun parsesFirstElementAndMapsBreakdown() {
        val html = """
            <html><body>
            <script>
              let arr = [{"cjxm1":"82","cjxm1bl":"50%","cjxm2":"91","cjxm2bl":"40%","cjxm3":"88","cjxm3bl":"10%","note":"a];b"},{"cjxm1":"0"}];
            </script>
            </body></html>
        """.trimIndent()

        val detail = JwcParsers.parsePscjDetail(html)!!

        assertEquals("82", detail.finalExamScore)
        assertEquals("50%", detail.finalExamRatio)
        assertEquals("91", detail.regularScore)
        assertEquals("40%", detail.regularRatio)
        assertEquals("88", detail.practiceScore)
        assertEquals("10%", detail.practiceRatio)
    }

    @Test
    fun mergeKeepsExistingValuesWhenDetailIsBlankAndKeepsZero() {
        val item = GradeItem(
            courseName = "课程甲",
            finalExamScore = "70",
            finalExamRatio = "60%",
            regularScore = "75",
            regularRatio = "30%",
        )
        val detail = PscjDetail(
            finalExamScore = "80",
            finalExamRatio = "",
            regularScore = "",
            regularRatio = "",
            practiceScore = "0",
            practiceRatio = "20%",
        )

        val merged = JwcParsers.mergePscjDetail(item, detail)

        assertEquals("80", merged.finalExamScore)
        assertEquals("60%", merged.finalExamRatio)
        assertEquals("75", merged.regularScore)
        assertEquals("30%", merged.regularRatio)
        assertEquals("0", merged.practiceScore)
        assertEquals("20%", merged.practiceRatio)
        assertEquals("课程甲", merged.courseName)
    }

    @Test
    fun rejectsMissingEmptyOrMalformedArray() {
        assertNull(JwcParsers.parsePscjDetail("<html><script>let other = [{}];</script></html>"))
        assertNull(JwcParsers.parsePscjDetail("<html><script>let arr = [];</script></html>"))
        assertNull(JwcParsers.parsePscjDetail("<html><script>let arr = [{\"cjxm1\":}];</script></html>"))
        assertNull(JwcParsers.parsePscjDetail("<html><script>let arr = [1, 2];</script></html>"))
        assertNull(JwcParsers.parsePscjDetail(""))
    }

    @Test
    fun gradeListKeepsPscjQueryFields() {
        val form = """
            <html><body><form>
            <select id="kksj"><option value="2026-2027-1" selected>2026-2027-1</option></select>
            <input name="cjcx_list">
            </form></body></html>
        """.trimIndent()
        val payload = """
            {"code":0,"count":1,"pjcj":"80","pjxfjd":"3.0","sxzxf":"2","tjsj":"2026-12-31",
             "data":[{"kc_mc":"课程甲","kch":"C001","xnxqid":"2026-2027-1","xf":"2","zcjstr":"85","zcj":85,
             "jd":"3.5","ksfs":"考试","kcsx":"必修","kcxzmc":"专业","zxs":"32",
             "xs0101id":"S001","jx0404id":"J001","cj0708id":"CJ001"}]}
        """.trimIndent()

        val snapshot = JwcParsers.parseGrades(form, listOf(payload), 123L)
        val item = snapshot.items.single()

        assertEquals("S001", item.xs0101id)
        assertEquals("J001", item.jx0404id)
        assertEquals("CJ001", item.cj0708id)
        assertEquals("85", item.zcjRaw)
        assertEquals("85", item.score)
        assertNull(item.regularScore)
        assertEquals(123L, snapshot.fetchedAt)
    }
}
