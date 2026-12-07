package com.privacyhub.app.domain.detox

import com.privacyhub.app.data.db.DetoxProfileEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The shield override the start sheet writes must bypass the whole chain,
 * node binding included - a picked "None" that still leaves a block would be
 * a bug, and it is exactly the coincidence this feature removes.
 */
class ResolveProfileSentinelTest {

    private fun profile(id: Long, name: String, projectId: Long? = null, isDefault: Boolean = false) =
        DetoxProfileEntity(
            id = id, name = name, projectId = projectId, isDefault = isDefault
        )

    private val nodeBound = profile(2L, "NodeBound")
    private val explicit = profile(1L, "Explicit")
    private val projectDefault = profile(3L, "ProjectDefault", projectId = 10L)
    private val globalDefault = profile(4L, "GlobalDefault", isDefault = true)

    @Test
    fun `explicit none bypasses node binding project and global defaults`() {
        val resolved = DetoxCoordinator.resolveProfile(
            explicitId = DetoxCoordinator.NO_SHIELD,
            nodeId = 99L,
            projectId = 10L,
            profiles = listOf(explicit, nodeBound, projectDefault, globalDefault),
            nodeOverrides = mapOf(99L to nodeBound.id)
        )
        assertNull(resolved)
    }

    @Test
    fun `explicit profile still wins over node override`() {
        val resolved = DetoxCoordinator.resolveProfile(
            explicitId = explicit.id,
            nodeId = 99L,
            projectId = 10L,
            profiles = listOf(explicit, nodeBound, projectDefault, globalDefault),
            nodeOverrides = mapOf(99L to nodeBound.id)
        )
        assertEquals(explicit, resolved)
    }

    @Test
    fun `null explicit falls through node then project then global`() {
        val profiles = listOf(explicit, nodeBound, projectDefault, globalDefault)
        assertEquals(nodeBound, DetoxCoordinator.resolveProfile(
            null, 99L, 10L, profiles, mapOf(99L to nodeBound.id)))
        assertEquals(projectDefault, DetoxCoordinator.resolveProfile(
            null, 99L, 10L, profiles, emptyMap()))
        assertEquals(globalDefault, DetoxCoordinator.resolveProfile(
            null, 99L, null, profiles, emptyMap()))
        assertNull(DetoxCoordinator.resolveProfile(
            null, null, null, emptyList(), emptyMap()))
        // The documented final catch-all: a global-scope profile wins over
        // running unblocked, even when nothing else matched.
        assertEquals(explicit, DetoxCoordinator.resolveProfile(
            null, null, null, listOf(explicit), emptyMap()))
    }
}