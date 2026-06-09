package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.VirtualMachine
import com.example.data.VirtualFile
import kotlinx.coroutines.isActive
import com.example.ui.Point
import com.example.ui.SnakeGameState
import com.example.ui.VMViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.random.Random

// Elegant Dark Design Theme Palette
val CyberDark = Color(0xFF1C1B1F)        // Theme background
val CyberGray = Color(0xFF2B2930)        // Container background
val CyberAccent = Color(0xFFD0BCFF)      // Elegant primary purple accent
val CyberTerminalBg = Color(0xFF121114)  // Slightly darker console background
val CyberTextGreen = Color(0xFF00FF41)   // Terminal text green
val CyberTextAmber = Color(0xFFCCC2DC)   // Elegant secondary text purple/gray
val CyberTextBlue = Color(0xFFEADDFF)    // Secondary container purple/lavender
val CyberCardBg = Color(0xFF211F26)      // Darker secondary card layout

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HyperVisorTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = CyberDark
                ) {
                    HyperVisorApp()
                }
            }
        }
    }
}

@Composable
fun HyperVisorTheme(content: @Composable () -> Unit) {
    val darkColorScheme = darkColorScheme(
        primary = CyberAccent,
        background = CyberDark,
        surface = CyberGray,
        onPrimary = Color(0xFF381E72),
        onBackground = Color(0xFFE6E1E5),
        onSurface = Color(0xFFE6E1E5)
    )
    MaterialTheme(
        colorScheme = darkColorScheme,
        content = content
    )
}

@Composable
fun HyperVisorApp(vmViewModel: VMViewModel = viewModel()) {
    val activeTab by vmViewModel.activeTab.collectAsState()
    val vms by vmViewModel.vms.collectAsState()
    val selectedVmId by vmViewModel.selectedVmId.collectAsState()

    var showCreateDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            HeaderSection(onAddVM = { showCreateDialog = true })
        },
        bottomBar = {
            CustomBottomNavigation(
                activeTab = activeTab,
                onTabSelected = { tab -> vmViewModel.activeTab.value = tab }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(CyberDark, CyberGray)
                    )
                )
        ) {
            when (activeTab) {
                "vms" -> {
                    VMListDashboard(
                        vms = vms,
                        onSelectVM = { id -> vmViewModel.selectVMForConsole(id) },
                        onTogglePower = { vm ->
                            if (vm.powerStatus == "ON") vmViewModel.shutdownVM(vm.id)
                            else vmViewModel.startVM(vm.id)
                        },
                        onDeleteVM = { id -> vmViewModel.deleteVM(id) },
                        onWipeDisk = { id -> vmViewModel.wipeVMDisk(id) },
                        onMountIso = { id, iso -> vmViewModel.mountNewIso(id, iso) },
                        onEjectIso = { id -> vmViewModel.ejectCurrentIso(id) },
                        availableISOs = vmViewModel.availableISOs
                    )
                }
                "console" -> {
                    if (selectedVmId == null || vms.none { it.id == selectedVmId }) {
                        NoVmSelectedScreen(vms, onSelect = { id -> vmViewModel.selectVMForConsole(id) })
                    } else {
                        val activeVM = vms.first { it.id == selectedVmId }
                        VMConsoleScreen(
                            vm = activeVM,
                            vmViewModel = vmViewModel
                        )
                    }
                }
                "iso_store" -> {
                    IsoStoreScreen(
                        availableISOs = vmViewModel.availableISOs,
                        vms = vms,
                        onMountToVm = { vmId, iso -> vmViewModel.mountNewIso(vmId, iso) }
                    )
                }
            }

            if (showCreateDialog) {
                CreateVMDialog(
                    availableISOs = vmViewModel.availableISOs,
                    onDismiss = { showCreateDialog = false },
                    onCreate = { name, ram, disk, cores, iso ->
                        vmViewModel.createVM(name, ram, disk, cores, iso)
                        showCreateDialog = false
                    }
                )
            }
        }
    }
}

