package com.es4rak.facernd;

import android.annotation.SuppressLint;
import android.os.Bundle;
import android.util.Log;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ExperimentalGetImage;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;

import com.google.android.gms.tasks.Task;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;

import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class RegistrationActivity extends AppCompatActivity {

    private static final String TAG = "RegistrationActivity";

    private PreviewView previewView;
    private EditText etUserName;
    private Button btnCapture, btnBack;
    private TextView tvStatus;

    private FaceDetector faceDetector;
    private ExecutorService cameraExecutor;
    private FaceStorageHelper storageHelper;

    private boolean isCapturing = false;

    @SuppressLint("SetTextI18n")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_registration);

        previewView = findViewById(R.id.previewView);
        etUserName = findViewById(R.id.etUserName);
        btnCapture = findViewById(R.id.btnCapture);
        btnBack = findViewById(R.id.btnBack);
        tvStatus = findViewById(R.id.tvStatus);

        storageHelper = new FaceStorageHelper(this);
        cameraExecutor = Executors.newSingleThreadExecutor();

        // Initialize face detector with landmark detection
        FaceDetectorOptions options = new FaceDetectorOptions.Builder().setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE).setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL).setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL).build();

        faceDetector = FaceDetection.getClient(options);

        startCamera();

        btnCapture.setOnClickListener(v -> {
            String userName = etUserName.getText().toString().trim();
            if (userName.isEmpty()) {
                Toast.makeText(this, "Please enter a name", Toast.LENGTH_SHORT).show();
                return;
            }

            isCapturing = true;
            btnCapture.setEnabled(false);
            tvStatus.setText("Capturing face...");
        });

        btnBack.setOnClickListener(v -> finish());
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> cameraProviderFuture = ProcessCameraProvider.getInstance(this);

        cameraProviderFuture.addListener(() -> {
            try {
                ProcessCameraProvider cameraProvider = cameraProviderFuture.get();
                bindCameraUseCases(cameraProvider);
            } catch (ExecutionException | InterruptedException e) {
                Log.e(TAG, "Error starting camera", e);
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void bindCameraUseCases(@NonNull ProcessCameraProvider cameraProvider) {
        // Preview use case
        Preview preview = new Preview.Builder().build();
        preview.setSurfaceProvider(previewView.getSurfaceProvider());

        // Image analysis use case
        ImageAnalysis imageAnalysis = new ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();

        imageAnalysis.setAnalyzer(cameraExecutor, this::processImage);

        // Select front camera
        CameraSelector cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA;

        // Unbind all use cases before rebinding
        cameraProvider.unbindAll();

        // Bind use cases to camera
        cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageAnalysis);
    }

    @OptIn(markerClass = ExperimentalGetImage.class)
    private void processImage(@NonNull ImageProxy imageProxy) {
        @SuppressLint("UnsafeOptInUsageError") android.media.Image mediaImage = imageProxy.getImage();

        if (mediaImage != null) {
            InputImage image = InputImage.fromMediaImage(mediaImage, imageProxy.getImageInfo().getRotationDegrees());

            @SuppressLint("SetTextI18n") Task<List<Face>> result = faceDetector.process(image).addOnSuccessListener(faces -> {
                if (!faces.isEmpty()) {
                    Face face = faces.get(0);

                    if (isCapturing) {
                        // Extract face features and save
                        List<Float> faceFeatures = FaceRecognitionHelper.extractFaceFeatures(face);

                        String userName = etUserName.getText().toString().trim();
                        boolean saved = storageHelper.saveUser(userName, faceFeatures, null);

                        runOnUiThread(() -> {
                            if (saved) {
                                tvStatus.setText("Registration successful!");
                                Toast.makeText(RegistrationActivity.this, "User registered successfully!", Toast.LENGTH_SHORT).show();

                                // Delay before finishing
                                previewView.postDelayed(() -> finish(), 1500);
                            } else {
                                tvStatus.setText("Registration failed. Try again.");
                                btnCapture.setEnabled(true);
                            }
                        });

                        isCapturing = false;
                    } else {
                        runOnUiThread(() -> tvStatus.setText("Face detected. Ready to capture."));
                    }
                } else {
                    runOnUiThread(() -> tvStatus.setText("No face detected"));
                }
            }).addOnFailureListener(e -> {
                Log.e(TAG, "Face detection failed", e);
                runOnUiThread(() -> tvStatus.setText("Detection error"));
            }).addOnCompleteListener(task -> imageProxy.close());
        } else {
            imageProxy.close();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        cameraExecutor.shutdown();
        faceDetector.close();
    }
}