package net.yura.ios.bluetooth;

import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import apple.c.Globals;
import apple.corebluetooth.CBATTRequest;
import apple.corebluetooth.CBCentralManager;
import apple.corebluetooth.CBCharacteristic;
import apple.corebluetooth.CBL2CAPChannel;
import apple.corebluetooth.CBMutableCharacteristic;
import apple.corebluetooth.CBMutableService;
import apple.corebluetooth.CBPeripheral;
import apple.corebluetooth.CBPeripheralManager;
import apple.corebluetooth.CBService;
import apple.corebluetooth.CBUUID;
import apple.corebluetooth.c.CoreBluetooth;
import apple.corebluetooth.enums.CBATTError;
import apple.corebluetooth.enums.CBAttributePermissions;
import apple.corebluetooth.enums.CBCharacteristicProperties;
import apple.corebluetooth.enums.CBManagerState;
import apple.corebluetooth.enums.CBPeripheralState;
import apple.corebluetooth.protocol.CBCentralManagerDelegate;
import apple.corebluetooth.protocol.CBPeripheralDelegate;
import apple.corebluetooth.protocol.CBPeripheralManagerDelegate;
import apple.foundation.NSArray;
import apple.foundation.NSData;
import apple.foundation.NSDate;
import apple.foundation.NSDictionary;
import apple.foundation.NSError;
import apple.foundation.NSInputStream;
import apple.foundation.NSMutableDictionary;
import apple.foundation.NSNumber;
import apple.foundation.NSOutputStream;
import apple.foundation.NSRunLoop;
import apple.foundation.NSUserDefaults;
import apple.foundation.c.Foundation;
import apple.foundation.enums.NSStreamStatus;
import apple.opaque.dispatch_queue_t;
import apple.uikit.UIDevice;
import org.moe.natj.general.ptr.BytePtr;
import org.moe.natj.general.ptr.impl.PtrFactory;

/**
 * {@link BLETransport} implemented with CoreBluetooth through the Multi-OS Engine bindings.
 * <p>
 * The app's Info.plist needs <code>NSBluetoothAlwaysUsageDescription</code>, L2CAP channels need iOS 11.
 * <p>
 * All CoreBluetooth delegate callbacks run on a private serial dispatch queue, the {@link BLETransport.Listener} is
 * called from a separate Java thread so the stack can block without stopping CoreBluetooth. Each L2CAP channel has its
 * own thread that owns the channel's NSStreams and runs them on its run loop.
 */
public class CoreBluetoothTransport implements BLETransport {

    private static final String ADDRESS_KEY = "net.yura.ios.bluetooth.address";

    private static final int STATE_TIMEOUT = 10 * 1000;

    private static final int CALLBACK_TIMEOUT = 15 * 1000;

    private final Object lock = new Object();

    private final Object publishLock = new Object();

    private final ExecutorService callbacks = Executors.newSingleThreadExecutor();

    private final CentralDelegate centralDelegate = new CentralDelegate();

    private final PeripheralManagerDelegate peripheralManagerDelegate = new PeripheralManagerDelegate();

    private final PeripheralDelegate peripheralDelegate = new PeripheralDelegate();

    private final Map<String, Peer> peers = new HashMap<String, Peer>();

    private final Map<Integer, Boolean> published = new HashMap<Integer, Boolean>();

    private Listener listener;

    private dispatch_queue_t queue;

    private CBCentralManager central;

    private CBPeripheralManager peripheralManager;

    private CBUUID bridgeUUID;

    private CBUUID deviceInfoUUID;

    private long localAddress;

    private String localName;

    private long centralState = CBManagerState.Unknown;

    private long peripheralState = CBManagerState.Unknown;

    private byte[] deviceInfo;

    private CBMutableService service;

    private boolean serviceAdded;

    private boolean addServiceDone;

    private NSError addServiceError;

    private boolean advertisingDone;

    private NSError advertisingError;

    private boolean publishDone;

    private int publishPSM;