@Composable
fun HeaderSection(onAddVM: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.Dns,
                contentDescription = "Hypervisor Logo",
                tint = CyberAccent,
                modifier = Modifier
                    .size(28.dp)
                    .testTag("hypervisor_logo")
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = "HyperVisor VM",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "Embedded Hardware Engine",
                    fontSize = 11.sp,
                    color = CyberAccent,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Button(
            onClick = onAddVM,
            colors = ButtonDefaults.buttonColors(containerColor = CyberAccent),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("create_vm_fab")
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = "Create VM",
                tint = Color(0xFF381E72),
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("Create VM", color = Color(0xFF381E72), fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
    }
}

@Composable
fun CustomBottomNavigation(activeTab: String, onTabSelected: (String) -> Unit) {
    NavigationBar(
        containerColor = CyberGray,
        tonalElevation = 8.dp,
        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        NavigationBarItem(
            selected = activeTab == "vms",
            onClick = { onTabSelected("vms") },
            icon = { Icon(Icons.Filled.Computer, contentDescription = "Dashboard") },
            label = { Text("Dashboard") },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = CyberAccent,
                selectedTextColor = Color(0xFFE6E1E5),
                indicatorColor = Color(0xFF4A4458),
                unselectedIconColor = Color(0xFFCAC4D0),
                unselectedTextColor = Color(0xFFCAC4D0)
            ),
            modifier = Modifier.testTag("nav_dashboard")
        )
        NavigationBarItem(
            selected = activeTab == "console",
            onClick = { onTabSelected("console") },
            icon = { Icon(Icons.Filled.Terminal, contentDescription = "Console Screen") },
            label = { Text("Console") },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = CyberAccent,
                selectedTextColor = Color(0xFFE6E1E5),
                indicatorColor = Color(0xFF4A4458),
                unselectedIconColor = Color(0xFFCAC4D0),
                unselectedTextColor = Color(0xFFCAC4D0)
            ),
            modifier = Modifier.testTag("nav_console")
        )
        NavigationBarItem(
            selected = activeTab == "iso_store",
            onClick = { onTabSelected("iso_store") },
            icon = { Icon(Icons.Filled.Album, contentDescription = "ISO Store") },
            label = { Text("ISO Library") },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = CyberAccent,
                selectedTextColor = Color(0xFFE6E1E5),
                indicatorColor = Color(0xFF4A4458),
                unselectedIconColor = Color(0xFFCAC4D0),
                unselectedTextColor = Color(0xFFCAC4D0)
            ),
            modifier = Modifier.testTag("nav_isos")
        )
    }
}

@Composable
fun VMListDashboard(
    vms: List<VirtualMachine>,
    onSelectVM: (Int) -> Unit,
    onTogglePower: (VirtualMachine) -> Unit,
    onDeleteVM: (Int) -> Unit,
    onWipeDisk: (Int) -> Unit,
    onMountIso: (Int, String) -> Unit,
    onEjectIso: (Int) -> Unit,
    availableISOs: List<Pair<String, String>>
) {
    if (vms.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.DeveloperBoard,
                    contentDescription = "Empty Dashboard",
                    tint = Color.Gray,
                    modifier = Modifier.size(64.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "No Virtual Hardware Configured",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Tap 'Create VM' on the upper header to declare a new hardware container box.",
                    fontSize = 13.sp,
                    color = Color.Gray,
                    textAlign = TextAlign.Center
                )
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item {
                Text(
                    text = "ACTIVATED HARDWARE CLUSTER",
                    fontSize = 11.sp,
                    color = Color.Gray,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.5.sp,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }

            items(vms, key = { it.id }) { vm ->
                VMHardwareCard(
                    vm = vm,
                    onSelect = { onSelectVM(vm.id) },
                    onTogglePower = { onTogglePower(vm) },
                    onDelete = { onDeleteVM(vm.id) },
                    onWipe = { onWipeDisk(vm.id) },
                    onMount = { onMountIso(vm.id, it) },
                    onEject = { onEjectIso(vm.id) },
                    availableISOs = availableISOs
                )
            }
        }
    }
}

