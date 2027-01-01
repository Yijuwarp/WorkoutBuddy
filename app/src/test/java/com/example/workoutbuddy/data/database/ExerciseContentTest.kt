package com.example.workoutbuddy.data.database

import com.example.workoutbuddy.ui.components.MUSCLE_GROUP_DRAWINGS
import com.example.workoutbuddy.ui.components.exerciseDrawableName
import com.example.workoutbuddy.viewmodel.RECOVERY_MUSCLE_GROUPS
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class ExerciseContentTest {
    private val exercises = DatabaseInitializer.getSeedExercises()

    @Test
    fun everyExerciseHasBothDrawingsAndNoDrawingIsLeftOver() {
        val expected = exercises.flatMap { listOf("ic", "art").map { prefix -> exerciseDrawableName(prefix, it.name) } }.toSet()
        val found = File("src/main/res").walk().filter { Regex("(ic|art)_ex_.*").matches(it.name) }
            .map { it.nameWithoutExtension }.toList()

        assertEquals(expected, found.toSet())
        assertEquals("the same drawing exists twice", found.toSet().size, found.size)
    }

    @Test
    fun everyMuscleGroupHasItsOwnDrawing() {
        assertEquals(emptyList<String>(), RECOVERY_MUSCLE_GROUPS - MUSCLE_GROUP_DRAWINGS.keys)
        assertEquals(MUSCLE_GROUP_DRAWINGS.size, MUSCLE_GROUP_DRAWINGS.values.toSet().size)
    }

    @Test
    fun everyExerciseLinksStraightToAVideo() {
        val link = Regex("""https://www\.youtube\.com/watch\?v=[\w-]{11}""")
        assertEquals(emptyList<String>(), exercises.filterNot { link.matches(it.youtubeUrl) }.map { it.name })
    }

    @Test
    fun burpeesAreHard() {
        assertEquals("HARD", exercises.single { it.name == "Burpees" }.difficulty)
    }
}
