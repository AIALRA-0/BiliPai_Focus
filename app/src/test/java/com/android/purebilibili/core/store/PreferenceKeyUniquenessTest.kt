package com.android.purebilibili.core.store

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PreferenceKeyUniquenessTest {
    @Test
    fun storedKeysHaveOneValueTypeAndFocusKeysHaveSingleOwners() {
        val directory = File("src/main/java/com/android/purebilibili/core/store")
        val declaration = Regex("""(?:val|var)\s+\w+\s*=\s*(\w+PreferencesKey)\(\s*"([^"]+)"""")
        val occurrences = directory.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { file ->
                declaration.findAll(file.readText()).map { match ->
                    Triple(match.groupValues[2], match.groupValues[1], file.name)
                }
            }
            .groupBy { it.first }
        assertTrue(occurrences.size > 600, "Missing settings sources")
        assertTrue("focus_follow_group_config_json_v1" in occurrences)
        for ((key, definitions) in occurrences) {
            assertEquals(1, definitions.map { it.second }.distinct().size, "Conflicting types for $key in $definitions")
            if (key.startsWith("focus_") || key in setOf("top_tab_order", "top_tab_visible_tabs", "show_detail_related_videos")) {
                assertEquals(1, definitions.size, "Duplicate ownership of $key in $definitions")
            }
        }
    }
}