@Composable
fun VMHardwareCard(
    vm: VirtualMachine,
    onSelect: () -> Unit,
    onTogglePower: () -> Unit,
    onDelete: () -> Unit,
    onWipe: () -> Unit,
    onMount: (String) -> Unit,
    onEject: () -> Unit,
    availableISOs: List<Pair<String, String>>
) {
    var showSettingsModal by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .border(
                width = 1.dp,
                color = if (vm.powerStatus == "ON") CyberAccent.copy(alpha = 0.5f) else Color(0xFF4A4458).copy(alpha = 0.3f),
                shape = RoundedCornerShape(28.dp)
            )
            .testTag("vm_card_${vm.id}"),
        colors = CardDefaults.cardColors(containerColor = CyberGray),
        shape = RoundedCornerShape(28.dp)
    ) {
        Column(modifier = Modifier.padding(24.dp)) {
            // Title Header Line
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = vm.name,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    
                    // Style status badge pill from the design guidelines
                    Box(
                        modifier = Modifier
                            .background(
                                color = if (vm.powerStatus == "ON") CyberAccent else Color(0xFFFFB4AB).copy(alpha = 0.15f),
                                shape = RoundedCornerShape(100.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = if (vm.powerStatus == "ON") "RUNNING" else "STOPPED",
                            fontSize = 9.sp,
                            color = if (vm.powerStatus == "ON") Color(0xFF381E72) else Color(0xFFFFB4AB),
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        )
                    }
                }

                Row {
                    IconButton(
                        onClick = { showSettingsModal = true },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Config Settings",
                            tint = Color(0xFF938F99),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Delete",
                            tint = Color(0xFFFFB4AB).copy(alpha = 0.8f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Spec Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                SpecIndicatorChip(
                    icon = Icons.Outlined.Memory,
                    label = "${vm.ramMb} MB RAM"
                )
                SpecIndicatorChip(
                    icon = Icons.Filled.HardDrive,
                    label = "${vm.diskGb} GB Disk"
                )
                SpecIndicatorChip(
                    icon = Icons.Outlined.Dns,
                    label = "${vm.cores} CPU Cores"
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Mounted ISO Indicator or Installed OS
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CyberDark.copy(alpha = 0.5f), shape = RoundedCornerShape(8.dp))
                    .padding(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "BOOT MEDIA DEVICE:",
                        fontSize = 10.sp,
                        color = Color.LightGray,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (vm.mountedIsoName != null) {
                        Box(
                            modifier = Modifier
                                .background(CyberAccent.copy(alpha = 0.15f), shape = RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                "ISO MOUNTED",
                                fontSize = 8.sp,
                                color = CyberAccent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Text(
                            "STANDALONE BOOT",
                            fontSize = 8.sp,
                            color = Color.Gray,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (vm.mountedIsoName != null) "💿 ${vm.mountedIsoName}" else "💾 Storage Drive (/dev/sda1)",
                    fontSize = 13.sp,
                    color = Color.White,
                    fontWeight = FontWeight.Medium
                )
                
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "OS FAMILY: " + (vm.installedOsType ?: "BARE METAL / UNINSTALLED"),
                    fontSize = 11.sp,
                    color = if (vm.isBootable) CyberAccent else Color.Gray,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Command Action Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onTogglePower,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (vm.powerStatus == "ON") Color(0xFFBA1A1A) else CyberAccent
                    ),
                    modifier = Modifier
                        .height(38.dp)
                        .testTag("power_button_${vm.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PowerSettingsNew,
                        contentDescription = "Power",
                        tint = if (vm.powerStatus == "ON") Color.White else Color(0xFF381E72),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (vm.powerStatus == "ON") "ACPI OFF" else "BOOT SYSTEM",
                        color = if (vm.powerStatus == "ON") Color.White else Color(0xFF381E72),
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }

                Button(
                    onClick = onSelect,
                    colors = ButtonDefaults.buttonColors(containerColor = CyberCardBg, contentColor = CyberAccent),
                    modifier = Modifier.height(38.dp)
                ) {
                    Text("OPEN MONITOR", fontSize = 12.sp, color = CyberAccent, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showSettingsModal) {
        VMSettingsDialog(
            vm = vm,
            availableISOs = availableISOs,
            onDismiss = { showSettingsModal = false },
            onMount = {
                onMount(it)
                showSettingsModal = false
            },
            onEject = {
                onEject()
                showSettingsModal = false
            },
            onWipe = {
                onWipe()
                showSettingsModal = false
            }
        )
    }
}

@Composable
fun SpecIndicatorChip(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .background(CyberDark.copy(alpha = 0.3f), shape = RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.LightGray)
        Spacer(modifier = Modifier.width(4.dp))
        Text(label, fontSize = 11.sp, color = Color.White)
    }
}

// Retro CRT Terminal layout
@Composable
fun VMConsoleScreen(
    vm: VirtualMachine,
    vmViewModel: VMViewModel
) {
    val state = vmViewModel.consoleStates[vm.id] ?: return
    var textInput by remember { mutableStateOf("") }
    val logsListState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    // Auto-scroll to lowest point on logs mutation
    LaunchedEffect(state.logs.size) {
        if (state.logs.isNotEmpty()) {
            logsListState.animateScrollToItem(state.logs.size - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        // Physical BIOS Bezel Console bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CyberGray, shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (vm.powerStatus == "ON") CyberAccent else Color(0xFFFFB4AB))
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = vm.name,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }

            // Power control inline
            Button(
                onClick = {
                    if (vm.powerStatus == "ON") vmViewModel.shutdownVM(vm.id)
                    else vmViewModel.startVM(vm.id)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (vm.powerStatus == "ON") Color(0xFFBA1A1A) else CyberAccent
                ),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier
                    .height(28.dp)
                    .minimumInteractiveComponentSize()
            ) {
                Text(
                    if (vm.powerStatus == "ON") "ACPI HALT" else "POWER ON",
                    fontSize = 10.sp,
                    color = if (vm.powerStatus == "ON") Color.White else Color(0xFF381E72),
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Output Display Box (CRT Bezel Emulator Frame)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(CyberTerminalBg)
                .border(width = 3.dp, color = CyberGray)
                .padding(8.dp)
        ) {
            if (vm.powerStatus == "OFF") {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Filled.PowerSettingsNew,
                            contentDescription = "Off",
                            tint = Color.DarkGray,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "SYSTEM POWER TERMINATED [HALTED]",
                            color = Color.Gray,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Boot the Virtual Core engine above.",
                            color = Color.DarkGray,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        )
                    }
                }
            } else if (state.isEditorMode) {
                // Inline Visual Text Editor mode overlay
                TerminalTextEditor(
                    filePath = state.editorFilePath,
                    initialContent = state.editorContent,
                    onSave = { updated -> vmViewModel.saveEditorContent(vm.id, updated) },
                    onCancel = { vmViewModel.cancelEditor(vm.id) }
                )
            } else if (vm.installedOsType == "PICODESKTOP" && vm.mountedIsoName == null) {
                // Interactive graphical desktop interface!
                PicoDesktopWorkspace(vm = vm, vmViewModel = vmViewModel)
            } else {
                // Normal Monospace Terminal Logs display stream
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = logsListState,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(state.logs) { logLine ->
                        val color = when {
                            logLine.startsWith("ERROR") || logLine.startsWith("CRITICAL") -> Color.Red
                            logLine.contains("SUCCESS") || logLine.contains("OK") -> CyberTextGreen
                            logLine.startsWith("[user@") || logLine.startsWith("C:\\>") -> CyberTextBlue
                            logLine.startsWith("===") || logLine.startsWith("---") -> CyberTextAmber
                            else -> Color.LightGray
                        }
                        Text(
                            text = logLine,
                            color = color,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }

        // Command Entry bar below monitor
        if (vm.powerStatus == "ON" && !state.isEditorMode && !(vm.installedOsType == "PICODESKTOP" && vm.mountedIsoName == null)) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CyberGray, shape = RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp))
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val pText = if (state.isBasicMode) "BASIC> " else if (state.currentDirectory.contains("\\")) "${state.currentDirectory}> " else "$ "
                Text(
                    text = pText,
                    color = CyberAccent,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )

                TextField(
                    value = textInput,
                    onValueChange = { textInput = it },
                    textStyle = androidx.compose.ui.text.TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        color = Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("terminal_input"),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    placeholder = {
                        Text(
                            "Type commands or run game controller...",
                            fontSize = 11.sp,
                            color = Color.Gray,
                            fontFamily = FontFamily.Monospace
                        )
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (textInput.isNotEmpty()) {
                                vmViewModel.handleTerminalInput(vm.id, textInput)
                                textInput = ""
                            }
                            focusManager.clearFocus()
                        }
                    ),
                    singleLine = true
                )

                IconButton(
                    onClick = {
                        if (textInput.isNotEmpty()) {
                            vmViewModel.handleTerminalInput(vm.id, textInput)
                            textInput = ""
                        }
                        focusManager.clearFocus()
                    },
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("submit_button")
                ) {
                    Icon(Icons.Filled.Send, contentDescription = "Execute", tint = CyberAccent)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Action Quick Assistant Bar (for handy VM interaction on screen!)
            Text(
                "INTERACTIVE COMMAND ASSISTANT:",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Gray,
                modifier = Modifier.padding(vertical = 4.dp)
            )

            val isoMounting = vm.mountedIsoName != null
            val shortcutList = if (isoMounting) {
                listOf(
                    Pair("1. partition fdisk", "fdisk"),
                    Pair("2. format mkfs", "mkfs"),
                    Pair("3. cp system binaries", "install"),
                    Pair("4. write bootloader", "bootloader"),
                    Pair("5. reboot system", "reboot")
                )
            } else if (vm.installedOsType == "COSMICDOS") {
                if (state.isBasicMode) {
                    listOf(
                        Pair("list program", "LIST"),
                        Pair("run interpreter", "RUN"),
                        Pair("save to disk", "SAVE \"DEMO.BAS\""),
                        Pair("load program", "LOAD \"DEMO.BAS\""),
                        Pair("exit basic", "SYSTEM")
                    )
                } else {
                    listOf(
                        Pair("dir contents", "DIR"),
                        Pair("sys health", "SYS"),
                        Pair("mem spec", "MEM"),
                        Pair("launch Basic", "BASIC"),
                        Pair("clear", "CLS")
                    )
                }
            } else {
                // LiteOS helpers
                listOf(
                    Pair("dir ls", "ls"),
                    Pair("doc manual", "cat /etc/welcome.txt"),
                    Pair("diagnostics 'neofetch'", "neofetch"),
                    Pair("matrix rain", "matrix"),
                    Pair("play 'snake'", "snake")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                shortcutList.forEach { pair ->
                    Box(
                        modifier = Modifier
                            .background(CyberGray, shape = RoundedCornerShape(4.dp))
                            .border(width = 1.dp, color = CyberAccent.copy(alpha = 0.3f), shape = RoundedCornerShape(4.dp))
                            .clickable {
                                vmViewModel.handleTerminalInput(vm.id, pair.second)
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text(pair.first, fontSize = 10.sp, color = CyberAccent, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Direction pad if game is playing
            if (state.snakeState != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    ArrowKeyboardVirtual(
                        onMove = { dir ->
                            vmViewModel.handleTerminalInput(vm.id, dir)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun ArrowKeyboardVirtual(onMove: (String) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = { onMove("up") },
            modifier = Modifier
                .size(40.dp)
                .background(CyberGray, RoundedCornerShape(8.dp))
                .border(1.dp, CyberAccent.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
        ) {
            Icon(Icons.Filled.ArrowUpward, contentDescription = "Up", tint = CyberAccent)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconButton(
                onClick = { onMove("left") },
                modifier = Modifier
                    .size(40.dp)
                    .background(CyberGray, RoundedCornerShape(8.dp))
                    .border(1.dp, CyberAccent.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
            ) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Left", tint = CyberAccent)
            }
            Spacer(modifier = Modifier.width(40.dp))
            IconButton(
                onClick = { onMove("right") },
                modifier = Modifier
                    .size(40.dp)
                    .background(CyberGray, RoundedCornerShape(8.dp))
                    .border(1.dp, CyberAccent.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
            ) {
                Icon(Icons.Filled.ArrowForward, contentDescription = "Right", tint = CyberAccent)
            }
        }

        IconButton(
            onClick = { onMove("down") },
            modifier = Modifier
                .size(40.dp)
                .background(CyberGray, RoundedCornerShape(8.dp))
                .border(1.dp, CyberAccent.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
        ) {
            Icon(Icons.Filled.ArrowDownward, contentDescription = "Down", tint = CyberAccent)
        }
    }
}

@Composable
fun NoVmSelectedScreen(vms: List<VirtualMachine>, onSelect: (Int) -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Terminal,
                contentDescription = "Empty Console",
                tint = Color.Gray,
                modifier = Modifier.size(64.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "No Monitor Feed Channel",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Select a configured Hardware Node below to stream BIOS console screens directly:",
                fontSize = 13.sp,
                color = Color.Gray,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))

            vms.forEach { vm ->
                Button(
                    onClick = { onSelect(vm.id) },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberCardBg),
                    modifier = Modifier
                        .fillMaxWidth(0.81f)
                        .padding(vertical = 4.dp)
                ) {
                    Text("📺 STREAM: ${vm.name}", color = CyberAccent, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// Fullscreen Virtual Terminal raw text file editor modifier
@Composable
fun TerminalTextEditor(
    filePath: String,
    initialContent: String,
    onSave: (String) -> Unit,
    onCancel: () -> Unit
) {
    var editorContent by remember { mutableStateOf(initialContent) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .border(width = 1.dp, color = CyberAccent)
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CyberAccent.copy(alpha = 0.15f))
                .padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "LITEOS FULLSCREEN TEXT EDITOR - $filePath",
                color = CyberAccent,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        TextField(
            value = editorContent,
            onValueChange = { editorContent = it },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("editor_text_area"),
            textStyle = androidx.compose.ui.text.TextStyle(
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                color = Color.Green
            ),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = CyberTerminalBg,
                unfocusedContainerColor = CyberTerminalBg,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent
            ),
            placeholder = {
                Text("(Write text cargo parameters here...)", fontFamily = FontFamily.Monospace, color = Color.DarkGray)
            }
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = { onSave(editorContent) },
                colors = ButtonDefaults.buttonColors(containerColor = CyberAccent),
                modifier = Modifier
                    .weight(1f)
                    .testTag("editor_save_button")
            ) {
                Text("SAVE & COMPILE TO HDD", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
            Button(
                onClick = onCancel,
                colors = ButtonDefaults.buttonColors(containerColor = Color.DarkGray),
                modifier = Modifier.weight(1f)
            ) {
                Text("DISCARD NOTES", color = Color.White, fontSize = 11.sp)
            }
        }
    }
}

// Gorgeous Graphical Desktop Shell interface for PicoDesktop ISO OS!
@Composable
fun PicoDesktopWorkspace(
    vm: VirtualMachine,
    vmViewModel: VMViewModel
) {
    var openReadme by remember { mutableStateOf(false) }
    var openCanvasPaint by remember { mutableStateOf(false) }
    var openStatsProfiler by remember { mutableStateOf(false) }

    // Coordinates of visual window cells to simulate floating desk frames
    var readmeOffset by remember { mutableStateOf(Offset(20f, 60f)) }
    var paintOffset by remember { mutableStateOf(Offset(80f, 150f)) }
    var statsOffset by remember { mutableStateOf(Offset(120f, 40f)) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF0F1E36), Color(0xFF030D1B))
                )
            )
            .border(width = 1.dp, color = Color(0xFF1E293B))
    ) {
        // Starfield matrix drawings
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = Random(42)
            for (i in 0..30) {
                val cx = r.nextFloat() * size.width
                val cy = r.nextFloat() * size.height
                val radius = r.nextFloat() * 2f + 1f
                drawCircle(color = Color.LightGray.copy(alpha = 0.4f), radius = radius, center = Offset(cx, cy))
            }
        }

        // Desktop Grid with retro 8bit Icons
        Column(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            PicoIcon(
                label = "ReadMe.txt",
                icon = Icons.Filled.Description,
                onClick = { openReadme = true }
            )
            PicoIcon(
                label = "Pixel Paint",
                icon = Icons.Filled.Brush,
                onClick = { openCanvasPaint = true }
            )
            PicoIcon(
                label = "System Health",
                icon = Icons.Filled.BarChart,
                onClick = { openStatsProfiler = true }
            )
        }

        // Floating Dialog Windows
        if (openReadme) {
            PicoFloatingWindow(
                title = "README_DESKTOP.TXT",
                offset = readmeOffset,
                onMove = { readmeOffset += it },
                onClose = { openReadme = false }
            ) {
                Text(
                    text = "Welcome to PicoDesktop v2.0!\n\nThis is a fully graphic microoperating system compiled from disk files.\n\nYou can move windows, paint custom grids, and review hardware gauges.",
                    color = Color.White,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        if (openCanvasPaint) {
            PicoFloatingWindow(
                title = "PIXEL_PAINT_STUDIO.PX",
                offset = paintOffset,
                onMove = { paintOffset += it },
                onClose = { openCanvasPaint = false }
            ) {
                // Interactive pixel paint canvas inside window
                PixelColorCanvasApp(vmId = vm.id, vmViewModel = vmViewModel)
            }
        }

        if (openStatsProfiler) {
            PicoFloatingWindow(
                title = "SYSTEM_INTEGRITY.EXE",
                offset = statsOffset,
                onMove = { statsOffset += it },
                onClose = { openStatsProfiler = false }
            ) {
                PicoStatsProfiler(vm = vm)
            }
        }

        // Bottom desk status bar launcher
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(32.dp)
                .background(Color(0xFF1E293B))
                .border(width = 1.dp, color = Color.White.copy(alpha = 0.1f)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .background(CyberAccent)
                    .fillMaxHeight()
                    .clickable {
                        openReadme = true
                        openCanvasPaint = true
                    }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Tv, contentDescription = "", tint = Color.Black, modifier = Modifier.size(12.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("C:\\PICO", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color.Black)
            }

            Text(
                text = "Mem: ${vm.ramMb}MB | CPU: 100% OK",
                fontSize = 10.sp,
                color = Color.LightGray,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
    }
}

@Composable
fun PicoIcon(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .background(Color(0xFF334155), shape = RoundedCornerShape(8.dp))
                .border(1.dp, Color.White.copy(alpha = 0.2f), shape = RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = CyberAccent, modifier = Modifier.size(24.dp))
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            fontSize = 10.sp,
            color = Color.White,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
fun PicoFloatingWindow(
    title: String,
    offset: Offset,
    onMove: (Offset) -> Unit,
    onClose: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .offset { IntOffset(offset.x.roundToInt(), offset.y.roundToInt()) }
            .width(230.dp)
            .background(Color(0xFF0F172A), shape = RoundedCornerShape(8.dp))
            .border(width = 2.dp, color = Color(0xFF334155), shape = RoundedCornerShape(8.dp))
    ) {
        Column {
            // Drag title bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E293B))
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            onMove(dragAmount)
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = CyberAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(16.dp)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.Red, modifier = Modifier.size(12.dp))
                }
            }

            // Window Content space
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp)
                    .background(CyberTerminalBg)
            ) {
                content()
            }
        }
    }
}

// Actual Color matrix paint creator inside PicoDesktop saving files to virtual disk DB
@Composable
fun PixelColorCanvasApp(vmId: Int, vmViewModel: VMViewModel) {
    val gridSize = 8
    var activeColorIndex by remember { mutableStateOf(1) } // Default color index
    val colorsList = listOf(Color.Black, Color.Red, Color.Green, Color.Blue, Color.Yellow, Color.White)

    // Grid states. Holds color indices 0..5
    val grid = remember { mutableStateListOf<Int>() }
    
    // Initialize empty grid if size matches
    LaunchedEffect(Unit) {
        if (grid.isEmpty()) {
            val fileSaved = vmViewModel.getVirtualFile(vmId, "/home/user/gallery/smiley.px")
            if (fileSaved != null && fileSaved.content.isNotEmpty()) {
                // Parse smiley grid from disk
                try {
                    val split = fileSaved.content.split(",")
                    split.forEach { 
                        val idx = it.trim().toIntOrNull() ?: 0
                        grid.add(idx)
                    }
                } catch(e: Exception) {
                    for (i in 0 until (gridSize * gridSize)) grid.add(0)
                }
            } else {
                for (i in 0 until (gridSize * gridSize)) grid.add(0)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Color selecting palette
        Row(
            modifier = Modifier.padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            colorsList.forEachIndexed { index, color ->
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .background(color)
                        .border(
                            width = if (activeColorIndex == index) 2.dp else 1.dp,
                            color = if (activeColorIndex == index) CyberAccent else Color.Gray,
                            shape = RoundedCornerShape(2.dp)
                        )
                        .clickable { activeColorIndex = index }
                )
            }
        }

        // Draw painting grid Box
        Box(
            modifier = Modifier
                .size(140.dp)
                .border(width = 1.dp, color = Color.Gray)
        ) {
            if (grid.size == gridSize * gridSize) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(gridSize),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(grid.size) { index ->
                        val colorIdx = grid[index]
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .background(colorsList[colorIdx])
                                .border(width = 0.5.dp, color = Color.DarkGray)
                                .clickable {
                                    grid[index] = activeColorIndex
                                }
                        )
                    }
                }
            } else {
                CircularProgressIndicator()
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Button(
            onClick = {
                val csvContent = grid.joinToString(",")
                vmViewModel.saveEditorContent(vmId, csvContent)
            },
            colors = ButtonDefaults.buttonColors(containerColor = CyberAccent),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
            modifier = Modifier
                .height(26.dp)
                .fillMaxWidth(0.9f)
        ) {
            Text("SAVE IMAGE TO HDD", fontSize = 9.sp, color = Color.Black, fontWeight = FontWeight.Bold)
        }
    }
}

// Gorgeous Dynamic Canvas Drawing Oscillograms for PicoDesktop Stats Windows
@Composable
fun PicoStatsProfiler(vm: VirtualMachine) {
    var rawValues = remember { mutableStateListOf<Float>() }

    // Tick oscillating processor charts
    LaunchedEffect(Unit) {
        while (isActive) {
            rawValues.add(Random.nextFloat() * 40f + 20f)
            if (rawValues.size > 20) {
                rawValues.removeAt(0)
            }
            delay(400)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(8.dp)
    ) {
        Text("CPU CORE UTILITY HISTOGRAM", color = Color.LightGray, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .background(Color.Black)
                .border(width = 1.dp, color = Color.DarkGray)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val points = rawValues.toList()
                if (points.isNotEmpty()) {
                    val stepX = size.width / 20f
                    for (i in 0 until points.size - 1) {
                        val x1 = i * stepX
                        val y1 = size.height - (points[i] / 100f * size.height)
                        val x2 = (i + 1) * stepX
                        val y2 = size.height - (points[i + 1] / 100f * size.height)
                        drawLine(
                            color = CyberAccent,
                            start = Offset(x1, y1),
                            end = Offset(x2, y2),
                            strokeWidth = 2f
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text("MEMORY ALLOCATION GAUGE", color = Color.LightGray, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 2.dp)
        ) {
            LinearProgressIndicator(
                progress = { 0.35f },
                color = CyberAccent,
                trackColor = Color.DarkGray,
                modifier = Modifier
                    .weight(1f)
                    .height(6.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("35%", color = Color.White, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
fun IsoStoreScreen(
    availableISOs: List<Pair<String, String>>,
    vms: List<VirtualMachine>,
    onMountToVm: (Int, String) -> Unit
) {
    var showMountSheetForIso by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(
            text = "💿 SECTOR ISO LIBRARY DEPOSITORY",
            fontSize = 11.sp,
            color = Color.Gray,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp
        )
        Spacer(modifier = Modifier.height(14.dp))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(availableISOs) { (isoName, description) ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = CyberCardBg)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Album, contentDescription = "", tint = CyberAccent, modifier = Modifier.size(24.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = isoName,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = description,
                            fontSize = 13.sp,
                            color = Color.LightGray,
                            lineHeight = 18.sp
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Button(
                            onClick = { showMountSheetForIso = isoName },
                            colors = ButtonDefaults.buttonColors(containerColor = CyberAccent),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.height(34.dp).testTag("mount_iso_${isoName.substringBefore(".")}")
                        ) {
                            Text("MOUNT DVD TO EMULATOR", fontSize = 11.sp, color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showMountSheetForIso != null) {
        MountIsoSelectorDialog(
            isoName = showMountSheetForIso!!,
            vms = vms,
            onDismiss = { showMountSheetForIso = null },
            onSelectVm = { vmId ->
                onMountToVm(vmId, showMountSheetForIso!!)
                showMountSheetForIso = null
            }
        )
    }
}

// Dialog selectors
@Composable
fun CreateVMDialog(
    availableISOs: List<Pair<String, String>>,
    onDismiss: () -> Unit,
    onCreate: (String, Int, Int, Int, String?) -> Unit
) {
    var name by remember { mutableStateOf("Retro Core Workspace") }
    var ram by remember { mutableFloatStateOf(512f) }
    var disk by remember { mutableFloatStateOf(8f) }
    var cores by remember { mutableIntStateOf(1) }
    var selectedIso by remember { mutableStateOf<String?>(availableISOs.first().first) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Assemble Hardware VM", fontWeight = FontWeight.Bold, color = Color.White) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("VM Name tag") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyberAccent,
                        focusedLabelColor = CyberAccent
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("add_vm_name_field")
                )

                // RAM Slider
                Column {
                    Text("Allocated RAM: ${ram.toInt()} MB", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Slider(
                        value = ram,
                        onValueChange = { ram = it },
                        valueRange = 256f..2048f,
                        steps = 7,
                        colors = SliderDefaults.colors(thumbColor = CyberAccent, activeTrackColor = CyberAccent)
                    )
                }

                // Disk Slider
                Column {
                    Text("Virtual Hard Drive: ${disk.toInt()} GB", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Slider(
                        value = disk,
                        onValueChange = { disk = it },
                        valueRange = 2f..32f,
                        steps = 15,
                        colors = SliderDefaults.colors(thumbColor = CyberAccent, activeTrackColor = CyberAccent)
                    )
                }

                // Cores Slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("CPU Core count:", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        (1..4).forEach { num ->
                            AssistChip(
                                onClick = { cores = num },
                                label = { Text(num.toString()) },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = if (cores == num) CyberAccent else CyberGray,
                                    labelColor = if (cores == num) Color.Black else Color.LightGray
                                )
                            )
                        }
                    }
                }

                // ISO Boot loader selection
                Column {
                    Text("Initial Boot Optical Disk (ISO):", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(6.dp))
                    availableISOs.forEach { (iso, _) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedIso = if (selectedIso == iso) null else iso }
                                .padding(vertical = 4.dp)
                        ) {
                            RadioButton(
                                selected = selectedIso == iso,
                                onClick = { selectedIso = if (selectedIso == iso) null else iso },
                                colors = RadioButtonDefaults.colors(selectedColor = CyberAccent)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(iso, color = Color.White, fontSize = 12.sp)
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedIso = null }
                            .padding(vertical = 4.dp)
                    ) {
                        RadioButton(
                            selected = selectedIso == null,
                            onClick = { selectedIso = null },
                            colors = RadioButtonDefaults.colors(selectedColor = CyberAccent)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("No ISO (Bare Metal Boot)", color = Color.LightGray, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name, ram.toInt(), disk.toInt(), cores, selectedIso) },
                colors = ButtonDefaults.buttonColors(containerColor = CyberAccent),
                modifier = Modifier.testTag("submit_create_vm")
            ) {
                Text("ASSEMBLE CONTAINER", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", color = Color.LightGray)
            }
        },
        containerColor = CyberGray
    )
}

@Composable
fun VMSettingsDialog(
    vm: VirtualMachine,
    availableISOs: List<Pair<String, String>>,
    onDismiss: () -> Unit,
    onMount: (String) -> Unit,
    onEject: () -> Unit,
    onWipe: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Hardware Bus Settings: ${vm.name}", fontWeight = FontWeight.Bold, color = Color.White) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Boot Priority details
                Text(
                    text = "Boot priority order: DVD-ROM optical driver matches ISO blocks if loaded. Hard disk sda boots if unmounted.",
                    color = Color.LightGray,
                    fontSize = 11.sp
                )

                // Mount selection
                Column {
                    Text("DVD-ROM MOUNT CONTROLS:", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    if (vm.mountedIsoName != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(CyberDark, shape = RoundedCornerShape(8.dp))
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(vm.mountedIsoName, color = Color.White, fontSize = 12.sp)
                            Button(
                                onClick = onEject,
                                colors = ButtonDefaults.buttonColors(containerColor = Color.Red.copy(alpha = 0.8f)),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(28.dp).minimumInteractiveComponentSize()
                            ) {
                                Text("EJECT", fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        availableISOs.forEach { (iso, _) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onMount(iso) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(iso, color = Color.LightGray, fontSize = 12.sp)
                                Icon(Icons.Filled.ArrowForward, contentDescription = "", tint = CyberAccent, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                HorizontalDivider(color = Color.DarkGray)

                // Critical Wipe / Hard Disk initialization
                Column {
                    Text(
                        "HARD DISK CONTROLLER (/dev/sda):",
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = onWipe,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Red.copy(alpha = 0.15f)),
                        modifier = Modifier.fillMaxWidth().testTag("wipe_disk_button")
                    ) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = Color.Red, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("FORMAT & WIPE PHYSICAL STORAGE", color = Color.Red, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("CLOSE", color = CyberAccent, fontWeight = FontWeight.Bold)
            }
        },
        containerColor = CyberGray
    )
}

@Composable
fun MountIsoSelectorDialog(
    isoName: String,
    vms: List<VirtualMachine>,
    onDismiss: () -> Unit,
    onSelectVm: (Int) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mount: $isoName", fontWeight = FontWeight.Bold, color = Color.White) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Select target Emulator Node to mount optical disk:", color = Color.LightGray, fontSize = 12.sp)

                if (vms.isEmpty()) {
                    Text("No VMs configured. Run VM setup first.", color = Color.Red, fontSize = 12.sp)
                }

                vms.forEach { vm ->
                    Button(
                        onClick = { onSelectVm(vm.id) },
                        colors = ButtonDefaults.buttonColors(containerColor = CyberCardBg),
                        modifier = Modifier.fillMaxWidth().testTag("mount_target_${vm.id}")
                    ) {
                        Text(vm.name, color = CyberAccent, fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", color = Color.LightGray)
            }
        },
        containerColor = CyberGray
    )
}

// Inline extension sizes for drawables
private val Icons.Filled.HardDrive: androidx.compose.ui.graphics.vector.ImageVector
    get() = Icons.Filled.Storage
