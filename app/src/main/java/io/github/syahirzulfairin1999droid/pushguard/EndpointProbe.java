package io.github.syahirzulfairin1999droid.pushguard;

import android.net.Network;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.TimeUnit;

import javax.net.SocketFactory;

final class EndpointProbe {
    private static final String HOST = "mtalk.google.com";
    private static final int PORT = 5228;
    private static final int CONNECT_TIMEOUT_MS = 3500;
    private static final int MAX_ADDRESSES = 4;

    private EndpointProbe() {}

    static String check(Network network) {
        InetAddress[] addresses;
        try {
            addresses = network.getAllByName(HOST);
        } catch (IOException | SecurityException error) {
            return "DNS lookup failed for mtalk.google.com on this network.";
        }
        if (connect(network.getSocketFactory(), addresses, PORT)) {
            return "TCP port 5228 reachable. This check does not exercise FCM registration or delivery.";
        }
        return "TCP port 5228 could not be reached on this attempt. Compare Wi-Fi and mobile data.";
    }

    static boolean connect(SocketFactory sockets, InetAddress[] addresses, int port) {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(CONNECT_TIMEOUT_MS);
        int count = Math.min(addresses.length, MAX_ADDRESSES);
        for (int i = 0; i < count && !Thread.currentThread().isInterrupted(); i++) {
            long remaining = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
            if (remaining <= 0) break;
            int timeout = Math.max(1, (int) remaining / (count - i));
            try (Socket socket = sockets.createSocket()) {
                socket.connect(new InetSocketAddress(addresses[i], port), timeout);
                return true;
            } catch (IOException | SecurityException error) {
                // Try another resolved address within the same total connect budget.
            }
        }
        return false;
    }
}
