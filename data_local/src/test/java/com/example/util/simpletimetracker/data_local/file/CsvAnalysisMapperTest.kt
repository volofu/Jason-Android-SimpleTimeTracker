package com.example.util.simpletimetracker.data_local.file

import com.example.util.simpletimetracker.domain.category.model.Category
import com.example.util.simpletimetracker.domain.color.model.AppColor
import com.example.util.simpletimetracker.domain.daysOfWeek.model.DayOfWeek
import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroCycleLogEntry
import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroCycleSettings
import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroCycleType
import com.example.util.simpletimetracker.domain.pomodoro.model.PomodoroWorkSchedule
import com.example.util.simpletimetracker.data_local.file.CsvAnalysisMapper.WorkDefinition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvAnalysisMapperTest {

    private val subject = CsvAnalysisMapper()

    private fun category(id: Long, name: String) =
        Category(id = id, name = name, color = AppColor(0, "", null), note = "")

    private val udu = category(1, "UduTech")
    private val jobs = category(2, "Job Search")
    private val breaks = category(3, "Pomodoro Breaks")

    @Test
    fun workNotDefinedMeansEverythingIsWork() {
        val result = subject.mapRecordColumns(10, listOf(udu), WorkDefinition(emptySet(), emptySet()), 0)
        assertEquals(listOf("1", "", "0"), result)
    }

    @Test
    fun workByCategory() {
        val work = WorkDefinition(setOf(1, 2), emptySet())
        assertEquals(listOf("1", "UduTech", "0"), subject.mapRecordColumns(10, listOf(udu), work, 3))
        assertEquals(
            listOf("1", "UduTech; Job Search", "0"),
            subject.mapRecordColumns(10, listOf(udu, jobs), work, 3),
        )
    }

    @Test
    fun workByActivityOnly() {
        val work = WorkDefinition(setOf(1), setOf(11))
        assertEquals(listOf("1", "Other work", "0"), subject.mapRecordColumns(11, emptyList(), work, 3))
        assertEquals(listOf("0", "", "0"), subject.mapRecordColumns(12, emptyList(), work, 3))
    }

    @Test
    fun breakCategory() {
        val work = WorkDefinition(setOf(1), emptySet())
        assertEquals(listOf("0", "", "1"), subject.mapRecordColumns(20, listOf(breaks), work, 3))
        // Without the category nothing is a break.
        assertEquals(listOf("0", "", "0"), subject.mapRecordColumns(20, listOf(breaks), work, 0))
    }

    @Test
    fun sections() {
        val rows = subject.mapSections(
            cycles = listOf(
                PomodoroCycleLogEntry(2000, PomodoroCycleType.Break, 60_000, 300_000),
                PomodoroCycleLogEntry(1000, PomodoroCycleType.Focus, 1_500_000, 1_500_000),
            ),
            settings = PomodoroCycleSettings(1_500_000, 300_000, 900_000, 4),
            schedule = PomodoroWorkSchedule.Default
                .with(DayOfWeek.SATURDAY, PomodoroWorkSchedule.Window(10 * 60 + 30, 14 * 60)),
            workCategoryNames = listOf("UduTech"),
            workActivityNames = listOf("Deep work"),
            formatDateTime = { "t$it" },
        )

        assertTrue(listOf("#pomodoro settings", "focus seconds", "1500") in rows)
        assertTrue(listOf("#pomodoro settings", "periods until long break", "4") in rows)
        assertTrue(listOf("#work hours", "monday", "09:00", "19:00") in rows)
        assertTrue(listOf("#work hours", "saturday", "10:30", "14:00") in rows)
        assertTrue(listOf("#work definition", "category", "UduTech") in rows)
        assertTrue(listOf("#work definition", "activity", "Deep work") in rows)
        // Sorted by time, skipped break is not completed.
        val cycles = rows.filter { it.firstOrNull() == "#pomodoro cycles" }
        assertEquals(listOf("#pomodoro cycles", "focus", "1500", "1500", "1", "t1000"), cycles[1])
        assertEquals(listOf("#pomodoro cycles", "break", "60", "300", "0", "t2000"), cycles[2])
    }

    @Test
    fun extraRowsAreNotImportedAsRecords() {
        // Import reads activity, start and end from the first three columns and needs dates in both.
        val rows = subject.mapSections(
            cycles = listOf(PomodoroCycleLogEntry(1000, PomodoroCycleType.Focus, 1000, 1000)),
            settings = PomodoroCycleSettings(1, 1, 1, 1),
            schedule = PomodoroWorkSchedule.Default,
            workCategoryNames = listOf("A"),
            workActivityNames = emptyList(),
            formatDateTime = { "2026-01-01 10:00:00" },
        )
        rows.filter { it.size >= 3 }.forEach {
            // Second column is a word and never a date.
            assertTrue(it[1].isNotEmpty() && it[1].none(Char::isDigit))
        }
    }
}
