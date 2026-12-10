package net.yura.ios.bluetooth;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import javax.bluetooth.BluetoothConnectionException;
import javax.bluetooth.DataElement;
import javax.bluetooth.DeviceClass;
import javax.bluetooth.DiscoveryAgent;
import javax.bluetooth.DiscoveryListener;
import javax.bluetooth.L2CAPConnection;
import javax.bluetooth.L2CAPConnectionNotifier;
import javax.bluetooth.LocalDevice;
import javax.bluetooth.RemoteDevice;
import javax.bluetooth.ServiceRecord;
import javax.bluetooth.UUID;
import javax.microedition.io.Connection;
import javax.microedition.io.Connector;
import javax.microedition.io.StreamConnection;
import javax.microedition.io.StreamConnectionNotifier;
import javax.obex.ClientSession;
import javax.obex.HeaderSet;
import javax.obex.Operation;
import javax.obex.ResponseCodes;
import javax.obex.ServerRequestHandler;
import javax.obex.SessionNotifier;
import com.intel.bluetooth.BlueCoveConfigProperties;
import com.intel.bluetooth.BlueCoveImpl;
import com.intel.bluetooth.EmulatorTestsHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs the JSR-82 API end to end on {@link com.intel.bluetooth.BluetoothStackIOS}, every device is a separate thread
 * with its own stack on top of a {@link LoopbackTransport}.
 */
@Timeout(60)
public class BluetoothStackIOSTest {

    private static final UUID SERVICE_UUID = new UUID("B10E5E7C1D2E4F60A1B2C3D4E5F60718", false);

    private static final UUID OTHER_UUID = new UUID("B10E5E7C1D2E4F60A1B2C3D4E5F60719", false);

    private final BlockingQueue<Object> fromOther = new LinkedBlockingQueue<Object>();

    private final List<OtherDevice> others = new ArrayList<OtherDevice>();

    @BeforeEach
    public void setUp() throws Exception {
        EmulatorTestsHelper.startInProcessServer();
        EmulatorTestsHelper.useThreadLocalEmulator();
    }

    @AfterEach
    public void tearDown() throws Exception {
        for (OtherDevice other : others) {
            other.thread.interrupt();
        }
        EmulatorTestsHelper.stopInProcessServer();
    }

    /**
     * Runs the task in another thread that is another Bluetooth device.
     */
    private OtherDevice other(Callable<Object> task) throws Exception {
        OtherDevice other = new OtherDevice(task);
        others.add(other);
        return other;
    }

    private static class OtherDevice {
        private final Thread thread;
        private final CountDownLatch done = new CountDownLatch(1);
        private volatile Object result;
        private volatile Throwable error;

        OtherDevice(final Callable<Object> task) throws Exception {
            thread = EmulatorTestsHelper.runNewEmulatorStack(new Runnable() {
                public void run() {
                    try {
                        result = task.call();
                    }
                    catch (Throwable t) {
                        error = t;
                    }
                    finally {
                        done.countDown();
                    }
                }
            });
        }

        Object get() throws Exception {
            assertTrue(done.await(30, TimeUnit.SECONDS), "other device timed out");
            if (error instanceof Exception) {
                throw (Exception) error;
            }
            if (error != null) {
                throw new RuntimeException(error);
            }
            return result;
        }
    }

    private Object take() throws InterruptedException {
        Object value = fromOther.poll(30, TimeUnit.SECONDS);
        assertNotNull(value, "nothing received from other device");
        return value;
    }

    private static class Collector implements DiscoveryListener {
        final List<RemoteDevice> devices = Collections.synchronizedList(new ArrayList<RemoteDevice>());
        final List<DeviceClass> classes = Collections.synchronizedList(new ArrayList<DeviceClass>());
        final List<ServiceRecord> records = Collections.synchronizedList(new ArrayList<ServiceRecord>());
        final CountDownLatch completed = new CountDownLatch(1);
        volatile int result = -1;

