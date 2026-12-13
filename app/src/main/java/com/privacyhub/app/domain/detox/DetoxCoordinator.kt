package com.privacyhub.app.domain.detox

import com.privacyhub.app.data.db.DetoxActivationEntity
import com.privacyhub.app.data.db.DetoxProfileEntity

enum class DetoxSource(val key: String) { POMODORO("POMODORO"), SCHEDULED("SCHEDULED"), MANUAL("MANUAL");
    companion object { fun of(s: String) = entries.firstOrNull { it.key == s } ?: MANUAL } }

/**
 * Pure coordination rules. No Android, no Room, no clock dependency.
 * A source is live while its row is ACTIVE, not expired and not inside an
 * emergency override window. Releasing one source never touches another.
 */
object DetoxCoordinator {
    /**
     * Sentinel for "this session runs with no shield on purpose". The start
     * sheet lets the user override the auto resolution, and the override has
     * to bypass the whole chain - node binding, project default and global
     * default included - otherwise picking None would still leave a block.
     */
    const val NO_SHIELD = -1L

    fun isSourceLive(a: DetoxActivationEntity, now: Long): Boolean =
        a.status == "ACTIVE" &&
            (a.endsAt == 0L || a.endsAt > now) &&
            (a.overrideUntil == 0L || a.overrideUntil <= now)

    fun liveSources(activations: List<DetoxActivationEntity>, now: Long): List<DetoxActivationEntity> =
        activations.filter { isSourceLive(it, now) }

    fun anyLive(activations: List<DetoxActivationEntity>, now: Long): Boolean =
        liveSources(activations, now).isNotEmpty()

    /** Union of package names across all live profiles; no per-source precedence to break. */
    fun combinedRestrictions(profilesById: Map<Long, DetoxProfileEntity>,
                             packagesByProfile: Map<Long, List<String>>,
                             activations: List<DetoxActivationEntity>, now: Long): Set<String> =
        liveSources(activations, now)
            .mapNotNull { profilesById[it.profileId]?.id }
            .flatMap { packagesByProfile[it].orEmpty().asIterable() }
            .toSet()

    /**
     * Lock Now's own profiles. The Lock Now selector manages these two rows
     * itself (Phone Lock re-fills blocked apps with every launchable app on
     * each run), so they must never be picked by the generic focus-session
     * fallback below: an unconfigured Pomodoro session would otherwise
     * resolve to "Phone Lock" and block the whole phone.
     */
    val LOCK_NOW_PROFILE_NAMES = setOf("Phone Lock", "App Lock")

    /**
     * Predictable priority: explicit session selection → node override →
     * project default → global default. Returns null when Detox must stay off.
     *
     * The global-default fallback skips the Lock Now managed profiles
     * ([LOCK_NOW_PROFILE_NAMES]): they exist for the manual lock selector,
     * not as shields for focus sessions. Without this exclusion the first
     * project-less profile — "Phone Lock", whose detox_apps row set is every
     * launchable app — became the default shield for every auto-activated
     * session, so an App Lock selection could never narrow the block.
     */
    fun resolveProfile(explicitId: Long?, nodeId: Long?, projectId: Long?,
                       profiles: List<DetoxProfileEntity>,
                       nodeOverrides: Map<Long, Long?>): DetoxProfileEntity? {
        if (explicitId == NO_SHIELD) return null
        explicitId?.let { id -> profiles.firstOrNull { it.id == id }?.let { return it } }
        nodeId?.let { n -> nodeOverrides[n]?.let { pid -> profiles.firstOrNull { it.id == pid }?.let { return it } } }
        projectId?.let { p -> profiles.firstOrNull { it.projectId == p && !it.isDefault }?.let { return it } }
        val fallbackPool = profiles.filter { it.projectId == null && it.name !in LOCK_NOW_PROFILE_NAMES }
        return fallbackPool.firstOrNull { it.isDefault } ?: fallbackPool.firstOrNull()
    }
}
