package me.nimd.etbridge.core.data.demo

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import me.nimd.etbridge.core.data.network.EtlabApi
import me.nimd.etbridge.core.domain.AttendanceMerge
import me.nimd.etbridge.core.model.AcademicAnalysis
import me.nimd.etbridge.core.model.ActivityPointsData
import me.nimd.etbridge.core.model.Course
import me.nimd.etbridge.core.model.CourseDetails
import me.nimd.etbridge.core.model.DayTimetable
import me.nimd.etbridge.core.model.DutyLeavesData
import me.nimd.etbridge.core.model.InternalResult
import me.nimd.etbridge.core.model.KtuResults
import me.nimd.etbridge.core.model.SemesterOption
import me.nimd.etbridge.core.model.EtlabJson
import me.nimd.etbridge.core.model.EvaluationsData
import me.nimd.etbridge.core.model.FeesData
import me.nimd.etbridge.core.model.Institute
import me.nimd.etbridge.core.model.StudentProfile
import me.nimd.etbridge.core.model.StudyMaterial
import me.nimd.etbridge.core.model.SubjectAttendance
import me.nimd.etbridge.core.model.SurveyItem
import me.nimd.etbridge.core.model.Teacher
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Everything the repository needs from ETLab. Implemented by the live API and by demo mode. */
interface EtlabDataSource {
    suspend fun profile(): StudentProfile
    suspend fun attendance(): List<SubjectAttendance>
    suspend fun monthTimetable(month: YearMonth): List<DayTimetable>
    suspend fun evaluations(): EvaluationsData
    suspend fun teachers(): List<Teacher>
    suspend fun studyMaterials(): List<StudyMaterial>
    suspend fun fees(): FeesData
    suspend fun activityPoints(): ActivityPointsData
    suspend fun dutyLeaves(): DutyLeavesData
    suspend fun surveys(): List<SurveyItem>
    suspend fun semesterList(): List<SemesterOption>
    suspend fun internalResults(semId: Int?): List<InternalResult>
    suspend fun ktuResults(position: Int?): KtuResults
    suspend fun courses(): List<Course>
    suspend fun courseDetails(courseId: String): CourseDetails
    suspend fun academicAnalysis(): AcademicAnalysis
}

@Singleton
class RemoteDataSource @Inject constructor(private val api: EtlabApi) : EtlabDataSource {
    override suspend fun profile() = api.profile()
    override suspend fun attendance() = api.attendance()

    /**
     * The scheduled timetable with ETLab's attendance records overlaid, so each marked hour
     * shows the subject actually taught (what ETLab's own calendar shows). If the attendance
     * call fails we still return the schedule; the next sync corrects it.
     */
    override suspend fun monthTimetable(month: YearMonth): List<DayTimetable> = coroutineScope {
        val attendance = async { runCatching { api.attendanceByDay(month) } }
        val scheduled = api.monthTimetable(month)
        val records = attendance.await().getOrElse { e ->
            if (e is CancellationException) throw e
            null
        }
        AttendanceMerge.merge(scheduled, records)
    }

    override suspend fun evaluations() = api.evaluations()

    override suspend fun teachers() = api.teachers()
    override suspend fun studyMaterials() = api.studyMaterials()
    override suspend fun fees() = api.fees()
    override suspend fun activityPoints() = api.activityPoints()
    override suspend fun dutyLeaves() = api.dutyLeaves()
    override suspend fun surveys() = api.surveys()
    override suspend fun semesterList() = api.semesterList()
    override suspend fun internalResults(semId: Int?) = api.internalResults(semId)
    override suspend fun ktuResults(position: Int?) = api.ktuResults(position)
    override suspend fun courses() = api.courses()
    override suspend fun courseDetails(courseId: String) = api.courseDetails(courseId)
    override suspend fun academicAnalysis() = api.academicAnalysis()
}

/**
 * Demo mode (username/password "demo"): serves the webapp's mockData.ts fixtures, exported to
 * assets/demo. All yyyy-MM-dd dates are shifted by whole weeks so the demo timetable always
 * lines up with the current week (weekdays stay correct).
 */
@Singleton
class DemoDataSource @Inject constructor(
    @ApplicationContext private val context: Context,
) : EtlabDataSource {

    private val anchorMonday = LocalDate.of(2026, 11, 16)
    private val dateRegex = Regex("\\b(\\d{4})-(\\d{2})-(\\d{2})\\b")

    private val shiftDays: Long
        get() = ChronoUnit.WEEKS.between(anchorMonday, LocalDate.now().with(DayOfWeek.MONDAY)) * 7

    private suspend fun <T> load(name: String, serializer: KSerializer<T>): T = withContext(Dispatchers.IO) {
        delay(120) // a hint of latency so loading states are exercised in demo mode
        val raw = context.assets.open("demo/$name.json").bufferedReader().use { it.readText() }
        val shift = shiftDays
        val shifted = if (shift == 0L) raw else dateRegex.replace(raw) { m ->
            runCatching { LocalDate.parse(m.value).plusDays(shift).toString() }.getOrDefault(m.value)
        }
        EtlabJson.decodeFromString(serializer, shifted)
    }

    suspend fun institutes(): List<Institute> = load("fallback_institutes", ListSerializer(Institute.serializer()))

    override suspend fun profile() = load("demo_profile", StudentProfile.serializer())
    override suspend fun attendance() = load("demo_attendance", ListSerializer(SubjectAttendance.serializer()))
    override suspend fun monthTimetable(month: YearMonth) =
        load("demo_month_timetable", ListSerializer(DayTimetable.serializer()))
            .filter { it.date.startsWith(month.toString()) }

    override suspend fun evaluations() = load("demo_evaluations", EvaluationsData.serializer())
    override suspend fun teachers() = load("demo_teachers", ListSerializer(Teacher.serializer()))
    override suspend fun studyMaterials() = load("demo_materials", ListSerializer(StudyMaterial.serializer()))
    override suspend fun fees() = load("demo_fees", FeesData.serializer())
    override suspend fun activityPoints() = load("demo_activity_points", ActivityPointsData.serializer())
    override suspend fun dutyLeaves() = load("demo_duty_leaves", DutyLeavesData.serializer())
    override suspend fun surveys() = load("demo_surveys", ListSerializer(SurveyItem.serializer()))
    override suspend fun semesterList() = load("demo_semesters", ListSerializer(SemesterOption.serializer()))
    override suspend fun internalResults(semId: Int?): List<InternalResult> {
        val all = load("demo_internal_results", MapSerializer(String.serializer(), ListSerializer(InternalResult.serializer())))
        val id = semId ?: semesterList().lastOrNull()?.id
        return all[id.toString()].orEmpty()
    }
    override suspend fun ktuResults(position: Int?): KtuResults {
        val all = load("demo_ktu_results", ListSerializer(KtuResults.serializer()))
        return all.firstOrNull { it.semPosition == (position ?: all.last().semPosition) } ?: all.first()
    }
    override suspend fun courses() = load("demo_courses", ListSerializer(Course.serializer()))

    override suspend fun courseDetails(courseId: String): CourseDetails {
        val all = load("demo_course_details", MapSerializer(String.serializer(), CourseDetails.serializer()))
        return all[courseId] ?: CourseDetails(id = courseId, name = "Course Details")
    }

    override suspend fun academicAnalysis() = load("demo_academic_analysis", AcademicAnalysis.serializer())
}
