package com.es4rak.facernd;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.Button;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

public class MainActivity extends AppCompatActivity {

    private static final int CAMERA_PERMISSION_REQUEST = 100;
    private Button btnRegister, btnAttendance;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        btnRegister = findViewById(R.id.btnRegister);
        btnAttendance = findViewById(R.id.btnAttendance);

        // Check camera permission
        if (!hasCameraPermission()) {
            requestCameraPermission();
        }

        btnRegister.setOnClickListener(v -> {
            if (hasCameraPermission()) {
                startActivity(new Intent(MainActivity.this, RegistrationActivity.class));
            } else {
                requestCameraPermission();
            }
        });

        btnAttendance.setOnClickListener(v -> {
            if (hasCameraPermission()) {
                // Check if there are registered users
                FaceStorageHelper storageHelper = new FaceStorageHelper(this);
                if (storageHelper.getUserCount() == 0) {
                    Toast.makeText(this, "No users registered. Please register first.", Toast.LENGTH_SHORT).show();
                } else {
                    startActivity(new Intent(MainActivity.this, AttendanceActivity.class));
                }
            } else {
                requestCameraPermission();
            }
        });
    }

    private boolean hasCameraPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestCameraPermission() {
        ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, CAMERA_PERMISSION_REQUEST);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == CAMERA_PERMISSION_REQUEST) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "Camera permission granted", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Camera permission is required", Toast.LENGTH_SHORT).show();
            }
        }
    }
}