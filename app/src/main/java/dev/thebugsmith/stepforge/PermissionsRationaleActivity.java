package dev.thebugsmith.stepforge;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;

/** Shown by Health Connect when the user taps the privacy/permissions info for this app. */
public final class PermissionsRationaleActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView tv = new TextView(this);
        tv.setPadding(48, 96, 48, 48);
        tv.setGravity(Gravity.START);
        tv.setTextSize(16f);
        tv.setText("StepForge writes simulated walking records (steps and distance) into Health Connect.\n\n"
                + "It is a debugging tool: records are generated locally from a speed setting. "
                + "StepForge can read and delete only the records it wrote itself. "
                + "The user can revoke these permissions at any time in Health Connect.");
        setContentView(tv);
    }
}
