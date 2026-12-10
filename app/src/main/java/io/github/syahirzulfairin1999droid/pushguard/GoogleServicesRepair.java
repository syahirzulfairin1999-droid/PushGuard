package io.github.syahirzulfairin1999droid.pushguard;

import android.content.Context;
import android.content.Intent;

import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.GoogleApiAvailabilityLight;

final class GoogleServicesRepair {
    private GoogleServicesRepair() {}

    static Intent resolution(Context context, int code) {
        return switch (code) {
            case ConnectionResult.SERVICE_MISSING, ConnectionResult.SERVICE_DISABLED,
                    ConnectionResult.SERVICE_VERSION_UPDATE_REQUIRED ->
                    GoogleApiAvailabilityLight.getInstance().getErrorResolutionIntent(context, code, "pushguard");
            default -> null;
        };
    }
}
