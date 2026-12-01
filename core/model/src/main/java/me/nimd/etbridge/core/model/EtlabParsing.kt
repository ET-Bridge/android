package me.nimd.etbridge.core.model

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Normalizers for ETLab payloads whose raw shape is too loose to decode directly
 * (mirrors the normalizers in webapp/src/api/client.ts; keep the two in sync).
 */
object EtlabParsing {

    private fun JsonElement?.text(): String? =
        (this as? JsonPrimitive)?.takeIf { this !is JsonNull }?.content?.trim()?.takeIf { it.isNotEmpty() && it != "null" }

    /** "", "-" and null mean "not published". */
    private fun JsonElement?.numOrNull(): Double? {
        val t = text()?.removeSuffix("%")?.trim() ?: return null
        if (t == "-") return null
        return parseLenientDouble(t, Double.NaN).takeIf { !it.isNaN() }
    }

    private fun JsonElement?.strOrNull(): String? = text()?.takeIf { it != "-" }

    private fun JsonObject.arr(key: String): List<JsonElement> = (this[key] as? JsonArray).orEmpty()

    /** ETLab sends "2026-11-02T00:00:00+05:30"; keep the local calendar date. */
    private fun ymd(v: JsonElement?): String = v.text()?.take(10).orEmpty()

    fun semesterList(raw: JsonElement): List<SemesterOption> =
        (raw as? JsonArray).orEmpty().mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val id = o["id"].numOrNull()?.toInt() ?: return@mapNotNull null
            SemesterOption(id = id, name = o["name"].text() ?: "Semester $id")
        }

    fun internalResults(raw: JsonElement): List<InternalResult> =
        (raw as? JsonArray).orEmpty().mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val subject = o["subject"].text().orEmpty()
            val code = o["code"].text() ?: subject.substringBefore(" - ").trim()
            InternalResult(
                code = code,
                name = o["subject_name"].text() ?: subject.substringAfter(" - ", code).trim(),
                type = o["subject_type"].strOrNull(),
                mark = o["final_mark"].numOrNull() ?: o["mark"].numOrNull() ?: o["obtained_mark"].numOrNull(),
                maxMark = o["max_mark"].numOrNull() ?: 0.0,
                grade = o["grade"].strOrNull(),
            )
        }

    private val fraction = Regex("""(\d+(?:\.\d+)?)\s*/\s*(\d+(?:\.\d+)?)""")

    fun ktuResults(raw: JsonElement): KtuResults {
        val o = raw as? JsonObject ?: JsonObject(emptyMap())
        val subjects = o.arr("subjects").mapNotNull { el ->
            val s = el as? JsonObject ?: return@mapNotNull null
            val frac = s["attendance"].text()?.let { fraction.find(it) }
            val attendance = frac?.let {
                val present = it.groupValues[1].toDouble()
                val total = it.groupValues[2].toDouble()
                KtuAttendance(
                    present = present.toInt(),
                    total = total.toInt(),
                    percent = s["attendance_percent"].numOrNull() ?: if (total > 0) present / total * 100 else 0.0,
                )
            }
            KtuSubjectResult(
                code = s["code"].text().orEmpty(),
                name = (s["name"].text() ?: s["subject_name"].text()).orEmpty(),
                credits = (s["credits"] ?: s["credit"]).numOrNull(),
                earnedCredits = s["earned_credits"].numOrNull(),
                grade = s["grade"].strOrNull(),
                status = s["status"].strOrNull(),
                attendance = attendance,
            )
        }
        val semesters = o.arr("semesters").mapNotNull { el ->
            val s = el as? JsonObject ?: return@mapNotNull null
            val pos = s["position"].numOrNull()?.toInt() ?: return@mapNotNull null
            KtuSemester(pos, s["name"].text() ?: "Semester $pos")
        }
        val position = o["sem_position"].numOrNull()?.toInt() ?: semesters.lastOrNull()?.position ?: 1
        val semester = o["semester"].text() ?: "Semester $position"
        return KtuResults(
            semPosition = position,
            semester = semester,
            semesters = semesters.ifEmpty { listOf(KtuSemester(position, semester)) },
            regNo = o["reg_no"].strOrNull(),
            // Zero means "not published" for these until KTU publishes grades.
            sgpa = (o["sgpa"] ?: o["gpa"]).numOrNull()?.takeIf { it > 0 },
            cgpa = o["cgpa"].numOrNull()?.takeIf { it > 0 },
            earnedCredits = o["earned_credits"].numOrNull(),
            totalCredits = o["total_credits"].numOrNull(),
            subjects = subjects,
        )
    }

    fun dutyLeave(o: JsonObject, periods: Int = 0): DutyLeave {
        val hours = o.arr("requested_hours").mapNotNull { el ->
            val h = el as? JsonObject ?: return@mapNotNull null
            val date = ymd(h["date"])
            val hour = h["hour"].numOrNull()?.toInt() ?: return@mapNotNull null
            if (date.isEmpty()) null else RequestedHour(date, hour)
        }
        val days = o.arr("requested_days").map(::ymd).filter { it.isNotEmpty() }
        val start = ymd(o["start_date"] ?: o["from_date"]).ifEmpty { days.firstOrNull().orEmpty() }
        val end = ymd(o["end_date"] ?: o["to_date"]).ifEmpty { days.lastOrNull() ?: start }
        return DutyLeave(
            id = o["id"].text() ?: "$start-${o["reason"].text().orEmpty()}",
            reason = o["reason"].strOrNull(),
            startDate = start,
            endDate = end,
            status = o["status"].strOrNull(),
            type = o["type"].strOrNull(),
            mode = o["mode"].strOrNull(),
            semester = o["semester"].strOrNull(),
            appliedDate = o["applied_date"].strOrNull(),
            requestedDays = days,
            requestedHours = hours,
            hours = when {
                hours.isNotEmpty() -> hours.size.toDouble()
                days.isNotEmpty() && periods > 0 -> (days.size * periods).toDouble()
                else -> o["hours"].numOrNull() ?: 0.0
            },
        )
    }

    fun dutyLeaves(raw: JsonElement): DutyLeavesData =
        DutyLeavesData(requests = (raw as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::dutyLeave) })

    /** Returns null when the payload isn't an overview object (caller falls back to /dutyleaves). */
    fun dutyLeaveOverview(raw: JsonElement): DutyLeavesData? {
        val o = raw as? JsonObject ?: return null
        val periods = o["periods"].numOrNull()?.toInt() ?: 0
        val requests = o.arr("semesters")
            .flatMap { (it as? JsonObject)?.arr("requests").orEmpty() }
            .mapNotNull { (it as? JsonObject)?.let { r -> dutyLeave(r, periods) } }
            .distinctBy { it.id }
            .sortedByDescending { it.startDate }
        val summary = (o["summary"] as? JsonObject)?.let { s ->
            fun n(k: String) = s[k].numOrNull()?.toInt() ?: 0
            DutyLeaveSummary(
                totalRequests = n("total_requests"),
                pendingRequests = n("pending_requests"),
                approvedRequests = n("approved_requests"),
                rejectedRequests = n("rejected_requests"),
                requestedDays = n("requested_days"),
                requestedHours = n("requested_hours"),
                attendanceAdded = n("attendance_added"),
            )
        }
        val credited = o.arr("credited_hours").mapNotNull { el ->
            val c = el as? JsonObject ?: return@mapNotNull null
            DutyLeaveCredit(
                code = c["code"].text().orEmpty(),
                displayCode = c["display_code"].strOrNull(),
                subject = c["subject"].text().orEmpty(),
                dutyLeaveHours = c["duty_leave_hours"].numOrNull() ?: 0.0,
                onDutyHours = c["on_duty_hours"].numOrNull() ?: 0.0,
            )
        }
        return DutyLeavesData(requests, summary, credited)
    }
}
