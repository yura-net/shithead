package com.intel.bluetooth;

import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.util.Enumeration;
import java.util.Hashtable;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Vector;
import javax.bluetooth.BluetoothConnectionException;
import javax.bluetooth.BluetoothStateException;
import javax.bluetooth.DataElement;
import javax.bluetooth.DeviceClass;
import javax.bluetooth.DiscoveryAgent;
import javax.bluetooth.DiscoveryListener;
import javax.bluetooth.RemoteDevice;
import javax.bluetooth.ServiceRecord;
import javax.bluetooth.ServiceRegistrationException;
import javax.bluetooth.UUID;
import net.yura.ios.bluetooth.BLEChannel;
import net.yura.ios.bluetooth.BLETransport;
import net.yura.ios.bluetooth.Jsr82Wire;
import net.yura.ios.bluetooth.Jsr82Wire.DeviceInfo;
import net.yura.ios.bluetooth.Jsr82Wire.Request;
import net.yura.ios.bluetooth.Jsr82Wire.Response;

/**
 * JSR-82 BluetoothStack for iOS.
 * <p>
 * iOS apps can only use Bluetooth Low Energy (CoreBluetooth), so this stack implements the JSR-82 model on top of the
 * primitives in {@link BLETransport}, see {@link Jsr82Wire} for the details of the mapping:
 * <ul>
 * <li>Bluetooth addresses are stable random 48 bit values (iOS never exposes the real address).</li>
 * <li>Inquiry is a BLE scan + reading the {@link DeviceInfo} GATT characteristic of each found device, all inquiry access
 * codes are supported, a device in LIAC mode also answers GIAC inquiries.</li>
 * <li>RFCOMM channels and L2CAP PSMs are virtual, and tunnelled over L2CAP connection oriented channels, service records
 * are served over the same channels so service search works with any UUID and attribute.</li>
 * <li>authenticate=true or encrypt=true connections use an L2CAP channel published with encryption required, which makes
 * iOS pair the devices.</li>
 * </ul>
 * Only other devices running this stack can be discovered and connected to.
 */
public class BluetoothStackIOS implements BluetoothStack, BLETransport.Listener {

    /**
     * Phone/Smartphone with networking, capturing, object transfer and telephony service classes.
     */
    static final int DEFAULT_DEVICE_CLASS = 0x5A020C;

    private static final int ATTR_RETRIEVABLE_MAX = 256;

    private static final int HANDSHAKE_TIMEOUT = 20 * 1000;

    private static final int DEVICE_INFO_TIMEOUT = 10 * 1000;

    /**
     * How long to scan for a device that was not seen yet before giving up, like the BR/EDR page timeout.
     */
    private static final int RESOLVE_TIMEOUT = 10 * 1000;

    /**
     * Bluetooth core spec TGAP(104), max time a device stays in limited discoverable mode.
     */
    private static final int LIAC_TIMEOUT = 60 * 1000;

    private static final int[] DEFAULT_ATTRIBUTES = {BluetoothConsts.ServiceRecordHandle, BluetoothConsts.ServiceClassIDList,
            BluetoothConsts.ServiceRecordState, BluetoothConsts.ServiceID, BluetoothConsts.ProtocolDescriptorList};

    private BLETransport transport;

    private long localAddress;

    private String localName;

    private int serviceClasses;

    /**
     * Like a phone with Bluetooth visibility switched on the device starts in GIAC mode, but it is only advertised (so can
     * only be found) while it has open servers or after the application explicitly called setDiscoverable.
     */
    private int discoverable = DiscoveryAgent.GIAC;

    private boolean discoverableSet;

    private int discoverableGeneration;

    private int plainPSM;

    private int securePSM;

    private boolean advertising;

    private long nextHandle = 1;

    private long nextRecordHandle = 0x10000;

    private final Hashtable<Long, Server> servers = new Hashtable<Long, Server>();

    private final Hashtable<Long, Conn> connections = new Hashtable<Long, Conn>();

    private final Hashtable<Long, Peer> peers = new Hashtable<Long, Peer>();

    private final Object scanLock = new Object();

    private final Object peripheralLock = new Object();

    private final Vector<Vector<String>> scanQueues = new Vector<Vector<String>>();

    private final Vector<String> scanSeen = new Vector<String>();

    private DiscoveryListener inquiryListener;

    private boolean inquiryCancelled;

    private static class Peer {
        long address;
        String peerId;
        String name;
        int deviceClass;
        int discoverable;
        int plainPSM;
        int securePSM;
        boolean authenticated;
    }

    private static class Server {
        boolean l2cap;
        int channel;
        long recordHandle;
        ServiceRecordImpl record;
        boolean secure;
        int receiveMTU;
        int transmitMTU;
        boolean closed;
        final Vector<Incoming> pending = new Vector<Incoming>();
    }

    private static class Incoming {
        BLEChannel channel;
        Request request;
        Peer peer;
    }

    private static class Conn {
        BLEChannel channel;
        InputStream in;
        OutputStream out;
        long remoteAddress;
        boolean l2cap;
        boolean secure;
        int receiveMTU;
        int transmitMTU;
        final Vector<byte[]> packets = new Vector<byte[]>();
        boolean eof;
    }

    /**
     * Closes a channel if an operation takes longer then the timeout.
     */
    private static class Watchdog extends Thread {
        private final BLEChannel channel;
        private final int timeout;
        private boolean fired;
        private boolean cancelled;

        Watchdog(BLEChannel channel, int timeout) {
            super("JSR82-Watchdog");
            this.channel = channel;
            this.timeout = timeout;
            setDaemon(true);
            start();
        }

        public synchronized void run() {
            long end = System.currentTimeMillis() + timeout;
            long now;
            while (!cancelled && (now = System.currentTimeMillis()) < end) {
                try {
                    wait(end - now);
                }
                catch (InterruptedException e) {
                    return;
                }
            }
            if (!cancelled) {
                fired = true;
                channel.close();
            }
        }

        /**
         * @return false if the watchdog already closed the channel
         */
        synchronized boolean cancel() {
            cancelled = true;
            notifyAll();
            return !fired;
        }