    private NSError publishError;

    private interface Condition {
        boolean done();
    }

    private static class Peer {
        final String id;
        final Object operationLock = new Object();
        CBPeripheral peripheral;
        boolean connectDone;
        NSError connectError;
        boolean servicesDone;
        boolean characteristicsDone;
        NSError discoverError;
        CBCharacteristic deviceInfo;
        boolean readDone;
        NSError readError;
        byte[] value;
        boolean openDone;
        NSError openError;
        CBL2CAPChannel openedChannel;
        int channels;

        Peer(String id) {
            this.id = id;
        }
    }

    // ---------------------- BLETransport

    public void open(Listener listener) throws IOException {
        String version = UIDevice.currentDevice().systemVersion();
        if (Integer.parseInt(version.split("\\.")[0]) < 11) {
            throw new IOException("L2CAP channels need iOS 11, this is iOS " + version);
        }
        this.listener = listener;
        localAddress = loadAddress();
        localName = UIDevice.currentDevice().name();
        bridgeUUID = CBUUID.UUIDWithString(Jsr82Wire.BRIDGE_SERVICE_UUID);
        deviceInfoUUID = CBUUID.UUIDWithString(Jsr82Wire.DEVICE_INFO_CHARACTERISTIC_UUID);
        queue = Globals.dispatch_queue_create("net.yura.ios.bluetooth", null);
        central = CBCentralManager.alloc().initWithDelegateQueue(centralDelegate, queue);
        central.setDelegate(centralDelegate);
        peripheralManager = CBPeripheralManager.alloc().initWithDelegateQueue(peripheralManagerDelegate, queue);
        peripheralManager.setDelegate(peripheralManagerDelegate);
        await(new Condition() {
            public boolean done() {
                return centralState != CBManagerState.Unknown && centralState != CBManagerState.Resetting
                        && peripheralState != CBManagerState.Unknown && peripheralState != CBManagerState.Resetting;
            }
        }, STATE_TIMEOUT, "Bluetooth state");
        synchronized (lock) {
            if (centralState == CBManagerState.Unsupported || peripheralState == CBManagerState.Unsupported) {
                throw new IOException("Bluetooth LE is not supported on this device");
            }
            if (centralState == CBManagerState.Unauthorized || peripheralState == CBManagerState.Unauthorized) {
                throw new IOException("Bluetooth is not authorized, the app needs NSBluetoothAlwaysUsageDescription and the user must allow it");
            }
        }
    }

    public void close() {
        List<Peer> all;
        synchronized (lock) {
            all = new ArrayList<Peer>(peers.values());
            peers.clear();
        }
        if (central != null) {
            central.stopScan();
            for (Peer peer : all) {
                if (peer.peripheral != null) {
                    central.cancelPeripheralConnection(peer.peripheral);
                }
            }
        }
        if (peripheralManager != null) {
            peripheralManager.stopAdvertising();
            peripheralManager.removeAllServices();
            synchronized (lock) {
                for (Integer psm : published.keySet()) {
                    peripheralManager.unpublishL2CAPChannel((char) psm.intValue());
                }
                published.clear();
            }
        }
        callbacks.shutdown();
    }

    public boolean isPoweredOn() {
        synchronized (lock) {
            return centralState == CBManagerState.PoweredOn && peripheralState == CBManagerState.PoweredOn;
        }
    }

    public long getLocalAddress() {
        return localAddress;
    }

    public String getLocalName() {
        return localName;
    }

    /**
     * A random locally administered unicast address, saved so the device keeps it.
     */
    private static long loadAddress() {
        NSUserDefaults defaults = NSUserDefaults.standardUserDefaults();
        String hex = defaults.stringForKey(ADDRESS_KEY);
        if (hex == null) {
            long address = (new SecureRandom().nextLong() & 0xFCFFFFFFFFFFL) | 0x020000000000L;
            hex = Long.toHexString(address);
            defaults.setObjectForKey(hex, ADDRESS_KEY);
            defaults.synchronize();
        }
        return Long.parseLong(hex, 16);
    }

