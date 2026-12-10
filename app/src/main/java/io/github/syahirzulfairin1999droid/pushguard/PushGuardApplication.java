package io.github.syahirzulfairin1999droid.pushguard;

import android.app.Application;

public final class PushGuardApplication extends Application {
    @Override public void onCreate() {
        super.onCreate();
        FcmTestConfig.restore(this);
    }
}
