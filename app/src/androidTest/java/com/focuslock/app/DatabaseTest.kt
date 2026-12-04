package com.focuslock.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.focuslock.app.data.db.AppDatabase
import com.focuslock.app.data.db.AppEntity
import com.focuslock.app.data.db.UnlockHistoryEntity
import com.focuslock.app.data.db.UnlockType
import com.focuslock.app.data.db.UsageEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Runs on a device/emulator: ./gradlew connectedDebugAndroidTest */
@RunWith(AndroidJUnit4::class)
class DatabaseTest {
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun replaceDateOverwritesOnlyThatDay() = runBlocking {
        val dao = db.usageDao()
        dao.insertAll(listOf(UsageEntity(packageName = "a", date = "2026-12-01", totalUsageSeconds = 10)))
        dao.replaceDate("2026-12-02", listOf(UsageEntity(packageName = "a", date = "2026-12-02", totalUsageSeconds = 20)))
        dao.replaceDate("2026-12-02", listOf(UsageEntity(packageName = "a", date = "2026-12-02", totalUsageSeconds = 30)))
        val rows = dao.between("2026-12-01", "2026-12-02").associate { it.date to it.totalUsageSeconds }
        assertEquals(mapOf("2026-12-01" to 10L, "2026-12-02" to 30L), rows)
    }

    @Test
    fun selectedAppsAndOverridesPersist() = runBlocking {
        db.appDao().insertIgnore(
            listOf(
                AppEntity("com.instagram.android", "Instagram", "com.instagram.android", isSelected = true, dailyLimitMinutes = 30),
                AppEntity("com.whatsapp", "WhatsApp", "com.whatsapp"),
            ),
        )
        assertEquals(listOf("com.instagram.android"), db.appDao().getSelected().map { it.packageName })

        db.unlockHistoryDao().insert(
            UnlockHistoryEntity(packageName = "com.instagram.android", unlockTimestamp = 1_000L, unlockDuration = 10, unlockType = UnlockType.LIMIT_OVERRIDE),
        )
        val latest = db.unlockHistoryDao().latestFor("com.instagram.android")
        assertTrue(latest != null && latest.unlockDuration == 10L)
        assertEquals(1, db.unlockHistoryDao().countBetween(0L, 2_000L))
    }
}
