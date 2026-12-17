package p.documents;

import kotlin.ResultKt;
import kotlin.coroutines.Continuation;
import kotlin.coroutines.CoroutineContext;
import kotlin.coroutines.EmptyCoroutineContext;
import kotlin.coroutines.intrinsics.IntrinsicsKt;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

final class SuspendBridge {
    interface Call<T> { Object start(Continuation<T> continuation) throws Exception; }

    @SuppressWarnings("unchecked")
    static <T> T await(Call<T> call) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Continuation<T> continuation = new Continuation<T>() {
            @Override public CoroutineContext getContext() { return EmptyCoroutineContext.INSTANCE; }
            @Override public void resumeWith(Object value) {
                try {
                    ResultKt.throwOnFailure(value);
                    result.complete((T) value);
                } catch (Throwable error) {
                    result.completeExceptionally(error);
                }
            }
        };
        Object immediate = call.start(continuation);
        if (immediate != IntrinsicsKt.getCOROUTINE_SUSPENDED()) result.complete((T) immediate);
        return result.get(60, TimeUnit.SECONDS);
    }

    private SuspendBridge() {}
}
