package com.example.fingercam;

import android.Manifest;
import android.app.Activity;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.hardware.camera2.*;
import android.os.Bundle;
import android.util.Base64;
import android.view.*;
import android.widget.*;
import java.nio.ByteBuffer;
import java.util.Collections;

public class MainActivity extends Activity implements TextureView.SurfaceTextureListener {
    private TextureView preview;
    private TextView status;
    private CameraDevice camera;
    private boolean opening, busy;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        int w = getResources().getDisplayMetrics().widthPixels * 7 / 10;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setBackgroundColor(Color.BLACK);
        root.setPadding(24, 64, 24, 24);

        status = new TextView(this);
        status.setTextColor(Color.WHITE);
        status.setTextSize(18);
        status.setGravity(Gravity.CENTER);
        status.setText("ถือนิ้วหน้ากล้องหลัง ห่างราว 5-10 ซม. ให้เต็มกรอบและชัด");
        root.addView(status);

        FrameLayout box = new FrameLayout(this);
        preview = new TextureView(this);
        preview.setSurfaceTextureListener(this);
        box.addView(preview);
        box.addView(new ScanView(this));
        root.addView(box, new LinearLayout.LayoutParams(w, w * 4 / 3));

        button(root, "ลงทะเบียนนิ้ว (กด 3 ครั้ง)", () -> capture(true));
        button(root, "สแกน", () -> capture(false));
        button(root, "ลบนิ้วทั้งหมด", () -> {
            prefs().edit().clear().apply();
            status.setText("ลบแล้ว");
        });
        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);
    }

    private void button(LinearLayout root, String label, Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setOnClickListener(v -> action.run());
        root.addView(b);
    }

    private SharedPreferences prefs() { return getSharedPreferences("fingers", MODE_PRIVATE); }

    private void capture(boolean enroll) {
        if (busy || camera == null || !preview.isAvailable()) return;
        Bitmap shot = preview.getBitmap();
        busy = true;
        status.setText("กำลังประมวลผล...");
        new Thread(() -> {
            String msg = enroll ? enroll(shot) : verify(shot);
            runOnUiThread(() -> { status.setText(msg); busy = false; });
        }).start();
    }

    private String enroll(Bitmap shot) {
        float[] f = Matcher.process(shot, 0);
        if (f == null) return "ภาพไม่ชัด ลองใหม่";
        ByteBuffer buf = ByteBuffer.allocate(f.length * 4);
        buf.asFloatBuffer().put(f);
        int n = prefs().getInt("count", 0);
        prefs().edit().putString("t" + n, Base64.encodeToString(buf.array(), Base64.NO_WRAP))
                .putInt("count", n + 1).apply();
        return "บันทึกภาพที่ " + (n + 1) + " แล้ว";
    }

    private String verify(Bitmap shot) {
        int n = prefs().getInt("count", 0);
        if (n < 3) return "ลงทะเบียนให้ครบ 3 ภาพก่อน";
        float best = 0;
        for (int angle = -10; angle <= 10; angle += 5) {
            float[] probe = Matcher.process(shot, angle);
            if (probe == null) return "ภาพไม่ชัด ลองใหม่";
            for (int i = 0; i < n; i++) {
                float[] t = new float[probe.length];
                ByteBuffer.wrap(Base64.decode(prefs().getString("t" + i, ""), Base64.NO_WRAP))
                        .asFloatBuffer().get(t);
                best = Math.max(best, Matcher.score(t, probe));
            }
        }
        // threshold: tune by comparing your finger's score with other fingers
        return (best >= 0.35f ? "ผ่าน ✓" : "ไม่ผ่าน ✗") + String.format("  คะแนน %.2f", best);
    }

    private void open() {
        if (camera != null || opening || !preview.isAvailable()
                || checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return;
        try {
            CameraManager cm = getSystemService(CameraManager.class);
            for (String id : cm.getCameraIdList()) {
                if (cm.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING)
                        != CameraCharacteristics.LENS_FACING_BACK) continue;
                opening = true;
                cm.openCamera(id, new CameraDevice.StateCallback() {
                    public void onOpened(CameraDevice d) { opening = false; camera = d; start(); }
                    public void onDisconnected(CameraDevice d) { opening = false; d.close(); camera = null; }
                    public void onError(CameraDevice d, int e) { opening = false; d.close(); camera = null; }
                }, null);
                return;
            }
        } catch (CameraAccessException e) {
            status.setText("เปิดกล้องไม่ได้");
        }
    }

    private void start() {
        try {
            SurfaceTexture st = preview.getSurfaceTexture();
            st.setDefaultBufferSize(1440, 1080);
            Surface surface = new Surface(st);
            CaptureRequest.Builder req = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            req.addTarget(surface);
            req.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_TORCH);
            req.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            camera.createCaptureSession(Collections.singletonList(surface), new CameraCaptureSession.StateCallback() {
                public void onConfigured(CameraCaptureSession s) {
                    try { s.setRepeatingRequest(req.build(), null, null); }
                    catch (CameraAccessException | IllegalStateException e) { status.setText("กล้องมีปัญหา"); }
                }
                public void onConfigureFailed(CameraCaptureSession s) { status.setText("กล้องมีปัญหา"); }
            }, null);
        } catch (CameraAccessException e) {
            status.setText("กล้องมีปัญหา");
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 1);
        else open();
    }
    @Override protected void onPause() {
        if (camera != null) { camera.close(); camera = null; }
        super.onPause();
    }
    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) { open(); }
    public void onSurfaceTextureAvailable(SurfaceTexture s, int w, int h) { open(); }
    public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) {}
    public boolean onSurfaceTextureDestroyed(SurfaceTexture s) { return true; }
    public void onSurfaceTextureUpdated(SurfaceTexture s) {}
}
