package com.example.ui

import android.app.Application
import androidx.compose.runtime.mutableStateMapOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.util.Locale
import kotlin.random.Random

// Snake Game State parameters inside Monospace Console
data class Point(val x: Int, val y: Int)
data class SnakeGameState(
    val width: Int = 20,
    val height: Int = 10,
    val snake: List<Point> = listOf(Point(5, 5), Point(4, 5), Point(3, 5)),
    val direction: Point = Point(1, 0), // Moving right
    val food: Point = Point(12, 5),
    val score: Int = 0,
    val isGameOver: Boolean = false
)

data class VMConsoleState(
    val logs: List<String> = emptyList(),
    val currentDirectory: String = "/home/user",
    val isBasicMode: Boolean = false,
    val basicPrograms: MutableMap<Int, String> = mutableMapOf(), // Line number -> line code
    val isEditorMode: Boolean = false,
    val editorFilePath: String = "",
    val editorContent: String = "",
    val isMatrixMode: Boolean = false,
    val snakeState: SnakeGameState? = null
)

class VMViewModel(application: Application) : AndroidViewModel(application) {

    private val db = VMDatabase.getDatabase(application)
    private val repository = VMRepository(db.vmDao())

    val vms: StateFlow<List<VirtualMachine>> = repository.allVMs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // UI Navigation Tab
    // "vms" | "console" | "iso_store"
    var activeTab = MutableStateFlow("vms")

    // Selected VM ID for the console viewer
    var selectedVmId = MutableStateFlow<Int?>(null)

    // In-memory terminal console states mapped to VM ID
    val consoleStates = mutableStateMapOf<Int, VMConsoleState>()

    // Game loops of active virtual snake clients
    private val snakeJobs = mutableMapOf<Int, Job>()

    // Matrix effects timer jobs
    private val matrixJobs = mutableMapOf<Int, Job>()

    private val basicInterpreter = BasicInterpreter()

    // Preseeded ISO configurations
    val availableISOs = listOf(
        Pair("LiteOS_v1.2.iso", "Sleek, hackers-style Unix-like CLI operating system. Complete with system utilities, ASCII custom diagnostics, visual files editor, matrix screensaver, and retro snake game!"),
        Pair("CosmicDOS_v6.22.iso", "16-Bit IBM PC compatible OS. High realism BIOS diagnostics, files utility, memory optimizer, autoexec boot, and full standalone CosmicBASIC interpreter compiler with compiler execution engine!"),
        Pair("PicoDesktop_v2.0.iso", "A gorgeous graphical pixel-art windowing micro-OS. Features layered floating overlap dialog windows, active system resource gauge monitors, a live micro drawing canvas save-tool, and custom pixel snakes.")
    )

    init {
        // Automatically set up example VM on first boot if list is empty
        viewModelScope.launch {
            delay(1000)
            if (vms.value.isEmpty()) {
                createDemoVM()
            }
        }
    }

    private suspend fun createDemoVM() {
        val vmId = repository.createVM(
            name = "Space Station Mainframe",
            ramMb = 512,
            diskGb = 10,
            cores = 2,
            initialIso = "LiteOS_v1.2.iso"
        )
        // Install right away for demo sandbox
        repository.installOS(vmId.toInt(), "LITEOS")
    }

    fun selectVMForConsole(vmId: Int) {
        selectedVmId.value = vmId
        activeTab.value = "console"
        initializeConsoleIfEmpty(vmId)
    }

    private fun initializeConsoleIfEmpty(vmId: Int) {
        if (!consoleStates.containsKey(vmId)) {
            val initialState = VMConsoleState(
                logs = listOf(
                    "=========================================",
                    "  HyperVisor Virtual Emulator BIOS v1.02 ",
                    "  (C) 2018-2026 VirtualCore Systems Inc  ",
                    "=========================================",
                    "SYSTEM CPU ID: x86-64_QuadCore_Hyper_II",
                    "INITIALIZING MEMORY CHECK... PASS",
                    "MOUNTING PRIMARY DISK BLOCK CONTROLLER...",
                    "STANDBY..."
                )
            )
            consoleStates[vmId] = initialState
        }
    }

    fun startVM(vmId: Int) {
        viewModelScope.launch {
            val currentVM = vms.value.find { it.id == vmId } ?: return@launch
            val updated = currentVM.copy(powerStatus = "ON")
            repository.updateVM(updated)

            initializeConsoleIfEmpty(vmId)
            val state = consoleStates[vmId]!!

            // Start boot sequencing animations with delays
            writeConsoleLog(vmId, "")
            writeConsoleLog(vmId, "POWER SIGNAL SUCCESSFUL. BUS CLOCK DETECTED.")
            writeConsoleLog(vmId, "HARDWARE BOOT SEQUENCE INITIATED...")
            delay(500)
            writeConsoleLog(vmId, "Allocated RAM: ${currentVM.ramMb} MB OK.")
            writeConsoleLog(vmId, "Allocated CPU: ${currentVM.cores} Cores OK.")
            
            val storageSectors = currentVM.diskGb * 1024 * 1024 / 512
            writeConsoleLog(vmId, "Primary Disk Controller (/dev/sda): $storageSectors sectors of 512B [${currentVM.diskGb} GB]")

            if (currentVM.mountedIsoName != null && currentVM.bootOrderIsIsoFirst) {
                // Boot CD ISO
                writeConsoleLog(vmId, "BOOT PRIORITY: DVD-ROM DRIVE")
                writeConsoleLog(vmId, "READING CD SECTORS... FOUND MOUNTED ISO [${currentVM.mountedIsoName}]")
                delay(800)
                writeConsoleLog(vmId, "LOADING BOOT SECTOR INTO SEGMENT 0x07C0...")
                delay(500)
                bootInstaller(vmId, currentVM.mountedIsoName)
            } else if (currentVM.isBootable) {
                // Boot from HDD
                writeConsoleLog(vmId, "BOOT PRIORITY: HARD DISK DRIVE (/dev/sda)")
                writeConsoleLog(vmId, "READING SECTOR 0 (MBR)... SIGNATURE OK [0xAA55]")
                delay(500)
                writeConsoleLog(vmId, "DECOMPRESSING KERNEL SYS FILES...")
                delay(800)
                bootInstalledOS(vmId, currentVM.installedOsType ?: "LITEOS")
            } else {
                // No bootable media
                writeConsoleLog(vmId, "CRITICAL ERROR: NO BOOTABLE DEVICE DETECTED.")
                writeConsoleLog(vmId, "Insert an ISO OS installer in the VM Control panel,")
                writeConsoleLog(vmId, "and ensure boot order preferences prioritize DVD-ROM.")
            }
        }
    }

