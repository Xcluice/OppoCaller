package com.xcluice.phone;

import android.app.Application;

public class App extends Application {
    @Override public void onCreate() {
        super.onCreate();
        final Thread.UncaughtExceptionHandler next = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            public void uncaughtException(Thread t, Throwable e) {
                Diag.crash(App.this, "thread " + t.getName(), e);
                if (next != null) next.uncaughtException(t, e);
            }
        });
        Diag.log(this, "process started, default phone app: " + Diag.defaultDialer(this));
    }
}
