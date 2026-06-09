package com.example.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface VMDao {
    @Query("SELECT * FROM virtual_machines ORDER BY id DESC")
    fun getAllVMs(): Flow<List<VirtualMachine>>

    @Query("SELECT * FROM virtual_machines WHERE id = :id")
    fun getVMById(id: Int): Flow<VirtualMachine?>

    @Query("SELECT * FROM virtual_machines WHERE id = :id")
    suspend fun getVMByIdSync(id: Int): VirtualMachine?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVM(vm: VirtualMachine): Long

    @Update
    suspend fun updateVM(vm: VirtualMachine)

    @Delete
    suspend fun deleteVM(vm: VirtualMachine)

    @Query("DELETE FROM virtual_machines WHERE id = :vmId")
    suspend fun deleteVMById(vmId: Int)

    @Query("SELECT * FROM virtual_files WHERE vmId = :vmId ORDER BY filePath ASC")
    fun getFilesForVM(vmId: Int): Flow<List<VirtualFile>>

    @Query("SELECT * FROM virtual_files WHERE vmId = :vmId ORDER BY filePath ASC")
    suspend fun getFilesForVMSync(vmId: Int): List<VirtualFile>

    @Query("SELECT * FROM virtual_files WHERE vmId = :vmId AND filePath = :filePath LIMIT 1")
    suspend fun getFileByPathSync(vmId: Int, filePath: String): VirtualFile?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFile(file: VirtualFile): Long

    @Update
    suspend fun updateFile(file: VirtualFile)

    @Delete
    suspend fun deleteFile(file: VirtualFile)

    @Query("DELETE FROM virtual_files WHERE vmId = :vmId")
    suspend fun deleteFilesByVm(vmId: Int)

    @Query("DELETE FROM virtual_files WHERE vmId = :vmId AND filePath = :filePath")
    suspend fun deleteFileByPath(vmId: Int, filePath: String)
}