    public int publishChannel(boolean secure) throws IOException {
        synchronized (publishLock) {
            synchronized (lock) {
                publishDone = false;
                publishError = null;
            }
            peripheralManager.publishL2CAPChannelWithEncryption(secure);
            await(new Condition() {
                public boolean done() {
                    return publishDone;
                }
            }, CALLBACK_TIMEOUT, "publish L2CAP channel");
            synchronized (lock) {
                check(publishError, "publish L2CAP channel");
                published.put(Integer.valueOf(publishPSM), Boolean.valueOf(secure));
                return publishPSM;
            }
        }
    }

    public void unpublishChannel(int psm) {
        synchronized (lock) {
            published.remove(Integer.valueOf(psm));
        }
        peripheralManager.unpublishL2CAPChannel((char) psm);
    }

    @SuppressWarnings("unchecked")
    public void setDeviceInfo(byte[] value) throws IOException {
        synchronized (publishLock) {
            synchronized (lock) {
                deviceInfo = value.clone();
                if (serviceAdded) {
                    return;
                }
                addServiceDone = false;
                addServiceError = null;
            }
            // no value, so every read comes to peripheralManagerDidReceiveReadRequest and gets the current info
            CBMutableCharacteristic characteristic = CBMutableCharacteristic.alloc().initWithTypePropertiesValuePermissions(deviceInfoUUID,
                    CBCharacteristicProperties.Read, null, CBAttributePermissions.Readable);
            service = CBMutableService.alloc().initWithTypePrimary(bridgeUUID, true);
            service.setCharacteristics((NSArray<CBCharacteristic>) NSArray.arrayWithObject(characteristic));
            peripheralManager.addService(service);
            await(new Condition() {
                public boolean done() {
                    return addServiceDone;
                }
            }, CALLBACK_TIMEOUT, "add GATT service");
            synchronized (lock) {
                check(addServiceError, "add GATT service");
                serviceAdded = true;
            }
        }
    }

    @SuppressWarnings("unchecked")
    public void setAdvertising(boolean advertise) throws IOException {
        if (!advertise) {
            peripheralManager.stopAdvertising();
            return;
        }
        synchronized (lock) {
            advertisingDone = false;
            advertisingError = null;
        }
        NSMutableDictionary<String, Object> data = (NSMutableDictionary<String, Object>) NSMutableDictionary.dictionary();
        data.setObjectForKey(NSArray.arrayWithObject(bridgeUUID), CoreBluetooth.CBAdvertisementDataServiceUUIDsKey());
        data.setObjectForKey(localName, CoreBluetooth.CBAdvertisementDataLocalNameKey());
        peripheralManager.startAdvertising(data);
        await(new Condition() {
            public boolean done() {
                return advertisingDone;
            }
        }, CALLBACK_TIMEOUT, "start advertising");
        synchronized (lock) {
            check(advertisingError, "start advertising");
        }
    }

    @SuppressWarnings("unchecked")
    public void startScan() throws IOException {
        if (!isPoweredOn()) {
            throw new IOException("Bluetooth is off");
        }
        central.scanForPeripheralsWithServicesOptions((NSArray<CBUUID>) NSArray.arrayWithObject(bridgeUUID),
                (NSDictionary<String, ?>) NSDictionary.dictionaryWithObjectForKey(NSNumber.numberWithBool(false),
                        CoreBluetooth.CBCentralManagerScanOptionAllowDuplicatesKey()));
    }

    public void stopScan() {
        central.stopScan();
    }

    public byte[] readDeviceInfo(String peerId, int timeout) throws IOException {
        final Peer peer = peer(peerId);
        synchronized (peer.operationLock) {
            try {
                connect(peer, timeout);
                CBCharacteristic characteristic = discoverDeviceInfo(peer, timeout);
                synchronized (lock) {
                    peer.readDone = false;
                    peer.readError = null;
                }
                peer.peripheral.readValueForCharacteristic(characteristic);
                await(new Condition() {
                    public boolean done() {
                        return peer.readDone;
                    }
                }, timeout, "read device info");
                synchronized (lock) {
                    check(peer.readError, "read device info");
                    return peer.value;
                }
            }
            finally {
                disconnectIfIdle(peer);
            }
        }
    }

