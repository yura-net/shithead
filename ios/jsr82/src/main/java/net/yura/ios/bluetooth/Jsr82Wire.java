package net.yura.ios.bluetooth;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The on air format used between two iOS JSR-82 stacks.
 * <p>
 * iOS apps only have access to Bluetooth Low Energy, there is no BR/EDR, RFCOMM or SDP. To provide the JSR-82 API:
 * <ul>
 * <li>Device inquiry is a BLE scan for {@link #BRIDGE_SERVICE_UUID}, the found peripheral's {@link DeviceInfo} is read from
 * the {@link #DEVICE_INFO_CHARACTERISTIC_UUID} GATT characteristic.</li>
 * <li>Every RFCOMM/L2CAP/SDP connection is an L2CAP connection oriented channel (iOS 11+) to one of the two PSMs from the
 * {@link DeviceInfo} that starts with a {@link Request} / {@link Response} handshake, selecting the virtual RFCOMM channel
 * or L2CAP PSM that the JSR-82 application uses.</li>
 * <li>L2CAP packets are sent as a 2 byte length followed by the payload, RFCOMM is a plain byte stream.</li>
 * </ul>
 */
public class Jsr82Wire {

    public static final String BRIDGE_SERVICE_UUID = "4A535238-322D-4F53-9A5B-7E1F0C3D2B01";

    public static final String DEVICE_INFO_CHARACTERISTIC_UUID = "4A535238-322D-4F53-9A5B-7E1F0C3D2B02";

    public static final int VERSION = 1;

    private static final int MAGIC = ('J' << 24) | ('8' << 16) | ('2' << 8) | VERSION;

    public static final int TYPE_RFCOMM = 1;

    public static final int TYPE_L2CAP = 2;

    public static final int TYPE_SDP = 3;

    public static final int TYPE_PING = 4;

    public static final int FLAG_AUTHENTICATE = 1;

    public static final int FLAG_ENCRYPT = 2;

    /**
     * Response status, anything else is a {@link javax.bluetooth.BluetoothConnectionException} status.
     */
    public static final int STATUS_OK = 0;

    public static final int MAX_L2CAP_MTU = 0xFFFF;

    /**
     * GATT characteristics can not be longer then 512 bytes, keep the name well below that.
     */
    private static final int MAX_NAME_LENGTH = 100;

    private Jsr82Wire() {
    }

    public static class DeviceInfo {

        public long address;

        public int deviceClass;

        /**
         * JSR-82 discoverable mode (an inquiry access code) or 0 (NOT_DISCOVERABLE).
         */
        public int discoverable;

        public int plainPSM;

        public int securePSM;

        public String name;

        public byte[] toByteArray() {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try {
                write(new DataOutputStream(bytes));
            }
            catch (IOException e) {
                throw new RuntimeException(e);
            }
            return bytes.toByteArray();
        }

        void write(DataOutputStream out) throws IOException {
            out.writeByte(VERSION);
            writeAddress(out, address);
            out.writeByte(deviceClass >> 16);
            out.writeShort(deviceClass);
            out.writeInt(discoverable);
            out.writeShort(plainPSM);
            out.writeShort(securePSM);
            String n = name == null ? "" : name;
            out.writeUTF(n.length() > MAX_NAME_LENGTH ? n.substring(0, MAX_NAME_LENGTH) : n);
        }

        public static DeviceInfo read(byte[] data) throws IOException {
            if (data == null) {
                throw new IOException("no device info");
            }
            return read(new DataInputStream(new ByteArrayInputStream(data)));
        }

        static DeviceInfo read(DataInputStream in) throws IOException {
            int version = in.readUnsignedByte();
            if (version != VERSION) {
                throw new IOException("unsupported device info version " + version);
            }
            DeviceInfo info = new DeviceInfo();
            info.address = readAddress(in);
            info.deviceClass = (in.readUnsignedByte() << 16) | in.readUnsignedShort();
            info.discoverable = in.readInt();
            info.plainPSM = in.readUnsignedShort();
            info.securePSM = in.readUnsignedShort();
            info.name = in.readUTF();
            return info;
        }
    }

    /**
     * First thing the connecting device sends on a new channel.
     */
    public static class Request {

        public int type;

        /**
         * the RFCOMM channel or L2CAP PSM to connect to
         */
        public int channel;

        public int receiveMTU;

        /**
         * 0 if not specified
         */
        public int transmitMTU;

        public int flags;

        /**
         * the connecting device, so the server knows its address, name and class.
         */
        public DeviceInfo device;

        public void write(OutputStream os) throws IOException {
            DataOutputStream out = new DataOutputStream(os);
            out.writeInt(MAGIC);
            out.writeByte(type);
            out.writeShort(channel);
            out.writeShort(receiveMTU);
            out.writeShort(transmitMTU);
            out.writeByte(flags);
            device.write(out);
            out.flush();
        }

        public static Request read(InputStream is) throws IOException {
            DataInputStream in = new DataInputStream(is);
            int magic = in.readInt();
            if (magic != MAGIC) {
                throw new IOException("not a JSR-82 connection request " + Integer.toHexString(magic));
            }
            Request request = new Request();
            request.type = in.readUnsignedByte();
            request.channel = in.readUnsignedShort();
            request.receiveMTU = in.readUnsignedShort();
            request.transmitMTU = in.readUnsignedShort();
            request.flags = in.readUnsignedByte();
            request.device = DeviceInfo.read(in);
            return request;
        }
    }

    /**
     * Sent by the accepting device in reply to a {@link Request}.
     */
    public static class Response {

        public int status;

        public int receiveMTU;

        public void write(OutputStream os) throws IOException {
            DataOutputStream out = new DataOutputStream(os);
            out.writeByte(status);
            out.writeShort(receiveMTU);
            out.flush();
        }

        public static Response read(InputStream is) throws IOException {
            DataInputStream in = new DataInputStream(is);
            Response response = new Response();
            response.status = in.readUnsignedByte();
            response.receiveMTU = in.readUnsignedShort();
            return response;
        }
    }

    /**
     * After a {@link #TYPE_SDP} {@link Response} the server sends all its service records.
     *
     * @param records service record handle to the record serialized as a SDP DATSEQ of attribute id/value pairs
     */
    public static void writeServiceRecords(OutputStream os, Map<Long, byte[]> records) throws IOException {
        DataOutputStream out = new DataOutputStream(os);
        out.writeShort(records.size());
        for (Map.Entry<Long, byte[]> record : records.entrySet()) {
            out.writeInt(record.getKey().intValue());
            out.writeInt(record.getValue().length);
            out.write(record.getValue());
        }
        out.flush();
    }

    public static Map<Long, byte[]> readServiceRecords(InputStream is) throws IOException {
        DataInputStream in = new DataInputStream(is);
        int count = in.readUnsignedShort();
        Map<Long, byte[]> records = new LinkedHashMap<Long, byte[]>();
        for (int i = 0; i < count; i++) {
            long handle = in.readInt() & 0xFFFFFFFFL;
            byte[] record = new byte[in.readInt()];
            in.readFully(record);
            records.put(handle, record);
        }
        return records;
    }

    public static void writePacket(OutputStream out, byte[] data, int length) throws IOException {
        if (length > MAX_L2CAP_MTU) {
            throw new IOException("packet too big " + length);
        }
        byte[] packet = new byte[length + 2];
        packet[0] = (byte) (length >> 8);
        packet[1] = (byte) length;
        System.arraycopy(data, 0, packet, 2, length);
        out.write(packet);
        out.flush();
    }

    /**
     * @return the packet or null at the end of the stream
     */
    public static byte[] readPacket(InputStream is) throws IOException {
        int b1 = is.read();
        if (b1 < 0) {
            return null;
        }
        DataInputStream in = new DataInputStream(is);
        byte[] packet = new byte[(b1 << 8) | in.readUnsignedByte()];
        in.readFully(packet);
        return packet;
    }

    static void writeAddress(DataOutputStream out, long address) throws IOException {
        out.writeShort((int) (address >> 32));
        out.writeInt((int) address);
    }

    static long readAddress(DataInputStream in) throws IOException {
        return ((long) in.readUnsignedShort() << 32) | (in.readInt() & 0xFFFFFFFFL);
    }

    /**
     * JSR-82 L2CAP PSMs must have an odd least significant octet and an even most significant octet.
     *
     * @return the next valid PSM after the given one
     */
    public static int nextValidPSM(int psm) {
        do {
            psm++;
        }
        while (!isValidPSM(psm));
        return psm;
    }

    public static boolean isValidPSM(int psm) {
        return (psm & 0x1) == 1 && (psm & 0x100) == 0;
    }
}
