package p.ai;
import java.io.IOException;
import java.util.concurrent.CopyOnWriteArrayList;
public final class CancellationToken {
 private volatile boolean cancelled; private final CopyOnWriteArrayList<Runnable> hooks=new CopyOnWriteArrayList<>();
 public boolean isCancelled(){return cancelled||Thread.currentThread().isInterrupted();}
 public void throwIfCancelled() throws IOException {if(isCancelled())throw new IOException("Request cancelled");}
 public void cancel(){cancelled=true;for(Runnable r:hooks)r.run();hooks.clear();}
 public void onCancel(Runnable r){if(isCancelled())r.run();else{hooks.add(r);if(isCancelled()&&hooks.remove(r))r.run();}}
 public void remove(Runnable r){hooks.remove(r);}
}