    public BLEChannel openChannel(String peerId, int psm, int timeout) throws IOException {
        final Peer peer = peer(peerId);
        synchronized (peer.operationLock) {
            boolean opened = false;
            try {
                connect(peer, timeout);
                synchronized (lock) {
                    peer.openDone = false;
                    peer.openError = null;
                    peer.openedChannel = null;
                }
                peer.peripheral.openL2CAPChannel((char) psm);
                await(new Condition() {
                    public boolean done() {
                        return peer.openDone;
                    }
                }, timeout, "open L2CAP channel");
                CBL2CAPChannel channel;
                synchronized (lock) {
                    check(peer.openError, "open L2CAP channel");
                    channel = peer.openedChannel;
                    if (channel == null) {
                        throw new IOException("open L2CAP channel failed");
                    }
                    peer.channels++;
                }
                opened = true;
                return new StreamChannel(channel, peerId, false, new Runnable() {
                    public void run() {
                        synchronized (lock) {
                            peer.channels--;
                        }
                        disconnectIfIdle(peer);
                    }
                });
            }
            finally {
                if (!opened) {
                    disconnectIfIdle(peer);
                }
            }
        }
    }

    // ---------------------- helpers

    private Peer peer(String peerId) throws IOException {
        synchronized (lock) {
            Peer peer = peers.get(peerId);
            if (peer != null && peer.peripheral != null) {
                return peer;
            }
        }
        throw new IOException("Unknown device " + peerId);
    }

    private void connect(final Peer peer, int timeout) throws IOException {
        if (peer.peripheral.state() == CBPeripheralState.Connected) {
            return;
        }
        synchronized (lock) {
            peer.connectDone = false;
            peer.connectError = null;
        }
        central.connectPeripheralOptions(peer.peripheral, null);
        try {
            await(new Condition() {
                public boolean done() {
                    return peer.connectDone;
                }
            }, timeout, "connect");
        }
        catch (IOException e) {
            central.cancelPeripheralConnection(peer.peripheral);
            throw e;
        }
        synchronized (lock) {
            check(peer.connectError, "connect");
        }
    }

    @SuppressWarnings("unchecked")
    private CBCharacteristic discoverDeviceInfo(final Peer peer, int timeout) throws IOException {
        synchronized (lock) {
            if (peer.deviceInfo != null) {
                return peer.deviceInfo;
            }
            peer.servicesDone = false;
            peer.discoverError = null;
        }
        peer.peripheral.setDelegate(peripheralDelegate);
        peer.peripheral.discoverServices((NSArray<CBUUID>) NSArray.arrayWithObject(bridgeUUID));
        await(new Condition() {
            public boolean done() {
                return peer.servicesDone;
            }
        }, timeout, "discover services");
        CBService bridge = null;
        synchronized (lock) {
            check(peer.discoverError, "discover services");
            NSArray<? extends CBService> services = peer.peripheral.services();
            for (int i = 0; services != null && i < services.count(); i++) {
                if (isUUID(services.objectAtIndex(i).UUID(), Jsr82Wire.BRIDGE_SERVICE_UUID)) {
                    bridge = services.objectAtIndex(i);
                }
            }
            if (bridge == null) {
                throw new IOException("No JSR-82 service on device");
            }
            peer.characteristicsDone = false;
        }
        peer.peripheral.discoverCharacteristicsForService((NSArray<CBUUID>) NSArray.arrayWithObject(deviceInfoUUID), bridge);
        await(new Condition() {
            public boolean done() {
                return peer.characteristicsDone;
            }
        }, timeout, "discover characteristics");
        synchronized (lock) {
            check(peer.discoverError, "discover characteristics");
            if (peer.deviceInfo == null) {
                throw new IOException("No JSR-82 device info on device");
            }
            return peer.deviceInfo;
        }
    }