    fun shutdownVM(vmId: Int) {
        viewModelScope.launch {
            val currentVM = vms.value.find { it.id == vmId } ?: return@launch
            // Cancel background processes
            stopSnakeGame(vmId)
            stopMatrixEffect(vmId)

            val updated = currentVM.copy(powerStatus = "OFF")
            repository.updateVM(updated)

            writeConsoleLog(vmId, "SHUTDOWN SIGNAL RECEIVED. ACPI POWEROFF...")
            writeConsoleLog(vmId, "Saving files cached sectors... flushing drive buffers.")
            delay(400)
            writeConsoleLog(vmId, "VM POWER TERMINATED [HALTED]")
            
            // Clean editor & gaming modes
            val s = consoleStates[vmId] ?: VMConsoleState()
            consoleStates[vmId] = s.copy(
                isBasicMode = false,
                isEditorMode = false,
                isMatrixMode = false,
                snakeState = null
            )
        }
    }

    private fun bootInstaller(vmId: Int, isoName: String) {
        val osName = when {
            isoName.startsWith("LiteOS") -> "LiteOS_v1.2"
            isoName.startsWith("CosmicDOS") -> "CosmicDOS_v6.22"
            isoName.startsWith("PicoDesktop") -> "PicoDesktop_v2.0"
            else -> "Generic OS"
        }
        writeConsoleLog(vmId, "")
        writeConsoleLog(vmId, "===============================================")
        writeConsoleLog(vmId, "     WELCOME TO $osName INSTALLER MENU         ")
        writeConsoleLog(vmId, "===============================================")
        writeConsoleLog(vmId, "Preparing sandboxed system environment setup components.")
        writeConsoleLog(vmId, "This setup routine installs files onto (/dev/sda).")
        writeConsoleLog(vmId, "")
        writeConsoleLog(vmId, "To complete the OS setup onto the raw virtual storage,")
        writeConsoleLog(vmId, "you can use the QUICK COMMANDS PANEL below:")
        writeConsoleLog(vmId, "  - Tap '1. partition fdisk'")
        writeConsoleLog(vmId, "  - Tap '2. format mkfs'")
        writeConsoleLog(vmId, "  - Tap '3. cp system binaries'")
        writeConsoleLog(vmId, "  - Tap '4. write boot sector'")
        writeConsoleLog(vmId, "  - Tap '5. reboot'")
        writeConsoleLog(vmId, "===============================================")
    }

    private fun bootInstalledOS(vmId: Int, osType: String) {
        writeConsoleLog(vmId, "")
        when (osType.uppercase()) {
            "LITEOS" -> {
                writeConsoleLog(vmId, "Initializing LiteOS UNIX-style kernel...")
                writeConsoleLog(vmId, "Mounting ext4 filesystem at /dev/sda1... OK")
                writeConsoleLog(vmId, "Loading sh Bourne-Compatible shell binary...")
                writeConsoleLog(vmId, "Starting service manager (init)...")
                writeConsoleLog(vmId, "")
                writeConsoleLog(vmId, "-------------------------------------------------")
                writeConsoleLog(vmId, "Welcome to LiteOS CLI Shell (Type 'help' to start)")
                writeConsoleLog(vmId, "-------------------------------------------------")
                updateConsoleState(vmId) { it.copy(currentDirectory = "/home/user") }
            }
            "COSMICDOS" -> {
                writeConsoleLog(vmId, "CosmicDOS Starting...")
                writeConsoleLog(vmId, "A> LOAD HIGH MEMORY MANAGER... OK")
                writeConsoleLog(vmId, "A> DEVICE=C:\\DOS\\ANSI.SYS")
                writeConsoleLog(vmId, "A> LH C:\\DOS\\COMMAND.COM")
                writeConsoleLog(vmId, "A> CALLING SYSTEM INITS AUTOEXEC.BAT")
                writeConsoleLog(vmId, "")
                writeConsoleLog(vmId, "C:\\> ECHO OFF")
                writeConsoleLog(vmId, "Welcome to CosmicDOS v6.22!")
                writeConsoleLog(vmId, "Type HELP for supported operating utilities.")
                writeConsoleLog(vmId, "Type 'BASIC' to start development shell loops.")
                writeConsoleLog(vmId, "")
                updateConsoleState(vmId) { it.copy(currentDirectory = "C:\\") }
            }
            "PICODESKTOP" -> {
                writeConsoleLog(vmId, "Loading PicoDesktop Graphic System driver...")
                writeConsoleLog(vmId, "Allocating 2D FrameBuffer graphic structures... OK")
                writeConsoleLog(vmId, "Booting graphics shell canvas desktop environment...")
                // In PicoDesktop, we display full desktop UI instead of CLI!
                writeConsoleLog(vmId, "Graphical Shell Render success.")
            }
        }
    }

