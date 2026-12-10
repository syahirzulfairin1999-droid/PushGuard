package io.github.syahirzulfairin1999droid.pushguard;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.text.DateFormat;
import java.util.Date;

final class DiagnosticLog {
    private static final int MAX_ENTRIES = 40;

    private DiagnosticLog() {}

    static synchronized void add(Context context, String observation) {
        SharedPreferences storage = storage(context);
        JSONArray previous = entries(storage);
        JSONArray updated = new JSONArray();
        updated.put(DateFormat.getDateTimeInstance().format(new Date()) + " · " + observation);
        for (int i = 0; i < Math.min(previous.length(), MAX_ENTRIES - 1); i++) {
            updated.put(previous.optString(i));
        }
        storage.edit().putString("entries", updated.toString()).apply();
    }

    static synchronized String read(Context context) {
        JSONArray entries = entries(storage(context));
        if (entries.length() == 0) return "The diagnostic log is empty.";
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < entries.length(); i++) {
            if (i > 0) text.append("\n\n");
            text.append(entries.optString(i));
        }
        return text.toString();
    }

    static synchronized void clear(Context context) {
        storage(context).edit().remove("entries").apply();
    }

    private static SharedPreferences storage(Context context) {
        return context.getSharedPreferences("diagnostics", Context.MODE_PRIVATE);
    }

    private static JSONArray entries(SharedPreferences storage) {
        try {
            return new JSONArray(storage.getString("entries", "[]"));
        } catch (JSONException malformed) {
            return new JSONArray();
        }
    }
}