        synchronized boolean hasFired() {
            return fired;
        }
    }

    public BluetoothStackIOS() {
    }

    // ---------------------- Library initialization

    public boolean isNativeCodeLoaded() {
        return true;
    }

    public LibraryInformation[] requireNativeLibraries() {
        return null;
    }

    public int getLibraryVersion() {
        return BlueCoveImpl.nativeLibraryVersionExpected;
    }

    public int detectBluetoothStack() {
        return 0;
    }

    public void enableNativeDebug(Class nativeDebugCallback, boolean on) {
    }

    public void initialize() throws BluetoothStateException {
        String transportClass = BlueCoveImpl.getConfigProperty(BlueCoveConfigProperties.PROPERTY_IOS_TRANSPORT_CLASS);
        if (transportClass == null) {
            transportClass = "net.yura.ios.bluetooth.CoreBluetoothTransport";
        }
        try {
            transport = (BLETransport) Class.forName(transportClass).getDeclaredConstructor().newInstance();
        }
        catch (Throwable e) {
            throw (BluetoothStateException) UtilsJavaSE.initCause(new BluetoothStateException("BLE transport " + transportClass + " not available"), e);
        }
        try {
            transport.open(this);
        }
        catch (IOException e) {
            throw (BluetoothStateException) UtilsJavaSE.initCause(new BluetoothStateException(e.getMessage()), e);
        }
        localAddress = transport.getLocalAddress();
        localName = transport.getLocalName();
    }

    public void destroy() {
        Vector<Long> handles;
        synchronized (this) {
            inquiryCancelled = true;
            handles = new Vector<Long>(servers.keySet());
            notifyAll();
        }
        for (Long handle : handles) {
            closeServer(handle.longValue());
        }
        synchronized (this) {
            handles = new Vector<Long>(connections.keySet());
        }
        for (Long handle : handles) {
            closeConnection(handle.longValue());
        }
        if (transport != null) {
            transport.close();
        }
    }

    public String getStackID() {
        return BlueCoveImpl.STACK_IOS;
    }

    public String toString() {
        return getStackID();
    }

    public boolean isCurrentThreadInterruptedCallback() {
        return UtilsJavaSE.isCurrentThreadInterrupted();
    }

    public int getFeatureSet() {
        return FEATURE_L2CAP | FEATURE_SERVICE_ATTRIBUTES | FEATURE_SET_DEVICE_SERVICE_CLASSES;
    }

    // ---------------------- BLETransport.Listener

    public void peerDiscovered(String peerId, String name) {
        synchronized (this) {
            if (!scanSeen.contains(peerId)) {
                scanSeen.addElement(peerId);
            }
            for (Vector<String> queue : scanQueues) {
                if (!queue.contains(peerId)) {
                    queue.addElement(peerId);
                }
            }
            notifyAll();
        }
    }

    public void channelOpened(final BLEChannel channel) {
        Thread thread = new Thread("JSR82-Incoming") {
            public void run() {
                handleIncoming(channel);
            }
        };
        thread.setDaemon(true);
        thread.start();
    }

    /**
     * iOS forgets the published channels and GATT service when Bluetooth is switched off, publish them again when it is
     * switched back on.
     */
    public void poweredStateChanged(boolean poweredOn) {
        DebugLog.debug("Bluetooth powered on", poweredOn);
        if (!poweredOn) {
            synchronized (peripheralLock) {
                synchronized (this) {
                    plainPSM = 0;
                    securePSM = 0;
                }
                advertising = false;
            }
            return;
        }
        try {
            updatePeripheral();
        }
        catch (IOException e) {
            DebugLog.error("publish after power on", e);
        }
    }

    // ---------------------- LocalDevice

    public String getLocalDeviceBluetoothAddress() throws BluetoothStateException {
        return RemoteDeviceHelper.getBluetoothAddress(localAddress);
    }

    public String getLocalDeviceName() {
        return localName;
    }

    public DeviceClass getLocalDeviceClass() {
        return new DeviceClass(DEFAULT_DEVICE_CLASS | serviceClasses);
    }

    public void setLocalDeviceServiceClasses(int classOfDevice) {
        synchronized (this) {
            serviceClasses = classOfDevice & 0xFFE000;
        }
        try {
            updatePeripheral();
        }
        catch (IOException e) {
            DebugLog.error("update device class", e);
        }
    }

    public boolean setLocalDeviceDiscoverable(int mode) throws BluetoothStateException {
        if (mode != DiscoveryAgent.NOT_DISCOVERABLE && (mode < 0x9E8B00 || mode > 0x9E8B3F)) {
            return false;
        }
        verifyDeviceReady();
        final int generation;
        synchronized (this) {
            discoverable = mode;
            discoverableSet = true;
            generation = ++discoverableGeneration;
        }
        try {
            updatePeripheral();
        }
        catch (IOException e) {
            throw (BluetoothStateException) UtilsJavaSE.initCause(new BluetoothStateException(e.getMessage()), e);
        }
        if (mode == DiscoveryAgent.LIAC) {
            Thread liacTimeout = new Thread("JSR82-LIAC") {
                public void run() {
                    try {
                        Thread.sleep(LIAC_TIMEOUT);
                        synchronized (BluetoothStackIOS.this) {
                            if (generation != discoverableGeneration) {
                                return;
                            }
                        }
                        setLocalDeviceDiscoverable(DiscoveryAgent.NOT_DISCOVERABLE);
                    }
                    catch (Exception e) {
                        DebugLog.debug("LIAC timeout", e);
                    }
                }
            };
            liacTimeout.setDaemon(true);
            liacTimeout.start();
        }
        return true;
    }

    public synchronized int getLocalDeviceDiscoverable() {
        return discoverable;
    }

    public boolean isLocalDevicePowerOn() {
        return transport != null && transport.isPoweredOn();
    }