        public void deviceDiscovered(RemoteDevice device, DeviceClass deviceClass) {
            devices.add(device);
            classes.add(deviceClass);
        }

        public void servicesDiscovered(int transID, ServiceRecord[] serviceRecords) {
            records.addAll(java.util.Arrays.asList(serviceRecords));
        }

        public void serviceSearchCompleted(int transID, int respCode) {
            result = respCode;
            completed.countDown();
        }

        public void inquiryCompleted(int discType) {
            result = discType;
            completed.countDown();
        }

        int await() throws InterruptedException {
            assertTrue(completed.await(30, TimeUnit.SECONDS), "discovery did not complete");
            return result;
        }

        RemoteDevice find(String address) {
            synchronized (devices) {
                for (RemoteDevice device : devices) {
                    if (device.getBluetoothAddress().equals(address)) {
                        return device;
                    }
                }
            }
            return null;
        }
    }

    private Collector inquiry(int accessCode) throws Exception {
        Collector collector = new Collector();
        assertTrue(LocalDevice.getLocalDevice().getDiscoveryAgent().startInquiry(accessCode, collector));
        assertEquals(DiscoveryListener.INQUIRY_COMPLETED, collector.await());
        return collector;
    }

    private RemoteDevice discover(String address) throws Exception {
        RemoteDevice device = inquiry(DiscoveryAgent.GIAC).find(address);
        assertNotNull(device, "device " + address + " not found");
        return device;
    }

    private Collector search(int[] attrSet, UUID uuid, RemoteDevice device) throws Exception {
        Collector collector = new Collector();
        LocalDevice.getLocalDevice().getDiscoveryAgent().searchServices(attrSet, new UUID[] {uuid}, device, collector);
        collector.await();
        return collector;
    }

    /**
     * The other device opens the server and puts its address then the server notifier in {@link #fromOther}.
     */
    private interface Server {
        void serve(Connection notifier) throws Exception;
    }

    private OtherDevice server(final String url, final Server server) throws Exception {
        return other(new Callable<Object>() {
            public Object call() throws Exception {
                Connection notifier = Connector.open(url);
                fromOther.put(LocalDevice.getLocalDevice().getBluetoothAddress());
                fromOther.put(notifier);
                try {
                    server.serve(notifier);
                }
                finally {
                    notifier.close();
                }
                return null;
            }
        });
    }

    private static final Server ECHO = new Server() {
        public void serve(Connection notifier) throws Exception {
            StreamConnection conn = ((StreamConnectionNotifier) notifier).acceptAndOpen();
            InputStream in = conn.openInputStream();
            OutputStream out = conn.openOutputStream();
            int b;
            while ((b = in.read()) >= 0) {
                out.write(b);
            }
            in.close();
            out.close();
            conn.close();
        }
    };

    @Test
    public void testLocalDevice() throws Exception {
        LocalDevice local = LocalDevice.getLocalDevice();
        assertTrue(LocalDevice.isPowerOn());
        assertTrue(local.getBluetoothAddress().matches("[0-9A-F]{12}"), local.getBluetoothAddress());
        assertTrue(local.getFriendlyName().startsWith("Loopback "));
        assertEquals(0x0200, local.getDeviceClass().getMajorDeviceClass());
        assertEquals(0x0C, local.getDeviceClass().getMinorDeviceClass());
        assertEquals("1.1.1", LocalDevice.getProperty("bluetooth.api.version"));
        assertEquals("1.1.1", LocalDevice.getProperty("obex.api.version"));
        assertEquals("65535", LocalDevice.getProperty("bluetooth.l2cap.receiveMTU.max"));
        assertEquals("false", LocalDevice.getProperty("bluetooth.master.switch"));
        assertEquals("256", LocalDevice.getProperty("bluetooth.sd.attr.retrievable.max"));
        assertEquals("7", LocalDevice.getProperty("bluetooth.connected.devices.max"));
        assertEquals("ios", LocalDevice.getProperty("bluecove.stack"));

        assertEquals(DiscoveryAgent.GIAC, local.getDiscoverable());
        assertTrue(local.setDiscoverable(DiscoveryAgent.LIAC));
        assertEquals(DiscoveryAgent.LIAC, local.getDiscoverable());
        assertTrue(local.setDiscoverable(0x9E8B10));
        assertEquals(0x9E8B10, local.getDiscoverable());
        assertTrue(local.setDiscoverable(DiscoveryAgent.NOT_DISCOVERABLE));
        assertEquals(DiscoveryAgent.NOT_DISCOVERABLE, local.getDiscoverable());
        assertThrows(IllegalArgumentException.class, () -> local.setDiscoverable(0x123));
    }

