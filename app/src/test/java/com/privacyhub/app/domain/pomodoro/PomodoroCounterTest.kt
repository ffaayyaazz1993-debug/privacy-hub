package com.privacyhub.app.domain.pomodoro

import org.junit.Assert.assertEquals
import org.junit.Test

class PomodoroCounterTest {

    @Test
    fun `no block finished before the first interval`() {
        assertEquals(0, PomodoroCounter.completedBlocks(0, 1500))
        assertEquals(0, PomodoroCounter.completedBlocks(1499, 1500))
    }

    @Test
    fun `ticks at each block boundary`() {
        // Ascent semantics: 25 min finished = 1, 50 min = 2, 75 min = 3.
        assertEquals(1, PomodoroCounter.completedBlocks(1500, 1500))
        assertEquals(1, PomodoroCounter.completedBlocks(2999, 1500))
        assertEquals(2, PomodoroCounter.completedBlocks(3000, 1500))
        assertEquals(3, PomodoroCounter.completedBlocks(4500, 1500))
    }

    @Test
    fun `undefined block counts nothing`() {
        assertEquals(0, PomodoroCounter.completedBlocks(3600, 0))
        assertEquals(0, PomodoroCounter.completedBlocks(3600, -5))
    }

    @Test
    fun `block resolves from config first then planned`() {
        assertEquals(1500, PomodoroCounter.resolveBlockSeconds(1500, 3000))
        assertEquals(3000, PomodoroCounter.resolveBlockSeconds(0, 3000))
        assertEquals(0, PomodoroCounter.resolveBlockSeconds(0, 0))
    }
}
