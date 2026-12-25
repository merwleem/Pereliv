package ru.merwleem.flowly;

import org.bouncycastle.crypto.agreement.jpake.*;
import java.io.*;
import java.math.BigInteger;
import java.net.*;
import java.security.*;
import java.security.cert.*;
import java.util.*;
import javax.net.ssl.*;

/** Each provisional TLS connection must pass all three J-PAKE rounds, bound
 * to its server certificate, before exchanging names, requests or media. */
final class Link implements Closeable {
    static final int MAGIC=0x50524c31, MAX_FRAME=6*1024*1024;
    static final int PING=1, WAIT=2, CONFIG=3, FRAME=4, DENY=5, END=6, CANCEL=7, CONTROL=8, GESTURE=9, AUDIO=10, HIDE=11, SHOW=12,
            MIRROR=13, EXTEND=14, MONITOR_ERROR=15, DESKTOP_START=16, PAINTED=17, COMPAT=18,
            STILL=19, IDENTIFY=20, VIDEO_ERROR=21;
    // v1.0 removes all control characters from the authenticated name field.
    // These two extension bytes therefore also work with view-only v1.0 peers.
    private static final String V11="\036\002";
    private static final String V12="\035\003"+V11;
    private static final String V13="\034\004"+V12;
    private static final String V15="\033\005"+V13;
    private static final String V18="\032\010"+V15;
    private static final String V21="\031\011"+V18;
    boolean resumeVideo,remembers,multi,controlsSupported,liveGestures,holdUpdates;
    final SSLSocket tls;
    final DataInputStream in;
    final DataOutputStream out;

    static final class Identity extends X509ExtendedKeyManager {
        final PrivateKey key;
        final X509Certificate cert;
        final byte[] pin;

        Identity(PrivateKey key, X509Certificate cert) throws Exception {
            this.key=key;
            this.cert=cert;
            pin=fingerprint(cert);
        }
        public String[] getClientAliases(String t, Principal[] p){return null;}
        public String chooseClientAlias(String[] t,Principal[] p,Socket s){return null;}
        public String[] getServerAliases(String t,Principal[] p){
            return t.equalsIgnoreCase(key.getAlgorithm()) ? new String[]{"cast"} : null;
        }
        public String chooseServerAlias(String t,Principal[] p,Socket s){
            return getServerAliases(t,p)!=null ? "cast" : null;
        }
        public String chooseEngineServerAlias(String t,Principal[] p,SSLEngine e){
            return chooseServerAlias(t,p,null);
        }
        public PrivateKey getPrivateKey(String alias){return "cast".equals(alias)?key:null;}
        public X509Certificate[] getCertificateChain(String alias){
            return "cast".equals(alias)?new X509Certificate[]{cert}:null;
        }
    }

    private static byte[] fingerprint(X509Certificate cert) throws GeneralSecurityException {
        return MessageDigest.getInstance("SHA-256").digest(cert.getEncoded());
    }

    static final class Pinned implements X509TrustManager {
        final byte[] pin;
        Pinned(byte[] p){pin=p.clone();}
        public void checkClientTrusted(X509Certificate[] a,String t) throws CertificateException {
            throw new CertificateException();
        }
        public void checkServerTrusted(X509Certificate[] a,String t) throws CertificateException {
            try {
                if(a==null || a.length!=1 || !MessageDigest.isEqual(pin,fingerprint(a[0]))) {
                    throw new CertificateException("Certificate mismatch");
                }
            } catch(GeneralSecurityException ex){throw new CertificateException(ex);}
        }
        public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
    }

