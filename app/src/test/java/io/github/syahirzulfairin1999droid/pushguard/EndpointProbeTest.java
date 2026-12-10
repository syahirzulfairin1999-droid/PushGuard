package io.github.syahirzulfairin1999droid.pushguard;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.net.InetAddress;
import java.net.ServerSocket;

import javax.net.SocketFactory;

import org.junit.Test;

public class EndpointProbeTest {
    @Test public void tcpCheckTriesAnotherAddressWhenFirstIsUnavailable() throws Exception {
        InetAddress available = InetAddress.getByName("127.0.0.1");
        InetAddress unavailable = InetAddress.getByName("127.0.0.2");
        try (ServerSocket server = new ServerSocket(0, 1, available)) {
            assertTrue(EndpointProbe.connect(SocketFactory.getDefault(),
                    new InetAddress[]{unavailable, available}, server.getLocalPort()));
        }
    }

    @Test public void tcpCheckReportsNoDestination() {
        assertFalse(EndpointProbe.connect(SocketFactory.getDefault(), new InetAddress[0], 5228));
    }
}