    fun handleTerminalInput(vmId: Int, userInput: String) {
        val rawInput = userInput.trim()
        if (rawInput.isEmpty()) return

        val state = consoleStates[vmId] ?: return
        
        // Output entered line
        val promptSymbol = if (state.isBasicMode) "   " else if (state.currentDirectory.contains("\\")) "${state.currentDirectory}> " else "[user@retro ${state.currentDirectory.substringAfterLast("/")}]$ "
        writeConsoleLog(vmId, "$promptSymbol$userInput")

        if (state.isMatrixMode) {
            // Break matrix mode with any input
            stopMatrixEffect(vmId)
            writeConsoleLog(vmId, "Matrix screensaver halted.")
            return
        }

        if (state.snakeState != null) {
            // Typing in active snake game:
            val direction = when (rawInput.lowercase(Locale.ENGLISH)) {
                "w", "up" -> Point(0, -1)
                "s", "down" -> Point(0, 1)
                "a", "left" -> Point(-1, 0)
                "d", "right" -> Point(1, 0)
                "quit", "exit", "q" -> {
                    stopSnakeGame(vmId)
                    writeConsoleLog(vmId, "Snake retro sandbox simulation ended.")
                    return
                }
                else -> null
            }
            if (direction != null) {
                updateConsoleState(vmId) {
                    it.copy(snakeState = it.snakeState?.copy(direction = direction))
                }
            }
            return
        }

        val vm = vms.value.find { it.id == vmId } ?: return

        // 1. Check if VM is booted to Installer ISO vs HDD
        val isBootedFromIso = vm.mountedIsoName != null && vm.bootOrderIsIsoFirst

        if (isBootedFromIso) {
            handleInstallerCommand(vmId, rawInput, vm.mountedIsoName)
        } else if (vm.isBootable) {
            if (state.isBasicMode) {
                handleBasicShellCommand(vmId, rawInput)
            } else {
                handleInstalledOSCommand(vmId, rawInput, vm.installedOsType ?: "LITEOS")
            }
        } else {
            writeConsoleLog(vmId, "ERROR: CPU is running, but no OS loaded to execute. Mount an Installer ISO first.")
        }
    }

    // Command parser inside VM OS installer modes
    private fun handleInstallerCommand(vmId: Int, input: String, isoName: String) {
        val parts = input.lowercase().split(" ")
        val cmd = parts[0]

        when (cmd) {
            "help", "?" -> {
                writeConsoleLog(vmId, "INSTALLER UTILITIES AVAILABLE:")
                writeConsoleLog(vmId, "  fdisk             Partition virtual raw disk /dev/sda")
                writeConsoleLog(vmId, "  mkfs              Format new partition layout")
                writeConsoleLog(vmId, "  install           Copy core system binaries to storage block")
                writeConsoleLog(vmId, "  bootloader        Compile & write MBR boot sector")
                writeConsoleLog(vmId, "  reboot            Power cycle system and change boot variables")
            }
            "fdisk", "1", "1." -> {
                viewModelScope.launch {
                    writeConsoleLog(vmId, "fdisk /dev/sda")
                    writeConsoleLog(vmId, "Retrieving disk table properties...")
                    delay(300)
                    writeConsoleLog(vmId, "Writing partition metadata boundaries...")
                    writeConsoleLog(vmId, "Created Partition 1: /dev/sda1 (ext4 bootable sector, 100% space)")
                    repository.partitionVMDisk(vmId)
                    writeConsoleLog(vmId, "Partitioning complete.")
                }
            }
            "mkfs", "2", "2." -> {
                viewModelScope.launch {
                    val currentVM = vms.value.find { it.id == vmId } ?: return@launch
                    if (!currentVM.isPartitioned) {
                        writeConsoleLog(vmId, "ERROR: No partition table entries found. Run 'fdisk' first.")
                        return@launch
                    }
                    writeConsoleLog(vmId, "mkfs.ext4 /dev/sda1")
                    writeConsoleLog(vmId, "Initializing virtual ext4 superblock components...")
                    delay(400)
                    writeConsoleLog(vmId, "Writing journal tables... 0%... 50%... 100%")
                    writeConsoleLog(vmId, "Wrote inode structure configurations.")
                    repository.formatVMDisk(vmId)
                    writeConsoleLog(vmId, "System formatting successful.")
                }
            }
            "install", "3", "3." -> {
                viewModelScope.launch {
                    val currentVM = vms.value.find { it.id == vmId } ?: return@launch
                    if (!currentVM.isPartitioned || !currentVM.isFormatted) {
                        writeConsoleLog(vmId, "ERROR: Hard drive must be partitioned and formatted before file loading.")
                        return@launch
                    }
                    val currentOS = when {
                        isoName.startsWith("LiteOS") -> "LITEOS"
                        isoName.startsWith("CosmicDOS") -> "COSMICDOS"
                        isoName.startsWith("PicoDesktop") -> "PICODESKTOP"
                        else -> "LITEOS"
                    }
                    writeConsoleLog(vmId, "Running install script payload headers... Target: /dev/sda1")
                    writeConsoleLog(vmId, "Loading file trees from installer CD-ROM into flash sector caches...")
                    delay(400)
                    writeConsoleLog(vmId, "Copying /bin utilities...")
                    delay(400)
                    writeConsoleLog(vmId, "Copying user folders and system documentation...")
                    repository.installOS(vmId, currentOS)
                    writeConsoleLog(vmId, "File migration payload complete: $currentOS installed successfully.")
                }
            }
            "bootloader", "4", "4." -> {
                viewModelScope.launch {
                    val currentVM = vms.value.find { it.id == vmId } ?: return@launch
                    if (currentVM.installedOsType == null) {
                        writeConsoleLog(vmId, "ERROR: Cannot write loader files before operating engine is installed. Run 'install' first.")
                        return@launch
                    }
                    writeConsoleLog(vmId, "grub-install /dev/sda --force")
                    writeConsoleLog(vmId, "Compiling assembler bootstrapping code blocks...")
                    delay(500)
                    writeConsoleLog(vmId, "Loading MBR binary sector contents of size 512B...")
                    writeConsoleLog(vmId, "Setting up boot menu configuration structures...")
                    
                    // Update VM state to fully bootable
                    repository.updateVM(currentVM.copy(isBootable = true))
                    writeConsoleLog(vmId, "MBR loader sectors flagged bootable: [0xAA55] Written OK.")
                }
            }
            "reboot", "5", "5." -> {
                viewModelScope.launch {
                    writeConsoleLog(vmId, "Initiating emulator soft reboot sequence...")
                    delay(300)
                    
                    // Automatically unmount the ISO so they don't loop back to installer
                    // And prioritize booting from Hard disk
                    val currentVM = vms.value.find { it.id == vmId } ?: return@launch
                    repository.updateVM(currentVM.copy(
                        mountedIsoName = null,
                        bootOrderIsIsoFirst = false
                    ))
                    
                    writeConsoleLog(vmId, "ISO installer disk successfully ejected.")
                    shutdownVM(vmId)
                    delay(500)
                    startVM(vmId)
                }
            }
            else -> {
                writeConsoleLog(vmId, "Command not recognized in installer context. Type 'help' for details.")
            }
        }
    }