    private void disconnectIfIdle(Peer peer) {
        synchronized (lock) {
            if (peer.channels > 0) {
                return;
            }
        }
        central.cancelPeripheralConnection(peer.peripheral);
    }

    private void await(Condition condition, long timeout, String what) throws IOException {
        long end = System.currentTimeMillis() + timeout;
        synchronized (lock) {
            while (!condition.done()) {
                long left = end - System.currentTimeMillis();
                if (left <= 0) {
                    throw new InterruptedIOException(what + " timed out");
                }
                try {
                    lock.wait(left);
                }
                catch (InterruptedException e) {
                    throw new InterruptedIOException(what + " interrupted");
                }
            }
        }
    }

    private static void check(NSError error, String what) throws IOException {
        if (error != null) {
            throw new IOException(what + " failed: " + error.localizedDescription() + " (" + error.code() + ")");
        }
    }

    private static boolean isUUID(CBUUID uuid, String value) {
        return uuid != null && value.equalsIgnoreCase(uuid.UUIDString());
    }

    private static byte[] toBytes(NSData data) {
        if (data == null) {
            return null;
        }
        int length = (int) data.length();
        BytePtr buffer = PtrFactory.newByteArray(length);
        data.getBytesLength(buffer, length);
        return buffer.toByteArray(length);
    }

    private static NSData toNSData(byte[] bytes, int offset) {
        byte[] slice = new byte[bytes.length - offset];
        System.arraycopy(bytes, offset, slice, 0, slice.length);
        return NSData.dataWithBytesLength(PtrFactory.newByteArray(slice), slice.length);
    }

    private void callback(Runnable runnable) {
        try {
            callbacks.execute(runnable);
        }
        catch (RuntimeException e) {
            // closed
        }
    }

    private Peer peerFor(CBPeripheral peripheral) {
        String id = peripheral.identifier().UUIDString();
        Peer peer = peers.get(id);
        if (peer == null) {
            peer = new Peer(id);
            peers.put(id, peer);
        }
        peer.peripheral = peripheral;
        return peer;
    }

    // ---------------------- CoreBluetooth delegates, called on the dispatch queue

    private class CentralDelegate implements CBCentralManagerDelegate {

        public void centralManagerDidUpdateState(CBCentralManager manager) {
            synchronized (lock) {
                centralState = manager.state();
                lock.notifyAll();
            }
            stateChanged();
        }

        public void centralManagerDidDiscoverPeripheralAdvertisementDataRSSI(CBCentralManager manager, CBPeripheral peripheral,
                NSDictionary<String, ?> advertisementData, NSNumber RSSI) {
            final String id;
            synchronized (lock) {
                id = peerFor(peripheral).id;
            }
            Object advertisedName = advertisementData.objectForKey(CoreBluetooth.CBAdvertisementDataLocalNameKey());
            final String name = advertisedName instanceof String ? (String) advertisedName : peripheral.name();
            callback(new Runnable() {
                public void run() {
                    listener.peerDiscovered(id, name);
                }
            });
        }

        public void centralManagerDidConnectPeripheral(CBCentralManager manager, CBPeripheral peripheral) {
            synchronized (lock) {
                Peer peer = peerFor(peripheral);
                peer.connectDone = true;
                lock.notifyAll();
            }
        }

        public void centralManagerDidFailToConnectPeripheralError(CBCentralManager manager, CBPeripheral peripheral, NSError error) {
            synchronized (lock) {
                Peer peer = peerFor(peripheral);
                peer.connectError = error;
                peer.connectDone = true;
                lock.notifyAll();
            }
        }

