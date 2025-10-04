package com.example.bluetoothle

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.bluetoothle.ui.theme.BluetoothLETheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var mBluetoothAdapter: BluetoothAdapter? = null

    companion object {
        const val SCAN_PERIOD: Long = 5000
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val bluetoothManager: BluetoothManager = getSystemService(BluetoothManager::class.java)
        mBluetoothAdapter = bluetoothManager.adapter

        enableEdgeToEdge()
        setContent {
            BluetoothLETheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    // Show UI even without Bluetooth (demo mode for emulator)
                    ShowDevices(
                            bluetoothAdapter = mBluetoothAdapter,
                            modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}

class MyViewModel : ViewModel() {
    val scanResults = MutableLiveData<List<ScanResult>>(null)
    val fScanning = MutableLiveData<Boolean>(false)
    private val mResults = java.util.HashMap<String, ScanResult>()

    private val leScanCallback: ScanCallback =
            object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult) {
                    super.onScanResult(callbackType, result)
                    val device = result.device
                    val deviceAddress = device.address
                    mResults[deviceAddress] = result
                    Log.d("debug:", "Device address: $deviceAddress (${result.isConnectable})")
                }
            }

    @SuppressLint("MissingPermission")
    fun scanDevices(scanner: BluetoothLeScanner?) {
        viewModelScope.launch(Dispatchers.IO) {
            fScanning.postValue(true)

            if (scanner != null) {
                // Real Bluetooth scan
                val settings =
                        ScanSettings.Builder()
                                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                                .setReportDelay(0)
                                .build()
                scanner.startScan(null, settings, leScanCallback)
                delay(MainActivity.SCAN_PERIOD)
                scanner.stopScan(leScanCallback)
                scanResults.postValue(mResults.values.toList())
            } else {
                // Demo mode for emulator - simulate scan with delay
                Log.d("debug:", "Running in demo mode (no Bluetooth)")
                delay(MainActivity.SCAN_PERIOD)
                scanResults.postValue(emptyList())
            }

            fScanning.postValue(false)
        }
    }
}

