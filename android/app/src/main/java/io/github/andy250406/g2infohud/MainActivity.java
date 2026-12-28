package io.github.andy250406.g2infohud;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public final class MainActivity extends Activity {
    private static final int ACTIVITY_PERMISSION = 1;
    private static final int NOTIFICATION_PERMISSION = 2;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView status;
    private Button start;
    private Button stop;

    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            status.setText(StepService.status);
            start.setEnabled(!StepService.running && hasSensor());
            stop.setEnabled(StepService.running);
            handler.postDelayed(this, 500);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        int spacing = Math.round(24 * getResources().getDisplayMetrics().density);
        ScrollView root = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(spacing, spacing, spacing, spacing);
        root.addView(content);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                var bars = insets.getInsets(WindowInsets.Type.systemBars());
                content.setPadding(spacing + bars.left, spacing + bars.top, spacing + bars.right, spacing + bars.bottom);
            } else {
                root.setFitsSystemWindows(true);
            }
            return insets;
        });
        setContentView(root);

        TextView title = new TextView(this);
        title.setText("G2 Info HUD");
        title.setTextSize(26);
        content.addView(title);

        TextView instructions = new TextView(this);
        instructions.setText("측정을 시작하고 연결 코드를 복사해 Even 앱의 G2 Info HUD에 붙여넣으세요. 걸음수는 같은 휴대폰 안에서 전달됩니다.");
        content.addView(instructions);

        String code = StepService.pairingCode(this);
        Button copy = new Button(this);
        copy.setText("연결 코드 복사");
        copy.setOnClickListener(view -> {
            ClipboardManager clipboard = getSystemService(ClipboardManager.class);
            ClipData clip = ClipData.newPlainText("G2 Info HUD 연결 코드", code);
            if (Build.VERSION.SDK_INT >= 33) {
                android.os.PersistableBundle extras = new android.os.PersistableBundle();
                extras.putBoolean("android.content.extra.IS_SENSITIVE", true);
                clip.getDescription().setExtras(extras);
            }
            clipboard.setPrimaryClip(clip);
        });
        content.addView(copy);

        start = new Button(this);
        start.setText("걸음 측정 시작");
        start.setOnClickListener(view -> askToMeasure());
        content.addView(start);

        stop = new Button(this);
        stop.setText("측정 중지");
        stop.setOnClickListener(view -> stopService(new Intent(this, StepService.class)));
        content.addView(stop);

        status = new TextView(this);
        content.addView(status);
        if (!hasSensor()) {
            StepService.status = "이 휴대폰은 Android 걸음 카운터 센서를 제공하지 않습니다.";
        }
    }

    @Override protected void onStart() {
        super.onStart();
        refresh.run();
    }

    @Override protected void onStop() {
        handler.removeCallbacks(refresh);
        super.onStop();
    }

    private boolean hasSensor() {
        return getSystemService(SensorManager.class).getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null;
    }

    private void askToMeasure() {
        if (checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.ACTIVITY_RECOGNITION}, ACTIVITY_PERMISSION);
        } else if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
                !getPreferences(MODE_PRIVATE).getBoolean("asked_notifications", false)) {
            getPreferences(MODE_PRIVATE).edit().putBoolean("asked_notifications", true).apply();
            requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATION_PERMISSION);
        } else {
            startForegroundService(new Intent(this, StepService.class));
        }
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(request, permissions, grants);
        if (request == NOTIFICATION_PERMISSION) {
            askToMeasure();
        } else if (request == ACTIVITY_PERMISSION) {
            if (grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED) askToMeasure();
            else StepService.status = "걸음 측정을 하려면 신체 활동 권한을 허용하세요.";
        }
    }
}
