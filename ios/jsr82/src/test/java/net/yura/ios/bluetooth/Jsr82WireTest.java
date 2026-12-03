package net.yura.ios.bluetooth;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class Jsr82WireTest {

    private static Jsr82Wire.DeviceInfo deviceInfo() {
        Jsr82Wire.DeviceInfo info = new Jsr82Wire.DeviceInfo();
        info.address = 0xA1B2C3D4E5F6L;
        info.deviceClass = 0x5A020C;
        info.discoverable = 0x9E8B00;
        info.plainPSM = 0x81;
        info.securePSM = 0xC3;
        info.name = "Player's iPhone";
        return info;
    }

    @Test
    public void testDeviceInfo() throws IOException {
        byte[] data = deviceInfo().toByteArray();
        assertTrue(data.length < 512, "must fit in a GATT characteristic");
        Jsr82Wire.DeviceInfo read = Jsr82Wire.DeviceInfo.read(data);
        assertEquals(0xA1B2C3D4E5F6L, read.address);
        assertEquals(0x5A020C, read.deviceClass);
        assertEquals(0x9E8B00, read.discoverable);
        assertEquals(0x81, read.plainPSM);
        assertEquals(0xC3, read.securePSM);
        assertEquals("Player's iPhone", read.name);

        Jsr82Wire.DeviceInfo longName = deviceInfo();
        longName.name = new String(new char[1000]).replace('\0', 'x');
        assertTrue(longName.toByteArray().length < 512);
        assertThrows(IOException.class, () -> Jsr82Wire.DeviceInfo.read((byte[]) null));
        assertThrows(IOException.class, () -> Jsr82Wire.DeviceInfo.read(new byte[] {99}));
    }

    @Test
    public void testHandshake() throws IOException {
        Jsr82Wire.Request request = new Jsr82Wire.Request();
        request.type = Jsr82Wire.TYPE_L2CAP;
        request.channel = 0x1003;
        request.receiveMTU = 672;
        request.transmitMTU = 0xFFFF;
        request.flags = Jsr82Wire.FLAG_AUTHENTICATE;
        request.device = deviceInfo();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        request.write(out);
        Jsr82Wire.Response response = new Jsr82Wire.Response();
        response.status = 3;
        response.receiveMTU = 48;
        response.write(out);

        ByteArrayInputStream in = new ByteArrayInputStream(out.toByteArray());
        Jsr82Wire.Request readRequest = Jsr82Wire.Request.read(in);
        assertEquals(Jsr82Wire.TYPE_L2CAP, readRequest.type);
        assertEquals(0x1003, readRequest.channel);
        assertEquals(672, readRequest.receiveMTU);
        assertEquals(0xFFFF, readRequest.transmitMTU);
        assertEquals(Jsr82Wire.FLAG_AUTHENTICATE, readRequest.flags);
        assertEquals(0xA1B2C3D4E5F6L, readRequest.device.address);
        Jsr82Wire.Response readResponse = Jsr82Wire.Response.read(in);
        assertEquals(3, readResponse.status);
        assertEquals(48, readResponse.receiveMTU);

        assertThrows(IOException.class, () -> Jsr82Wire.Request.read(new ByteArrayInputStream("GET / HTTP/1.1".getBytes())));
    }

    @Test
    public void testPackets() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Jsr82Wire.writePacket(out, new byte[] {1, 2, 3, 4}, 3);
        Jsr82Wire.writePacket(out, new byte[0], 0);
        assertThrows(IOException.class, () -> Jsr82Wire.writePacket(out, new byte[0x10000], 0x10000));
        ByteArrayInputStream in = new ByteArrayInputStream(out.toByteArray());
        assertArrayEquals(new byte[] {1, 2, 3}, Jsr82Wire.readPacket(in));
        assertArrayEquals(new byte[0], Jsr82Wire.readPacket(in));
        assertNull(Jsr82Wire.readPacket(in));
    }

    @Test
    public void testServiceRecords() throws IOException {
        Map<Long, byte[]> records = new LinkedHashMap<Long, byte[]>();
        records.put(0x10000L, new byte[] {1, 2});
        records.put(0xFFFFFFFFL, new byte[0]);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Jsr82Wire.writeServiceRecords(out, records);
        Map<Long, byte[]> read = Jsr82Wire.readServiceRecords(new ByteArrayInputStream(out.toByteArray()));
        assertEquals(records.keySet(), read.keySet());
        assertArrayEquals(new byte[] {1, 2}, read.get(0x10000L));
    }

    @Test
    public void testPSM() {
        assertTrue(Jsr82Wire.isValidPSM(0x1001));
        assertTrue(Jsr82Wire.isValidPSM(0xFEFF));
        assertFalse(Jsr82Wire.isValidPSM(0x1002));
        assertFalse(Jsr82Wire.isValidPSM(0x1101));
        assertEquals(0x1003, Jsr82Wire.nextValidPSM(0x1001));
        assertEquals(0x1201, Jsr82Wire.nextValidPSM(0x10FF));
    }
}