@Composable
fun ShowDevices(
        bluetoothAdapter: BluetoothAdapter?,
        modifier: Modifier = Modifier,
        model: MyViewModel = viewModel()
) {
    val context = LocalContext.current
    val scanResults: List<ScanResult>? by model.scanResults.observeAsState(null)
    val isScanning: Boolean by model.fScanning.observeAsState(false)
    val isDemoMode = bluetoothAdapter == null

    // Permission launcher for Android 12+
    val permissionLauncher =
            rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { permissions ->
                val allGranted = permissions.values.all { it }
                if (allGranted) {
                    Log.d("debug:", "Permissions granted, starting scan")
                    val scanner = bluetoothAdapter?.bluetoothLeScanner
                    model.scanDevices(scanner)
                } else {
                    Log.d("debug:", "Permissions denied")
                }
            }

    fun requestPermissionsAndScan() {
        if (isDemoMode) {
            // Run in demo mode without permissions (emulator)
            Log.d("debug:", "Running in demo mode (emulator)")
            model.scanDevices(null)
            return
        }

        val requiredPermissions =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    arrayOf(
                            Manifest.permission.BLUETOOTH_SCAN,
                            Manifest.permission.BLUETOOTH_CONNECT,
                            Manifest.permission.ACCESS_FINE_LOCATION
                    )
                } else {
                    arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                }

        // Check if permissions are already granted
        val allPermissionsGranted =
                requiredPermissions.all { permission ->
                    context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
                }

        if (allPermissionsGranted) {
            val scanner = bluetoothAdapter?.bluetoothLeScanner
            model.scanDevices(scanner)
        } else {
            permissionLauncher.launch(requiredPermissions)
        }
    }

    Column(modifier = modifier.fillMaxSize().padding(16.dp)) {
        // Header
        Text(
                text = "Bluetooth LE Scanner",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(bottom = 16.dp)
        )

        // Demo mode warning
        if (isDemoMode) {
            Card(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    colors =
                            CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                            )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                            text = "⚠️ Demo Mode",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                            text =
                                    "Bluetooth not available (emulator). Test on a physical device for real scanning.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }

        // Scan Button
        Button(
                onClick = {
                    if (!isScanning) {
                        requestPermissionsAndScan()
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                enabled = !isScanning
        ) {
            if (isScanning) {
                CircularProgressIndicator(
                        modifier = Modifier.height(20.dp).padding(end = 8.dp),
                        color = MaterialTheme.colorScheme.onPrimary
                )
            }
            Text(text = if (isScanning) "Scanning..." else "Start Scan")
        }

        // Device List
        if (scanResults.isNullOrEmpty() && !isScanning) {
            Text(
                    text = "No devices found. Click 'Start Scan' to begin.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
            )
        } else {
            Text(
                    text = "Found Devices: ${scanResults?.size ?: 0}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(bottom = 8.dp)
            )

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                scanResults?.let { results -> items(results) { result -> DeviceCard(result) } }
            }
        }
    }
}

@SuppressLint("MissingPermission")
@Composable
fun DeviceCard(result: ScanResult) {
    Card(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            // Device Name
            Text(
                    text = result.device.name ?: "Unknown Device",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(4.dp))

            // Device Address
            Text(
                    text = "Address: ${result.device.address}",
                    style = MaterialTheme.typography.bodyMedium
            )

            // RSSI (Signal Strength)
            Text(
                    text = "RSSI: ${result.rssi} dBm",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Connectable Status
            Text(
                    text = "Connectable: ${if (result.isConnectable) "Yes" else "No"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // TX Power Level
            val txPower = result.txPower
            if (txPower != ScanResult.TX_POWER_NOT_PRESENT) {
                Text(
                        text = "TX Power: $txPower dBm",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Primary PHY
            val primaryPhy =
                    when (result.primaryPhy) {
                        1 -> "1M"
                        2 -> "2M"
                        3 -> "Coded"
                        else -> "Unknown"
                    }
            Text(
                    text = "Primary PHY: $primaryPhy",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Secondary PHY (if used)
            if (result.secondaryPhy != ScanResult.PHY_UNUSED) {
                val secondaryPhy =
                        when (result.secondaryPhy) {
                            1 -> "1M"
                            2 -> "2M"
                            3 -> "Coded"
                            else -> "Unknown"
                        }
                Text(
                        text = "Secondary PHY: $secondaryPhy",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Data Status
            val dataStatus =
                    when (result.dataStatus) {
                        ScanResult.DATA_COMPLETE -> "Complete"
                        ScanResult.DATA_TRUNCATED -> "Truncated"
                        else -> "Unknown"
                    }
            Text(
                    text = "Data Status: $dataStatus",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Advertising SID (if present)
            if (result.advertisingSid != ScanResult.SID_NOT_PRESENT) {
                Text(
                        text = "Advertising SID: ${result.advertisingSid}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Periodic Advertising Interval (if present)
            if (result.periodicAdvertisingInterval != ScanResult.PERIODIC_INTERVAL_NOT_PRESENT) {
                Text(
                        text = "Periodic Interval: ${result.periodicAdvertisingInterval} * 1.25ms",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Timestamp
            val timestampSeconds = result.timestampNanos / 1_000_000_000
            Text(
                    text = "Timestamp: ${timestampSeconds}s",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Scan Record - Service UUIDs
            result.scanRecord?.let { scanRecord ->
                val serviceUuids = scanRecord.serviceUuids
                if (!serviceUuids.isNullOrEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                            text = "Services: ${serviceUuids.size}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                    )
                    serviceUuids.take(3).forEach { uuid ->
                        Text(
                                text = "  • ${uuid}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (serviceUuids.size > 3) {
                        Text(
                                text = "  ... and ${serviceUuids.size - 3} more",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Manufacturer Data
                val manufacturerData = scanRecord.manufacturerSpecificData
                if (manufacturerData != null && manufacturerData.size() > 0) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                            text = "Manufacturer Data:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                    )
                    for (i in 0 until manufacturerData.size()) {
                        val manufacturerId = manufacturerData.keyAt(i)
                        val data = manufacturerData.valueAt(i)
                        val dataHex = data.joinToString(" ") { byte -> "%02X".format(byte) }
                        Text(
                                text = "  ID: $manufacturerId - $dataHex",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