    public String getLocalDeviceProperty(String property) {
        if (BluetoothConsts.PROPERTY_BLUETOOTH_CONNECTED_DEVICES_MAX.equals(property)) {
            return "7";
        }
        if (BluetoothConsts.PROPERTY_BLUETOOTH_SD_TRANS_MAX.equals(property)) {
            return "7";
        }
        if (BluetoothConsts.PROPERTY_BLUETOOTH_CONNECTED_INQUIRY_SCAN.equals(property)) {
            return BlueCoveImpl.TRUE;
        }
        if (BluetoothConsts.PROPERTY_BLUETOOTH_CONNECTED_PAGE_SCAN.equals(property)) {
            return BlueCoveImpl.TRUE;
        }
        if (BluetoothConsts.PROPERTY_BLUETOOTH_CONNECTED_INQUIRY.equals(property)) {
            return BlueCoveImpl.TRUE;
        }
        if (BluetoothConsts.PROPERTY_BLUETOOTH_CONNECTED_PAGE.equals(property)) {
            return BlueCoveImpl.TRUE;
        }
        if (BluetoothConsts.PROPERTY_BLUETOOTH_SD_ATTR_RETRIEVABLE_MAX.equals(property)) {
            return String.valueOf(ATTR_RETRIEVABLE_MAX);
        }
        if (BluetoothConsts.PROPERTY_BLUETOOTH_MASTER_SWITCH.equals(property)) {
            return BlueCoveImpl.FALSE;
        }
        if (BluetoothConsts.PROPERTY_BLUETOOTH_L2CAP_RECEIVEMTU_MAX.equals(property)) {
            return String.valueOf(Jsr82Wire.MAX_L2CAP_MTU);
        }
        if ("bluecove.stack.version".equals(property)) {
            return "CoreBluetooth";
        }
        return null;
    }

    private void verifyDeviceReady() throws BluetoothStateException {
        if (!isLocalDevicePowerOn()) {
            throw new BluetoothStateException("Bluetooth Device is not ready");
        }
    }

    private synchronized DeviceInfo localDeviceInfo() {
        DeviceInfo info = new DeviceInfo();
        info.address = localAddress;
        info.deviceClass = DEFAULT_DEVICE_CLASS | serviceClasses;
        info.discoverable = discoverable;
        info.plainPSM = plainPSM;
        info.securePSM = securePSM;
        info.name = localName;
        return info;
    }

    /**
     * Publishes the channels and GATT service, and advertises while the device is discoverable or has open servers.
     * Like BR/EDR page scan, being connectable is independent from being discoverable, an inquiry only reports devices in
     * a matching discoverable mode.
     */
    private void updatePeripheral() throws IOException {
        // transport calls can wait for CoreBluetooth callbacks, so they must not be made holding the stack lock
        synchronized (peripheralLock) {
            boolean needed;
            synchronized (this) {
                needed = (discoverableSet && discoverable != DiscoveryAgent.NOT_DISCOVERABLE) || !servers.isEmpty();
            }
            if (needed && plainPSM == 0) {
                int psm = transport.publishChannel(false);
                synchronized (this) {
                    plainPSM = psm;
                }
            }
            if (needed && securePSM == 0) {
                int psm = transport.publishChannel(true);
                synchronized (this) {
                    securePSM = psm;
                }
            }
            if (plainPSM != 0) {
                transport.setDeviceInfo(localDeviceInfo().toByteArray());
            }
            if (needed != advertising) {
                transport.setAdvertising(needed);
                advertising = needed;
            }
        }
    }

    // ---------------------- Remote Device authentication

    public boolean authenticateRemoteDevice(long address) throws IOException {
        if (isAuthenticated(address)) {
            return true;
        }
        try {
            Request request = new Request();
            request.type = Jsr82Wire.TYPE_PING;
            request.flags = Jsr82Wire.FLAG_AUTHENTICATE | Jsr82Wire.FLAG_ENCRYPT;
            connect(address, request, true, BluetoothConnectionParams.DEFAULT_CONNECT_TIMEOUT).channel.close();
            return true;
        }
        catch (IOException e) {
            DebugLog.debug("authenticate failed", e);
            return false;
        }
    }

    public boolean authenticateRemoteDevice(long address, String passkey) throws IOException {
        // iOS does not allow apps to supply the passkey, the system pairing dialog is shown instead
        return authenticateRemoteDevice(address);
    }

    public void removeAuthenticationWithRemoteDevice(long address) throws IOException {
        throw new NotSupportedIOException(getStackID());
    }

    private synchronized boolean isAuthenticated(long address) {
        Peer peer = peers.get(Long.valueOf(address));
        return peer != null && peer.authenticated;
    }

    public Boolean isRemoteDeviceTrusted(long address) {
        return null;
    }

    public Boolean isRemoteDeviceAuthenticated(long address) {
        return Boolean.valueOf(isAuthenticated(address));
    }

    // ---------------------- Device Inquiry

    public boolean startInquiry(int accessCode, DiscoveryListener listener) throws BluetoothStateException {
        verifyDeviceReady();
        synchronized (this) {
            if (inquiryListener != null) {
                throw new BluetoothStateException("Another inquiry already running");
            }
            inquiryListener = listener;
            inquiryCancelled = false;
        }
        DeviceInquiryRunnable inquiryRunnable = new DeviceInquiryRunnable() {
            public int runDeviceInquiry(DeviceInquiryThread startedNotify, int accessCode, DiscoveryListener listener) throws BluetoothStateException {
                try {
                    return runInquiry(this, startedNotify, accessCode, listener);
                }
                finally {
                    synchronized (BluetoothStackIOS.this) {
                        inquiryListener = null;
                    }
                }
            }

            public void deviceDiscoveredCallback(DiscoveryListener listener, long deviceAddr, int deviceClass, String deviceName, boolean paired) {
                RemoteDevice remoteDevice = RemoteDeviceHelper.createRemoteDevice(BluetoothStackIOS.this, deviceAddr, deviceName, paired);
                listener.deviceDiscovered(remoteDevice, new DeviceClass(deviceClass));
            }
        };
        boolean started = false;
        try {
            started = DeviceInquiryThread.startInquiry(this, inquiryRunnable, accessCode, listener);
            return started;
        }
        finally {
            if (!started) {
                synchronized (this) {
                    inquiryListener = null;
                }
            }
        }
    }