    @Test
    public void testInquiryFindsDiscoverableDevice() throws Exception {
        other(new Callable<Object>() {
            public Object call() throws Exception {
                LocalDevice local = LocalDevice.getLocalDevice();
                local.setDiscoverable(DiscoveryAgent.GIAC);
                fromOther.put(local.getBluetoothAddress());
                fromOther.put(local.getFriendlyName());
                Thread.sleep(20000);
                return null;
            }
        });
        String address = (String) take();
        String name = (String) take();
        Collector collector = inquiry(DiscoveryAgent.GIAC);
        RemoteDevice device = collector.find(address);
        assertNotNull(device);
        assertEquals(name, device.getFriendlyName(false));
        assertEquals(name, device.getFriendlyName(true));
        assertEquals(0x0200, collector.classes.get(collector.devices.indexOf(device)).getMajorDeviceClass());
        assertFalse(device.getBluetoothAddress().equals(LocalDevice.getLocalDevice().getBluetoothAddress()));

        RemoteDevice[] cached = LocalDevice.getLocalDevice().getDiscoveryAgent().retrieveDevices(DiscoveryAgent.CACHED);
        assertNotNull(cached);
        assertEquals(address, cached[0].getBluetoothAddress());
    }

    private String discoverableDevice(final int mode) throws Exception {
        other(new Callable<Object>() {
            public Object call() throws Exception {
                LocalDevice local = LocalDevice.getLocalDevice();
                // make it advertise first, then switch to the mode to test
                local.setDiscoverable(DiscoveryAgent.GIAC);
                local.setDiscoverable(mode);
                fromOther.put(local.getBluetoothAddress());
                Thread.sleep(20000);
                return null;
            }
        });
        return (String) take();
    }

    @Test
    public void testInquiryAccessCodes() throws Exception {
        String limited = discoverableDevice(DiscoveryAgent.LIAC);
        String general = discoverableDevice(DiscoveryAgent.GIAC);
        String dedicated = discoverableDevice(0x9E8B20);

        Collector liac = inquiry(DiscoveryAgent.LIAC);
        assertNotNull(liac.find(limited));
        assertNull(liac.find(general));
        assertNull(liac.find(dedicated));

        Collector giac = inquiry(DiscoveryAgent.GIAC);
        assertNotNull(giac.find(limited));
        assertNotNull(giac.find(general));
        assertNull(giac.find(dedicated));

        Collector iac = inquiry(0x9E8B20);
        assertNotNull(iac.find(dedicated));
        assertNull(iac.find(general));
    }

    @Test
    public void testNotDiscoverableDeviceIsNotFound() throws Exception {
        String hidden = discoverableDevice(DiscoveryAgent.NOT_DISCOVERABLE);
        assertNull(inquiry(DiscoveryAgent.GIAC).find(hidden));
    }

    @Test
    public void testCancelInquiry() throws Exception {
        BlueCoveImpl.setConfigProperty(BlueCoveConfigProperties.PROPERTY_INQUIRY_DURATION, "20");
        DiscoveryAgent agent = LocalDevice.getLocalDevice().getDiscoveryAgent();
        Collector collector = new Collector();
        assertTrue(agent.startInquiry(DiscoveryAgent.GIAC, collector));
        assertTrue(agent.cancelInquiry(collector));
        assertEquals(DiscoveryListener.INQUIRY_TERMINATED, collector.await());
        assertFalse(agent.cancelInquiry(collector));
    }

