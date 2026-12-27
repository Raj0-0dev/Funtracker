package com.contestpulse.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ContestDao {

    @Query("SELECT * FROM contests ORDER BY startTimeEpochSec ASC")
    fun observeAll(): Flow<List<ContestEntity>>

    @Query("SELECT * FROM contests ORDER BY startTimeEpochSec ASC")
    suspend fun getAllOnce(): List<ContestEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<ContestEntity>)

    @Query("DELETE FROM contests")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(items: List<ContestEntity>) {
        deleteAll()
        if (items.isNotEmpty()) {
            insertAll(items)
        }
    }
}
