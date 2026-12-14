package com.privacyhub.app.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface DumbPhoneDao {
    @Query("SELECT * FROM dumb_phone_slots ORDER BY slotIndex")
    fun observeAll(): Flow<List<DumbPhoneSlotEntity>>

    @Upsert
    suspend fun upsert(slot: DumbPhoneSlotEntity)

    @Query("DELETE FROM dumb_phone_slots WHERE slotIndex = :slotIndex")
    suspend fun clear(slotIndex: Int)
}