    // Handles terminal CLI command parsing for LITEOS and COSMICDOS
    private fun handleInstalledOSCommand(vmId: Int, input: String, osType: String) {
        val parts = input.split(" ")
        val cmd = parts[0].lowercase(Locale.ENGLISH)
        val args = parts.drop(1)

        val state = consoleStates[vmId] ?: return

        when (osType.uppercase()) {
            "LITEOS" -> {
                when (cmd) {
                    "help" -> {
                        writeConsoleLog(vmId, "LITEOS SHELL COMMAND UTILITIES AVAILABLE:")
                        writeConsoleLog(vmId, "  help           Show this manual help page")
                        writeConsoleLog(vmId, "  ls / dir       List files in the current active virtual sector")
                        writeConsoleLog(vmId, "  cd [dir]       Navigate into virtual storage directory path")
                        writeConsoleLog(vmId, "  pwd            Show current absolute directory tree level")
                        writeConsoleLog(vmId, "  cat [file]     Print ASCII text payload to screen console")
                        writeConsoleLog(vmId, "  edit [file]    Launch visual overlay editor file creator")
                        writeConsoleLog(vmId, "  mkdir [dir]    Build folder sector descriptors")
                        writeConsoleLog(vmId, "  rm [file]      Erase target binary files from DB disks")
                        writeConsoleLog(vmId, "  neofetch       Superb hardware and OS ASCII display report")
                        writeConsoleLog(vmId, "  matrix         Initiate neon visual code rainfall screensaver")
                        writeConsoleLog(vmId, "  snake          Play active retro game directly inside grid")
                        writeConsoleLog(vmId, "  clear          Reset console visual lines")
                        writeConsoleLog(vmId, "  halt / exit    Turn off the Virtual Machine")
                    }
                    "ls", "dir" -> {
                        viewModelScope.launch {
                            val files = repository.allVirtualFilesSync(vmId)
                            val path = state.currentDirectory
                            writeConsoleLog(vmId, " Directory info for $path:")
                            val filtered = files.filter { it.filePath.startsWith(path) }
                            if (filtered.isEmpty()) {
                                writeConsoleLog(vmId, "  (Directory is empty)")
                            } else {
                                filtered.forEach { f ->
                                    val shortName = f.filePath.substringAfterLast("/")
                                    val execMarker = if (f.isExecutable) "*" else ""
                                    writeConsoleLog(vmId, "  %-20s  %6d Bytes  %s".format("$shortName$execMarker", f.fileSize, if (f.isExecutable) "BIN" else "TXT"))
                                }
                            }
                        }
                    }
                    "cd" -> {
                        val target = args.getOrNull(0) ?: "/home/user"
                        val newPath = when {
                            target == "/" -> "/"
                            target == ".." -> {
                                val pre = state.currentDirectory.substringBeforeLast("/")
                                if (pre.isEmpty()) "/" else pre
                            }
                            target.startsWith("/") -> target
                            else -> {
                                val end = if (state.currentDirectory.endsWith("/")) "" else "/"
                                "${state.currentDirectory}$end$target"
                            }
                        }
                        updateConsoleState(vmId) { it.copy(currentDirectory = newPath) }
                        writeConsoleLog(vmId, "Current working directory: $newPath")
                    }
                    "pwd" -> {
                        writeConsoleLog(vmId, state.currentDirectory)
                    }
                    "cat" -> {
                        val file = args.getOrNull(0)
                        if (file == null) {
                            writeConsoleLog(vmId, "Usage: cat [filename]")
                            return
                        }
                        viewModelScope.launch {
                            val absolutePath = getAbsolutePath(state.currentDirectory, file)
                            val vf = repository.getVirtualFile(vmId, absolutePath)
                            if (vf != null) {
                                vf.content.lines().forEach { writeConsoleLog(vmId, it) }
                            } else {
                                writeConsoleLog(vmId, "ERROR: File '$file' not found on system path.")
                            }
                        }
                    }
                    "edit" -> {
                        val file = args.getOrNull(0)
                        if (file == null) {
                            writeConsoleLog(vmId, "Usage: edit [filename]")
                            return
                        }
                        viewModelScope.launch {
                            val absolutePath = getAbsolutePath(state.currentDirectory, file)
                            val vf = repository.getVirtualFile(vmId, absolutePath)
                            val initialContent = vf?.content ?: ""
                            updateConsoleState(vmId) {
                                it.copy(
                                    isEditorMode = true,
                                    editorFilePath = absolutePath,
                                    editorContent = initialContent
                                )
                            }
                            writeConsoleLog(vmId, "Launching Visual Editor payload overlay...")
                        }
                    }
                    "mkdir" -> {
                        val dirName = args.getOrNull(0)
                        if (dirName == null) {
                            writeConsoleLog(vmId, "Usage: mkdir [directory_name]")
                            return
                        }
                        viewModelScope.launch {
                            val fullPath = getAbsolutePath(state.currentDirectory, dirName)
                            // Simulate folder by adding a dummy directory node
                            repository.saveVirtualFile(vmId, "$fullPath/.dir", "DIR_DESCRIPTOR")
                            writeConsoleLog(vmId, "Created directory index segment.")
                        }
                    }
                    "rm" -> {
                        val file = args.getOrNull(0)
                        if (file == null) {
                            writeConsoleLog(vmId, "Usage: rm [filename]")
                            return
                        }
                        viewModelScope.launch {
                            val absolutePath = getAbsolutePath(state.currentDirectory, file)
                            val vf = repository.getVirtualFile(vmId, absolutePath)
                            if (vf != null) {
                                repository.deleteVirtualFile(vmId, absolutePath)
                                writeConsoleLog(vmId, "File deleted from disk storage index.")
                            } else {
                                writeConsoleLog(vmId, "ERROR: Target file does not exist.")
                            }
                        }
                    }
                    "neofetch" -> {
                        val vmType = vms.value.find { it.id == vmId }
                        val blockGraphic = """
     .-''''-.       user@retro-virtual-vm
    /  _--_  \      OS: LiteOS 1.2 x86_64
   |  (    )  |     HOST: HyperVisor Custom Sandbox
   |   `---'  |     KERNEL: v5.10.4-embedded
    \        /      UPTIME: ${Random.nextInt(1, 48)} mins
     `-....-'       RAM: ${vmType?.ramMb ?: 512} MB Allocated
                    CORES: ${vmType?.cores ?: 1} Core Processor
                    STORAGE: /dev/sda1 (${vmType?.diskGb ?: 8} GB Virtual Drive)
"""
                        blockGraphic.lines().forEach { writeConsoleLog(vmId, it) }
                    }
                    "matrix" -> {
                        startMatrixEffect(vmId)
                    }
                    "snake" -> {
                        startSnakeGame(vmId)
                    }
                    "clear" -> {
                        updateConsoleState(vmId) { it.copy(logs = emptyList()) }
                    }
                    "halt", "exit" -> {
                        shutdownVM(vmId)
                    }
                    else -> {
                        writeConsoleLog(vmId, "sh: command not found: $cmd. Type 'help' for instructions.")
                    }
                }
            }
            "COSMICDOS" -> {
                val upperCmd = cmd.uppercase(Locale.ENGLISH)
                when (upperCmd) {
                    "HELP" -> {
                        writeConsoleLog(vmId, "Supported DOS commands:")
                        writeConsoleLog(vmId, "  DIR          List folder contents on directory root")
                        writeConsoleLog(vmId, "  TYPE [f]     Display the ascii character data contents of a file")
                        writeConsoleLog(vmId, "  CD [path]    Change active subdirectory path")
                        writeConsoleLog(vmId, "  MD [dir]     Make new subdirectory paths")
                        writeConsoleLog(vmId, "  DEL [f]      Erase target file assets")
                        writeConsoleLog(vmId, "  VER          Print operating platform core build versions")
                        writeConsoleLog(vmId, "  MEM          Display statistics on system memory allocation")
                        writeConsoleLog(vmId, "  BASIC        Launch the GW-styled Interactive BASIC Interpreter")
                        writeConsoleLog(vmId, "  SYS          Run diagnostic routines on MBR system file segments")
                        writeConsoleLog(vmId, "  CLS          Wipe monitor output buffers")
                        writeConsoleLog(vmId, "  EXIT / HALT  Terminate emulator processor signal")
                    }
                    "DIR" -> {
                        viewModelScope.launch {
                            val files = repository.allVirtualFilesSync(vmId)
                            writeConsoleLog(vmId, " Volume in drive C has no label.")
                            writeConsoleLog(vmId, " Directory of C:\\")
                            writeConsoleLog(vmId, "")
                            var totalBytes = 0
                            files.forEach { f ->
                                val cleanedName = f.filePath.substringAfterLast("\\").substringAfterLast("/").uppercase()
                                if (cleanedName.isNotEmpty() && !cleanedName.startsWith(".")) {
                                    writeConsoleLog(vmId, "%-16s  %8d Bytes".format(cleanedName, f.fileSize))
                                    totalBytes += f.fileSize
                                }
                            }
                            writeConsoleLog(vmId, "     ${files.size} File(s)       $totalBytes bytes")
                            writeConsoleLog(vmId, "                 2,143,485 bytes free")
                        }
                    }
                    "TYPE" -> {
                        val file = args.getOrNull(0)
                        if (file == null) {
                            writeConsoleLog(vmId, "Required filename argument missing.")
                            return
                        }
                        viewModelScope.launch {
                            val path = if (file.contains("\\")) file else "C:\\${file.uppercase()}"
                            val vf = repository.getVirtualFile(vmId, path)
                            if (vf != null) {
                                vf.content.lines().forEach { writeConsoleLog(vmId, it) }
                            } else {
                                writeConsoleLog(vmId, "File not found - $file")
                            }
                        }
                    }
                    "CD" -> {
                        val target = args.getOrNull(0) ?: "C:\\"
                        val formatted = if (target.startsWith("C:\\")) target else "C:\\${target.uppercase()}"
                        updateConsoleState(vmId) { it.copy(currentDirectory = formatted) }
                        writeConsoleLog(vmId, "Directory changed successfully.")
                    }
                    "MD" -> {
                        val dir = args.getOrNull(0)
                        if (dir == null) {
                            writeConsoleLog(vmId, "Directory name required.")
                            return
                        }
                        viewModelScope.launch {
                            repository.saveVirtualFile(vmId, "C:\\${dir.uppercase()}\\.dir", "DIR")
                            writeConsoleLog(vmId, "Directory partition compiled successfully.")
                        }
                    }
                    "DEL" -> {
                        val file = args.getOrNull(0)
                        if (file == null) {
                            writeConsoleLog(vmId, "Filename required.")
                            return
                        }
                        viewModelScope.launch {
                            repository.deleteVirtualFile(vmId, "C:\\${file.uppercase()}")
                            writeConsoleLog(vmId, "File deleted from block sector index.")
                        }
                    }
                    "VER" -> {
                        writeConsoleLog(vmId, "CosmicDOS Kernel Emulator [Version 6.22-Embedded]")
                        writeConsoleLog(vmId, "(C) Copyright 1989-2026 Cosmic Systems Inc.")
                    }
                    "MEM" -> {
                        val ram = vms.value.find { it.id == vmId }?.ramMb ?: 512
                        writeConsoleLog(vmId, "Memory Type        Total      Used      Free")
                        writeConsoleLog(vmId, "----------------  --------  --------  --------")
                        writeConsoleLog(vmId, "Conventional        640K        42K       598K")
                        writeConsoleLog(vmId, "Upper Memory        384K       112K       272K")
                        writeConsoleLog(vmId, "Extended (XMS)    %-6sM       16M      %-6sM".format(ram - 1, ram - 17))
                        writeConsoleLog(vmId, "----------------  --------  --------  --------")
                        writeConsoleLog(vmId, "Total Memory      %-6sM       17M      %-6sM".format(ram, ram - 17))
                        writeConsoleLog(vmId, "Largest executable program size: 598K")
                    }
                    "BASIC" -> {
                        updateConsoleState(vmId) {
                            it.copy(
                                isBasicMode = true,
                                basicPrograms = mutableMapOf()
                            )
                        }
                        writeConsoleLog(vmId, "Launching CosmicBASIC v2.1 Interpreter Engine...")
                        writeConsoleLog(vmId, "(C) Copyright 1982-2026 Microsoft/Cosmic Inc.")
                        writeConsoleLog(vmId, "Type 'LIST' to review code, 'RUN' to execute.")
                        writeConsoleLog(vmId, "Type 'SAVE \"PROG.BAS\"' or 'LOAD \"PROG.BAS\"'.")
                        writeConsoleLog(vmId, "Type 'SYSTEM' to return back to CosmicDOS CLI environments.")
                        writeConsoleLog(vmId, "1000 Bytes Free.")
                        writeConsoleLog(vmId, "OK")
                    }
                    "SYS" -> {
                        writeConsoleLog(vmId, "Running Disk Check Diagnostics...")
                        writeConsoleLog(vmId, "All logical FAT12 headers verified. No sector faults.")
                    }
                    "CLS" -> {
                        updateConsoleState(vmId) { it.copy(logs = emptyList()) }
                    }
                    "EXIT", "HALT" -> {
                        shutdownVM(vmId)
                    }
                    else -> {
                        writeConsoleLog(vmId, "Bad command or file name - $upperCmd")
                    }
                }
            }
        }
    }

