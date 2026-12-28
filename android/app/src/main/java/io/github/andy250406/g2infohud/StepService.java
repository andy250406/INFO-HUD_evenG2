package io.github.andy250406.g2infohud;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.IBinder;
import android.os.SystemClock;
import android.provider.Settings;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

public final class StepService extends Service implements SensorEventListener {
    private static final String CHANNEL = "step-tracking";
    private static final String STOP = "io.github.andy250406.g2infohud.STOP";

    static volatile String status = "걸음 측정이 꺼져 있습니다.";
    static volatile boolean running;
    private volatile Total total = new Total("", 0);
    private SharedPreferences store;
    private SensorManager sensors;
    private StepServer server;
    private int previousRaw;
    private int baselineBoot;
    private String previousDay = "";
    private boolean firstReading = true;

    private record Total(String day, int count) {}

    static String pairingCode(Context context) {
        SharedPreferences settings = context.getSharedPreferences("hud", MODE_PRIVATE);
        String code = settings.getString("pairing", null);
        if (code != null) return code;
        code = UUID.randomUUID().toString().replace("-", "");
        settings.edit().putString("pairing", code).apply();
        return code;
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && STOP.equals(intent.getAction())) {
            status = "걸음 측정이 꺼져 있습니다.";
            stopSelf();
            return START_NOT_STICKY;
        }
        if (running) return START_NOT_STICKY;
        if (checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) {
            status = "신체 활동 권한을 허용하세요.";
            stopSelf();
            return START_NOT_STICKY;
        }

        startForeground(1, notification());
        store = getSharedPreferences("hud", MODE_PRIVATE);
        String today = LocalDate.now().toString();
        total = new Total(today, today.equals(store.getString("day", "")) ? store.getInt("count", 0) : 0);
        sensors = getSystemService(SensorManager.class);
        Sensor counter = sensors.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
        if (counter == null || !sensors.registerListener(this, counter, SensorManager.SENSOR_DELAY_NORMAL, 0)) {
            status = "걸음 카운터 센서를 시작할 수 없습니다.";
            stopSelf();
            return START_NOT_STICKY;
        }
        baselineBoot = Settings.Global.getInt(getContentResolver(), Settings.Global.BOOT_COUNT, -1);
        running = true;
        status = "측정 시작됨 · Even 앱 연결 대기 중";
        server = new StepServer(pairingCode(this), this::stepJson, () -> getMainExecutor().execute(() -> {
            status = "휴대폰 내부 연결 포트(8765)를 열 수 없습니다.";
            stopSelf();
        }));
        server.start();
        return START_NOT_STICKY;
    }

    private String stepJson() {
        Total current = total;
        String day = LocalDate.now().toString();
        int count = current.day.equals(day) ? current.count : 0;
        return "{\"count\":" + count + ",\"day\":\"" + day + "\"}";
    }

    @Override public void onSensorChanged(SensorEvent event) {
        if (event.values.length == 0 || !Float.isFinite(event.values[0]) || event.values[0] < 0) return;
        int raw = (int) event.values[0];
        long eventAgeMs = Math.max(0, (SystemClock.elapsedRealtimeNanos() - event.timestamp) / 1_000_000);
        String eventDay = Instant.ofEpochMilli(System.currentTimeMillis() - eventAgeMs)
                .atZone(ZoneId.systemDefault()).toLocalDate().toString();
        Total current = total;
        int count = eventDay.equals(current.day) ? current.count : 0;
        if (firstReading) {
            int storedRaw = store.getInt("raw", -1);
            if (eventDay.equals(store.getString("day", "")) && baselineBoot >= 0 &&
                    baselineBoot == store.getInt("boot", -1) && storedRaw >= 0 && raw >= storedRaw) {
                count += raw - storedRaw;
            }
        } else if (raw > previousRaw) {
            count += eventDay.equals(previousDay) ? raw - previousRaw : 1;
        }
        String today = LocalDate.now().toString();
        if (eventDay.equals(today)) {
            total = new Total(today, count);
            store.edit().putString("day", today).putInt("count", count).putInt("raw", raw)
                    .putInt("boot", baselineBoot).apply();
            status = "오늘 측정한 걸음수 " + count;
        }
        previousDay = eventDay;
        previousRaw = raw;
        firstReading = false;
    }

    private Notification notification() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL, "걸음 측정", NotificationManager.IMPORTANCE_LOW));
        int pendingFlags = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent open = PendingIntent.getActivity(this, 1, new Intent(this, MainActivity.class), pendingFlags);
        PendingIntent stop = PendingIntent.getService(this, 2,
                new Intent(this, StepService.class).setAction(STOP), pendingFlags);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("G2 Info HUD")
                .setContentText("휴대폰 걸음수를 측정 중입니다.")
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, "중지", stop).build())
                .setOngoing(true)
                .build();
    }

    @Override public void onDestroy() {
        running = false;
        if (sensors != null) sensors.unregisterListener(this);
        if (server != null) server.close();
        if (status.startsWith("측정") || status.startsWith("오늘 측정")) status = "걸음 측정이 꺼져 있습니다.";
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}
    @Override public IBinder onBind(Intent intent) { return null; }
}
