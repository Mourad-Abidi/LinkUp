package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RecentFileDao {

    @Query("SELECT * FROM recent_files ORDER BY accessedTime DESC")
    fun observeAll(): Flow<List<RecentFileEntity>>

    @Query("SELECT * FROM recent_files ORDER BY accessedTime DESC")
    suspend fun getAllSnapshot(): List<RecentFileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: RecentFileEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<RecentFileEntity>)

    @Query("DELETE FROM recent_files WHERE normalizedPath = :normalizedPath")
    suspend fun deleteByNormalizedPath(normalizedPath: String)

    @Query("DELETE FROM recent_files WHERE path = :path OR normalizedPath = :normalizedPath")
    suspend fun deleteByPath(path: String, normalizedPath: String)

    @Query("DELETE FROM recent_files WHERE path LIKE :pathPrefix || '%'")
    suspend fun deleteByPathPrefix(pathPrefix: String)

    @Query("DELETE FROM recent_files")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM recent_files")
    suspend fun count(): Int
}