    // GW-Style CosmicBASIC interactive sub-shell command interpreters
    private fun handleBasicShellCommand(vmId: Int, input: String) {
        val state = consoleStates[vmId] ?: return
        val parts = input.trim().split(" ", limit = 2)
        val firstWord = parts.getOrNull(0) ?: ""

        val lineNum = firstWord.toIntOrNull()
        if (lineNum != null) {
            // A line of code with number! Append to basic code maps
            val lineCode = parts.getOrNull(1)?.trim() ?: ""
            val programMap = state.basicPrograms
            if (lineCode.isEmpty()) {
                programMap.remove(lineNum)
            } else {
                programMap[lineNum] = lineCode
            }
            updateConsoleState(vmId) { it.copy(basicPrograms = programMap) }
            // Respond with prompt OK
            writeConsoleLog(vmId, "OK")
            return
        }

        // Basic compiler general inputs like LIST, RUN, SAVE, LOAD, SYSTEM
        val upperCmd = firstWord.uppercase(Locale.ENGLISH)
        when (upperCmd) {
            "LIST" -> {
                val programMap = state.basicPrograms
                if (programMap.isEmpty()) {
                    writeConsoleLog(vmId, "No lines loaded.")
                } else {
                    programMap.keys.sorted().forEach { k ->
                        writeConsoleLog(vmId, "$k ${programMap[k]}")
                    }
                }
                writeConsoleLog(vmId, "OK")
            }
            "NEW" -> {
                updateConsoleState(vmId) { it.copy(basicPrograms = mutableMapOf()) }
                writeConsoleLog(vmId, "OK")
            }
            "RUN" -> {
                val programMap = state.basicPrograms
                if (programMap.isEmpty()) {
                    writeConsoleLog(vmId, "Error: Basic workspace is empty. Write code first.")
                    writeConsoleLog(vmId, "OK")
                    return
                }
                // Construct single string block sorted by numbers
                val codeBlock = programMap.keys.sorted().map { num ->
                    "$num ${programMap[num]}"
                }.joinToString("\n")

                writeConsoleLog(vmId, "--- CosmicBASIC Interpreter execution: ---")
                val results = basicInterpreter.executeBasicCode(codeBlock)
                results.forEach { writeConsoleLog(vmId, " $it") }
                writeConsoleLog(vmId, "--- Program Finished OK ---")
                writeConsoleLog(vmId, "OK")
            }
            "SAVE" -> {
                val filenameArg = parts.getOrNull(1)?.trim() ?: "\"DEFAULT.BAS\""
                val cleanedName = filenameArg.replace("\"", "").uppercase()
                
                val programString = state.basicPrograms.keys.sorted().map { num ->
                    "$num ${state.basicPrograms[num]}"
                }.joinToString("\n")

                viewModelScope.launch {
                    val fullPath = "C:\\$cleanedName"
                    repository.saveVirtualFile(vmId, fullPath, programString)
                    writeConsoleLog(vmId, "Saved Basic code program successfully to disk [C:\\$cleanedName]")
                    writeConsoleLog(vmId, "OK")
                }
            }
            "LOAD" -> {
                val filenameArg = parts.getOrNull(1)?.trim() ?: "\"DEFAULT.BAS\""
                val cleanedName = filenameArg.replace("\"", "").uppercase()

                viewModelScope.launch {
                    val fullPath = "C:\\$cleanedName"
                    val file = repository.getVirtualFile(vmId, fullPath)
                    if (file == null) {
                        writeConsoleLog(vmId, "Error: File C:\\$cleanedName not found on disk.")
                        writeConsoleLog(vmId, "OK")
                        return@launch
                    }

                    // Parse program code lines back to map
                    val parsedProgram = mutableMapOf<Int, String>()
                    file.content.lines().forEach { line ->
                        val lineParts = line.trim().split(" ", limit = 2)
                        val num = lineParts.getOrNull(0)?.toIntOrNull()
                        val cod = lineParts.getOrNull(1) ?: ""
                        if (num != null) {
                            parsedProgram[num] = cod
                        }
                    }

                    updateConsoleState(vmId) { it.copy(basicPrograms = parsedProgram) }
                    writeConsoleLog(vmId, "Loaded Basic program [C:\\$cleanedName] successfully: ${parsedProgram.size} compile lines.")
                    writeConsoleLog(vmId, "OK")
                }
            }
            "SYSTEM" -> {
                updateConsoleState(vmId) { it.copy(isBasicMode = false) }
                writeConsoleLog(vmId, "C:\\>")
            }
            else -> {
                writeConsoleLog(vmId, "Syntax error - $upperCmd")
                writeConsoleLog(vmId, "OK")
            }
        }
    }

