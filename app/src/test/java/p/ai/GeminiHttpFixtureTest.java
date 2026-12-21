package p.ai;

import static org.junit.Assert.*;

import org.junit.Test;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;

/** Loopback HTTP fixture tests. Latches control timing; no external network or sleeps. */
public final class GeminiHttpFixtureTest {
    @Test public void localHttpsClientPathParsesSuccessfulGeminiEnvelope() throws Exception {
        String modelText="{\"type\":\"answer\",\"answer\":\"Fixture answer\",\"insufficient_evidence\":true,\"citations\":[],\"memory_ids\":[]}";
        String response=new org.json.JSONObject().put("candidates",new org.json.JSONArray().put(
                new org.json.JSONObject().put("content",new org.json.JSONObject().put("parts",
                        new org.json.JSONArray().put(new org.json.JSONObject().put("text",modelText)))))).toString();
        try(Fixture fixture=new Fixture(true,response)) {
            assertEquals(modelText,new GeminiClient(fixture.endpoint(),1000,1000).generate("question","synthetic-test-key","gemini-test"));
            assertTrue(fixture.received.await(1,TimeUnit.SECONDS));
        }
    }

    @Test public void actualHttpReadTimeoutIsEnforced() throws Exception {
        try(Fixture fixture=new Fixture(false)){
            GeminiClient client=new GeminiClient(fixture.endpoint(),1000,250);long start=System.nanoTime();
            try{client.generate("question","test-key","model");fail("Expected read timeout");}
            catch(IOException e){assertTrue("Expected socket timeout, got "+e,e instanceof SocketTimeoutException||hasCause(e,SocketTimeoutException.class));}
            assertTrue(fixture.received.await(1,TimeUnit.SECONDS));assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start)<2000);
        }
    }

    @Test public void cancellationAbortsAnInFlightLoopbackRequest() throws Exception {
        try(Fixture fixture=new Fixture(false)){
            ExecutorService pool=Executors.newSingleThreadExecutor();CancellationToken token=new CancellationToken();
            try{Future<?> f=pool.submit(()->{try{new GeminiClient(fixture.endpoint(),1000,10000).generate("question","test-key","model",token);fail("Expected cancellation");}catch(IOException expected){assertTrue(token.isCancelled());}});assertTrue(fixture.received.await(2,TimeUnit.SECONDS));token.cancel();f.get(2,TimeUnit.SECONDS);}
            finally{token.cancel();fixture.release.countDown();pool.shutdownNow();}
        }
    }

    @Test public void clientConnectTimeoutBoundsBlockedConnectionFixture() throws Exception {
        CountDownLatch connected=new CountDownLatch(1);AtomicReference<FixtureConnection> opened=new AtomicReference<>();
        URL url=new URL(null,"http://fixture/",new URLStreamHandler(){@Override protected URLConnection openConnection(URL u){FixtureConnection c=new FixtureConnection(u,connected);opened.set(c);return c;}});
        long start=System.nanoTime();
        try{new GeminiClient(url,150,500).generate("question","test-key","model");fail("Expected fixture connection timeout");}
        catch(SocketTimeoutException expected){assertTrue(expected.getMessage().contains("connect timed out"));}
        long elapsed=TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start);
        assertNotNull(opened.get());assertEquals(150,opened.get().getConnectTimeout());
        assertTrue("connect fixture exceeded its bounded timeout: "+elapsed,elapsed<1500);
    }

    /** A URLConnection fixture whose connect operation blocks until the timeout set by GeminiClient. */
    private static final class FixtureConnection extends HttpURLConnection {
        private final CountDownLatch connected;
        FixtureConnection(URL url,CountDownLatch connected){super(url);this.connected=connected;}
        @Override public void connect()throws IOException{try{if(!connected.await(getConnectTimeout(),TimeUnit.MILLISECONDS))throw new SocketTimeoutException("connect timed out in local fixture");}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException("fixture interrupted",e);}}
        @Override public OutputStream getOutputStream()throws IOException{connect();return new ByteArrayOutputStream();}
        @Override public void disconnect(){}
        @Override public boolean usingProxy(){return false;}
    }

    static final class Fixture implements AutoCloseable {
        final ServerSocket server;final CountDownLatch received=new CountDownLatch(1),release=new CountDownLatch(1);final Thread thread;final String responseBody;final AtomicReference<String> requestBody=new AtomicReference<>("");
        Fixture(boolean respond)throws IOException{this(respond,"{}");}
        Fixture(boolean respond,String responseBody)throws IOException{this.responseBody=responseBody;server=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"));thread=new Thread(()->serve(respond),"gemini-http-fixture");thread.setDaemon(true);thread.start();}
        URL endpoint()throws MalformedURLException{return new URL("http://127.0.0.1:"+server.getLocalPort()+"/v1beta/models/");}
        void serve(boolean respond){try(Socket socket=server.accept()){InputStream input=socket.getInputStream();int contentLength=0;ByteArrayOutputStream line=new ByteArrayOutputStream();boolean first=true;while(true){int c=input.read();if(c<0)break;if(c=='\n'){String header=line.toString(StandardCharsets.US_ASCII.name()).trim();line.reset();if(header.isEmpty())break;if(!first&&header.toLowerCase(java.util.Locale.ROOT).startsWith("content-length:"))contentLength=Integer.parseInt(header.substring(header.indexOf(':')+1).trim());first=false;}else if(c!='\r')line.write(c);}byte[] request=new byte[Math.min(contentLength,2_000_000)];int offset=0;while(offset<request.length){int n=input.read(request,offset,request.length-offset);if(n<0)break;offset+=n;}requestBody.set(new String(request,0,offset,StandardCharsets.UTF_8));received.countDown();if(respond){byte[] body=responseBody.getBytes(StandardCharsets.UTF_8);OutputStream o=socket.getOutputStream();o.write(("HTTP/1.1 200 OK\r\nContent-Length: "+body.length+"\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));o.write(body);o.flush();}else release.await();}catch(Exception ignored){}}
        @Override public void close(){release.countDown();try{server.close();thread.join(1000);}catch(IOException|InterruptedException e){Thread.currentThread().interrupt();}}
    }
    private static boolean hasCause(Throwable t,Class<?> c){for(Throwable x=t;x!=null;x=x.getCause())if(c.isInstance(x))return true;return false;}
}