    Link(Socket socket, Identity server, String code) throws Exception {
        boolean host=server!=null;
        socket.setTcpNoDelay(true);
        socket.setSoTimeout(15000);
        socket.setKeepAlive(true);
        byte[] pin=new byte[32];
        SSLContext ssl=SSLContext.getInstance("TLS");
        if(host){
            pin=server.pin;
            DataOutputStream raw=new DataOutputStream(socket.getOutputStream());
            raw.writeInt(MAGIC);
            raw.write(pin);
            raw.flush();
            ssl.init(new KeyManager[]{server},null,null);
        } else {
            DataInputStream raw=new DataInputStream(socket.getInputStream());
            if(raw.readInt()!=MAGIC)throw new IOException("Wrong peer");
            raw.readFully(pin);
            ssl.init(null,new TrustManager[]{new Pinned(pin)},null);
        }
        tls=(SSLSocket)ssl.getSocketFactory().createSocket(socket,
                socket.getInetAddress().getHostAddress(),socket.getPort(),true);
        tls.setUseClientMode(!host);
        ArrayList<String> versions=new ArrayList<>(Arrays.asList(tls.getSupportedProtocols()));
        versions.retainAll(Arrays.asList("TLSv1.3","TLSv1.2"));
        tls.setEnabledProtocols(versions.toArray(new String[0]));
        tls.setSoTimeout(30000);
        tls.startHandshake();
        in=new DataInputStream(new BufferedInputStream(tls.getInputStream(),32768));
        out=new DataOutputStream(new BufferedOutputStream(tls.getOutputStream(),32768));
        authenticate(host,code,Base64.getEncoder().encodeToString(pin));
    }

    private void number(BigInteger n) throws IOException {
        byte[] b=n.toByteArray();
        out.writeShort(b.length);
        out.write(b);
    }
    private BigInteger number() throws IOException {
        int n=in.readUnsignedShort();
        if(n==0||n>385)throw new IOException("Bad field");
        byte[] b=new byte[n];
        in.readFully(b);
        return new BigInteger(b);
    }
    private void proof(BigInteger[] a) throws IOException {number(a[0]);number(a[1]);}
    private BigInteger[] proof() throws IOException {return new BigInteger[]{number(),number()};}

    private void authenticate(boolean host,String code,String fingerprint) throws Exception {
        if(!code.matches("[0-9]{6}|[a-f0-9]{32}|[A-Za-z0-9_-]{43}"))throw new IOException("PIN format");
        String me=(host?"send/":"view/")+fingerprint;
        String them=(host?"view/":"send/")+fingerprint;
        char[] secret=code.toCharArray();
        JPAKEParticipant p=new JPAKEParticipant(me,secret);
        Arrays.fill(secret,'\0');
        JPAKERound1Payload r1=p.createRound1PayloadToSend();
        number(r1.getGx1());number(r1.getGx2());
        proof(r1.getKnowledgeProofForX1());proof(r1.getKnowledgeProofForX2());out.flush();
        p.validateRound1PayloadReceived(new JPAKERound1Payload(them,number(),number(),proof(),proof()));
        JPAKERound2Payload r2=p.createRound2PayloadToSend();
        number(r2.getA());proof(r2.getKnowledgeProofForX2s());out.flush();
        p.validateRound2PayloadReceived(new JPAKERound2Payload(them,number(),proof()));
        BigInteger key=p.calculateKeyingMaterial();
        JPAKERound3Payload r3=p.createRound3PayloadToSend(key);
        number(r3.getMacTag());out.flush();
        p.validateRound3PayloadReceived(new JPAKERound3Payload(them,number()),key);
    }

    // Keep the old suffix intact so pre-2.10 peers still recognise video and control.
    private static final String V210="\030\016"+V21;
    private static final String V211="\027\017"+V210;
    private static final String V212="\026\020"+V211;
    boolean desktopModes,identities,adaptive;
    synchronized void desktopStart(int w,int h)throws IOException{
        out.writeByte(DESKTOP_START);out.writeInt(w);out.writeInt(h);out.flush();
    }
    synchronized void still(byte[] jpg)throws IOException{
        if(jpg.length<1||jpg.length>MAX_FRAME)throw new IOException("Image size");
        out.writeByte(STILL);out.writeInt(jpg.length);out.write(jpg);out.flush();
    }
    String peerId="";
    final Set<String> matches=new TreeSet<>();

