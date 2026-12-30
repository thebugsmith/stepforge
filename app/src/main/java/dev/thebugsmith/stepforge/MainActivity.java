package dev.thebugsmith.stepforge;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.method.ScrollingMovementMethod;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.health.connect.client.HealthConnectClient;
import androidx.health.connect.client.PermissionController;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

public final class MainActivity extends ComponentActivity {
    private TextView statusView;
    private TextView progressView;
    private TextView logView;
    private TextView speedLabel;
    private EditText kmInput;
    private SeekBar speedBar;
    private ActivityResultLauncher<Set<String>> permLauncher;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable progressTick = new Runnable() {
        @Override
        public void run() {
            progressView.setText(FeederService.progressText);
            handler.postDelayed(this, 500);
        }
    };

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        permLauncher = registerForActivityResult(
                PermissionController.createRequestPermissionResultContract(),
                granted -> {
                    appendLog("permission result: " + granted);
                    refreshStatus();
                });

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(16), dp(16), dp(16));

        TextView title = new TextView(this);
        title.setText("StepForge — Health Connect test feeder");
        title.setTextSize(20f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        statusView = new TextView(this);
        statusView.setTextSize(13f);
        statusView.setPadding(0, dp(8), 0, dp(8));
        root.addView(statusView);

        Button grant = new Button(this);
        grant.setText("1. Grant Health Connect permissions");
        grant.setOnClickListener(v -> permLauncher.launch(
                new LinkedHashSet<>(Arrays.asList(Feeder.PERMS))));
        root.addView(grant);

        Button hcSettings = new Button(this);
        hcSettings.setText("Open Health Connect settings");
        hcSettings.setOnClickListener(v -> {
            try {
                Intent i = HealthConnectClient.Companion.getHealthConnectManageDataIntent(this);
                startActivity(i);
            } catch (Exception e) {
                appendLog("open settings failed: " + e);
            }
        });
        root.addView(hcSettings);

        LinearLayout kmRow = new LinearLayout(this);
        kmRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView kmLabel = new TextView(this);
        kmLabel.setText("Distance (km): ");
        kmLabel.setPadding(0, dp(12), 0, 0);
        kmInput = new EditText(this);
        kmInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        kmInput.setText("1.0");
        kmRow.addView(kmLabel);
        kmRow.addView(kmInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(kmRow);

        speedLabel = new TextView(this);
        speedLabel.setPadding(0, dp(8), 0, 0);
        root.addView(speedLabel);

        speedBar = new SeekBar(this);
        speedBar.setMax(65);
        speedBar.setProgress(50);
        speedBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                updateSpeedLabel();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        root.addView(speedBar);
        updateSpeedLabel();

        Button drip = new Button(this);
        drip.setText("2. Start live drip (30 s buckets in real time)");
        drip.setOnClickListener(v -> startDrip());
        root.addView(drip);

        Button stop = new Button(this);
        stop.setText("Stop drip");
        stop.setOnClickListener(v -> {
            Intent i = new Intent(this, FeederService.class).setAction(FeederService.ACTION_STOP);
            startService(i);
        });
        root.addView(stop);

        Button burstPast = new Button(this);
        burstPast.setText("3a. Burst write, backdated to just now");
        burstPast.setOnClickListener(v -> new Thread(() -> {
            double km = kmKm();
            double speed = speedKmh();
            long dur = Math.round(km / speed * 3600_000.0);
            long end = System.currentTimeMillis();
            long start = end - dur;
            try {
                int n = Feeder.writeSpan(this, start, end, speed);
                appendLog(String.format(Locale.US,
                        "burst-past: %.2f km @ %.1f km/h over %d min -> %d records inserted", km, speed, dur / 60000, n));
            } catch (Exception e) {
                appendLog("burst-past error: " + e);
            }
        }).start());
        root.addView(burstPast);

        Button burstFuture = new Button(this);
        burstFuture.setText("3b. Burst write, timestamped forward");
        burstFuture.setOnClickListener(v -> new Thread(() -> {
            double km = kmKm();
            double speed = speedKmh();
            long dur = Math.round(km / speed * 3600_000.0);
            long start = System.currentTimeMillis();
            long end = start + dur;
            try {
                int n = Feeder.writeSpan(this, start, end, speed);
                appendLog(String.format(Locale.US,
                        "burst-future: %.2f km @ %.1f km/h over %d min -> %d records inserted", km, speed, dur / 60000, n));
            } catch (Exception e) {
                appendLog("burst-future error: " + e);
            }
        }).start());
        root.addView(burstFuture);

        Button clear = new Button(this);
        clear.setText("Clear my records (last 24 h)");
        clear.setOnClickListener(v -> new Thread(() -> {
            try {
                appendLog(Feeder.clear(this));
            } catch (Exception e) {
                appendLog("clear error: " + e);
            }
        }).start());
        root.addView(clear);

        Button totals = new Button(this);
        totals.setText("Read 24 h totals (all sources)");
        totals.setOnClickListener(v -> new Thread(() -> {
            try {
                appendLog(Feeder.totals(this));
            } catch (Exception e) {
                appendLog("totals error: " + e);
            }
        }).start());
        root.addView(totals);

        progressView = new TextView(this);
        progressView.setPadding(0, dp(8), 0, dp(8));
        progressView.setTextSize(13f);
        root.addView(progressView);

        logView = new TextView(this);
        logView.setTextSize(12f);
        logView.setMovementMethod(new ScrollingMovementMethod());
        root.addView(logView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(220)));

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);
    }

    private double kmKm() {
        try {
            return Double.parseDouble(kmInput.getText().toString().trim());
        } catch (Exception e) {
            return 1.0;
        }
    }

    private double speedKmh() {
        return (speedBar.getProgress() + 40) / 10.0;
    }

    private void updateSpeedLabel() {
        double s = speedKmh();
        speedLabel.setText(String.format(Locale.US,
                "Speed: %.1f km/h   ·   %.0f steps/min   ·   %.0f m/min",
                s, Feeder.stepsPerMin(s), Feeder.metresPerMin(s)));
    }

    private void startDrip() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 7);
        }
        Intent i = new Intent(this, FeederService.class)
                .setAction(FeederService.ACTION_START)
                .putExtra(FeederService.EXTRA_KM, kmKm())
                .putExtra(FeederService.EXTRA_SPEED, speedKmh());
        startForegroundService(i);
        appendLog("drip started");
    }

    private void appendLog(String line) {
        android.util.Log.i("StepForge", line);
        runOnUiThread(() -> {
            logView.append(line + "\n");
        });
    }

    private void refreshStatus() {
        StringBuilder sb = new StringBuilder();
        int st = Feeder.sdkStatus(this);
        sb.append("Health Connect SDK status: ").append(st)
                .append(st == HealthConnectClient.SDK_AVAILABLE ? " (available)" : " (not available)").append('\n');
        statusView.setText(sb.toString());
        if (st != HealthConnectClient.SDK_AVAILABLE) return;
        new Thread(() -> {
            try {
                Set<String> g = Feeder.granted(this);
                String perm = Feeder.permsSummary(g);
                runOnUiThread(() -> {
                    statusView.setText(sb.toString() + "Permissions:\n" + perm);
                });
            } catch (Exception e) {
                appendLog("granted query error: " + e);
            }
        }).start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
        handler.post(progressTick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(progressTick);
    }
}
