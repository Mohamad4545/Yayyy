package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(tableName = "virtual_machines")
data class VirtualMachine(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val ramMb: Int = 512,
    val diskGb: Int = 8,
    val cores: Int = 1,
    val bootOrderIsIsoFirst: Boolean = true,
    val mountedIsoName: String? = null,
    val isPartitioned: Boolean = false,
    val isFormatted: Boolean = false,
    val isBootable: Boolean = false,
    val installedOsType: String? = null, // "LITEOS", "COSMICDOS", "PICODESKTOP"
    val powerStatus: String = "OFF"     // "OFF", "ON"
)

@Entity(
    tableName = "virtual_files",
    foreignKeys = [
        ForeignKey(
            entity = VirtualMachine::class,
            parentColumns = ["id"],
            childColumns = ["vmId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["vmId", "filePath"], unique = true)]
)
data class VirtualFile(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val vmId: Int,
    val filePath: String, // Absolute path like "/bin/sh"
    val isExecutable: Boolean = false,
    val fileSize: Int = 0,
    val content: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