    private int runInquiry(DeviceInquiryRunnable inquiryRunnable, DeviceInquiryThread startedNotify, int accessCode, DiscoveryListener listener)
            throws BluetoothStateException {
        Vector<String> queue;
        try {
            queue = startScan();
        }
        catch (IOException e) {
            throw (BluetoothStateException) UtilsJavaSE.initCause(new BluetoothStateException(e.getMessage()), e);
        }
        try {
            startedNotify.deviceInquiryStartedCallback();
            long end = System.currentTimeMillis() + DeviceInquiryThread.getConfigDeviceInquiryDuration() * 1000L;
            Vector<Long> reported = new Vector<Long>();
            while (true) {
                String peerId;
                synchronized (this) {
                    long now;
                    while (queue.isEmpty() && !inquiryCancelled && (now = System.currentTimeMillis()) < end) {
                        try {
                            wait(end - now);
                        }
                        catch (InterruptedException e) {
                            return DiscoveryListener.INQUIRY_TERMINATED;
                        }
                    }
                    if (inquiryCancelled) {
                        return DiscoveryListener.INQUIRY_TERMINATED;
                    }
                    if (queue.isEmpty()) {
                        return DiscoveryListener.INQUIRY_COMPLETED;
                    }
                    peerId = queue.remove(0);
                }
                Peer peer = refreshPeer(peerId, DEVICE_INFO_TIMEOUT);
                if (peer == null || peer.address == localAddress || !respondsToInquiry(peer.discoverable, accessCode)) {
                    continue;
                }
                synchronized (this) {
                    if (inquiryCancelled) {
                        return DiscoveryListener.INQUIRY_TERMINATED;
                    }
                }
                Long address = Long.valueOf(peer.address);
                if (!reported.contains(address)) {
                    reported.addElement(address);
                    inquiryRunnable.deviceDiscoveredCallback(listener, peer.address, peer.deviceClass, peer.name, peer.authenticated);
                }
            }
        }
        finally {
            stopScan(queue);
        }
    }

    static boolean respondsToInquiry(int discoverableMode, int accessCode) {
        if (discoverableMode == DiscoveryAgent.NOT_DISCOVERABLE) {
            return false;
        }
        return discoverableMode == accessCode || (accessCode == DiscoveryAgent.GIAC && discoverableMode == DiscoveryAgent.LIAC);
    }

    public boolean cancelInquiry(DiscoveryListener listener) {
        synchronized (this) {
            if (inquiryListener != listener) {
                return false;
            }
            inquiryCancelled = true;
            notifyAll();
            return true;
        }
    }

    private Vector<String> startScan() throws IOException {
        synchronized (scanLock) {
            Vector<String> queue = new Vector<String>();
            boolean start;
            synchronized (this) {
                start = scanQueues.isEmpty();
                if (start) {
                    scanSeen.removeAllElements();
                }
                else {
                    queue.addAll(scanSeen);
                }
                scanQueues.addElement(queue);
            }
            if (start) {
                try {
                    transport.startScan();
                }
                catch (IOException e) {
                    synchronized (this) {
                        scanQueues.removeElement(queue);
                    }
                    throw e;
                }
            }
            return queue;
        }
    }

    private void stopScan(Vector<String> queue) {
        synchronized (scanLock) {
            boolean stop;
            synchronized (this) {
                scanQueues.removeElement(queue);
                stop = scanQueues.isEmpty();
            }
            if (stop) {
                transport.stopScan();
            }
        }
    }

    /**
     * Reads the device info of a peer found by scanning.
     *
     * @return null if the device info can not be read
     */
    private Peer refreshPeer(String peerId, int timeout) {
        try {
            return updatePeer(DeviceInfo.read(transport.readDeviceInfo(peerId, timeout)), peerId);
        }
        catch (IOException e) {
            DebugLog.debug("can't read device info of " + peerId, e);
            return null;
        }
    }

    /**
     * @param peerId null if the info came from a remote central that connected to us
     */
    private synchronized Peer updatePeer(DeviceInfo info, String peerId) {
        Long key = Long.valueOf(info.address);
        Peer peer = peers.get(key);
        if (peer == null) {
            peer = new Peer();
            peer.address = info.address;
            peers.put(key, peer);
        }
        if (peerId != null) {
            peer.peerId = peerId;
        }
        peer.name = info.name;
        peer.deviceClass = info.deviceClass;
        peer.discoverable = info.discoverable;
        peer.plainPSM = info.plainPSM;
        peer.securePSM = info.securePSM;
        return peer;
    }

    /**
     * Finds the device with the given address, scanning for it if it was not seen yet.
     */
    private Peer resolvePeer(long address, int timeout) throws IOException {
        synchronized (this) {
            Peer peer = peers.get(Long.valueOf(address));
            if (peer != null && peer.peerId != null) {
                return peer;
            }
        }
        Vector<String> queue = startScan();
        try {
            long end = System.currentTimeMillis() + Math.min(timeout, RESOLVE_TIMEOUT);
            while (true) {
                String peerId;
                synchronized (this) {
                    long now;
                    while (queue.isEmpty() && (now = System.currentTimeMillis()) < end) {
                        try {
                            wait(end - now);
                        }
                        catch (InterruptedException e) {
                            throw new InterruptedIOException();
                        }
                    }
                    if (queue.isEmpty()) {
                        return null;
                    }
                    peerId = queue.remove(0);
                }
                Peer peer = refreshPeer(peerId, DEVICE_INFO_TIMEOUT);
                if (peer != null && peer.address == address) {
                    return peer;
                }
            }
        }
        finally {
            stopScan(queue);
        }
    }

    public String getRemoteDeviceFriendlyName(long address) throws IOException {
        Peer peer;
        synchronized (this) {
            peer = peers.get(Long.valueOf(address));
        }
        if (peer != null && peer.peerId != null) {
            Peer fresh = refreshPeer(peer.peerId, DEVICE_INFO_TIMEOUT);
            if (fresh != null) {
                return fresh.name;
            }
        }
        if (peer != null && peer.name != null) {
            return peer.name;
        }
        throw new IOException("Device " + RemoteDeviceHelper.getBluetoothAddress(address) + " not reachable");
    }