    @Test
    public void testServiceSearch() throws Exception {
        server("btspp://localhost:" + SERVICE_UUID + ";name=Echo", ECHO);
        String address = (String) take();
        RemoteDevice device = discover(address);

        Collector found = search(new int[] {0x0100}, SERVICE_UUID, device);
        assertEquals(DiscoveryListener.SERVICE_SEARCH_COMPLETED, found.result);
        assertEquals(1, found.records.size());
        ServiceRecord record = found.records.get(0);
        assertEquals("Echo", record.getAttributeValue(0x0100).getValue());
        assertNotNull(record.getAttributeValue(0x0000));
        assertNotNull(record.getAttributeValue(0x0001));
        assertNotNull(record.getAttributeValue(0x0004));
        assertEquals(address, record.getHostDevice().getBluetoothAddress());
        String url = record.getConnectionURL(ServiceRecord.NOAUTHENTICATE_NOENCRYPT, false);
        assertTrue(url.startsWith("btspp://" + address + ":1"), url);

        // the service name was not asked for, populateRecord gets it
        ServiceRecord defaults = search(null, SERVICE_UUID, device).records.get(0);
        assertNull(defaults.getAttributeValue(0x0100));
        assertTrue(defaults.populateRecord(new int[] {0x0100}));
        assertEquals("Echo", defaults.getAttributeValue(0x0100).getValue());

        // every RFCOMM record has the L2CAP and RFCOMM protocol UUIDs
        assertEquals(1, search(null, new UUID(0x0100), device).records.size());
        assertEquals(1, search(null, new UUID(0x0003), device).records.size());
        assertEquals(DiscoveryListener.SERVICE_SEARCH_NO_RECORDS, search(null, OTHER_UUID, device).result);

        DiscoveryAgent agent = LocalDevice.getLocalDevice().getDiscoveryAgent();
        String selected = agent.selectService(SERVICE_UUID, ServiceRecord.NOAUTHENTICATE_NOENCRYPT, false);
        assertTrue(selected.startsWith("btspp://" + address), selected);
        assertNull(agent.selectService(OTHER_UUID, ServiceRecord.NOAUTHENTICATE_NOENCRYPT, false));
        assertFalse(agent.cancelServiceSearch(12345));
    }

    @Test
    public void testRfcommConnection() throws Exception {
        OtherDevice server = server("btspp://localhost:" + SERVICE_UUID + ";name=Echo", new Server() {
            public void serve(Connection notifier) throws Exception {
                StreamConnection conn = ((StreamConnectionNotifier) notifier).acceptAndOpen();
                RemoteDevice client = RemoteDevice.getRemoteDevice(conn);
                fromOther.put(client.getBluetoothAddress());
                fromOther.put(client.getFriendlyName(false));
                InputStream in = conn.openInputStream();
                OutputStream out = conn.openOutputStream();
                int b;
                while ((b = in.read()) >= 0) {
                    out.write(b);
                }
                in.close();
                out.close();
                conn.close();
            }
        });
        String address = (String) take();
        take();
        String url = LocalDevice.getLocalDevice().getDiscoveryAgent().selectService(SERVICE_UUID, ServiceRecord.NOAUTHENTICATE_NOENCRYPT, false);
        StreamConnection conn = (StreamConnection) Connector.open(url);
        assertEquals(address, RemoteDevice.getRemoteDevice(conn).getBluetoothAddress());
        assertEquals(LocalDevice.getLocalDevice().getBluetoothAddress(), take());
        assertEquals(LocalDevice.getLocalDevice().getFriendlyName(), take());

        byte[] data = new byte[5000];
        for (int i = 0; i < data.length; i++) {
            data[i] = (byte) i;
        }
        OutputStream out = conn.openOutputStream();
        InputStream in = conn.openInputStream();
        out.write(data);
        byte[] echo = new byte[data.length];
        int read = 0;
        while (read < echo.length) {
            int count = in.read(echo, read, echo.length - read);
            assertTrue(count > 0);
            read += count;
        }
        assertArrayEquals(data, echo);
        // like all GCF connections the link is only closed once the streams are closed too
        in.close();
        out.close();
        conn.close();
        server.get();
    }