        public void centralManagerDidDisconnectPeripheralError(CBCentralManager manager, CBPeripheral peripheral, NSError error) {
            synchronized (lock) {
                Peer peer = peerFor(peripheral);
                // the GATT handles are not valid any more, and nothing that was waiting will get an answer
                peer.deviceInfo = null;
                NSError disconnected = error;
                if (!peer.connectDone) {
                    peer.connectError = disconnected;
                    peer.connectDone = true;
                }
                if (!peer.servicesDone || !peer.characteristicsDone) {
                    peer.discoverError = disconnected;
                    peer.servicesDone = true;
                    peer.characteristicsDone = true;
                }
                if (!peer.readDone) {
                    peer.readError = disconnected;
                    peer.readDone = true;
                }
                if (!peer.openDone) {
                    peer.openError = disconnected;
                    peer.openDone = true;
                }
                lock.notifyAll();
            }
        }
    }

    private class PeripheralDelegate implements CBPeripheralDelegate {

        public void peripheralDidDiscoverServices(CBPeripheral peripheral, NSError error) {
            synchronized (lock) {
                Peer peer = peerFor(peripheral);
                peer.discoverError = error;
                peer.servicesDone = true;
                lock.notifyAll();
            }
        }

        public void peripheralDidDiscoverCharacteristicsForServiceError(CBPeripheral peripheral, CBService service, NSError error) {
            synchronized (lock) {
                Peer peer = peerFor(peripheral);
                NSArray<? extends CBCharacteristic> characteristics = service.characteristics();
                for (int i = 0; characteristics != null && i < characteristics.count(); i++) {
                    if (isUUID(characteristics.objectAtIndex(i).UUID(), Jsr82Wire.DEVICE_INFO_CHARACTERISTIC_UUID)) {
                        peer.deviceInfo = characteristics.objectAtIndex(i);
                    }
                }
                peer.discoverError = error;
                peer.characteristicsDone = true;
                lock.notifyAll();
            }
        }

        public void peripheralDidUpdateValueForCharacteristicError(CBPeripheral peripheral, CBCharacteristic characteristic, NSError error) {
            if (!isUUID(characteristic.UUID(), Jsr82Wire.DEVICE_INFO_CHARACTERISTIC_UUID)) {
                return;
            }
            byte[] value = error == null ? toBytes(characteristic.value()) : null;
            synchronized (lock) {
                Peer peer = peerFor(peripheral);
                peer.value = value;
                peer.readError = error;
                peer.readDone = true;
                lock.notifyAll();
            }
        }

        public void peripheralDidOpenL2CAPChannelError(CBPeripheral peripheral, CBL2CAPChannel channel, NSError error) {
            synchronized (lock) {
                Peer peer = peerFor(peripheral);
                peer.openedChannel = channel;
                peer.openError = error;
                peer.openDone = true;
                lock.notifyAll();
            }
        }
    }

    private class PeripheralManagerDelegate implements CBPeripheralManagerDelegate {

        public void peripheralManagerDidUpdateState(CBPeripheralManager manager) {
            synchronized (lock) {
                peripheralState = manager.state();
                if (peripheralState != CBManagerState.PoweredOn) {
                    // iOS drops services and channels when Bluetooth is switched off
                    serviceAdded = false;
                    published.clear();
                }
                lock.notifyAll();
            }
            stateChanged();
        }

        public void peripheralManagerDidAddServiceError(CBPeripheralManager manager, CBService service, NSError error) {
            synchronized (lock) {
                addServiceError = error;
                addServiceDone = true;
                lock.notifyAll();
            }
        }

        public void peripheralManagerDidStartAdvertisingError(CBPeripheralManager manager, NSError error) {
            synchronized (lock) {
                advertisingError = error;
                advertisingDone = true;
                lock.notifyAll();
            }
        }

