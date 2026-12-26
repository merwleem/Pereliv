package ru.merwleem.flowly;

import java.net.*;
import java.io.*;

/** The USB transport always listens on Android. The TLS server is still the screen sender. */
final class UsbPort {
    static InetSocketAddress endpoint()throws IOException{
        return new InetSocketAddress(InetAddress.getByName("127.0.0.1"),42782);
    }
    static void announce(Socket socket,boolean showing)throws IOException{
        if(!socket.getInetAddress().isLoopbackAddress())throw new IOException("USB only");
        DataOutputStream out=new DataOutputStream(socket.getOutputStream());
        out.writeInt(0x46555331);
        out.writeByte(showing?1:2);
        out.flush();
    }
}
