package p.automation.navigation;

/** Tracks package/window transitions only. It never stores accessibility text or nodes. */
public final class ForegroundAppTracker {
    public static final class State {
        public final String packageName;
        public final int windowId;
        public final long observedAtMillis, generation;
        public State(String packageName,int windowId,long observedAtMillis,long generation) {
            this.packageName=packageName==null?"":packageName;this.windowId=windowId;
            this.observedAtMillis=observedAtMillis;this.generation=generation;
        }
    }
    private State current=new State("",-1,0,0);
    public synchronized boolean update(String packageName,int windowId,String observerPackage) {
        if(packageName==null||packageName.isEmpty()||packageName.equals(observerPackage))return false;
        current=new State(packageName,windowId,System.currentTimeMillis(),current.generation+1);notifyAll();return true;
    }
    public synchronized State current(){return current;}
    public synchronized State awaitDifferent(String priorPackage,long timeoutMillis,java.util.function.BooleanSupplier valid) throws InterruptedException {
        long deadline=System.currentTimeMillis()+timeoutMillis;
        while(current.packageName.isEmpty()||current.packageName.equals(priorPackage)) {
            if(!valid.getAsBoolean())return null;
            long left=deadline-System.currentTimeMillis();if(left<=0)return null;wait(Math.min(left,100));
        }
        return current;
    }
    public synchronized State awaitPackage(String expected,long timeoutMillis,java.util.function.BooleanSupplier valid) throws InterruptedException {
        long deadline=System.currentTimeMillis()+timeoutMillis;
        while(!expected.equals(current.packageName)) {
            if(!valid.getAsBoolean())return null;
            long left=deadline-System.currentTimeMillis();if(left<=0)return null;wait(Math.min(left,100));
        }
        return current;
    }
    public synchronized State awaitPackageAfter(String expected,long generation,long timeoutMillis,java.util.function.BooleanSupplier valid) throws InterruptedException {
        long deadline=System.currentTimeMillis()+timeoutMillis;
        while(!expected.equals(current.packageName)||current.generation<=generation){if(!valid.getAsBoolean())return null;long left=deadline-System.currentTimeMillis();if(left<=0)return null;wait(Math.min(left,100));}
        return current;
    }
    public synchronized State awaitGenerationAfter(long generation,long timeoutMillis,java.util.function.BooleanSupplier valid) throws InterruptedException {
        long deadline=System.currentTimeMillis()+timeoutMillis;
        while(current.generation<=generation){if(!valid.getAsBoolean())return null;long left=deadline-System.currentTimeMillis();if(left<=0)return null;wait(Math.min(left,100));}
        return current;
    }
    public synchronized void clear(){current=new State("",-1,0,current.generation+1);notifyAll();}
}
