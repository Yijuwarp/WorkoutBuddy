package com.example.workoutbuddy.data

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.workoutbuddy.data.database.DatabaseInitializer
import com.example.workoutbuddy.data.database.WorkoutDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class SeedRefreshTest {

    @Test
    fun correctedEquipmentReachesExistingInstalls() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Application>(), WorkoutDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val seeds = DatabaseInitializer.getSeedExercises()
            // As an earlier version left it: only the equipment differs.
            db.workoutDao().insertExercises(seeds.map { if (it.name == "Skull Crushers") it.copy(equipment = "WEIGHT_BENCH") else it })
            val before = db.workoutDao().getAllExercisesOnce().first { it.name == "Skull Crushers" }

            WorkoutRepository(db.workoutDao()).seedDatabaseIfEmpty()

            val all = db.workoutDao().getAllExercisesOnce()
            val fixed = seeds.first { it.name == "Skull Crushers" }.equipment
            assertEquals(before.copy(equipment = fixed), all.first { it.name == "Skull Crushers" })
            assertEquals(seeds.size, all.size)
        } finally {
            db.close()
        }
    }
}
