package com.amitdevstudio.dlora

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The browser module runs inside Dlora's app, so its stored settings and databases share Dlora's app storage. On
 * 7 Dec 2026 Lightning's settings move (DataStore migration) used the file name "settings", Dlora's own, and deleted
 * Dlora's settings at every browser start. This reads both modules' code and fails if any storage name is shared.
 */
class StorageNamesTest {
    private val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }

    private fun names(dir: String, patterns: List<Regex>): Set<String> {
        val consts = HashMap<String, String>()
        val found = HashSet<String>()
        File(root, dir).walkTopDown().filter { it.extension == "kt" }.forEach { f ->
            val text = f.readText()
            Regex("""const val (\w+) = "([^"]+)"""").findAll(text).forEach { consts[it.groupValues[1]] = it.groupValues[2] }
            patterns.forEach { p -> p.findAll(text).forEach { found += it.groupValues[1] } }
        }
        // A pattern may name a constant instead of a string: look it up.
        return found.map { consts[it] ?: it.trim('"') }.toSet()
    }

    @Test fun browserNeverSharesDloraStorage() {
        val prefs = Regex("""getSharedPreferences\(\s*("[^"]+"|\w+)""")
        val db = Regex("""databaseBuilder\([^,]+,[^,]+,\s*("[^"]+"|\w+)""")
        val dataStore = Regex("""preferencesDataStoreFile\(\s*("[^"]+"|\w+)""")
        val sqlite = Regex("""SQLiteOpenHelper\([^,]+,\s*("[^"]+"|\w+)""")
        val dlora = names("app/src/main/java", listOf(prefs, db, dataStore))
        val lightning = names("browser/src/main/java", listOf(prefs, db, dataStore, sqlite))
        assertTrue("Dlora's names were not found: the test reads the wrong folder", "settings" in dlora)
        val shared = dlora intersect lightning
        assertTrue("Storage names used by both Dlora and the browser module: $shared", shared.isEmpty())
    }
}
