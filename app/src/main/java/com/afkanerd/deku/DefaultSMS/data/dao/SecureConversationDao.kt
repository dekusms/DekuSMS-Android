package com.afkanerd.deku.DefaultSMS.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.afkanerd.deku.DefaultSMS.data.models.SecureConversation
import kotlinx.coroutines.flow.Flow


@Dao
interface SecureConversationDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(secureConversation: SecureConversation)

    @Query("SELECT EXISTS(SELECT 1 FROM SecureConversation WHERE sessionId = :sessionId AND address = :address AND timestamp = :timestamp)")
    fun isPresent(sessionId: ByteArray, address: String, timestamp: ByteArray): Boolean

    @Query("SELECT * FROM SecureConversation WHERE address = :address ORDER BY timestamp DESC LIMIT 1")
    fun fetch(address: String): Flow<SecureConversation?>

    @Query("SELECT * FROM SecureConversation WHERE sessionId = :sessionId AND address = :address ORDER BY timestamp DESC LIMIT 1")
    fun fetch(sessionId: ByteArray, address: String): SecureConversation?

    @Query("SELECT * FROM SecureConversation")
    fun fetchAll(): List<SecureConversation?>

    @Query("DELETE FROM SecureConversation WHERE address = :address")
    fun delete(address: String)
}