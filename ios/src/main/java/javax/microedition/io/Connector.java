package javax.microedition.io;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import com.intel.bluetooth.MicroeditionConnector;
import net.yura.ios.BundleConnection;
import net.yura.midp.io.HttpConnectionImpl;
import net.yura.midp.io.HttpsConnectionImpl;
import net.yura.midp.io.JavaFileConnection;

/**
 * Replaces the swingme-binding-ios Connector (it is stripped from that jar in build.gradle) to add the JSR-82
 * protocols, everything else is handled exactly the same way swingme-binding-ios 1.1.0 does.
 */
public class Connector {

    public static final int READ = 1;

    public static final int WRITE = 2;

    public static final int READ_WRITE = 3;

    private static final String PROTOCOL_ASSET = "file:///android_asset/";

    private static final String PROTOCOL_FILE = "file:";

    private static final String PROTOCOL_SOCKET = "socket:";

    private static final String PROTOCOL_SSL = "ssl:";

    private static final String PROTOCOL_HTTP = "http:";

    private static final String PROTOCOL_HTTPS = "https:";

    private static final String PROTOCOL_SMS = "sms:";

    /**
     * JSR-82 protocols handled by BlueCove, irdaobex is not available on iOS so it gives a ConnectionNotFoundException.
     */
    private static final String[] JSR82_PROTOCOLS = {"btspp:", "btl2cap:", "btgoep:", "tcpobex:", "irdaobex:"};

    public Connector() {
    }

    public static final Connection open(String name) throws IOException {
        return open(name, READ_WRITE);
    }

    public static final Connection open(String name, int mode) throws IOException {
        return open(name, mode, false);
    }

    public static final Connection open(String name, int mode, boolean timeouts) throws IOException {
        for (int i = 0; i < JSR82_PROTOCOLS.length; i++) {
            if (name.startsWith(JSR82_PROTOCOLS[i])) {
                return MicroeditionConnector.open(name, mode, timeouts);
            }
        }
        Connection connection = null;
        if (name.startsWith(PROTOCOL_ASSET)) {
            connection = new BundleConnection(name.substring(PROTOCOL_ASSET.length()));
        }
        else if (name.startsWith(PROTOCOL_FILE)) {
            connection = new JavaFileConnection(name);
        }
        else if (name.startsWith(PROTOCOL_SOCKET) || name.startsWith(PROTOCOL_SSL) || name.startsWith(PROTOCOL_SMS)) {
            // not supported by swingme-binding-ios
        }
        else if (name.startsWith(PROTOCOL_HTTP)) {
            connection = new HttpConnectionImpl(name, mode);
        }
        else if (name.startsWith(PROTOCOL_HTTPS)) {
            connection = new HttpsConnectionImpl(name, mode);
        }
        if (connection == null) {
            throw new UnsupportedOperationException(name);
        }
        return connection;
    }

    public static final DataInputStream openDataInputStream(String name) throws IOException {
        return new DataInputStream(openInputStream(name));
    }

    public static final DataOutputStream openDataOutputStream(String name) throws IOException {
        return new DataOutputStream(openOutputStream(name));
    }

    public static final InputStream openInputStream(String name) throws IOException {
        return ((InputConnection) open(name, READ)).openInputStream();
    }

    public static final OutputStream openOutputStream(String name) throws IOException {
        return ((OutputConnection) open(name, WRITE)).openOutputStream();
    }
}
