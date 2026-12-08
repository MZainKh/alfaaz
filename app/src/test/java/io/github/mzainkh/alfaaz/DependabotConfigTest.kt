package io.github.mzainkh.alfaaz

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * Dependabot groups take only minor and patch updates. A major one (AGP, Kotlin, an action) often needs code
 * changes, and inside a group it would hold back every other update in the same pull request.
 */
class DependabotConfigTest {
    private val lines = File("../.github/dependabot.yml").readLines()

    @Test
    fun everyEcosystemIsGrouped() {
        assertEquals(listOf("gradle", "github-actions"), groups().map { it.first })
    }

    @Test
    fun groupsLeaveMajorUpdatesOut() {
        groups().forEach { (name, block) ->
            val types = block.firstNotNullOfOrNull { UPDATE_TYPES.find(it)?.groupValues?.get(1) }
                ?.split(',')?.map { it.trim().trim('"', '\'') }?.sorted()
            assertEquals("update-types of group $name", listOf("minor", "patch"), types)
        }
    }

    /** Each group under a `groups:` key: its name and the lines inside it. */
    private fun groups(): List<Pair<String, List<String>>> {
        val found = mutableListOf<Pair<String, MutableList<String>>>()
        var groupsIndent = -1
        for (line in lines) {
            if (line.isBlank()) continue
            val indent = line.length - line.trimStart().length
            when {
                line.trim() == "groups:" -> groupsIndent = indent
                groupsIndent < 0 -> Unit
                indent <= groupsIndent -> groupsIndent = -1
                indent == groupsIndent + 2 -> found += line.trim().removeSuffix(":") to mutableListOf()
                else -> found.last().second += line
            }
        }
        return found
    }

    private companion object {
        val UPDATE_TYPES = Regex("""update-types:\s*\[(.*)]""")
    }
}
