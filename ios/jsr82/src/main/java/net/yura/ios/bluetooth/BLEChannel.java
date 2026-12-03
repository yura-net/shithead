package net.yura.ios.bluetooth;

import java.io.InputStream;
import java.io.OutputStream;

/**
 * A reliable, ordered byte stream between two devices (an L2CAP connection oriented channel on iOS).
 * <p>
 * {@link #close()} must unblock any thread blocked reading the input stream.
 */
public interface BLEChannel {

    /**
     * @return the PSM of the published channel this connection was made to
     */
    int getPSM();

    /**
     * @return transport specific identifier of the remote device
     */
    String getPeerId();

    /**
     * @return true if the link is encrypted
     */
    boolean isSecure();

    InputStream getInputStream();

    OutputStream getOutputStream();

    void close();
}
