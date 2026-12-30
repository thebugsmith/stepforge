package dev.thebugsmith.stepforge;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.method.ScrollingMovementMethod;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import android.content.res.Configuration;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.health.connect.client.HealthConnectClient;
import androidx.health.connect.client.PermissionController;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

public final class MainActivity extends AppCompatActivity {
    private TextView statusTitle;
    private TextView statusDetail;
    private View statusDot;
    private Button grantBtn;
    private EditText kmInput;
    private SeekBar speedBar;
    private TextView speedValue;
    private TextView statSteps;
    private TextView statMetres;
    private TextView statTime;
    private Button startBtn;
    private ProgressBar progressBar;
    private TextView progressLabel;
    private TextView logView;
    private final ArrayDeque<String> logLines = new ArrayDeque<>();
    private LinearLayout testsBody;
    private TextView testsArrow;
    private ActivityResultLauncher<Set<String>> permLauncher;
    private ImageButton themeBtn;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable progressTick = new Runnable() {
        @Override
        public void run() {
            updateProgressUi();
            handler.postDelayed(this, 500);
        }
    };

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private TextView text(String s, float size, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(size);
        tv.setTextColor(getColor(color));
        if (bold) tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        return tv;
    }

    private Button button(String s, int bg, int textColor, int heightDp) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(14f);
        b.setTextColor(getColor(textColor));
        b.setBackgroundResource(bg);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        b.setStateListAnimator(null);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(14), 0, dp(14), 0);
        b.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(heightDp)));
        return b;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackgroundResource(R.drawable.bg_card);
        c.setPadding(dp(16), dp(16), dp(16), dp(16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        c.setLayoutParams(lp);
        return c;
    }

    private void addStat(LinearLayout row, String caption, TextView valueView) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        valueView.setTextSize(20f);
        valueView.setTextColor(getColor(R.color.text_primary));
        valueView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        valueView.setGravity(Gravity.CENTER);
        TextView cap = text(caption, 10f, R.color.text_muted, false);
        cap.setLetterSpacing(0.08f);
        cap.setGravity(Gravity.CENTER);
        col.addView(valueView);
        col.addView(cap);
        row.addView(col);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        permLauncher = registerForActivityResult(
                PermissionController.createRequestPermissionResultContract(),
                granted -> {
                    appendLog("permission result: " + granted.size() + " granted");
                    refreshStatus();
                });

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setPadding(0, dp(12), 0, dp(24));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(8), dp(18), dp(8));
        scroll.addView(root);

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = dp(18);
        header.setLayoutParams(hlp);

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_launcher_foreground);
        logo.setBackgroundResource(R.drawable.bg_circle_accent);
        logo.setPadding(dp(7), dp(7), dp(7), dp(7));
        header.addView(logo, new LinearLayout.LayoutParams(dp(48), dp(48)));

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setPadding(dp(14), 0, 0, 0);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titleCol.addView(text("StepForge", 24f, R.color.text_primary, true));
        titleCol.addView(text("Synthetic walking for Health Connect", 13f, R.color.text_muted, false));
        header.addView(titleCol);

        themeBtn = new ImageButton(this);
        themeBtn.setBackgroundResource(R.drawable.bg_circle_soft);
        themeBtn.setPadding(dp(9), dp(9), dp(9), dp(9));
        themeBtn.setScaleType(ImageView.ScaleType.FIT_CENTER);
        themeBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
        themeBtn.setOnClickListener(v -> toggleTheme());
        header.addView(themeBtn);
        root.addView(header);

        // Status card
        LinearLayout statusCard = card();
        LinearLayout statusRow = new LinearLayout(this);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        statusDot = new View(this);
        statusDot.setBackgroundResource(R.drawable.bg_dot_amber);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(10), dp(10));
        dlp.rightMargin = dp(10);
        statusRow.addView(statusDot, dlp);
        statusTitle = text("Checking Health Connect…", 15f, R.color.text_primary, true);
        statusRow.addView(statusTitle);
        statusCard.addView(statusRow);
        statusDetail = text("", 12f, R.color.text_muted, false);
        statusDetail.setPadding(0, dp(6), 0, 0);
        statusCard.addView(statusDetail);
        TextView hint = text("Games read Health Connect through Google Fit. In the Google Fit app turn on \"Sync Fit with Health Connect\" once.", 11f, R.color.text_muted, false);
        hint.setPadding(0, dp(8), 0, 0);
        statusCard.addView(hint);

        LinearLayout statusBtns = new LinearLayout(this);
        statusBtns.setOrientation(LinearLayout.HORIZONTAL);
        statusBtns.setPadding(0, dp(12), 0, 0);
        grantBtn = button("Grant access", R.drawable.bg_btn_ghost, R.color.accent_dark, 42);
        grantBtn.setLayoutParams(new LinearLayout.LayoutParams(0, dp(42), 1f));
        grantBtn.setOnClickListener(v -> permLauncher.launch(new LinkedHashSet<>(Arrays.asList(Feeder.PERMS))));
        statusBtns.addView(grantBtn);
        View spacer = new View(this);
        statusBtns.addView(spacer, new LinearLayout.LayoutParams(dp(10), dp(1)));
        Button openBtn = button("Health Connect", R.drawable.bg_btn_ghost, R.color.accent_dark, 42);
        openBtn.setLayoutParams(new LinearLayout.LayoutParams(0, dp(42), 1f));
        openBtn.setOnClickListener(v -> {
            try {
                startActivity(HealthConnectClient.Companion.getHealthConnectManageDataIntent(this));
            } catch (Exception e) {
                appendLog("open settings failed: " + e);
            }
        });
        statusBtns.addView(openBtn);
        statusCard.addView(statusBtns);
        root.addView(statusCard);

        // Walk card
        LinearLayout walkCard = card();
        TextView walkLabel = text("WALK", 11f, R.color.accent, true);
        walkLabel.setLetterSpacing(0.12f);
        walkCard.addView(walkLabel);

        LinearLayout distRow = new LinearLayout(this);
        distRow.setOrientation(LinearLayout.HORIZONTAL);
        distRow.setGravity(Gravity.CENTER_VERTICAL);
        distRow.setPadding(0, dp(12), 0, 0);
        TextView distLabel = text("Distance", 15f, R.color.text_primary, false);
        distLabel.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        distRow.addView(distLabel);
        kmInput = new EditText(this);
        kmInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        kmInput.setText("1.0");
        kmInput.setTextSize(16f);
        kmInput.setTextColor(getColor(R.color.text_primary));
        kmInput.setGravity(Gravity.CENTER);
        kmInput.setBackgroundResource(R.drawable.bg_input);
        kmInput.setPadding(dp(8), dp(8), dp(8), dp(8));
        kmInput.setSelectAllOnFocus(true);
        distRow.addView(kmInput, new LinearLayout.LayoutParams(dp(82), dp(46)));
        TextView kmSuffix = text(" km", 15f, R.color.text_muted, false);
        kmSuffix.setPadding(dp(6), 0, 0, 0);
        distRow.addView(kmSuffix);
        walkCard.addView(distRow);

        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setPadding(0, dp(10), 0, 0);
        int[] presets = {1, 3, 5, 10};
        for (int p : presets) {
            TextView chip = text(p + " km", 12f, R.color.accent_dark, true);
            chip.setBackgroundResource(R.drawable.bg_chip);
            chip.setPadding(dp(12), dp(6), dp(12), dp(6));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.rightMargin = dp(8);
            chip.setLayoutParams(clp);
            chip.setOnClickListener(v -> {
                kmInput.setText(String.valueOf(p));
                updateStats();
            });
            chips.addView(chip);
        }
        walkCard.addView(chips);

        LinearLayout speedRow = new LinearLayout(this);
        speedRow.setOrientation(LinearLayout.HORIZONTAL);
        speedRow.setPadding(0, dp(16), 0, 0);
        TextView speedTitle = text("Speed", 15f, R.color.text_primary, false);
        speedTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        speedRow.addView(speedTitle);
        speedValue = text("9.0 km/h", 15f, R.color.accent, true);
        speedRow.addView(speedValue);
        walkCard.addView(speedRow);

        speedBar = new SeekBar(this);
        speedBar.setMax(65);
        speedBar.setProgress(50);
        speedBar.setPadding(0, dp(8), 0, 0);
        speedBar.setProgressTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.accent)));
        speedBar.setThumbTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.accent)));
        speedBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                updateStats();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        walkCard.addView(speedBar);

        TextView range = text("4.0 km/h", 10f, R.color.text_muted, false);
        TextView range2 = text("10.5 km/h", 10f, R.color.text_muted, false);
        LinearLayout rangeRow = new LinearLayout(this);
        rangeRow.setOrientation(LinearLayout.HORIZONTAL);
        range.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        rangeRow.addView(range);
        rangeRow.addView(range2);
        walkCard.addView(rangeRow);

        LinearLayout stats = new LinearLayout(this);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        stats.setPadding(0, dp(14), 0, dp(4));
        statSteps = new TextView(this);
        statMetres = new TextView(this);
        statTime = new TextView(this);
        addStat(stats, "STEPS / MIN", statSteps);
        addStat(stats, "METRES / MIN", statMetres);
        addStat(stats, "DURATION", statTime);
        walkCard.addView(stats);

        startBtn = button("Start feeding", R.drawable.bg_btn_primary, R.color.on_accent, 54);
        startBtn.setTextSize(16f);
        LinearLayout.LayoutParams sbp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(54));
        sbp.topMargin = dp(12);
        startBtn.setLayoutParams(sbp);
        startBtn.setOnClickListener(v -> {
            if (FeederService.active) {
                startService(new Intent(this, FeederService.class).setAction(FeederService.ACTION_STOP));
            } else {
                startDrip();
            }
        });
        walkCard.addView(startBtn);

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(1000);
        progressBar.setProgressDrawable(getDrawable(R.drawable.progress_horizontal));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(8));
        plp.topMargin = dp(14);
        progressBar.setLayoutParams(plp);
        progressBar.setVisibility(View.GONE);
        walkCard.addView(progressBar);

        progressLabel = text("", 12f, R.color.text_muted, false);
        progressLabel.setPadding(0, dp(6), 0, 0);
        progressLabel.setVisibility(View.GONE);
        walkCard.addView(progressLabel);
        root.addView(walkCard);

        kmInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                updateStats();
            }
        });

        // Test tools card
        LinearLayout testsCard = card();
        LinearLayout testsHeader = new LinearLayout(this);
        testsHeader.setOrientation(LinearLayout.HORIZONTAL);
        testsHeader.setGravity(Gravity.CENTER_VERTICAL);
        TextView testsTitle = text("Test tools", 15f, R.color.text_primary, true);
        testsTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        testsHeader.addView(testsTitle);
        testsArrow = text("Show", 12f, R.color.accent, true);
        testsHeader.addView(testsArrow);
        testsHeader.setOnClickListener(v -> {
            boolean show = testsBody.getVisibility() != View.VISIBLE;
            testsBody.setVisibility(show ? View.VISIBLE : View.GONE);
            testsArrow.setText(show ? "Hide" : "Show");
        });
        testsCard.addView(testsHeader);

        testsBody = new LinearLayout(this);
        testsBody.setOrientation(LinearLayout.VERTICAL);
        testsBody.setVisibility(View.GONE);
        testsBody.setPadding(0, dp(12), 0, 0);

        Button burstPast = button("Burst write (backdated)", R.drawable.bg_btn_ghost, R.color.accent_dark, 42);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42));
        bp.bottomMargin = dp(8);
        burstPast.setLayoutParams(bp);
        burstPast.setOnClickListener(v -> new Thread(() -> {
            double km = kmKm();
            double speed = speedKmh();
            long dur = Math.round(km / speed * 3600_000.0);
            long end = System.currentTimeMillis();
            try {
                int n = Feeder.writeSpan(this, end - dur, end, speed);
                appendLog(String.format(Locale.US,
                        "burst-past: %.2f km @ %.1f km/h over %d min -> %d records inserted", km, speed, dur / 60000, n));
                toast(String.format(Locale.US, "Wrote %.2f km (%d records)", km, n));
            } catch (Exception e) {
                appendLog("burst-past error: " + e);
                toast("Write failed: " + e.getMessage());
            }
        }).start());
        testsBody.addView(burstPast);

        Button burstFuture = button("Burst write (forward-dated)", R.drawable.bg_btn_ghost, R.color.accent_dark, 42);
        LinearLayout.LayoutParams bp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42));
        bp2.bottomMargin = dp(8);
        burstFuture.setLayoutParams(bp2);
        burstFuture.setOnClickListener(v -> new Thread(() -> {
            double km = kmKm();
            double speed = speedKmh();
            long dur = Math.round(km / speed * 3600_000.0);
            long start = System.currentTimeMillis();
            try {
                int n = Feeder.writeSpan(this, start, start + dur, speed);
                appendLog(String.format(Locale.US,
                        "burst-future: %.2f km @ %.1f km/h over %d min -> %d records inserted", km, speed, dur / 60000, n));
                toast(String.format(Locale.US, "Wrote %.2f km (%d records)", km, n));
            } catch (Exception e) {
                appendLog("burst-future error: " + e);
                toast("Write failed: " + e.getMessage());
            }
        }).start());
        testsBody.addView(burstFuture);

        Button totals = button("Read 24 h totals", R.drawable.bg_btn_ghost, R.color.accent_dark, 42);
        LinearLayout.LayoutParams bp3 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42));
        bp3.bottomMargin = dp(8);
        totals.setLayoutParams(bp3);
        totals.setOnClickListener(v -> new Thread(() -> {
            try {
                String text = Feeder.totals(this);
                appendLog("24h totals | " + text.replace("\n", " | "));
                runOnUiThread(() -> new AlertDialog.Builder(this)
                        .setTitle("Last 24 hours")
                        .setMessage(text)
                        .setPositiveButton("OK", null)
                        .show());
            } catch (Exception e) {
                appendLog("totals error: " + e);
                toast("Couldn't read totals: " + e.getMessage());
            }
        }).start());
        testsBody.addView(totals);

        Button clear = button("Clear my records (last 24 h)", R.drawable.bg_btn_ghost, R.color.danger, 42);
        clear.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42)));
        clear.setOnClickListener(v -> new Thread(() -> {
            try {
                appendLog(Feeder.clear(this));
                toast("Cleared records from the last 24 h");
            } catch (Exception e) {
                appendLog("clear error: " + e);
                toast("Clear failed: " + e.getMessage());
            }
        }).start());
        testsBody.addView(clear);

        logView = new TextView(this);
        logView.setTextSize(11f);
        logView.setTextColor(getColor(R.color.text_muted));
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setPadding(dp(2), dp(10), dp(2), dp(2));
        logView.setLineSpacing(0f, 1.15f);
        testsBody.addView(logView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        testsCard.addView(testsBody);
        root.addView(testsCard);

        setContentView(scroll);
        updateStats();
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

    private void updateStats() {
        if (speedValue == null || statSteps == null) return;
        double speed = speedKmh();
        double km = kmKm();
        speedValue.setText(String.format(Locale.US, "%.1f km/h", speed));
        statSteps.setText(String.format(Locale.US, "%.0f", Feeder.stepsPerMin(speed)));
        statMetres.setText(String.format(Locale.US, "%.0f", Feeder.metresPerMin(speed)));
        long secs = Math.round(km / speed * 3600.0);
        statTime.setText(String.format(Locale.US, "%d:%02d", secs / 60, secs % 60));
    }

    private boolean isNight() {
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    private void updateThemeIcon() {
        if (themeBtn == null) return;
        boolean night = isNight();
        themeBtn.setImageResource(night ? R.drawable.ic_theme_light : R.drawable.ic_theme_dark);
        themeBtn.setContentDescription(night ? "Switch to light mode" : "Switch to dark mode");
    }

    private void toggleTheme() {
        StepForgeApp.setThemeMode(this, isNight() ? StepForgeApp.THEME_LIGHT : StepForgeApp.THEME_DARK);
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
        handler.postDelayed(this::updateProgressUi, 200);
    }

    private void updateProgressUi() {
        boolean active = FeederService.active;
        startBtn.setText(active ? "Stop feeding" : "Start feeding");
        startBtn.setBackgroundResource(active ? R.drawable.bg_btn_danger : R.drawable.bg_btn_primary);
        boolean showProgress = active || FeederService.writtenMeters > 0;
        progressBar.setVisibility(showProgress ? View.VISIBLE : View.GONE);
        progressLabel.setVisibility(showProgress ? View.VISIBLE : View.GONE);
        if (FeederService.targetMeters > 0) {
            progressBar.setProgress((int) Math.min(1000, 1000 * FeederService.writtenMeters / FeederService.targetMeters));
        }
        String status = FeederService.progressText;
        if ((active || FeederService.writtenMeters > 0) && !status.isEmpty()) {
            progressLabel.setText(status);
        }
    }

    private void toast(String msg) {
        runOnUiThread(() -> Toast.makeText(this, msg, Toast.LENGTH_SHORT).show());
    }

    private void appendLog(String line) {
        android.util.Log.i("StepForge", line);
        runOnUiThread(() -> {
            if (logView == null) return;
            logLines.addLast(line);
            while (logLines.size() > 40) logLines.removeFirst();
            logView.setText(String.join("\n", logLines));
        });
    }

    private void refreshStatus() {
        int st = Feeder.sdkStatus(this);
        if (st != HealthConnectClient.SDK_AVAILABLE) {
            runOnUiThread(() -> {
                statusTitle.setText("Health Connect unavailable");
                statusDetail.setText("SDK status " + st + ". Install or update Health Connect.");
                statusDot.setBackgroundResource(R.drawable.bg_dot_amber);
                grantBtn.setVisibility(View.GONE);
            });
            return;
        }
        new Thread(() -> {
            try {
                Set<String> g = Feeder.granted(this);
                int count = 0;
                for (String p : Feeder.PERMS) if (g.contains(p)) count++;
                final int grantedCount = count;
                runOnUiThread(() -> {
                    boolean all = grantedCount == Feeder.PERMS.length;
                    statusDot.setBackgroundResource(all ? R.drawable.bg_dot_green : R.drawable.bg_dot_amber);
                    statusTitle.setText(all ? "Health Connect ready" : "Permissions needed");
                    statusDetail.setText(all
                            ? "Step and distance read/write granted"
                            : grantedCount + " of " + Feeder.PERMS.length + " permissions granted");
                    grantBtn.setVisibility(all ? View.GONE : View.VISIBLE);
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
        updateStats();
        updateThemeIcon();
        handler.post(progressTick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(progressTick);
    }
}
