package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class VMRepository(private val vmDao: VMDao) {

    val allVMs: Flow<List<VirtualMachine>> = vmDao.getAllVMs()

    fun getVMById(id: Int): Flow<VirtualMachine?> = vmDao.getVMById(id)

    fun getFilesForVM(vmId: Int): Flow<List<VirtualFile>> = vmDao.getFilesForVM(vmId)

    suspend fun createVM(name: String, ramMb: Int, diskGb: Int, cores: Int, initialIso: String?): Long {
        val vm = VirtualMachine(
            name = name,
            ramMb = ramMb,
            diskGb = diskGb,
            cores = cores,
            mountedIsoName = initialIso,
            bootOrderIsIsoFirst = initialIso != null
        )
        return vmDao.insertVM(vm)
    }

    suspend fun deleteVM(vmId: Int) = withContext(Dispatchers.IO) {
        vmDao.deleteVMById(vmId)
    }

    suspend fun updateVM(vm: VirtualMachine) = withContext(Dispatchers.IO) {
        vmDao.updateVM(vm)
    }

    suspend fun mountIso(vmId: Int, isoName: String) = withContext(Dispatchers.IO) {
        val vm = vmDao.getVMByIdSync(vmId)
        if (vm != null) {
            vmDao.updateVM(vm.copy(mountedIsoName = isoName, bootOrderIsIsoFirst = true))
        }
    }

    suspend fun unmountIso(vmId: Int) = withContext(Dispatchers.IO) {
        val vm = vmDao.getVMByIdSync(vmId)
        if (vm != null) {
            vmDao.updateVM(vm.copy(mountedIsoName = null, bootOrderIsIsoFirst = false))
        }
    }

    // Interactive Installer: Partitions the disk
    suspend fun partitionVMDisk(vmId: Int) = withContext(Dispatchers.IO) {
        val vm = vmDao.getVMByIdSync(vmId)
        if (vm != null) {
            vmDao.updateVM(vm.copy(isPartitioned = true))
        }
    }

    // Interactive Installer: Formats the disk partition
    suspend fun formatVMDisk(vmId: Int) = withContext(Dispatchers.IO) {
        val vm = vmDao.getVMByIdSync(vmId)
        if (vm != null) {
            vmDao.updateVM(vm.copy(isFormatted = true))
        }
    }

    // Interactive Installer: Copies system Files depending on chosen OS and writes system loader
    suspend fun installOS(vmId: Int, osType: String) = withContext(Dispatchers.IO) {
        val vm = vmDao.getVMByIdSync(vmId) ?: return@withContext
        
        // Clean old files if any
        vmDao.deleteFilesByVm(vmId)

        // Generate files based on OS
        val files = when (osType.uppercase()) {
            "LITEOS" -> listOf(
                VirtualFile(
                    vmId = vmId,
                    filePath = "/etc/welcome.txt",
                    content = """=== Welcome to LiteOS Unix-like Platform ===
LiteOS is a sleek, multi-threaded command line OS.
Fully integrated with virtual disk /dev/sda1.

Commands available:
  ls, cd [dir], pwd, cat [file], edit [file], mkdir [dir]
  rm [file], neofetch, matrix, snake, halt

Try typing 'neofetch' to view system state, or playing 'snake'!
Use the visual 'edit' editor to build files.
"""
                ),
                VirtualFile(
                    vmId = vmId,
                    filePath = "/bin/sh",
                    isExecutable = true,
                    content = "[LiteOS Shell System Binary]"
                ),
                VirtualFile(
                    vmId = vmId,
                    filePath = "/home/user/readme.txt",
                    content = "LiteOS User Space Readme:\nCreated your own storage box! Type 'edit my_program.txt' to modify text. Create folders using 'mkdir notes'."
                ),
                VirtualFile(
                    vmId = vmId,
                    filePath = "/home/user/credits.txt",
                    content = "HyperVisor RetroVM Engine v1.0\nCreated in Kotlin and Jetpack Compose.\nYour files represent real blocks stored in the SQLite schema."
                )
            )
            "COSMICDOS" -> listOf(
                VirtualFile(
                    vmId = vmId,
                    filePath = "/AUTOEXEC.BAT",
                    content = "ECHO OFF\nCLS\nECHO Welcome to CosmicDOS v6.22!\nECHO Type HELP for supported commands.\nECHO Enter 'BASIC' to start the CosmicBASIC development interpreter.\n"
                ),
                VirtualFile(
                    vmId = vmId,
                    filePath = "/COMMAND.COM",
                    isExecutable = true,
                    content = "[CosmicDOS Cmd Processor]"
                ),
                VirtualFile(
                    vmId = vmId,
                    filePath = "/DEMO.BAS",
                    content = "10 PRINT \"*** COSMICBASIC SCRIPT SIMULATION ***\"\n20 FOR I = 1 TO 5\n30 PRINT \"Loop execution count:\"; I\n40 NEXT I\n50 PRINT \"Operation success!\"\n"
                ),
                VirtualFile(
                    vmId = vmId,
                    filePath = "/INFO.TXT",
                    content = "CosmicDOS 16-Bit Operating System Core.\nAllocated conventional base RAM: 640 KB.\nExtended RAM: Enabled."
                )
            )
            "PICODESKTOP" -> listOf(
                VirtualFile(
                    vmId = vmId,
                    filePath = "/desktop/welcome.txt",
                    content = "Welcome to PicoDesktop Graphical micro-OS!\n\nThis operating system uses advanced visual grid components.\nYou have active desktop icons.\nTry out Pixel Draw to paint or Snake Game to play!"
                ),
                VirtualFile(
                    vmId = vmId,
                    filePath = "/home/user/credits.txt",
                    content = "PicoDesktop graphical shell client. Designed on Compose Vector Graphics."
                ),
                // Preloaded cool drawing in pixel format
                VirtualFile(
                    vmId = vmId,
                    filePath = "/home/user/gallery/smiley.px",
                    content = "16,16,16,16,0,0,0,0,0,1,1,1,1,0,0,0,0,0,0,0,0,1,1,0,0,0,0,1,1,0,0,0,0,0,1,0,0,0,0,0,0,0,0,1,0,0,0,1,0,0,0,2,0,0,0,2,0,0,0,1,0,0,1,0,0,0,2,0,0,0,2,0,0,0,1,0,1,0,0,0,0,0,0,0,0,0,0,0,0,1,0,1,0,0,0,3,0,0,0,3,0,0,0,1,0,1,0,0,0,0,3,3,3,3,3,0,0,0,1,0,0,1,0,0,0,0,0,0,0,0,0,0,0,1,0,0,0,1,0,0,0,0,0,0,0,0,0,0,1,0,0,0,0,0,1,1,0,0,0,0,1,1,0,0,0,0,0,0,0,0,0,1,1,1,1,0,0,0,0,0,0"
                )
            )
            else -> emptyList()
        }

        // Insert standard files and bytes
        for (f in files) {
            val withBytes = f.copy(fileSize = f.content.toByteArray().size)
            vmDao.insertFile(withBytes)
        }

        // Update VM configuration: configured partitioned, formatted, bootable
        vmDao.updateVM(
            vm.copy(
                isPartitioned = true,
                isFormatted = true,
                isBootable = true,
                installedOsType = osType.uppercase()
            )
        )
    }

    suspend fun saveVirtualFile(vmId: Int, filePath: String, content: String) = withContext(Dispatchers.IO) {
        val existingFile = vmDao.getFileByPathSync(vmId, filePath)
        if (existingFile != null) {
            vmDao.updateFile(existingFile.copy(content = content, fileSize = content.toByteArray().size))
        } else {
            val newFile = VirtualFile(
                vmId = vmId,
                filePath = filePath,
                content = content,
                isExecutable = filePath.startsWith("/bin/") || filePath.endsWith(".BAS"),
                fileSize = content.toByteArray().size
            )
            vmDao.insertFile(newFile)
        }
    }

    suspend fun deleteVirtualFile(vmId: Int, filePath: String) = withContext(Dispatchers.IO) {
        vmDao.deleteFileByPath(vmId, filePath)
    }

    suspend fun getVirtualFile(vmId: Int, filePath: String): VirtualFile? = withContext(Dispatchers.IO) {
        vmDao.getFileByPathSync(vmId, filePath)
    }

    suspend fun allVirtualFilesSync(vmId: Int): List<VirtualFile> = withContext(Dispatchers.IO) {
        vmDao.getFilesForVMSync(vmId)
    }
}
