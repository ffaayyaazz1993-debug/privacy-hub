package com.privacyhub.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One of the three quick-launch slots of the Dumb Phone interface
 * (Detox → INTRA → + FAB → Dumb Phone). slotIndex 1..3 is the primary key;
 * an empty table simply means every slot still reads "Add App N".
 */
@Entity(tableName = "dumb_phone_slots")
data class DumbPhoneSlotEntity(
    @PrimaryKey val slotIndex: Int,
    val packageName: String,
    val label: String,
)