    // Run only on an authenticated screen channel, never on a file channel.
    // The local installation ID is a lookup hint. Only proof of an existing
    // pair secret may reuse trust or merge rows, including pre-2.11 rows.
    private static byte[] proof(String key,boolean host,byte[] challenge)throws Exception{
        javax.crypto.Mac mac=javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(new javax.crypto.spec.SecretKeySpec(Base64.getUrlDecoder().decode(key),"HmacSHA256"));
        mac.update((byte)(host?41:42));
        return mac.doFinal(challenge);
    }
    String screenKey(boolean host,String id,Map<String,String> known,String active)throws Exception{
        if(!identities&&!active.isEmpty())return active;
        byte[] mine=new byte[16],theirs=new byte[16];
        new SecureRandom().nextBytes(mine);
        out.write(mine);out.flush();in.readFully(theirs);
        byte[] fresh=java.nio.ByteBuffer.allocate(32).put(host?mine:theirs).put(host?theirs:mine).array();
        if(identities){
            out.writeUTF(id);out.flush();peerId=in.readUTF();
            if(!peerId.matches("[0-9a-f]{32}")||id.equals(peerId))throw new IOException("Device identity");
            byte[] challenge=java.nio.ByteBuffer.allocate(96).put(fresh)
                .put((host?id:peerId).getBytes("US-ASCII")).put((host?peerId:id).getBytes("US-ASCII")).array();
            List<String> candidates=new ArrayList<>();
            for(Map.Entry<String,String> e:known.entrySet()){
                if(e.getValue().isEmpty()||e.getValue().equals(peerId))candidates.add(e.getKey());
            }
            if(candidates.size()>256)throw new IOException("Too many pairs");
            out.writeShort(candidates.size());
            for(String key:candidates)out.write(proof(key,host,challenge));
            out.flush();
            int count=in.readUnsignedShort();
            if(count>256)throw new IOException("Too many pairs");
            List<byte[]> remote=new ArrayList<>();
            for(int i=0;i<count;i++){byte[] p=new byte[32];in.readFully(p);remote.add(p);}
            for(String key:candidates){
                byte[] expected=proof(key,!host,challenge);
                for(byte[] p:remote)if(MessageDigest.isEqual(p,expected)){matches.add(key);break;}
            }
            if(!active.isEmpty()){
                if(!matches.contains(active))throw new IOException("Trust changed");
                return active;
            }
            if(!matches.isEmpty())return matches.iterator().next();
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(fresh);
    }
    String peerType="";
    String names(String name) throws IOException {
        byte[] b=(name+V212).getBytes("UTF-8");
        out.writeShort(b.length);
        out.write(b);
        out.flush();
        int n=in.readUnsignedShort();
        if(n<1||n>192)throw new IOException("Bad name");
        b=new byte[n];
        in.readFully(b);
        String rawName=new String(b,"UTF-8");
        peerType=rawName.startsWith("\u200b")?"pc":rawName.startsWith("\u200c")?"tablet":rawName.startsWith("\u200d")?"phone":"";
        adaptive=rawName.endsWith(V212);
        identities=rawName.endsWith(V211);
        desktopModes=rawName.endsWith(V210);
        resumeVideo=rawName.endsWith(V21);
        remembers=rawName.endsWith(V18);
        multi=rawName.endsWith(V15);
        holdUpdates=rawName.endsWith(V13);
        liveGestures=rawName.endsWith(V12);
        controlsSupported=rawName.endsWith(V11);
        String s=rawName.replaceAll("[\\p{C}\\p{Zl}\\p{Zp}]","").trim();
        if(s.isEmpty())return "Android";
        return s.substring(0,Math.min(32,s.length()));
    }
    synchronized void signal(int type) throws IOException {
        out.writeByte(type);out.flush();
    }
    synchronized void control(long grant)throws IOException{
        if(!controlsSupported)return;
        out.writeByte(CONTROL);out.writeLong(grant);out.flush();
    }
    synchronized void touch(Touch action)throws IOException{
        if(!controlsSupported)return;
        out.writeByte(GESTURE);action.write(out);out.flush();
    }
    synchronized void audio(byte[] block,int count)throws IOException{
        if(!controlsSupported||count<0||count>3840||count%4!=0)throw new IOException("PCM block");
        out.writeByte(AUDIO);out.writeShort(count);
        if(count!=0)out.write(block,0,count);
        out.flush();
    }
    synchronized void config(int w,int h,byte[] sps,byte[] pps) throws IOException {
        out.writeByte(CONFIG);out.writeInt(w);out.writeInt(h);
        out.writeInt(sps.length);out.write(sps);
        out.writeInt(pps.length);out.write(pps);
        out.flush();
    }
    synchronized void frame(byte[] data,int size,long time,int flags) throws IOException {
        if(size<1||size>MAX_FRAME)throw new IOException("Frame size");
        out.writeByte(FRAME);out.writeInt(size);out.writeLong(time);out.writeInt(flags);
        out.write(data,0,size);out.flush();
    }
    public void close() throws IOException {tls.close();}
}
