package dev.thebugsmith.stepforge;

import android.content.Context;
import android.os.Build;

import androidx.health.connect.client.HealthConnectClient;
import androidx.health.connect.client.aggregate.AggregationResult;
import androidx.health.connect.client.aggregate.AggregateMetric;
import androidx.health.connect.client.permission.HealthPermission;
import androidx.health.connect.client.records.DistanceRecord;
import androidx.health.connect.client.records.Record;
import androidx.health.connect.client.records.StepsRecord;
import androidx.health.connect.client.records.metadata.Device;
import androidx.health.connect.client.records.metadata.Metadata;
import androidx.health.connect.client.request.AggregateRequest;
import androidx.health.connect.client.response.InsertRecordsResponse;
import androidx.health.connect.client.time.TimeRangeFilter;
import androidx.health.connect.client.units.Length;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

import kotlin.Unit;
import kotlin.jvm.JvmClassMappingKt;
import kotlin.reflect.KClass;

/** Builds and writes Health Connect records that mimic a walking stream. */
final class Feeder {
    static final String[] PERMS = {
            HealthPermission.WRITE_STEPS,
            HealthPermission.WRITE_DISTANCE,
            HealthPermission.READ_STEPS,
            HealthPermission.READ_DISTANCE
    };

    static final long BUCKET_MS = 30_000L;
    private static final Random RNG = new Random();

    private Feeder() {}

    static HealthConnectClient client(Context ctx) {
        return HealthConnectClient.Companion.getOrCreate(ctx);
    }

    static int sdkStatus(Context ctx) {
        return HealthConnectClient.Companion.getSdkStatus(ctx);
    }

    static Set<String> granted(Context ctx) throws Exception {
        return Kt.await(cont -> client(ctx).getPermissionController().getGrantedPermissions(cont));
    }

    /** Internal speed index: DeFit's seekbar+40 equals km/h * 10. */
    static double speedIndex(double speedKmh) {
        return speedKmh * 10.0;
    }

    /** Steps per minute for a speed in km/h, mirroring DeFit's formula. */
    static double stepsPerMin(double speedKmh) {
        double i2 = speedIndex(speedKmh) * 1000.0 / 6.0;
        return 180.0 - (16000.0 - i2) / 145.0;
    }

    /** Metres per minute for a speed in km/h. */
    static double metresPerMin(double speedKmh) {
        return speedIndex(speedKmh) * 1000.0 / 6.0 / 100.0;
    }

    static Device device() {
        return new Device(Device.TYPE_PHONE, Build.MANUFACTURER, Build.MODEL);
    }

    private static double gaussianNoise() {
        double g = RNG.nextGaussian() / 30.0;
        if (g > 0.1) g = 0.1;
        if (g < -0.1) g = -0.1;
        return g;
    }

    static long bucketSteps(long durMs, double speedKmh) {
        double minutes = durMs / 60000.0;
        double spm = stepsPerMin(speedKmh);
        long v = Math.round((gaussianNoise() * 200.0 + spm) * minutes);
        return Math.max(0, v);
    }

    static double bucketMetres(long durMs, double speedKmh) {
        double minutes = durMs / 60000.0;
        double i2 = speedIndex(speedKmh) * 1000.0 / 6.0; // metres/min * 100
        long centi = Math.round((gaussianNoise() * 10000.0 + i2) * minutes);
        return Math.max(0, centi) / 100.0;
    }

    private static List<Record> bucketRecords(long t, long e, long steps, double metres) {
        List<Record> out = new ArrayList<>();
        ZoneOffset zs = ZoneId.systemDefault().getRules().getOffset(Instant.ofEpochMilli(t));
        ZoneOffset ze = ZoneId.systemDefault().getRules().getOffset(Instant.ofEpochMilli(e));
        Instant is = Instant.ofEpochMilli(t);
        Instant ie = Instant.ofEpochMilli(e);
        out.add(new StepsRecord(is, zs, ie, ze, steps, Metadata.autoRecorded(device())));
        out.add(new DistanceRecord(is, zs, ie, ze, Length.meters(metres), Metadata.autoRecorded(device())));
        return out;
    }

    /** Builds step + distance records for every 30 s bucket covering [startMs, endMs]. */
    static List<Record> buildRecords(long startMs, long endMs, double speedKmh) {
        List<Record> out = new ArrayList<>();
        long t = startMs;
        while (t < endMs) {
            long e = Math.min(t + BUCKET_MS, endMs);
            long dur = e - t;
            out.addAll(bucketRecords(t, e, bucketSteps(dur, speedKmh), bucketMetres(dur, speedKmh)));
            t = e;
        }
        return out;
    }

