package net.yura.ios.bluetooth;

import java.io.IOException;

/**
 * The small set of Bluetooth Low Energy primitives the iOS JSR-82 stack ({@link com.intel.bluetooth.BluetoothStackIOS})
 * needs from the platform.
 * <p>
 * On a device this is implemented by <code>CoreBluetoothTransport</code> (CoreBluetooth through the MOE bindings), in
 * unit tests by an in memory loopback implementation.
 * <p>
 * Every device publishes one GATT service ({@link Jsr82Wire#BRIDGE_SERVICE_UUID}) with a single readable characteristic
 * ({@link Jsr82Wire#DEVICE_INFO_CHARACTERISTIC_UUID}) that holds the {@link Jsr82Wire.DeviceInfo}, and up to two L2CAP
 * connection oriented channels (one plain, one that requires encryption/pairing). Everything else (RFCOMM, L2CAP and SDP)
 * is tunnelled over those channels by the stack.
 * <p>
 * All methods may block, implementations must not call back into the {@link Listener} while holding locks the stack
 * could be waiting on.
 */
public interface BLETransport {

    interface Listener {

        /**
         * A peripheral advertising {@link Jsr82Wire#BRIDGE_SERVICE_UUID} was seen while scanning.
         *
         * @param peerId transport specific identifier that can be passed to {@link #readDeviceInfo} and {@link #openChannel}
         * @param name   the advertised name, may be null
         */
        void peerDiscovered(String peerId, String name);

        /**
         * A remote central opened one of our published L2CAP channels.
         */
        void channelOpened(BLEChannel channel);

        /**
         * The Bluetooth radio was switched on or off.
         */
        void poweredStateChanged(boolean poweredOn);
    }

    /**
     * Starts the transport and waits until the state of the Bluetooth radio is known.
     *
     * @throws IOException if Bluetooth LE is not supported or the app is not authorized to use it
     */
    void open(Listener listener) throws IOException;

    void close();

    boolean isPoweredOn();

    /**
     * iOS never exposes the real Bluetooth address, so this is a stable random 48 bit address the transport persists.
     */
    long getLocalAddress();

    String getLocalName();

    /**
     * Publishes a new L2CAP channel that remote centrals can open.
     *
     * @param secure if true connecting to the channel requires an encrypted (paired) link
     * @return the PSM assigned by the platform
     */
    int publishChannel(boolean secure) throws IOException;

    void unpublishChannel(int psm);

    /**
     * Sets the value of the device info characteristic, the first call publishes the GATT bridge service.
     */
    void setDeviceInfo(byte[] value) throws IOException;

    /**
     * Starts or stops advertising the GATT bridge service.
     */
    void setAdvertising(boolean advertise) throws IOException;

    /**
     * Starts scanning for peripherals advertising the bridge service, results are sent to
     * {@link Listener#peerDiscovered}. Every peer must be reported at least once per call to this method.
     */
    void startScan() throws IOException;

    void stopScan();

    /**
     * Connects to the peer (if needed) and reads the device info characteristic.
     */
    byte[] readDeviceInfo(String peerId, int timeout) throws IOException;

    /**
     * Connects to the peer (if needed) and opens an L2CAP channel to the given PSM.
     */
    BLEChannel openChannel(String peerId, int psm, int timeout) throws IOException;
}
