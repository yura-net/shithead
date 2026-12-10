package com.intel.bluetooth;

import javax.bluetooth.BluetoothStateException;
import net.yura.ios.bluetooth.LoopbackTransport;

/**
 * Same API as the BlueCove emulator module's EmulatorTestsHelper, so BlueCove's own emulator based tests run unchanged,
 * but every device is a {@link BluetoothStackIOS} on top of a {@link LoopbackTransport} instead of the BlueCove emulator.
 */
public class EmulatorTestsHelper {

    private static int threadNumber;

    private static synchronized int nextThreadNum() {
        return threadNumber++;
    }

    public static void startInProcessServer() {
        System.setProperty(BlueCoveConfigProperties.PROPERTY_IOS_TRANSPORT_CLASS, LoopbackTransport.class.getName());
        System.setProperty(BlueCoveConfigProperties.PROPERTY_INQUIRY_DURATION, "1");
    }

    public static void stopInProcessServer() {
        BlueCoveImpl.shutdown();
        LoopbackTransport.reset();
    }

    public static void useThreadLocalEmulator() throws BluetoothStateException {
        BlueCoveImpl.useThreadLocalBluetoothStack();
        BlueCoveImpl.setConfigProperty(BlueCoveConfigProperties.PROPERTY_STACK, BlueCoveImpl.STACK_IOS);
        BlueCoveImpl.getThreadBluetoothStackID();
    }

    private static class RunBefore implements Runnable {

        private final Runnable runnable;

        private final Object startedEvent = new Object();

        private boolean started = false;

        private BluetoothStateException startException;

        RunBefore(Runnable runnable) {
            this.runnable = runnable;
        }

        public void run() {
            try {
                useThreadLocalEmulator();
            }
            catch (BluetoothStateException e) {
                startException = e;
            }
            finally {
                synchronized (startedEvent) {
                    started = true;
                    startedEvent.notifyAll();
                }
            }
            runnable.run();
        }
    }

    /**
     * Runs the runnable in a new thread that has its own Bluetooth device.
     */
    public static Thread runNewEmulatorStack(Runnable runnable) throws BluetoothStateException {
        RunBefore r = new RunBefore(runnable);
        int id = nextThreadNum();
        ThreadGroup g = new ThreadGroup("TestHelperThreadGroup-" + id);
        Thread t = new Thread(g, r, "TestHelperThread-" + id);
        synchronized (r.startedEvent) {
            t.start();
            while (!r.started) {
                try {
                    r.startedEvent.wait();
                }
                catch (InterruptedException e) {
                    throw (BluetoothStateException) UtilsJavaSE.initCause(new BluetoothStateException(e.getMessage()), e);
                }
            }
            if (r.startException != null) {
                throw r.startException;
            }
        }
        return t;
    }
}