        public void peripheralManagerDidReceiveReadRequest(CBPeripheralManager manager, CBATTRequest request) {
            if (!isUUID(request.characteristic().UUID(), Jsr82Wire.DEVICE_INFO_CHARACTERISTIC_UUID)) {
                manager.respondToRequestWithResult(request, CBATTError.ReadNotPermitted);
                return;
            }
            byte[] info;
            synchronized (lock) {
                info = deviceInfo;
            }
            int offset = (int) request.offset();
            if (info == null) {
                manager.respondToRequestWithResult(request, CBATTError.ReadNotPermitted);
            }
            else if (offset > info.length) {
                manager.respondToRequestWithResult(request, CBATTError.InvalidOffset);
            }
            else {
                request.setValue(toNSData(info, offset));
                manager.respondToRequestWithResult(request, CBATTError.Success);
            }
        }

        public void peripheralManagerDidPublishL2CAPChannelError(CBPeripheralManager manager, char PSM, NSError error) {
            synchronized (lock) {
                publishPSM = PSM;
                publishError = error;
                publishDone = true;
                lock.notifyAll();
            }
        }

        public void peripheralManagerDidUnpublishL2CAPChannelError(CBPeripheralManager manager, char PSM, NSError error) {
        }

        public void peripheralManagerDidOpenL2CAPChannelError(CBPeripheralManager manager, CBL2CAPChannel channel, NSError error) {
            if (channel == null || error != null) {
                return;
            }
            Boolean secure;
            synchronized (lock) {
                secure = published.get(Integer.valueOf(channel.PSM()));
            }
            final StreamChannel incoming = new StreamChannel(channel, channel.peer().identifier().UUIDString(), Boolean.TRUE.equals(secure), null);
            callback(new Runnable() {
                public void run() {
                    listener.channelOpened(incoming);
                }
            });
        }
    }

    private void stateChanged() {
        final boolean on = isPoweredOn();
        callback(new Runnable() {
            public void run() {
                listener.poweredStateChanged(on);
            }
        });
    }

    // ---------------------- L2CAP channel streams

    /**
     * Thread safe unbounded byte queue.
     */
    static class ByteQueue {

        private byte[] buffer = new byte[4096];

        private int start;

        private int end;

        private boolean closed;

        synchronized void write(byte[] b, int off, int len) throws IOException {
            if (closed) {
                throw new IOException("Channel closed");
            }
            if (end + len > buffer.length) {
                byte[] bigger = new byte[Math.max(buffer.length * 2, end - start + len)];
                System.arraycopy(buffer, start, bigger, 0, end - start);
                end -= start;
                start = 0;
                buffer = bigger;
            }
            System.arraycopy(b, off, buffer, end, len);
            end += len;
            notifyAll();
        }

        synchronized int read(byte[] b, int off, int len) throws IOException {
            while (start == end && !closed) {
                try {
                    wait();
                }
                catch (InterruptedException e) {
                    throw new InterruptedIOException();
                }
            }
            if (start == end) {
                return -1;
            }
            int count = Math.min(len, end - start);
            System.arraycopy(buffer, start, b, off, count);
            start += count;
            notifyAll();
            return count;
        }

        synchronized byte[] peek(int max) {
            byte[] chunk = new byte[Math.min(max, end - start)];
            System.arraycopy(buffer, start, chunk, 0, chunk.length);
            return chunk;
        }

        synchronized void skip(int count) {
            start += count;
            notifyAll();
        }

        synchronized int available() {
            return end - start;
        }

        /**
         * Waits while more then max bytes are queued.
         */
        synchronized void waitBelow(int max) throws IOException {
            while (end - start > max && !closed) {
                try {
                    wait();
                }
                catch (InterruptedException e) {
                    throw new InterruptedIOException();
                }
            }
        }

        synchronized void close() {
            closed = true;
            notifyAll();
        }
    }

    static class StreamChannel implements BLEChannel {

        private static final int CHUNK = 4096;

        private static final int MAX_QUEUED = 64 * 1024;

        // keep a reference so the channel and its streams stay alive
        private final CBL2CAPChannel channel;

        private final String peerId;

        private final boolean secure;

        private final int psm;

        private final Runnable onClose;

        private final ByteQueue received = new ByteQueue();

