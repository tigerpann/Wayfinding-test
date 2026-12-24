package io.github.tigerpann.wayfinder.car;

import androidx.annotation.NonNull;
import androidx.car.app.CarAppService;
import androidx.car.app.Session;
import androidx.car.app.validation.HostValidator;

/** Where Android Auto starts Wayfinder. */
public class CarService extends CarAppService {

    @NonNull
    @Override
    public HostValidator createHostValidator() {
        // Only Google's own car apps may connect.
        return new HostValidator.Builder(getApplicationContext())
            .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample)
            .build();
    }

    @NonNull
    @Override
    public Session onCreateSession() {
        return new CarSession();
    }
}