    public RemoteDevice[] retrieveDevices(int option) {
        // let RemoteDeviceHelper use its cache
        return null;
    }

    // ---------------------- Service search

    public int searchServices(int[] attrSet, UUID[] uuidSet, RemoteDevice device, DiscoveryListener listener) throws BluetoothStateException {
        verifyDeviceReady();
        SearchServicesRunnable searchRunnable = new SearchServicesRunnable() {
            public int runSearchServices(SearchServicesThread sst, int[] attrSet, UUID[] uuidSet, RemoteDevice device, DiscoveryListener listener)
                    throws BluetoothStateException {
                sst.searchServicesStartedCallback();
                Map<Long, byte[]> records;
                try {
                    records = fetchServiceRecords(RemoteDeviceHelper.getAddress(device));
                }
                catch (IOException e) {
                    DebugLog.debug("service search failed", e);
                    return DiscoveryListener.SERVICE_SEARCH_DEVICE_NOT_REACHABLE;
                }
                if (sst.isTerminated()) {
                    return DiscoveryListener.SERVICE_SEARCH_TERMINATED;
                }
                Vector<ServiceRecord> found = new Vector<ServiceRecord>();
                for (Map.Entry<Long, byte[]> entry : records.entrySet()) {
                    ServiceRecordImpl full = new ServiceRecordImpl(BluetoothStackIOS.this, device, entry.getKey().longValue());
                    try {
                        full.loadByteArray(entry.getValue());
                    }
                    catch (IOException e) {
                        DebugLog.error("invalid service record", e);
                        continue;
                    }
                    if (!hasUUIDs(full, uuidSet)) {
                        continue;
                    }
                    ServiceRecordImpl record = new ServiceRecordImpl(BluetoothStackIOS.this, device, entry.getKey().longValue());
                    copyAttributes(full, record, DEFAULT_ATTRIBUTES);
                    if (attrSet != null) {
                        copyAttributes(full, record, attrSet);
                    }
                    found.addElement(record);
                }
                if (found.isEmpty()) {
                    return DiscoveryListener.SERVICE_SEARCH_NO_RECORDS;
                }
                listener.servicesDiscovered(sst.getTransID(), found.toArray(new ServiceRecord[found.size()]));
                return DiscoveryListener.SERVICE_SEARCH_COMPLETED;
            }
        };
        return SearchServicesThread.startSearchServices(this, searchRunnable, attrSet, uuidSet, device, listener);
    }

    private static boolean copyAttributes(ServiceRecordImpl from, ServiceRecordImpl to, int[] attrIDs) {
        boolean any = false;
        for (int i = 0; i < attrIDs.length; i++) {
            DataElement value = from.getAttributeValue(attrIDs[i]);
            if (value != null) {
                to.populateAttributeValue(attrIDs[i], value);
                any = true;
            }
        }
        return any;
    }

