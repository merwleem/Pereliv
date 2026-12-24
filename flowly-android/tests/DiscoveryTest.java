package ru.merwleem.flowly;

import java.net.*;
import java.util.*;

public final class DiscoveryTest {
    public static void main(String[] args) throws Exception {
        try(DatagramSocket socket=new DatagramSocket()){
            List<InetAddress> results=Lan.search(socket);
            System.out.println("Found "+results.size()+" offer(s) on the test LAN.");
            if(results.isEmpty())throw new AssertionError("Missing discovery response.");
        }
    }
}
