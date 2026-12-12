package com.aqsati.manager.data
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
@Entity(tableName = "activity_logs", indices = [Index("createdAt"), Index("category")])
data class ActivityLogEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0,val category: String,val title: String,val details: String = "",val createdAt: Long = System.currentTimeMillis())
