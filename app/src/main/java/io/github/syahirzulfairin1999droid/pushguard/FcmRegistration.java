package io.github.syahirzulfairin1999droid.pushguard;

import android.content.Context;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.messaging.FirebaseMessaging;

import java.io.IOException;

final class FcmRegistration {
    interface Transport {
        Task<String> getToken();
        Task<Void> deleteToken();
    }

    private static Task<String> active;

    private FcmRegistration() {}

    static synchronized boolean busy() {
        return active != null && !active.isComplete();
    }

    static synchronized Task<String> request(Context context, boolean renew) {
        if (!FcmTestConfig.enabled(context)) {
            return Tasks.forException(new IllegalStateException("No FCM test project configured."));
        }
        if (busy()) return Tasks.forException(new IllegalStateException("Registration in progress."));
        try {
            FirebaseMessaging messaging = FirebaseMessaging.getInstance();
            active = request(new Transport() {
                @Override public Task<String> getToken() { return messaging.getToken(); }
                @Override public Task<Void> deleteToken() { return messaging.deleteToken(); }
            }, renew);
        } catch (RuntimeException error) {
            return Tasks.forException(error);
        }
        return active;
    }

    static Task<String> request(Transport transport, boolean renew) {
        if (!renew) return transport.getToken();
        return transport.deleteToken().onSuccessTask(ignored -> transport.getToken());
    }

    static boolean temporary(Exception error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (!(cause instanceof IOException) || cause.getMessage() == null) continue;
            switch (cause.getMessage()) {
                case "SERVICE_NOT_AVAILABLE", "INTERNAL_SERVER_ERROR", "InternalServerError", "TIMEOUT" -> {
                    return true;
                }
                default -> { }
            }
        }
        return false;
    }
}
