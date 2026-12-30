package dev.thebugsmith.stepforge;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;

public final class StepForgeApp extends Application {
    private static final String PREFS = "settings";
    private static final String KEY_THEME = "theme_mode";

    static final int THEME_SYSTEM = 0;
    static final int THEME_LIGHT = 1;
    static final int THEME_DARK = 2;

    static int getThemeMode(Context context) {
        SharedPreferences sp = context.getSharedPreferences(PREFS, MODE_PRIVATE);
        return sp.getInt(KEY_THEME, THEME_SYSTEM);
    }

    static void setThemeMode(Context context, int mode) {
        context.getSharedPreferences(PREFS, MODE_PRIVATE).edit().putInt(KEY_THEME, mode).apply();
        AppCompatDelegate.setDefaultNightMode(toNightMode(mode));
    }

    private static int toNightMode(int mode) {
        switch (mode) {
            case THEME_LIGHT:
                return AppCompatDelegate.MODE_NIGHT_NO;
            case THEME_DARK:
                return AppCompatDelegate.MODE_NIGHT_YES;
            default:
                return AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        AppCompatDelegate.setDefaultNightMode(toNightMode(getThemeMode(this)));
    }
}
