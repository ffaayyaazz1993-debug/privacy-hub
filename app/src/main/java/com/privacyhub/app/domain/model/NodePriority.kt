package com.privacyhub.app.domain.model

/**
 * Node priority, stored in the already-existing `nodes.priority` Int column.
 * No schema migration is needed: 0/1/2/3 are the historical values.
 */
enum class NodePriority(val value: Int, val label: String) {
    NONE(0, "None"),
    LOW(1, "Low"),
    MEDIUM(2, "Medium"),
    HIGH(3, "High");

    companion object {
        fun from(value: Int): NodePriority = entries.firstOrNull { it.value == value } ?: NONE
    }
}