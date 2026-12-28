package habits.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** The habits file must survive damage, and a file the app can't read must never be thrown away. */
class StoreFileTest {
    @get:Rule val tmp = TemporaryFolder()
    private val one = Store(habits = listOf(Habit("a", "Read")))
    private val two = Store(habits = listOf(Habit("a", "Read"), Habit("b", "Walk")))

    @Test fun savesAndLoads() {
        StoreFile(tmp.root).apply { load(); save(one) }
        val f = StoreFile(tmp.root)
        assertEquals(one, f.load())
        assertFalse(f.recoveredFromBackup || f.unreadable)
    }

    @Test fun damagedFileFallsBackToTheLastGoodCopyAndKeepsIt() {
        StoreFile(tmp.root).apply { load(); save(one); save(two) }
        File(tmp.root, "habits.json").writeText("{ not a backup")
        val f = StoreFile(tmp.root)
        assertEquals(one, f.load())
        assertTrue(f.recoveredFromBackup)
        assertEquals("the damaged file is kept aside", 1, f.kept().size)
        // The next save must not copy the damaged file over the good copy.
        f.save(two)
        assertEquals(one, Backup.decode(File(tmp.root, "habits.json.bak").readText()))
        assertEquals(two, StoreFile(tmp.root).load())
    }

    @Test fun fileFromANewerVersionIsKeptNotWipedByTheNextSave() {
        val newer = """{"version":99,"habits":[{"id":"z","name":"From the future"}]}"""
        File(tmp.root, "habits.json").writeText(newer)
        val f = StoreFile(tmp.root)
        assertEquals(Store(), f.load())
        assertTrue(f.unreadable)
        f.save(one) // the user adds a habit to the empty list
        assertEquals(newer, f.kept().single().readText())
        assertFalse("an unreadable file never becomes the last good copy", File(tmp.root, "habits.json.bak").exists())
    }

    @Test fun firstStartIsNotAProblem() {
        val f = StoreFile(tmp.root)
        assertEquals(Store(), f.load())
        assertFalse(f.unreadable || f.recoveredFromBackup)
    }

    @Test fun onlyTheNewestFewUnreadableCopiesAreKept() {
        var t = 1000L
        repeat(7) {
            File(tmp.root, "habits.json").writeText("broken $it")
            StoreFile(tmp.root) { t++ }.load()
        }
        assertEquals(4, StoreFile(tmp.root).kept().size)
    }
}
