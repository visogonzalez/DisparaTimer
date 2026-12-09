import bluetooth
import network
import time
import socket
from micropython import const
import machine
from machine import Pin

r1=Pin(16,Pin.OUT)
r2=Pin(17,Pin.OUT)
led2= Pin("LED", Pin.OUT)
led2.on()
r1.off()
r2.on()


_IRQ_CENTRAL_CONNECT = const(1)
_IRQ_CENTRAL_DISCONNECT = const(2)
_IRQ_GATTS_WRITE = const(3)

_FLAG_WRITE = const(0x0008)
_FLAG_NOTIFY = const(0x0010)

_UART_UUID = bluetooth.UUID("6E400001-B5A3-F393-E0A9-E50E24DCCA9E")
_UART_RX_UUID = bluetooth.UUID("6E400002-B5A3-F393-E0A9-E50E24DCCA9E")
_UART_TX_UUID = bluetooth.UUID("6E400003-B5A3-F393-E0A9-E50E24DCCA9E")
_UART_CCCD_UUID = bluetooth.UUID("00002902-0000-1000-8000-00805f9b34fb")

_UART_SERVICE = (
    _UART_UUID,
    (
        (_UART_RX_UUID, _FLAG_WRITE),
        (_UART_TX_UUID, _FLAG_NOTIFY),
    ),
)

class PicoBLERX:
    def __init__(self, ble, name="disparatimer"):
        self._ble = ble
        self._ble.active(True)
        self._ble.irq(self._irq)
        ((self._rx_handle, self._tx_handle),) = self._ble.gatts_register_services((_UART_SERVICE,))
        self._connections = set()
        
        name_bytes = name.encode("utf-8")
        self._payload = b"\x02\x01\x06" + bytes([len(name_bytes) + 1, 0x09]) + name_bytes
        
        self._advertise()
        self.led = machine.Pin("LED", machine.Pin.OUT)

    def _irq(self, event, data):
        if event == _IRQ_CENTRAL_CONNECT:
            conn_handle, _, _ = data
            self._connections.add(conn_handle)
            self.led.on()
        elif event == _IRQ_CENTRAL_DISCONNECT:
            conn_handle, _, _ = data
            self._connections.discard(conn_handle)
            self.led.off()
            self._advertise()
        elif event == _IRQ_GATTS_WRITE:
            conn_handle, value_handle = data
            if value_handle == self._rx_handle:
                msg = self._ble.gatts_read(self._rx_handle).decode("utf-8", "ignore").strip()
                #print("Mensaje recibido:", msg)
                r1.toggle()
                r2.toggle()

    def _advertise(self, interval_us=500000):
        self._ble.gap_advertise(interval_us, adv_data=self._payload)

def ap_mode(ssid, password):
    # Disabling WiFI station interface, otherwise AP mode doesn't work
    # Now making our WiFi AP
    ap = network.WLAN(network.AP_IF)
    sta_if = network.WLAN(network.STA_IF)
    sta_if.active(False)
    ap.config(essid=ssid, password=password, pm = 0x111022)
    ap.active(True)

    while ap.active() == False:
        pass
    print('AP Mode Is Active, You can Now Connect')
    print('IP Address To Connect to:: ' + ap.ifconfig()[0])

    s2 = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    s2.bind(('0.0.0.0', 5005))
    s3 = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    s3.bind(('0.0.0.0', 6005))

    while True:
      data, addre = s2.recvfrom(1024)
      #print('Got a connection from %s' % str(addre))
      #print('Content = %s' % str(data))
      r1.toggle()
      r2.toggle()

ble = bluetooth.BLE()
PicoBLERX(ble)
ap_mode('DISPARA','DISPARAFILM')