        private final ByteQueue toSend = new ByteQueue();

        private static final int CLOSE_FLUSH_TIMEOUT = 2000;

        private volatile boolean closed;

        private volatile long closeDeadline;

        private final InputStream inputStream = new InputStream() {
            public int read() throws IOException {
                byte[] b = new byte[1];
                return read(b, 0, 1) < 0 ? -1 : b[0] & 0xFF;
            }

            public int read(byte[] b, int off, int len) throws IOException {
                return len == 0 ? 0 : received.read(b, off, len);
            }

            public int available() {
                return received.available();
            }
        };

        private final OutputStream outputStream = new OutputStream() {
            public void write(int b) throws IOException {
                write(new byte[] {(byte) b}, 0, 1);
            }

            public void write(byte[] b, int off, int len) throws IOException {
                if (closed) {
                    throw new IOException("Channel closed");
                }
                toSend.write(b, off, len);
                toSend.waitBelow(MAX_QUEUED);
            }
        };

        StreamChannel(CBL2CAPChannel channel, String peerId, boolean secure, Runnable onClose) {
            this.channel = channel;
            this.peerId = peerId;
            this.secure = secure;
            this.psm = channel.PSM();
            this.onClose = onClose;
            Thread thread = new Thread("JSR82-L2CAP-" + Integer.toHexString(psm)) {
                public void run() {
                    runStreams();
                }
            };
            thread.setDaemon(true);
            thread.start();
        }

        /**
         * NSStreams are only used from this thread, scheduled on its run loop.
         */
        private void runStreams() {
            NSInputStream in = channel.inputStream();
            NSOutputStream out = channel.outputStream();
            NSRunLoop runLoop = NSRunLoop.currentRunLoop();
            String mode = Foundation.NSDefaultRunLoopMode();
            in.scheduleInRunLoopForMode(runLoop, mode);
            out.scheduleInRunLoopForMode(runLoop, mode);
            in.open();
            out.open();
            BytePtr buffer = PtrFactory.newByteArray(CHUNK);
            try {
                // after close the data already written is still sent
                while (!closed || (toSend.available() > 0 && System.currentTimeMillis() < closeDeadline)) {
                    runLoop.runModeBeforeDate(mode, NSDate.dateWithTimeIntervalSinceNow(0.01));
                    while (in.hasBytesAvailable()) {
                        int count = (int) in.readMaxLength(buffer, CHUNK);
                        if (count <= 0) {
                            break;
                        }
                        received.write(buffer.toByteArray(count), 0, count);
                    }
                    while (toSend.available() > 0 && out.hasSpaceAvailable()) {
                        byte[] chunk = toSend.peek(CHUNK);
                        int count = (int) out.writeMaxLength(PtrFactory.newByteArray(chunk), chunk.length);
                        if (count <= 0) {
                            break;
                        }
                        toSend.skip(count);
                    }
                    if (isFinished(in.streamStatus()) || isFinished(out.streamStatus())) {
                        break;
                    }
                }
            }
            catch (IOException e) {
                // closed
            }
            finally {
                closed = true;
                received.close();
                toSend.close();
                in.close();
                out.close();
                in.removeFromRunLoopForMode(runLoop, mode);
                out.removeFromRunLoopForMode(runLoop, mode);
                if (onClose != null) {
                    onClose.run();
                }
            }
        }

        private static boolean isFinished(long status) {
            return status == NSStreamStatus.AtEnd || status == NSStreamStatus.Closed || status == NSStreamStatus.Error;
        }

        public int getPSM() {
            return psm;
        }

        public String getPeerId() {
            return peerId;
        }

        public boolean isSecure() {
            return secure;
        }

        public InputStream getInputStream() {
            return inputStream;
        }

        public OutputStream getOutputStream() {
            return outputStream;
        }

        public void close() {
            closeDeadline = System.currentTimeMillis() + CLOSE_FLUSH_TIMEOUT;
            closed = true;
            received.close();
        }
    }
}
