package net.yura.ios.bluetooth;

import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * In memory {@link BLETransport}, every instance is a device and all instances in the JVM can see each other.
 * <p>
 * Used to run the JSR-82 API (and the iOS stack) end to end in unit tests, the way BlueCove used its emulator.
 */
public class LoopbackTransport implements BLETransport {

    private static final Map<String, LoopbackTransport> AIR = new HashMap<String, LoopbackTransport>();

    private static int deviceCount;

    private final String peerId;

    private final long address;

    private final String name;

    private Listener listener;

    private boolean open;

    private boolean poweredOn = true;

    private boolean advertising;

    private boolean scanning;

    private byte[] deviceInfo;

    private int nextPSM = 0x80;

    private final Map<Integer, Boolean> published = new HashMap<Integer, Boolean>();

    private final List<Channel> channels = new ArrayList<Channel>();

    public LoopbackTransport() {
        synchronized (AIR) {
            deviceCount++;
            peerId = "peer-" + deviceCount;
            address = 0x0B1E00000000L + deviceCount;
            name = "Loopback " + deviceCount;
        }
    }

    /**
     * Forgets all the devices, call between tests.
     */
    public static void reset() {
        List<LoopbackTransport> all;
        synchronized (AIR) {
            all = new ArrayList<LoopbackTransport>(AIR.values());
        }
        for (LoopbackTransport transport : all) {
            transport.close();
        }
    }

    private static LoopbackTransport find(String peerId) throws IOException {
        synchronized (AIR) {
            LoopbackTransport transport = AIR.get(peerId);
            if (transport == null || !transport.poweredOn) {
                throw new IOException("peer " + peerId + " not in range");
            }
            return transport;
        }
    }

    /**
     * Callbacks happen on other threads, like CoreBluetooth delegate callbacks.
     */
    private static void async(Runnable runnable) {
        Thread thread = new Thread(runnable, "Loopback-Callback");
        thread.setDaemon(true);
        thread.start();
    }

    public void open(Listener listener) throws IOException {
        this.listener = listener;
        synchronized (AIR) {
            open = true;
            AIR.put(peerId, this);
        }
    }

    public void close() {
        List<Channel> toClose;
        synchronized (AIR) {
            open = false;
            AIR.remove(peerId);
            toClose = new ArrayList<Channel>(channels);
            channels.clear();
        }
        for (Channel channel : toClose) {
            channel.close();
        }
    }

    public boolean isPoweredOn() {
        return poweredOn;
    }

    public long getLocalAddress() {
        return address;
    }

    public String getLocalName() {
        return name;
    }

    public int publishChannel(boolean secure) throws IOException {
        synchronized (AIR) {
            int psm = nextPSM++;
            published.put(psm, secure);
            return psm;
        }
    }

    public void unpublishChannel(int psm) {
        synchronized (AIR) {
            published.remove(psm);
        }
    }

    public void setDeviceInfo(byte[] value) throws IOException {
        synchronized (AIR) {
            deviceInfo = value.clone();
        }
    }

    public void setAdvertising(boolean advertise) throws IOException {
        List<LoopbackTransport> scanners = new ArrayList<LoopbackTransport>();
        synchronized (AIR) {
            advertising = advertise;
            if (advertise) {
                for (LoopbackTransport transport : AIR.values()) {
                    if (transport != this && transport.scanning) {
                        scanners.add(transport);
                    }
                }
            }
        }
        for (final LoopbackTransport scanner : scanners) {
            async(new Runnable() {
                public void run() {
                    scanner.listener.peerDiscovered(peerId, name);
                }
            });
        }
    }

    public void startScan() throws IOException {
        final List<LoopbackTransport> found = new ArrayList<LoopbackTransport>();
        synchronized (AIR) {
            scanning = true;
            for (LoopbackTransport transport : AIR.values()) {
                if (transport != this && transport.advertising) {
                    found.add(transport);
                }
            }
        }
        async(new Runnable() {
            public void run() {
                for (LoopbackTransport transport : found) {
                    listener.peerDiscovered(transport.peerId, transport.name);
                }
            }
        });
    }

    public void stopScan() {
        synchronized (AIR) {
            scanning = false;
        }
    }

    public byte[] readDeviceInfo(String peerId, int timeout) throws IOException {
        LoopbackTransport peer = find(peerId);
        synchronized (AIR) {
            if (peer.deviceInfo == null) {
                throw new IOException("no bridge service on " + peerId);
            }
            return peer.deviceInfo.clone();
        }
    }

    public BLEChannel openChannel(String peerId, int psm, int timeout) throws IOException {
        final LoopbackTransport peer = find(peerId);
        Pipe toServer = new Pipe();
        Pipe toClient = new Pipe();
        final Channel server;
        Channel client;
        synchronized (AIR) {
            Boolean secure = peer.published.get(psm);
            if (secure == null) {
                throw new IOException("PSM " + Integer.toHexString(psm) + " not published on " + peerId);
            }
            client = new Channel(psm, peerId, secure, toClient, toServer);
            server = new Channel(psm, this.peerId, secure, toServer, toClient);
            channels.add(client);
            peer.channels.add(server);
        }
        async(new Runnable() {
            public void run() {
                peer.listener.channelOpened(server);
            }
        });
        return client;
    }

    /**
     * One direction of a channel, a thread safe unbounded byte queue.
     */
    static class Pipe {

        private byte[] buffer = new byte[1024];

        private int start;

        private int end;

        private boolean writerClosed;

        private boolean readerClosed;

        synchronized void write(byte[] b, int off, int len) throws IOException {
            if (readerClosed || writerClosed) {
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
            while (start == end && !writerClosed && !readerClosed) {
                try {
                    wait();
                }
                catch (InterruptedException e) {
                    throw new InterruptedIOException();
                }
            }
            if (readerClosed) {
                throw new IOException("Channel closed");
            }
            if (start == end) {
                return -1;
            }
            int count = Math.min(len, end - start);
            System.arraycopy(buffer, start, b, off, count);
            start += count;
            return count;
        }

        synchronized int available() {
            return end - start;
        }

        synchronized void closeWriter() {
            writerClosed = true;
            notifyAll();
        }

        synchronized void closeReader() {
            readerClosed = true;
            notifyAll();
        }
    }

    class Channel implements BLEChannel {

        private final int psm;

        private final String remotePeerId;

        private final boolean secure;

        private final Pipe in;

        private final Pipe out;

        private final InputStream inputStream = new InputStream() {
            public int read() throws IOException {
                byte[] b = new byte[1];
                return read(b, 0, 1) < 0 ? -1 : b[0] & 0xFF;
            }

            public int read(byte[] b, int off, int len) throws IOException {
                if (len == 0) {
                    return 0;
                }
                return in.read(b, off, len);
            }

            public int available() {
                return in.available();
            }
        };

        private final OutputStream outputStream = new OutputStream() {
            public void write(int b) throws IOException {
                write(new byte[] {(byte) b}, 0, 1);
            }

            public void write(byte[] b, int off, int len) throws IOException {
                out.write(b, off, len);
            }
        };

        Channel(int psm, String remotePeerId, boolean secure, Pipe in, Pipe out) {
            this.psm = psm;
            this.remotePeerId = remotePeerId;
            this.secure = secure;
            this.in = in;
            this.out = out;
        }

        public int getPSM() {
            return psm;
        }

        public String getPeerId() {
            return remotePeerId;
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
            out.closeWriter();
            in.closeReader();
        }
    }
}