    // Helper functions for terminal logs writing
    private fun writeConsoleLog(vmId: Int, log: String) {
        val state = consoleStates[vmId] ?: return
        val updatedLogs = state.logs.toMutableList()
        updatedLogs.add(log)
        // Keep screen buffer lightweight but generous
        if (updatedLogs.size > 250) {
            updatedLogs.removeAt(0)
        }
        consoleStates[vmId] = state.copy(logs = updatedLogs)
    }

    private inline fun updateConsoleState(vmId: Int, crossinline update: (VMConsoleState) -> VMConsoleState) {
        val state = consoleStates[vmId] ?: return
        consoleStates[vmId] = update(state)
    }

    private fun getAbsolutePath(currentDir: String, targetFile: String): String {
        return when {
            targetFile.startsWith("/") -> targetFile
            currentDir == "/" -> "/$targetFile"
            else -> "$currentDir/$targetFile"
        }
    }

    // Visual matrix simulation triggers on terminal console
    private fun startMatrixEffect(vmId: Int) {
        stopMatrixEffect(vmId)
        updateConsoleState(vmId) { it.copy(isMatrixMode = true) }
        
        matrixJobs[vmId] = viewModelScope.launch {
            val glyphs = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ@#\$%&*+<>".toCharArray()
            writeConsoleLog(vmId, "Initializing Matrix screensaver. Press any keyboard key to break...")
            delay(1000)

            while (isActive) {
                // Generate simulated row of falling green matrix code
                val row = StringBuilder()
                for (i in 0 until 40) {
                    if (Random.nextFloat() > 0.7f) {
                        row.append(" ")
                    } else {
                        row.append(glyphs[Random.nextInt(glyphs.size)])
                    }
                    row.append(" ")
                }
                writeConsoleLog(vmId, row.toString())
                delay(120)
            }
        }
    }

