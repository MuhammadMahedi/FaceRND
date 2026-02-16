package com.es4rak.facernd;

import android.annotation.SuppressLint;
import android.os.Bundle;
import android.util.Log;
import android.widget.Button;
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

import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AttendanceActivity extends AppCompatActivity {

    private static final String TAG = "AttendanceActivity";

    private PreviewView previewView;
    private TextView tvStatus, tvUserName, tvBlinkStatus, tvInstructions;
    private Button btnMarkAttendance, btnBack;

    private FaceDetector faceDetector;
    private ExecutorService cameraExecutor;
    private FaceStorageHelper storageHelper;

    private List<FaceStorageHelper.RegisteredUser> registeredUsers;
    private FaceStorageHelper.RegisteredUser recognizedUser = null;

    // Blink detection state machine
    private boolean waitingForBlink = false;
    private boolean eyesWereOpen = false;
    private boolean blinkDetected = false;
    private int blinkCount = 0;
    private long lastBlinkTime = 0;

    private boolean isProcessingAttendance = false;
    private int consecutiveRecognitionCount = 0;
    private static final int REQUIRED_RECOGNITIONS = 5; // Require 5 consecutive recognitions for stability

    // Track unrecognized faces to prevent multiple attempts
    private int consecutiveUnrecognizedCount = 0;
    private static final int MAX_UNRECOGNIZED_ATTEMPTS = 10;


    private boolean verificationComplete = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_attendance);

        initializeViews();

        storageHelper = new FaceStorageHelper(this);
        cameraExecutor = Executors.newSingleThreadExecutor();

        // Load registered users
        registeredUsers = storageHelper.getAllUsers();

        if (registeredUsers.isEmpty()) {
            Toast.makeText(this, "No registered users found. Please register first.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        // Initialize face detector
        FaceDetectorOptions options = new FaceDetectorOptions.Builder().setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE).setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL).setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL).setMinFaceSize(0.15f).build();

        faceDetector = FaceDetection.getClient(options);

        startCamera();
        setupClickListeners();
    }

    @SuppressLint("SetTextI18n")
    private void initializeViews() {
        previewView = findViewById(R.id.previewView);
        tvStatus = findViewById(R.id.tvStatus);
        tvUserName = findViewById(R.id.tvUserName);
        tvBlinkStatus = findViewById(R.id.tvBlinkStatus);
        tvInstructions = findViewById(R.id.tvInstructions);
        btnMarkAttendance = findViewById(R.id.btnMarkAttendance);
        btnBack = findViewById(R.id.btnBack);

        // Button is disabled by default - only enabled for recognized users with blink
        btnMarkAttendance.setEnabled(false);

        // Show instructions
        if (tvInstructions != null) {
            tvInstructions.setText("⚠️ Only registered users can mark attendance");
        }
    }

    private void setupClickListeners() {
        btnMarkAttendance.setOnClickListener(v -> {
            if (recognizedUser != null && blinkDetected) {
                markAttendance();
            } else if (recognizedUser == null) {
                Toast.makeText(this, "Face not recognized. Only registered users can mark attendance.", Toast.LENGTH_LONG).show();
            } else if (!blinkDetected) {
                Toast.makeText(this, "Please blink to confirm you are a live person", Toast.LENGTH_SHORT).show();
            }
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
                runOnUiThread(() -> Toast.makeText(this, "Camera initialization failed", Toast.LENGTH_SHORT).show());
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

        try {
            // Unbind all use cases before rebinding
            cameraProvider.unbindAll();

            // Bind use cases to camera
            cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageAnalysis);
        } catch (Exception e) {
            Log.e(TAG, "Use case binding failed", e);
        }
    }

    @SuppressLint("SetTextI18n")
    @OptIn(markerClass = ExperimentalGetImage.class)
    private void processImage(@NonNull ImageProxy imageProxy) {

        // Stop processing if verification is complete or attendance is being processed
        if (isProcessingAttendance || verificationComplete) {
            imageProxy.close();
            return;
        }

        @SuppressLint("UnsafeOptInUsageError") android.media.Image mediaImage = imageProxy.getImage();

        if (mediaImage == null) {
            imageProxy.close();
            return;
        }

        InputImage image = InputImage.fromMediaImage(mediaImage, imageProxy.getImageInfo().getRotationDegrees());

        faceDetector.process(image).addOnSuccessListener(this::processFaces).addOnFailureListener(e -> {
            Log.e(TAG, "Face detection failed", e);
            runOnUiThread(() -> tvStatus.setText("Detection error"));
            resetRecognitionState();
        }).addOnCompleteListener(task -> imageProxy.close());
    }

    @SuppressLint("SetTextI18n")
    private void processFaces(List<Face> faces) {
        if (faces.isEmpty()) {
            resetRecognitionState();
            runOnUiThread(() -> {
                tvUserName.setText("User: None");
                tvStatus.setText("No face detected");
                tvBlinkStatus.setText("Please position your face in the frame");
                btnMarkAttendance.setEnabled(false);
            });
            return;
        }

        if (faces.size() > 1) {
            resetRecognitionState();
            runOnUiThread(() -> {
                tvUserName.setText("User: Multiple Faces");
                tvStatus.setText("Multiple faces detected");
                tvBlinkStatus.setText("Please ensure only ONE person is in frame");
                btnMarkAttendance.setEnabled(false);
            });
            return;
        }

        Face face = faces.get(0);
        recognizeFace(face);
    }

    @SuppressLint("SetTextI18n")
    private void recognizeFace(Face face) {
        try {
            // Extract features
            List<Float> faceFeatures = FaceRecognitionHelper.extractFaceFeatures(face);

            // Try to match with registered users
            FaceStorageHelper.RegisteredUser matchedUser = FaceRecognitionHelper.matchFace(faceFeatures, registeredUsers);

            if (matchedUser != null) {
                // RECOGNIZED USER - Reset unrecognized counter
                consecutiveUnrecognizedCount = 0;

                // Check if it's the same user as before
                if (recognizedUser == null || !recognizedUser.name.equals(matchedUser.name)) {
                    recognizedUser = matchedUser;
                    consecutiveRecognitionCount = 1;
                    resetBlinkDetection();
                } else {
                    consecutiveRecognitionCount++;
                }

                // Only start blink detection after consistent recognition
                if (consecutiveRecognitionCount >= REQUIRED_RECOGNITIONS) {
                    detectBlink(face);
                }

                updateUIForRecognizedUser();

            } else {
                // UNRECOGNIZED USER - This is the key security feature
                consecutiveUnrecognizedCount++;
                recognizedUser = null;
                consecutiveRecognitionCount = 0;
                resetBlinkDetection();

                runOnUiThread(() -> {
                    tvUserName.setText("User: Unknown");
                    tvStatus.setText("Face not recognized");
                    tvBlinkStatus.setText("You are not registered in the system");
                    btnMarkAttendance.setEnabled(false); // CRITICAL: Button stays disabled

                    // After multiple failed attempts, show warning
                    if (consecutiveUnrecognizedCount >= MAX_UNRECOGNIZED_ATTEMPTS) {
                        Log.d(TAG, "Unrecognized user. Please register first or contact administrator.");
                        consecutiveUnrecognizedCount = 0; // Reset counter after warning
                    }
                });
            }

        } catch (Exception e) {
            Log.e(TAG, "Error in face recognition", e);
            resetRecognitionState();
        }
    }

    private void detectBlink(Face face) {
        if (blinkDetected) {
            return; // Already detected blink
        }

        boolean eyesOpen = FaceRecognitionHelper.areEyesOpen(face);
        boolean eyesClosed = FaceRecognitionHelper.areEyesClosed(face);

        long currentTime = System.currentTimeMillis();

        if (!waitingForBlink) {
            // Start waiting for blink when eyes are open
            if (eyesOpen) {
                waitingForBlink = true;
                eyesWereOpen = true;
            }
        } else {
            // Detect blink sequence: open -> closed -> open
            if (eyesWereOpen && eyesClosed) {
                eyesWereOpen = false; // Eyes closed
            } else if (!eyesWereOpen && eyesOpen) {
                // Complete blink detected!
                if (currentTime - lastBlinkTime > 300) { // Debounce (300ms)
                    blinkCount++;
                    lastBlinkTime = currentTime;

                    if (blinkCount >= 1) { // Require at least 1 blink
                        blinkDetected = true;
                    }
                }
                eyesWereOpen = true;
            }
        }
    }

    @SuppressLint("SetTextI18n")
    private void updateUIForRecognizedUser() {
        runOnUiThread(() -> {
            if (recognizedUser != null) {
                tvUserName.setText("User: " + recognizedUser.name);

                if (consecutiveRecognitionCount < REQUIRED_RECOGNITIONS) {
                    tvStatus.setText("Verifying identity... (" + consecutiveRecognitionCount + "/" + REQUIRED_RECOGNITIONS + ")");
                    tvBlinkStatus.setText("Please hold still...");
                    btnMarkAttendance.setEnabled(false);
                } else {
                    tvStatus.setText("Identity verified!");

                    if (blinkDetected) {
                        tvBlinkStatus.setText("Liveness confirmed! Ready to mark attendance.");
                        btnMarkAttendance.setEnabled(true); // ONLY enabled for recognized + blink

                        verificationComplete = true; // STOPS detection

                    } else if (waitingForBlink) {
                        tvBlinkStatus.setText("Please blink to confirm you are live...");
                        btnMarkAttendance.setEnabled(false);
                    } else {
                        tvBlinkStatus.setText("Detecting liveness...");
                        btnMarkAttendance.setEnabled(false);
                    }
                }
            }
        });
    }

    private void resetRecognitionState() {
        recognizedUser = null;
        consecutiveRecognitionCount = 0;
        resetBlinkDetection();
    }

    private void resetBlinkDetection() {
        waitingForBlink = false;
        eyesWereOpen = false;
        blinkDetected = false;
        blinkCount = 0;
    }

    @SuppressLint("SetTextI18n")
    private void markAttendance() {
        if (recognizedUser == null || isProcessingAttendance) {
            return;
        }

        if (!blinkDetected) {
            Toast.makeText(this, "Please blink to confirm liveness first", Toast.LENGTH_SHORT).show();
            return;
        }

        isProcessingAttendance = true;

        // Get current timestamp
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
        String timestamp = sdf.format(new Date());

        // Log attendance (in production, save to database)
        String message = "Attendance marked for " + recognizedUser.name + " at " + timestamp;
        Log.i(TAG, message);

        runOnUiThread(() -> {
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
            tvStatus.setText("Attendance marked successfully!");
            tvBlinkStatus.setText("Thank you, " + recognizedUser.name + "!");
            btnMarkAttendance.setEnabled(false);

            // Delay before going back
            previewView.postDelayed(() -> finish(), 2500);
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (cameraExecutor != null && !cameraExecutor.isShutdown()) {
            cameraExecutor.shutdown();
        }
        if (faceDetector != null) {
            faceDetector.close();
        }
    }
}