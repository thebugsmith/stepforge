package dev.thebugsmith.stepforge;

import java.lang.reflect.Field;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import kotlin.coroutines.Continuation;
import kotlin.coroutines.CoroutineContext;
import kotlin.coroutines.EmptyCoroutineContext;
import kotlin.coroutines.intrinsics.IntrinsicsKt;

/** Bridges Kotlin suspend functions to blocking Java calls. */
final class Kt {
    interface SuspendFn<T> {
        Object invoke(Continuation<? super T> c) throws Exception;
    }

    @SuppressWarnings("unchecked")
    static <T> T await(SuspendFn<T> fn) throws Exception {
        final CompletableFuture<Object> f = new CompletableFuture<>();
        final Continuation<T> cont = new Continuation<T>() {
            @Override
            public CoroutineContext getContext() {
                return EmptyCoroutineContext.INSTANCE;
            }

            @Override
            public void resumeWith(Object o) {
                if (o != null && "kotlin.Result$Failure".equals(o.getClass().getName())) {
                    try {
                        Field fe = o.getClass().getDeclaredField("exception");
                        fe.setAccessible(true);
                        f.completeExceptionally((Throwable) fe.get(o));
                    } catch (Exception e) {
                        f.completeExceptionally(e);
                    }
                } else {
                    f.complete(o);
                }
            }
        };
        Object r = fn.invoke(cont);
        if (r != IntrinsicsKt.getCOROUTINE_SUSPENDED()) {
            return (T) r;
        }
        try {
            return (T) f.get();
        } catch (ExecutionException e) {
            Throwable c = e.getCause();
            if (c instanceof Exception) throw (Exception) c;
            throw new RuntimeException(c);
        }
    }
}