    @Test
    public void testConnectBeforeAcceptAndOpen() throws Exception {
        final CountDownLatch connected = new CountDownLatch(1);
        OtherDevice server = server("btspp://localhost:" + SERVICE_UUID + ";name=Late", new Server() {
            public void serve(Connection notifier) throws Exception {
                // like a BR/EDR listening socket, the client is connected before acceptAndOpen is called
                assertTrue(connected.await(20, TimeUnit.SECONDS));
                StreamConnection conn = ((StreamConnectionNotifier) notifier).acceptAndOpen();
                InputStream in = conn.openInputStream();
                fromOther.put(Integer.valueOf(in.read()));
                in.close();
                conn.close();
            }
        });
        String address = (String) take();
        take();
        StreamConnection conn = (StreamConnection) Connector.open("btspp://" + address + ":1");
        OutputStream out = conn.openOutputStream();
        out.write(99);
        connected.countDown();
        assertEquals(99, take());
        out.close();
        conn.close();
        server.get();
    }

    @Test
    public void testL2capConnection() throws Exception {
        OtherDevice server = server("btl2cap://localhost:" + SERVICE_UUID + ";name=L2;ReceiveMTU=512", new Server() {
            public void serve(Connection notifier) throws Exception {
                L2CAPConnection conn = ((L2CAPConnectionNotifier) notifier).acceptAndOpen();
                fromOther.put(new int[] {conn.getReceiveMTU(), conn.getTransmitMTU()});
                byte[] buffer = new byte[conn.getReceiveMTU()];
                while (true) {
                    int length;
                    try {
                        length = conn.receive(buffer);
                    }
                    catch (IOException closed) {
                        break;
                    }
                    byte[] packet = new byte[length];
                    System.arraycopy(buffer, 0, packet, 0, length);
                    conn.send(packet);
                }
                conn.close();
            }
        });
        String address = (String) take();
        take();
        String url = LocalDevice.getLocalDevice().getDiscoveryAgent().selectService(SERVICE_UUID, ServiceRecord.NOAUTHENTICATE_NOENCRYPT, false);
        assertTrue(url.startsWith("btl2cap://" + address + ":1001"), url);
        L2CAPConnection conn = (L2CAPConnection) Connector.open(url + ";ReceiveMTU=256");
        assertEquals(256, conn.getReceiveMTU());
        assertEquals(512, conn.getTransmitMTU());
        int[] serverMTU = (int[]) take();
        assertEquals(512, serverMTU[0]);
        assertEquals(256, serverMTU[1]);

        // packet boundaries are kept, including empty packets
        int[] sizes = {10, 0, 200, 1};
        for (int size : sizes) {
            conn.send(new byte[size]);
        }
        byte[] buffer = new byte[256];
        for (int size : sizes) {
            assertEquals(size, conn.receive(buffer));
        }

        // the server can only send 256 bytes back, and a too small buffer drops the rest of the packet
        byte[] big = new byte[400];
        big[0] = 1;
        big[9] = 9;
        conn.send(big);
        conn.send(new byte[] {7});
        byte[] small = new byte[10];
        assertEquals(10, conn.receive(small));
        assertEquals(1, small[0]);
        assertEquals(9, small[9]);
        long end = System.currentTimeMillis() + 5000;
        while (!conn.ready() && System.currentTimeMillis() < end) {
            Thread.sleep(10);
        }
        assertTrue(conn.ready());
        assertEquals(1, conn.receive(buffer));
        assertEquals(7, buffer[0]);
        conn.close();
        server.get();
    }

