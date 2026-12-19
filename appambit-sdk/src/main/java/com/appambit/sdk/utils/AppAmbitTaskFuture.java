package com.appambit.sdk.utils;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class AppAmbitTaskFuture<T> {

    private static final String TAG = "AppAmbitTaskFuture";

    private final CountDownLatch mCountDownLatch = new CountDownLatch(1);
    private final Handler mHandler = new Handler(Looper.getMainLooper());

    private final List<Callback<T>> successCallbacks = new ArrayList<>();
    private final List<ErrorCallback> errorCallbacks = new ArrayList<>();

    private T result;
    private Throwable error;

    private boolean isCompleted = false;

    public interface Callback<T> {
        void onSuccess(T success);
    }

    public interface ErrorCallback {
        void onError(Throwable error);
    }

    public synchronized void then(Callback<T> callback) {
        if (isCompleted) {
            if (error == null) {
                mHandler.post(() -> callback.onSuccess(result));
            }
        } else {
            successCallbacks.add(callback);
        }
    }

    public synchronized void onError(ErrorCallback callback) {
        if (isCompleted) {
            if (error != null) {
                mHandler.post(() -> callback.onError(error));
            }
        } else {
            errorCallbacks.add(callback);
        }
    }

    public synchronized void complete(T value) {
        if (isCompleted)
            return;

        result = value;
        isCompleted = true;

        mCountDownLatch.countDown();

        for (Callback<T> cb : successCallbacks) {
            mHandler.post(() -> cb.onSuccess(value));
        }

        successCallbacks.clear();
        errorCallbacks.clear();
    }

    public synchronized void fail(Throwable throwable) {
        if (isCompleted)
            return;

        error = throwable;
        isCompleted = true;

        mCountDownLatch.countDown();

        if (errorCallbacks.isEmpty()) {
            logUnhandled(throwable);
        }

        for (ErrorCallback cb : errorCallbacks) {
            mHandler.post(() -> cb.onError(throwable));
        }

        successCallbacks.clear();
        errorCallbacks.clear();
    }

    public T getBlocking() throws InterruptedException {
        assertBlockingAllowed();
        mCountDownLatch.await();
        if (error != null)
            throw new RuntimeException(error);
        return result;
    }

    public T getBlocking(long timeout, TimeUnit unit) throws InterruptedException {
        assertBlockingAllowed();
        boolean finished = mCountDownLatch.await(timeout, unit);
        if (!finished)
            throw new RuntimeException("Timeout waiting for future");
        if (error != null)
            throw new RuntimeException(error);
        return result;
    }

    public boolean isDone() {
        return mCountDownLatch.getCount() == 0;
    }

    public boolean isFailed() {
        return isDone() && error != null;
    }

    private static void logUnhandled(Throwable throwable) {
        try {
            Log.w(TAG, "Task failed with no onError callback registered yet: " + throwable);
        } catch (RuntimeException ignored) {
        }
    }

    private static void assertBlockingAllowed() {
        Looper mainLooper = Looper.getMainLooper();
        if (mainLooper != null && Looper.myLooper() == mainLooper) {
            throw new IllegalStateException(
                    "getBlocking() cannot run on the Android main thread; use then()/onError() instead.");
        }
        if (SdkThreadFactory.isSdkThread()) {
            throw new IllegalStateException(
                    "getBlocking() cannot run on an AppAmbit SDK executor; use callbacks instead.");
        }
    }
}