    /**
     * Writes one bucket [startMs, endMs]. A non-negative overrideMetres uses that exact
     * distance; otherwise speed + noise decide it. Returns the distance written in metres.
     */
    static double writeBucket(Context ctx, long startMs, long endMs, double speedKmh, double overrideMetres) throws Exception {
        long dur = endMs - startMs;
        double minutes = dur / 60000.0;
        double metres;
        long steps;
        if (overrideMetres >= 0) {
            metres = overrideMetres;
            double ideal = metresPerMin(speedKmh) * minutes;
            double ratio = ideal > 0.001 ? metres / ideal : 1.0;
            steps = Math.max(0, Math.round(stepsPerMin(speedKmh) * minutes * ratio));
        } else {
            metres = bucketMetres(dur, speedKmh);
            steps = bucketSteps(dur, speedKmh);
        }
        List<Record> records = bucketRecords(startMs, endMs, steps, metres);
        Kt.await(cont -> client(ctx).insertRecords(records, cont));
        return metres;
    }

    /** Writes records for [startMs, endMs] and returns the number of record ids created. */
    static int writeSpan(Context ctx, long startMs, long endMs, double speedKmh) throws Exception {
        List<Record> records = buildRecords(startMs, endMs, speedKmh);
        InsertRecordsResponse resp = Kt.await(cont -> client(ctx).insertRecords(records, cont));
        return resp.getRecordIdsList().size();
    }

    /** Deletes all records this app wrote in the window (Health Connect scopes deletes to the caller). */
    static String clear(Context ctx) throws Exception {
        Instant start = Instant.ofEpochMilli(System.currentTimeMillis() - 24L * 3600_000L);
        Instant end = Instant.ofEpochMilli(System.currentTimeMillis() + 24L * 3600_000L);
        TimeRangeFilter f = TimeRangeFilter.between(start, end);
        HealthConnectClient c = client(ctx);
        KClass<StepsRecord> ks = JvmClassMappingKt.getKotlinClass(StepsRecord.class);
        KClass<DistanceRecord> kd = JvmClassMappingKt.getKotlinClass(DistanceRecord.class);
        Kt.await(cont -> c.deleteRecords(ks, f, (kotlin.coroutines.Continuation<? super Unit>) cont));
        Kt.await(cont -> c.deleteRecords(kd, f, (kotlin.coroutines.Continuation<? super Unit>) cont));
        return "deleted own steps+distance records in the last 24h window";
    }

    /** Aggregates all sources' steps and distance for the last 24 h. */
    static String totals(Context ctx) throws Exception {
        Instant end = Instant.now();
        Instant start = end.minusSeconds(24L * 3600L);
        Set<AggregateMetric<?>> metrics = new LinkedHashSet<>();
        metrics.add(StepsRecord.COUNT_TOTAL);
        metrics.add(DistanceRecord.DISTANCE_TOTAL);
        AggregateRequest req = new AggregateRequest(metrics, TimeRangeFilter.between(start, end), Collections.emptySet());
        AggregationResult res = Kt.await(cont -> client(ctx).aggregate(req, cont));
        Long steps = res.get(StepsRecord.COUNT_TOTAL);
        Length dist = res.get(DistanceRecord.DISTANCE_TOTAL);
        StringBuilder sources = new StringBuilder();
        for (androidx.health.connect.client.records.metadata.DataOrigin o : res.getDataOrigins()) {
            String p = o.getPackageName();
            String label;
            if (p.equals("dev.thebugsmith.stepforge")) label = "StepForge";
            else if (p.contains("fitness")) label = "Google Fit";
            else if (p.startsWith("com.android.healthconnect.phone")) label = "On-device";
            else if (p.equals("android")) label = "Android";
            else label = p;
            if (sources.length() > 0) sources.append(", ");
            sources.append(label);
        }
        return String.format(Locale.US, "Steps: %s\nDistance: %s\n\nSources: %s",
                steps == null ? "0" : String.format(Locale.US, "%,d", steps),
                dist == null ? "0 m" : String.format(Locale.US, "%.3f km (%,.1f m)", dist.getKilometers(), dist.getMeters()),
                sources.length() == 0 ? "none" : sources);
    }

    static String permsSummary(Set<String> granted) {
        StringBuilder sb = new StringBuilder();
        for (String p : Arrays.asList(PERMS)) {
            sb.append(granted.contains(p) ? "OK  " : "MISSING ").append(p).append('\n');
        }
        return sb.toString();
    }
}
