package io.github.syahirzulfairin1999droid.pushguard;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;

final class FcmTestConfig {
    private FcmTestConfig() {}

    static boolean enabled(Context context) {
        return preferences(context).contains("app_id");
    }

    static void configure(Context context, String project, String appId, String apiKey) {
        if (enabled(context)) throw new IllegalStateException("Remove the existing project first.");
        validate(project, appId, apiKey);
        initialize(context, project, appId, apiKey);
        preferences(context).edit().putString("project", project).putString("app_id", appId)
                .putString("api_key", apiKey).apply();
    }

    static void restore(Context context) {
        if (!enabled(context)) return;
        SharedPreferences config = preferences(context);
        try {
            initialize(context, config.getString("project", ""), config.getString("app_id", ""),
                    config.getString("api_key", ""));
        } catch (RuntimeException error) {
            preferences(context).edit().clear().apply();
            DiagnosticLog.add(context, "Saved FCM test project could not be initialized.");
        }
    }

    static void disable(Context context) {
        if (FcmRegistration.busy()) throw new IllegalStateException("Registration in progress.");
        RegistrationRetryJob.setEnabled(context, false);
        preferences(context).edit().clear().apply();
        if (FirebaseApp.getApps(context).isEmpty()) return;
        FirebaseApp app = FirebaseApp.getInstance();
        FirebaseMessaging messaging = FirebaseMessaging.getInstance();
        messaging.setAutoInitEnabled(false);
        messaging.deleteToken().addOnCompleteListener(task -> {
            app.delete();
            if (!task.isSuccessful()) {
                DiagnosticLog.add(context, "FCM test was turned off; Google did not confirm token deletion.");
            }
        });
    }

    static void validate(String project, String appId, String key) {
        if (!project.matches("[a-z][a-z0-9-]{4,28}[a-z0-9]")
                || !appId.matches("1:[0-9]+:android:[a-fA-F0-9]+")
                || !key.matches("AIza[A-Za-z0-9_-]{35}")) {
            throw new IllegalArgumentException("Use the Project ID, Android App ID and API key from your Firebase Android app.");
        }
    }

    private static void initialize(Context context, String project, String appId, String apiKey) {
        String sender = appId.split(":")[1];
        FirebaseOptions options = new FirebaseOptions.Builder()
                .setProjectId(project)
                .setApplicationId(appId)
                .setApiKey(apiKey)
                .setGcmSenderId(sender)
                .build();
        FirebaseApp.initializeApp(context, options);
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("fcm_test_project", Context.MODE_PRIVATE);
    }
}