    private fun stopMatrixEffect(vmId: Int) {
        matrixJobs[vmId]?.cancel()
        matrixJobs.remove(vmId)
        updateConsoleState(vmId) { it.copy(isMatrixMode = false) }
    }

    // Retro Snake Game logic inside absolute pure Monospace Shell
    private fun startSnakeGame(vmId: Int) {
        stopSnakeGame(vmId)
        val initialGame = SnakeGameState()
        updateConsoleState(vmId) { it.copy(snakeState = initialGame) }

        writeConsoleLog(vmId, "=========================================")
        writeConsoleLog(vmId, "      RETRO MONOSPACE SNAKE GAME         ")
        writeConsoleLog(vmId, "=========================================")
        writeConsoleLog(vmId, " Controls:")
        writeConsoleLog(vmId, "  - Tap Arrow Buttons below virtual pad,")
        writeConsoleLog(vmId, "  - Or type 'w' (up), 's' (down),")
        writeConsoleLog(vmId, "            'a' (left), 'd' (right).")
        writeConsoleLog(vmId, " Type 'exit' to terminate game session.")
        writeConsoleLog(vmId, "=========================================")

        snakeJobs[vmId] = viewModelScope.launch {
            delay(1200)
            while (isActive) {
                val state = consoleStates[vmId] ?: break
                val s = state.snakeState ?: break
                if (s.isGameOver) {
                    writeConsoleLog(vmId, "GAME OVER! Final Score: ${s.score}")
                    writeConsoleLog(vmId, "Type 'snake' to challenge again, or 'exit' back to CLI.")
                    stopSnakeGame(vmId)
                    break
                }

                // Update snake tick
                val currentHead = s.snake.first()
                val nextHead = Point(
                    (currentHead.x + s.direction.x + s.width) % s.width,
                    (currentHead.y + s.direction.y + s.height) % s.height
                )

                // Self Collision Check
                if (s.snake.contains(nextHead)) {
                    updateConsoleState(vmId) { it.copy(snakeState = s.copy(isGameOver = true)) }
                    continue
                }

                val newSnake = mutableListOf(nextHead)
                var newFood = s.food
                var newScore = s.score

                // Food Collision check
                if (nextHead == s.food) {
                    newSnake.addAll(s.snake)
                    newScore += 100
                    // Respawn food randomly
                    newFood = Point(Random.nextInt(s.width), Random.nextInt(s.height))
                } else {
                    newSnake.addAll(s.snake.dropLast(1))
                }

                val updatedGame = s.copy(
                    snake = newSnake,
                    food = newFood,
                    score = newScore
                )
                updateConsoleState(vmId) { it.copy(snakeState = updatedGame) }

                // Draw game board frame in console
                renderSnakeConsole(vmId, updatedGame)

                delay(300) // Snake speeds safely
            }
        }
    }

