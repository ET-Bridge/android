package me.nimd.etbridge.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Shapes captured from ETLab in Dec 2026 (personal fields removed). */
class EtlabParsingTest {
    private fun json(s: String) = EtlabJson.parseToJsonElement(s)

    @Test fun internalResults() {
        val rows = EtlabParsing.internalResults(json("""
            [{"subject":"GXEST104 - Introduction to Electrical & Electronics Engineering","code":"GXEST104",
              "subject_name":"Introduction to Electrical & Electronics Engineering","subject_type":"Theory",
              "mark":"25","grade":"","final_mark":25,"max_mark":"40"}]
        """))
        val r = rows.single()
        assertEquals("GXEST104", r.code)
        assertEquals(25.0, r.mark); assertEquals(40.0, r.maxMark)
        assertNull(r.grade)
        assertEquals(62.5, r.percent)
    }

    @Test fun ktuResultsTreatDashesAsUnknown() {
        val k = EtlabParsing.ktuResults(json("""
            {"sem_position":1,"semester":"Ist Semester","semesters":[{"position":1,"name":"Ist Semester"}],"reg_no":"",
             "exams":[],"subjects":[{"subject_id":1885,"code":"GAMAT101","name":"Mathematics for Information Science - 1",
             "attendance":"31/43","attendance_percent":"72%","earned_credits":"0","credits":"3","grade":"-","attempts":{},"status":"-"}],
             "earned_credits":"-","total_credits":"20","cgpa":""}
        """))
        assertEquals(1, k.semPosition); assertEquals(listOf(KtuSemester(1, "Ist Semester")), k.semesters)
        assertNull(k.sgpa); assertNull(k.cgpa); assertNull(k.earnedCredits); assertEquals(20.0, k.totalCredits)
        val s = k.subjects.single()
        assertNull(s.grade); assertNull(s.status); assertEquals(3.0, s.credits); assertEquals(0.0, s.earnedCredits)
        assertEquals(KtuAttendance(31, 43, 72.0), s.attendance)
    }

    @Test fun dutyLeaveOverview() {
        val d = EtlabParsing.dutyLeaveOverview(json("""
            {"current_semester_id":59,"summary":{"semester":"All Semesters","total_requests":1,"pending_requests":0,
              "approved_requests":1,"rejected_requests":0,"attendance_added":0,"requested_days":1,"requested_hours":2},
             "semesters":[{"summary":{},"requests":[{"id":47702,"semester_id":59,"semester":"Ist Semester",
               "start_date":"2026-11-02T00:00:00+05:30","end_date":"2026-11-02T00:00:00+05:30","reason":"Fest",
               "status":"Approved","type":"Direct Duty Leave","mode":"hour-wise","applied_date":"2026-12-01 11:35:49",
               "requested_days":["2026-11-02T00:00:00+05:30"],
               "requested_hours":[{"date":"2026-11-02T00:00:00+05:30","hour":3},{"date":"2026-11-02T00:00:00+05:30","hour":4}],
               "can_edit":false,"can_delete":false}]}],
             "credited_hours":[{"semester_id":59,"subject_id":1890,"subject":"Workshop","code":"GXESL106","display_code":"GXESL106",
               "duty_leave_hours":4,"on_duty_hours":0}],
             "periods":7}
        """))!!
        val r = d.requests.single()
        assertEquals("2026-11-02", r.startDate); assertEquals("2026-11-02", r.endDate)
        assertEquals(listOf(RequestedHour("2026-11-02", 3), RequestedHour("2026-11-02", 4)), r.requestedHours)
        assertEquals(2.0, r.hours); assertTrue(r.isApproved)
        assertEquals(1, d.summary!!.approvedRequests); assertEquals(2, d.summary.requestedHours)
        assertEquals(4.0, d.credited.single().total)
    }

    @Test fun dayWiseDutyLeaveUsesPeriods() {
        val d = EtlabParsing.dutyLeaveOverview(json("""
            {"semesters":[{"requests":[{"id":1,"start_date":"2026-11-02","end_date":"2026-11-03","status":"Pending",
              "mode":"daily","requested_days":["2026-11-02","2026-11-03"],"requested_hours":[]}]}],"periods":6}
        """))!!
        assertEquals(12.0, d.requests.single().hours)
    }

    @Test fun semesterList() {
        assertEquals(listOf(SemesterOption(59, "Ist Semester")), EtlabParsing.semesterList(json("""[{"id":59,"name":"Ist Semester"}]""")))
    }
}
