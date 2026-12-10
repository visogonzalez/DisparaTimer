package com.ebookfrenzy.disparafilmtimer;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.content.Context;
import android.util.Log;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

public class BlePicoManager {
    private static final String TAG = "BlePicoManager";
    //private static final String TARGET_DEVICE_NAME = "DT-DISPARATIMER"; // Nombre de tu Pico 2 W

    private static final String prefijoNombre = "DT-";

    // UUIDs Nordic UART (NUS)
    private static final UUID UART_SERVICE_UUID = UUID.fromString("6E400001-B5A3-F393-E0A9-E50E24DCCA9E");
    private static final UUID UART_RX_CHAR_UUID = UUID.fromString("6E400002-B5A3-F393-E0A9-E50E24DCCA9E");

    private String targetPrefix;
    private boolean isScanning = false;

    // Interfaz para avisar a la Activity cuando esté listo
    public interface BleCallback {
        void onReadyToSend();
        void onDisconnected();
    }

    private final Context context;
    private final BluetoothLeScanner bleScanner;
    private final BleCallback callback;
    private BluetoothGatt bluetoothGatt;
    private BluetoothGattCharacteristic rxCharacteristic;

    public BlePicoManager(Context context, BleCallback callback) {
        this.context = context;
        this.callback = callback;
        BluetoothManager bluetoothManager = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter bluetoothAdapter = bluetoothManager.getAdapter();
        this.bleScanner = (bluetoothAdapter != null) ? bluetoothAdapter.getBluetoothLeScanner() : null;
    }

    @SuppressLint("MissingPermission")
    public void startAutoConnect() {
        if (bleScanner == null || isScanning) return;
        this.targetPrefix = prefijoNombre;
        isScanning = true;
        Log.d(TAG, "Escaneando dispositivos que empiecen por: " + prefijoNombre);
        bleScanner.startScan(scanCallback);
    }

    private final ScanCallback scanCallback = new ScanCallback() {
        @SuppressLint("MissingPermission")
        @Override
        public void onScanResult(int callbackType, ScanResult result) {
            BluetoothDevice device = result.getDevice();
            String deviceName = device.getName();

            // Comprobar si el nombre empieza por la cadena deseada
            if (deviceName != null && deviceName.startsWith(targetPrefix)) {
                Log.d(TAG, "Dispositivo encontrado: " + deviceName + " [" + device.getAddress() + "]");
                detenerEscaneo();
                conectarDispositivo(device);
            }
        }
    };

    @SuppressLint("MissingPermission")
    private void detenerEscaneo() {
        if (bleScanner != null && isScanning) {
            isScanning = false;
            bleScanner.stopScan(scanCallback);
        }
    }

    @SuppressLint("MissingPermission")
    private void conectarDispositivo(BluetoothDevice device) {
        Log.d(TAG, "Conectando a " + device.getName() + "...");
        // TRANSPORT_LE es vital para evitar errores de conexión en Android modernos
        bluetoothGatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE);
    }

    private final BluetoothGattCallback gattCallback = new BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        @Override
        public void onConnectionStateChange(BluetoothGatt gatt, int status, int newState) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                gatt.discoverServices();
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                rxCharacteristic = null;
                String deviceName =null;
                String deviceAddress = null;
                if (callback != null) callback.onDisconnected();
            }
        }

        @Override
        public void onServicesDiscovered(BluetoothGatt gatt, int status) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                BluetoothGattService uartService = gatt.getService(UART_SERVICE_UUID);
                if (uartService != null) {
                    rxCharacteristic = uartService.getCharacteristic(UART_RX_CHAR_UUID);
                    if (rxCharacteristic != null && callback != null) {
                        // Avisamos a la Activity que ya se puede enviar el mensaje
                        callback.onReadyToSend();
                    }
                }
            }
        }
    };

    @SuppressLint("MissingPermission")
    public void sendMessage(String message) {
        if (bluetoothGatt == null || rxCharacteristic == null) return;

        byte[] data = message.getBytes(StandardCharsets.UTF_8);

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            bluetoothGatt.writeCharacteristic(rxCharacteristic, data, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);
        } else {
            rxCharacteristic.setValue(data);
            rxCharacteristic.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);
            bluetoothGatt.writeCharacteristic(rxCharacteristic);
        }
        Log.d(TAG, "Mensaje RX enviado automáticamente: " + message);
    }

    @SuppressLint("MissingPermission")
    public String getConnectedDeviceName() {
        if (bluetoothGatt != null && bluetoothGatt.getDevice() != null) {
            String name = bluetoothGatt.getDevice().getName();
            return (name != null && !name.isEmpty()) ? name : "Dispositivo sin nombre";
        }
        return null; // No hay ningún dispositivo conectado
    }

    @SuppressLint("MissingPermission")
    public void close() {
        if (bleScanner != null) {
            bleScanner.stopScan(scanCallback);
        }
        if (bluetoothGatt != null) {
            bluetoothGatt.disconnect();
            bluetoothGatt.close();
            bluetoothGatt = null;
        }
    }
}