    @Test
    public void testL2capUnacceptableMTU() throws Exception {
        server("btl2cap://localhost:" + SERVICE_UUID + ";name=L2;ReceiveMTU=100", new Server() {
            public void serve(Connection notifier) throws Exception {
                ((L2CAPConnectionNotifier) notifier).acceptAndOpen().close();
            }
        });
        String address = (String) take();
        take();
        // we insist on sending bigger packets then the server can receive
        BluetoothConnectionException e = assertThrows(BluetoothConnectionException.class,
                () -> Connector.open("btl2cap://" + address + ":1001;TransmitMTU=200"));
        assertEquals(BluetoothConnectionException.UNACCEPTABLE_PARAMS, e.getStatus());
        L2CAPConnection conn = (L2CAPConnection) Connector.open("btl2cap://" + address + ":1001;TransmitMTU=100");
        assertEquals(100, conn.getTransmitMTU());
        conn.close();
    }

    @Test
    public void testUnknownChannelAndPSM() throws Exception {
        server("btspp://localhost:" + SERVICE_UUID + ";name=Echo", ECHO);
        String address = (String) take();
        BluetoothConnectionException rfcomm = assertThrows(BluetoothConnectionException.class, () -> Connector.open("btspp://" + address + ":7"));
        assertEquals(BluetoothConnectionException.FAILED_NOINFO, rfcomm.getStatus());
        BluetoothConnectionException l2cap = assertThrows(BluetoothConnectionException.class, () -> Connector.open("btl2cap://" + address + ":1003"));
        assertEquals(BluetoothConnectionException.UNKNOWN_PSM, l2cap.getStatus());
        BluetoothConnectionException noDevice = assertThrows(BluetoothConnectionException.class, () -> Connector.open("btspp://001122334455:1"));
        assertEquals(BluetoothConnectionException.FAILED_NOINFO, noDevice.getStatus());
    }

    @Test
    public void testAuthenticatedService() throws Exception {
        server("btspp://localhost:" + SERVICE_UUID + ";name=Secure;authenticate=true", ECHO);
        String address = (String) take();
        BluetoothConnectionException blocked = assertThrows(BluetoothConnectionException.class,
                () -> Connector.open("btspp://" + address + ":1;authenticate=false"));
        assertEquals(BluetoothConnectionException.SECURITY_BLOCK, blocked.getStatus());

        String url = LocalDevice.getLocalDevice().getDiscoveryAgent().selectService(SERVICE_UUID, ServiceRecord.AUTHENTICATE_NOENCRYPT, false);
        assertTrue(url.contains("authenticate=true"), url);
        StreamConnection conn = (StreamConnection) Connector.open(url);
        RemoteDevice device = RemoteDevice.getRemoteDevice(conn);
        assertTrue(device.isAuthenticated());
        conn.openOutputStream().write(42);
        assertEquals(42, conn.openInputStream().read());
        conn.close();
    }

    @Test
    public void testAuthenticateRemoteDevice() throws Exception {
        server("btspp://localhost:" + SERVICE_UUID + ";name=Echo", ECHO);
        String address = (String) take();
        take();
        StreamConnection conn = (StreamConnection) Connector.open("btspp://" + address + ":1");
        RemoteDevice device = RemoteDevice.getRemoteDevice(conn);
        assertFalse(device.isAuthenticated());
        assertFalse(device.isEncrypted());
        assertTrue(device.authenticate());
        assertTrue(device.isAuthenticated());
        conn.close();
        // JSR-82: authenticate needs an open connection
        assertThrows(IOException.class, () -> device.authenticate());
    }