    /**
     * Like a SDP service search pattern, the record must contain every UUID in any of its attributes.
     */
    static boolean hasUUIDs(ServiceRecord record, UUID[] uuidSet) {
        int[] ids = record.getAttributeIDs();
        for (int u = 0; u < uuidSet.length; u++) {
            boolean found = false;
            for (int i = 0; i < ids.length && !found; i++) {
                found = containsUUID(record.getAttributeValue(ids[i]), uuidSet[u]);
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }

    private static boolean containsUUID(DataElement element, UUID uuid) {
        switch (element.getDataType()) {
            case DataElement.UUID:
                return uuid.equals(element.getValue());
            case DataElement.DATSEQ:
            case DataElement.DATALT:
                for (Enumeration e = (Enumeration) element.getValue(); e.hasMoreElements();) {
                    if (containsUUID((DataElement) e.nextElement(), uuid)) {
                        return true;
                    }
                }
                return false;
            default:
                return false;
        }
    }

    public boolean cancelServiceSearch(int transID) {
        SearchServicesThread sst = SearchServicesThread.getServiceSearchThread(transID);
        if (sst != null) {
            synchronized (this) {
                if (!sst.isTerminated()) {
                    sst.setTerminated();
                    return true;
                }
            }
        }
        return false;
    }

    public boolean populateServicesRecordAttributeValues(ServiceRecordImpl serviceRecord, int[] attrIDs) throws IOException {
        if (attrIDs.length > ATTR_RETRIEVABLE_MAX) {
            throw new IllegalArgumentException();
        }
        byte[] data = fetchServiceRecords(RemoteDeviceHelper.getAddress(serviceRecord.getHostDevice())).get(Long.valueOf(serviceRecord.getHandle()));
        if (data == null) {
            return false;
        }
        ServiceRecordImpl full = new ServiceRecordImpl(this, serviceRecord.getHostDevice(), serviceRecord.getHandle());
        full.loadByteArray(data);
        return copyAttributes(full, serviceRecord, attrIDs);
    }

    private Map<Long, byte[]> fetchServiceRecords(long address) throws IOException {
        Request request = new Request();
        request.type = Jsr82Wire.TYPE_SDP;
        Conn conn = connect(address, request, false, BluetoothConnectionParams.DEFAULT_CONNECT_TIMEOUT);
        Watchdog watchdog = new Watchdog(conn.channel, HANDSHAKE_TIMEOUT);
        try {
            return Jsr82Wire.readServiceRecords(conn.in);
        }
        finally {
            watchdog.cancel();
            conn.channel.close();
        }
    }

    private synchronized Map<Long, byte[]> localServiceRecords() throws IOException {
        Map<Long, byte[]> records = new LinkedHashMap<Long, byte[]>();
        for (Server server : servers.values()) {
            records.put(Long.valueOf(server.recordHandle), server.record.toByteArray());
        }
        return records;
    }

    // ---------------------- connections common

    /**
     * Opens a channel to the remote device and does the {@link Request}/{@link Response} handshake.
     */
    private Conn connect(long address, Request request, boolean secure, int timeout) throws IOException {
        Peer peer = resolvePeer(address, timeout);
        if (peer == null) {
            throw new BluetoothConnectionException(BluetoothConnectionException.FAILED_NOINFO,
                    "Device " + RemoteDeviceHelper.getBluetoothAddress(address) + " not found");
        }
        int psm = secure ? peer.securePSM : peer.plainPSM;
        if (psm == 0) {
            Peer fresh = refreshPeer(peer.peerId, DEVICE_INFO_TIMEOUT);
            psm = fresh == null ? 0 : (secure ? fresh.securePSM : fresh.plainPSM);
            if (psm == 0) {
                throw new BluetoothConnectionException(BluetoothConnectionException.FAILED_NOINFO, "Device has no JSR-82 services");
            }
        }
        BLEChannel channel;
        try {
            channel = transport.openChannel(peer.peerId, psm, timeout);
        }
        catch (IOException e) {
            // the PSMs change if the remote device switched Bluetooth off and on again
            Peer fresh = refreshPeer(peer.peerId, DEVICE_INFO_TIMEOUT);
            int freshPSM = fresh == null ? 0 : (secure ? fresh.securePSM : fresh.plainPSM);
            if (freshPSM == 0 || freshPSM == psm) {
                throw (IOException) UtilsJavaSE.initCause(new BluetoothConnectionException(BluetoothConnectionException.FAILED_NOINFO, e.getMessage()), e);
            }
            try {
                channel = transport.openChannel(peer.peerId, freshPSM, timeout);
            }
            catch (IOException retry) {
                throw (IOException) UtilsJavaSE.initCause(new BluetoothConnectionException(BluetoothConnectionException.FAILED_NOINFO, retry.getMessage()), retry);
            }
        }
        Watchdog watchdog = new Watchdog(channel, timeout);
        try {
            request.device = localDeviceInfo();
            request.write(channel.getOutputStream());
            Response response = Response.read(channel.getInputStream());
            if (!watchdog.cancel()) {
                throw new BluetoothConnectionException(BluetoothConnectionException.TIMEOUT);
            }
            if (response.status != Jsr82Wire.STATUS_OK) {
                throw new BluetoothConnectionException(response.status, "Connection rejected by remote device");
            }
            Conn conn = new Conn();
            conn.channel = channel;
            conn.in = channel.getInputStream();
            conn.out = channel.getOutputStream();
            conn.remoteAddress = address;
            conn.l2cap = request.type == Jsr82Wire.TYPE_L2CAP;
            conn.secure = secure || channel.isSecure();
            conn.receiveMTU = request.receiveMTU;
            conn.transmitMTU = response.receiveMTU;
            if (conn.secure) {
                synchronized (this) {
                    peer.authenticated = true;
                }
            }
            return conn;
        }
        catch (IOException e) {
            channel.close();
            if (watchdog.hasFired()) {
                throw (IOException) UtilsJavaSE.initCause(new BluetoothConnectionException(BluetoothConnectionException.TIMEOUT), e);
            }
            throw e;
        }
        finally {
            watchdog.cancel();
        }
    }

    private void handleIncoming(BLEChannel channel) {
        Watchdog watchdog = new Watchdog(channel, HANDSHAKE_TIMEOUT);
        try {
            Request request = Request.read(channel.getInputStream());
            watchdog.cancel();
            Peer peer = updatePeer(request.device, null);
            if (channel.isSecure()) {
                synchronized (this) {
                    peer.authenticated = true;
                }
            }
            switch (request.type) {
                case Jsr82Wire.TYPE_SDP:
                    respond(channel, Jsr82Wire.STATUS_OK, 0);
                    Jsr82Wire.writeServiceRecords(channel.getOutputStream(), localServiceRecords());
                    waitForCloseByRemote(channel);
                    break;
                case Jsr82Wire.TYPE_PING:
                    respond(channel, Jsr82Wire.STATUS_OK, 0);
                    waitForCloseByRemote(channel);
                    break;
                case Jsr82Wire.TYPE_RFCOMM:
                case Jsr82Wire.TYPE_L2CAP:
                    Incoming incoming = new Incoming();
                    incoming.channel = channel;
                    incoming.request = request;
                    incoming.peer = peer;
                    queueIncoming(incoming);
                    break;
                default:
                    channel.close();
            }
        }
        catch (IOException e) {
            DebugLog.debug("incoming connection failed", e);
            channel.close();
        }
    }

    /**
     * Like a BR/EDR listening socket the connection is accepted straight away and waits for acceptAndOpen.
     */
    private void queueIncoming(Incoming incoming) throws IOException {
        Request request = incoming.request;
        boolean l2cap = request.type == Jsr82Wire.TYPE_L2CAP;
        Server server = null;
        int status = l2cap ? BluetoothConnectionException.UNKNOWN_PSM : BluetoothConnectionException.FAILED_NOINFO;
        synchronized (this) {
            for (Server s : servers.values()) {
                if (s.l2cap == l2cap && s.channel == request.channel && !s.closed) {
                    server = s;
                }
            }
        }
        if (server != null) {
            if (server.secure && !incoming.channel.isSecure()) {
                status = BluetoothConnectionException.SECURITY_BLOCK;
            }
            else if (l2cap && ((request.transmitMTU > server.receiveMTU) || (server.transmitMTU > 0 && server.transmitMTU > request.receiveMTU))) {
                status = BluetoothConnectionException.UNACCEPTABLE_PARAMS;
            }
            else {
                status = Jsr82Wire.STATUS_OK;
            }
        }
        if (status != Jsr82Wire.STATUS_OK) {
            respond(incoming.channel, status, 0);
            waitForCloseByRemote(incoming.channel);
            return;
        }
        respond(incoming.channel, Jsr82Wire.STATUS_OK, server.receiveMTU);
        synchronized (this) {
            if (!server.closed) {
                server.pending.addElement(incoming);
                notifyAll();
                return;
            }
        }
        incoming.channel.close();
    }

    private static void respond(BLEChannel channel, int status, int receiveMTU) throws IOException {
        Response response = new Response();
        response.status = status;
        response.receiveMTU = receiveMTU;
        response.write(channel.getOutputStream());
    }

    /**
     * Closing straight after writing could lose data that is still buffered, so the side that sent the last data waits
     * for the other side to close.
     */
    private static void waitForCloseByRemote(BLEChannel channel) {
        Watchdog watchdog = new Watchdog(channel, HANDSHAKE_TIMEOUT);
        try {
            InputStream in = channel.getInputStream();
            while (in.read() >= 0) {
                // ignore
            }
        }
        catch (IOException e) {
            // closed
        }
        finally {
            watchdog.cancel();
            channel.close();
        }
    }

    private synchronized long register(Conn conn) {
        long handle = nextHandle++;
        connections.put(Long.valueOf(handle), conn);
        return handle;
    }

    private synchronized Conn connection(long handle) throws IOException {
        Conn conn = connections.get(Long.valueOf(handle));
        if (conn == null) {
            throw new IOException("Connection closed");
        }
        return conn;
    }

    private void closeConnection(long handle) {
        Conn conn;
        synchronized (this) {
            conn = connections.remove(Long.valueOf(handle));
        }
        if (conn != null) {
            conn.channel.close();
            synchronized (conn) {
                conn.eof = true;
                conn.notifyAll();
            }
        }
    }

    private long openServer(boolean l2cap, BluetoothConnectionNotifierParams params, int receiveMTU, int transmitMTU, ServiceRecordImpl record)
            throws IOException {
        verifyDeviceReady();
        Server server = new Server();
        server.l2cap = l2cap;
        server.secure = params.authenticate || params.encrypt || params.authorize;
        server.receiveMTU = receiveMTU;
        server.transmitMTU = transmitMTU;
        server.record = record;
        long handle;
        synchronized (this) {
            if (l2cap) {
                server.channel = params.bluecove_ext_psm != 0 ? params.bluecove_ext_psm : 0x1001;
                while (isChannelUsed(true, server.channel)) {
                    if (params.bluecove_ext_psm != 0) {
                        throw new BluetoothConnectionException(BluetoothConnectionException.NO_RESOURCES, "PSM already in use");
                    }
                    server.channel = Jsr82Wire.nextValidPSM(server.channel);
                }
            }
            else {
                server.channel = BluetoothConsts.RFCOMM_CHANNEL_MIN;
                while (isChannelUsed(false, server.channel)) {
                    if (++server.channel > BluetoothConsts.RFCOMM_CHANNEL_MAX) {
                        throw new BluetoothConnectionException(BluetoothConnectionException.NO_RESOURCES, "No free RFCOMM channels");
                    }
                }
            }
            server.recordHandle = nextRecordHandle++;
            if (l2cap) {
                record.populateL2CAPAttributes((int) server.recordHandle, server.channel, params.uuid, params.name);
            }
            else {
                record.populateRFCOMMAttributes(server.recordHandle, server.channel, params.uuid, params.name, params.obex);
            }
            handle = nextHandle++;
            servers.put(Long.valueOf(handle), server);
        }
        try {
            updatePeripheral();
        }
        catch (IOException e) {
            closeServer(handle);
            throw e;
        }
        return handle;
    }

    private boolean isChannelUsed(boolean l2cap, int channel) {
        for (Server server : servers.values()) {
            if (server.l2cap == l2cap && server.channel == channel) {
                return true;
            }
        }
        return false;
    }

    private long acceptAndOpen(long handle) throws IOException {
        Server server;
        synchronized (this) {
            server = servers.get(Long.valueOf(handle));
        }
        if (server == null) {
            throw new IOException("Notifier is closed");
        }
        Incoming incoming;
        synchronized (this) {
            while (server.pending.isEmpty() && !server.closed) {
                try {
                    wait();
                }
                catch (InterruptedException e) {
                    throw new InterruptedIOException();
                }
            }
            if (server.closed) {
                throw new InterruptedIOException("Notifier is closed");
            }
            incoming = server.pending.remove(0);
        }
        Conn conn = new Conn();
        conn.channel = incoming.channel;
        conn.in = incoming.channel.getInputStream();
        conn.out = incoming.channel.getOutputStream();
        conn.remoteAddress = incoming.peer.address;
        conn.l2cap = server.l2cap;
        conn.secure = incoming.channel.isSecure();
        conn.receiveMTU = server.receiveMTU;
        conn.transmitMTU = incoming.request.receiveMTU;
        if (conn.l2cap) {
            startPacketReader(conn);
        }
        return register(conn);
    }

    private void closeServer(long handle) {
        Server server;
        synchronized (this) {
            server = servers.remove(Long.valueOf(handle));
            if (server == null) {
                return;
            }
            server.closed = true;
            notifyAll();
        }
        // connections that were never accepted
        for (Incoming incoming : server.pending) {
            incoming.channel.close();
        }
        try {
            updatePeripheral();
        }
        catch (IOException e) {
            DebugLog.error("update peripheral", e);
        }
    }

    // ---------------------- Client and Server RFCOMM connections

    public long connectionRfOpenClientConnection(BluetoothConnectionParams params) throws IOException {
        verifyDeviceReady();
        Request request = new Request();
        request.type = Jsr82Wire.TYPE_RFCOMM;
        request.channel = params.channel;
        request.flags = (params.authenticate ? Jsr82Wire.FLAG_AUTHENTICATE : 0) | (params.encrypt ? Jsr82Wire.FLAG_ENCRYPT : 0);
        return register(connect(params.address, request, params.authenticate || params.encrypt, params.timeout));
    }

    public int rfGetSecurityOpt(long handle, int expected) throws IOException {
        return connection(handle).secure ? ServiceRecord.AUTHENTICATE_ENCRYPT : ServiceRecord.NOAUTHENTICATE_NOENCRYPT;
    }

    public void connectionRfCloseClientConnection(long handle) throws IOException {
        closeConnection(handle);
    }

    public void connectionRfCloseServerConnection(long handle) throws IOException {
        closeConnection(handle);
    }

    public long rfServerOpen(BluetoothConnectionNotifierParams params, ServiceRecordImpl serviceRecord) throws IOException {
        return openServer(false, params, 0, 0, serviceRecord);
    }

    public void rfServerUpdateServiceRecord(long handle, ServiceRecordImpl serviceRecord, boolean acceptAndOpen) throws ServiceRegistrationException {
        // records are serialized when a service search arrives, so the change is already visible
    }

    public long rfServerAcceptAndOpenRfServerConnection(long handle) throws IOException {
        return acceptAndOpen(handle);
    }

    public void rfServerClose(long handle, ServiceRecordImpl serviceRecord) throws IOException {
        closeServer(handle);
    }

    public long getConnectionRfRemoteAddress(long handle) throws IOException {
        return connection(handle).remoteAddress;
    }

    public boolean rfEncrypt(long address, long handle, boolean on) throws IOException {
        // the encryption of a CoreBluetooth L2CAP channel is fixed when it is published
        return false;
    }

    public int connectionRfRead(long handle) throws IOException {
        return connection(handle).in.read();
    }

    public int connectionRfRead(long handle, byte[] b, int off, int len) throws IOException {
        return connection(handle).in.read(b, off, len);
    }

    public int connectionRfReadAvailable(long handle) throws IOException {
        return connection(handle).in.available();
    }

    /**
     * Like real RFCOMM data is sent straight away, a lot of JSR-82 apps never call flush.
     */
    public void connectionRfWrite(long handle, int b) throws IOException {
        Conn conn = connection(handle);
        synchronized (conn.out) {
            conn.out.write(b);
            conn.out.flush();
        }
    }

    public void connectionRfWrite(long handle, byte[] b, int off, int len) throws IOException {
        Conn conn = connection(handle);
        synchronized (conn.out) {
            conn.out.write(b, off, len);
            conn.out.flush();
        }
    }

    public void connectionRfFlush(long handle) throws IOException {
        Conn conn = connection(handle);
        synchronized (conn.out) {
            conn.out.flush();
        }
    }

    // ---------------------- Client and Server L2CAP connections

    public long l2OpenClientConnection(BluetoothConnectionParams params, int receiveMTU, int transmitMTU) throws IOException {
        verifyDeviceReady();
        Request request = new Request();
        request.type = Jsr82Wire.TYPE_L2CAP;
        request.channel = params.channel;
        request.receiveMTU = receiveMTU;
        request.transmitMTU = transmitMTU > 0 ? transmitMTU : 0;
        request.flags = (params.authenticate ? Jsr82Wire.FLAG_AUTHENTICATE : 0) | (params.encrypt ? Jsr82Wire.FLAG_ENCRYPT : 0);
        Conn conn = connect(params.address, request, params.authenticate || params.encrypt, params.timeout);
        startPacketReader(conn);
        return register(conn);
    }

    private void startPacketReader(final Conn conn) {
        Thread reader = new Thread("JSR82-L2CAP-Reader") {
            public void run() {
                try {
                    byte[] packet;
                    while ((packet = Jsr82Wire.readPacket(conn.in)) != null) {
                        synchronized (conn) {
                            conn.packets.addElement(packet);
                            conn.notifyAll();
                        }
                    }
                }
                catch (IOException e) {
                    DebugLog.debug("L2CAP connection closed", e);
                }
                finally {
                    synchronized (conn) {
                        conn.eof = true;
                        conn.notifyAll();
                    }
                }
            }
        };
        reader.setDaemon(true);
        reader.start();
    }

    public void l2CloseClientConnection(long handle) throws IOException {
        closeConnection(handle);
    }

    public long l2ServerOpen(BluetoothConnectionNotifierParams params, int receiveMTU, int transmitMTU, ServiceRecordImpl serviceRecord)
            throws IOException {
        return openServer(true, params, receiveMTU, transmitMTU, serviceRecord);
    }

    public void l2ServerUpdateServiceRecord(long handle, ServiceRecordImpl serviceRecord, boolean acceptAndOpen) throws ServiceRegistrationException {
        // records are serialized when a service search arrives, so the change is already visible
    }

    public long l2ServerAcceptAndOpenServerConnection(long handle) throws IOException {
        return acceptAndOpen(handle);
    }

    public void l2CloseServerConnection(long handle) throws IOException {
        closeConnection(handle);
    }

    public void l2ServerClose(long handle, ServiceRecordImpl serviceRecord) throws IOException {
        closeServer(handle);
    }

    public int l2GetSecurityOpt(long handle, int expected) throws IOException {
        return rfGetSecurityOpt(handle, expected);
    }

    public int l2GetTransmitMTU(long handle) throws IOException {
        return connection(handle).transmitMTU;
    }

    public int l2GetReceiveMTU(long handle) throws IOException {
        return connection(handle).receiveMTU;
    }

    public boolean l2Ready(long handle) throws IOException {
        Conn conn = connection(handle);
        synchronized (conn) {
            // when the remote closed the connection receive will not block, it throws
            return !conn.packets.isEmpty() || conn.eof;
        }
    }

    public int l2Receive(long handle, byte[] inBuf) throws IOException {
        Conn conn = connection(handle);
        byte[] packet;
        synchronized (conn) {
            while (conn.packets.isEmpty() && !conn.eof) {
                try {
                    conn.wait();
                }
                catch (InterruptedException e) {
                    throw new InterruptedIOException();
                }
            }
            if (conn.packets.isEmpty()) {
                throw new IOException("Connection closed");
            }
            packet = conn.packets.remove(0);
        }
        // JSR-82: if the packet is bigger then the buffer the rest is discarded
        int length = Math.min(packet.length, inBuf.length);
        System.arraycopy(packet, 0, inBuf, 0, length);
        return length;
    }

    public void l2Send(long handle, byte[] data, int transmitMTU) throws IOException {
        Conn conn = connection(handle);
        int length = data.length;
        if (transmitMTU > 0 && length > transmitMTU) {
            length = transmitMTU;
        }
        if (length > conn.transmitMTU) {
            length = conn.transmitMTU;
        }
        synchronized (conn.out) {
            Jsr82Wire.writePacket(conn.out, data, length);
        }
    }

    public long l2RemoteAddress(long handle) throws IOException {
        return connection(handle).remoteAddress;
    }

    public boolean l2Encrypt(long address, long handle, boolean on) throws IOException {
        return rfEncrypt(address, handle, on);
    }
}