    private fun renderSnakeConsole(vmId: Int, s: SnakeGameState) {
        val board = Array(s.height) { CharArray(s.width) { ' ' } }
        // Draw food
        board[s.food.y][s.food.x] = '*'

        // Draw snake body
        s.snake.forEachIndexed { idx, point ->
            board[point.y][point.x] = if (idx == 0) 'O' else 'o'
        }

        val outputFrame = mutableListOf<String>()
        outputFrame.add("+" + "-".repeat(s.width) + "+")
        for (y in 0 until s.height) {
            val sb = StringBuilder("|")
            for (x in 0 until s.width) {
                sb.append(board[y][x])
            }
            sb.append("|")
            outputFrame.add(sb.toString())
        }
        outputFrame.add("+" + "-".repeat(s.width) + "+")
        outputFrame.add(" SCORE: ${s.score} | CONTROLS: W, A, S, D | EXIT TO QUIT")

        // Write Frame
        outputFrame.forEach { writeConsoleLog(vmId, it) }
    }

    private fun stopSnakeGame(vmId: Int) {
        snakeJobs[vmId]?.cancel()
        snakeJobs.remove(vmId)
        updateConsoleState(vmId) { it.copy(snakeState = null) }
    }

    // Graphical VM settings modifiers
    fun createVM(name: String, ramMb: Int, diskGb: Int, cores: Int, mountedIso: String?) {
        viewModelScope.launch {
            repository.createVM(name, ramMb, diskGb, cores, mountedIso)
        }
    }

    fun modifyVMSettings(vm: VirtualMachine) {
        viewModelScope.launch {
            repository.updateVM(vm)
        }
    }

    fun deleteVM(id: Int) {
        viewModelScope.launch {
            repository.deleteVM(id)
            if (selectedVmId.value == id) {
                selectedVmId.value = null
            }
        }
    }

    fun mountNewIso(vmId: Int, isoName: String) {
        viewModelScope.launch {
            repository.mountIso(vmId, isoName)
        }
    }

    fun ejectCurrentIso(vmId: Int) {
        viewModelScope.launch {
            repository.unmountIso(vmId)
        }
    }

    fun wipeVMDisk(vmId: Int) {
        viewModelScope.launch {
            val currentVM = vms.value.find { it.id == vmId } ?: return@launch
            repository.updateVM(currentVM.copy(
                isPartitioned = false,
                isFormatted = false,
                isBootable = false,
                installedOsType = null,
                powerStatus = "OFF"
            ))
            db.vmDao().deleteFilesByVm(vmId)
            
            // Flush active transient modes
            val s = consoleStates[vmId] ?: VMConsoleState()
            consoleStates[vmId] = s.copy(
                isBasicMode = false,
                isEditorMode = false,
                isMatrixMode = false,
                snakeState = null,
                logs = listOf("DISK FULLY INOCULATED AND ERASED. UNINSTALLED BARE METAL SYSTEM.")
            )
        }
    }

    // Save visual text editor content
    fun saveEditorContent(vmId: Int, content: String) {
        val state = consoleStates[vmId] ?: return
        viewModelScope.launch {
            repository.saveVirtualFile(vmId, state.editorFilePath, content)
            writeConsoleLog(vmId, "Saved changes to ${state.editorFilePath} successfully.")
            updateConsoleState(vmId) {
                it.copy(isEditorMode = false, editorFilePath = "", editorContent = "")
            }
        }
    }

    fun cancelEditor(vmId: Int) {
        writeConsoleLog(vmId, "Editor discarded without saving.")
        updateConsoleState(vmId) {
            it.copy(isEditorMode = false, editorFilePath = "", editorContent = "")
        }
    }

    suspend fun getVirtualFile(vmId: Int, filePath: String): VirtualFile? {
        return repository.getVirtualFile(vmId, filePath)
    }
}