    @Test
    public void testUpdateRecord() throws Exception {
        server("btspp://localhost:" + SERVICE_UUID + ";name=Echo", new Server() {
            public void serve(Connection notifier) throws Exception {
                ServiceRecord record = LocalDevice.getLocalDevice().getRecord(notifier);
                record.setAttributeValue(0x4000, new DataElement(DataElement.STRING, "updated"));
                record.setDeviceServiceClasses(0x100000);
                LocalDevice.getLocalDevice().updateRecord(record);
                fromOther.put(Integer.valueOf(LocalDevice.getLocalDevice().getDeviceClass().getServiceClasses()));
                ((StreamConnectionNotifier) notifier).acceptAndOpen().close();
            }
        });
        String address = (String) take();
        take();
        assertTrue((((Integer) take()).intValue() & 0x100000) != 0);
        Collector discovered = inquiry(DiscoveryAgent.GIAC);
        RemoteDevice device = discovered.find(address);
        assertTrue((discovered.classes.get(discovered.devices.indexOf(device)).getServiceClasses() & 0x100000) != 0);
        ServiceRecord record = search(new int[] {0x4000}, SERVICE_UUID, device).records.get(0);
        assertEquals("updated", record.getAttributeValue(0x4000).getValue());
    }

    @Test
    public void testCloseNotifierStopsAcceptAndOpen() throws Exception {
        final StreamConnectionNotifier notifier = (StreamConnectionNotifier) Connector.open("btspp://localhost:" + SERVICE_UUID);
        final BlockingQueue<Object> result = new LinkedBlockingQueue<Object>();
        Thread acceptor = new Thread() {
            public void run() {
                try {
                    notifier.acceptAndOpen();
                    result.add("accepted");
                }
                catch (IOException e) {
                    result.add(e);
                }
            }
        };
        acceptor.start();
        Thread.sleep(200);
        notifier.close();
        assertTrue(result.poll(10, TimeUnit.SECONDS) instanceof IOException);
    }

    @Test
    public void testObexPutAndGet() throws Exception {
        final byte[] data = "Shithead over OBEX".getBytes("UTF-8");
        final ByteArrayOutputStream received = new ByteArrayOutputStream();
        server("btgoep://localhost:" + SERVICE_UUID + ";name=OBEX", new Server() {
            public void serve(Connection notifier) throws Exception {
                Connection conn = ((SessionNotifier) notifier).acceptAndOpen(new ServerRequestHandler() {
                    public int onPut(Operation op) {
                        try {
                            InputStream in = op.openInputStream();
                            int b;
                            while ((b = in.read()) >= 0) {
                                received.write(b);
                            }
                            in.close();
                            return ResponseCodes.OBEX_HTTP_OK;
                        }
                        catch (IOException e) {
                            return ResponseCodes.OBEX_HTTP_INTERNAL_ERROR;
                        }
                    }

                    public int onGet(Operation op) {
                        try {
                            OutputStream out = op.openOutputStream();
                            out.write(received.toByteArray());
                            out.close();
                            return ResponseCodes.OBEX_HTTP_OK;
                        }
                        catch (IOException e) {
                            return ResponseCodes.OBEX_HTTP_INTERNAL_ERROR;
                        }
                    }
                });
                fromOther.put(conn);
                Thread.sleep(20000);
            }
        });
        take();
        take();
        String url = LocalDevice.getLocalDevice().getDiscoveryAgent().selectService(SERVICE_UUID, ServiceRecord.NOAUTHENTICATE_NOENCRYPT, false);
        ClientSession session = (ClientSession) Connector.open(url);
        assertEquals(ResponseCodes.OBEX_HTTP_OK, session.connect(null).getResponseCode());

        HeaderSet put = session.createHeaderSet();
        put.setHeader(HeaderSet.NAME, "game.txt");
        Operation putOperation = session.put(put);
        OutputStream out = putOperation.openOutputStream();
        out.write(data);
        out.close();
        assertEquals(ResponseCodes.OBEX_HTTP_OK, putOperation.getResponseCode());
        putOperation.close();

        HeaderSet get = session.createHeaderSet();
        get.setHeader(HeaderSet.NAME, "game.txt");
        Operation getOperation = session.get(get);
        InputStream in = getOperation.openInputStream();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) >= 0) {
            body.write(b);
        }
        in.close();
        assertEquals(ResponseCodes.OBEX_HTTP_OK, getOperation.getResponseCode());
        getOperation.close();
        assertArrayEquals(data, body.toByteArray());

        session.disconnect(null);
        session.close();
    }
}
