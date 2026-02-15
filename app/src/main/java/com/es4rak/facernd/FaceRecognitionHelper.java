package com.es4rak.facernd;

import android.graphics.Rect;
import android.util.Log;

import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceLandmark;

import java.util.ArrayList;
import java.util.List;

public class FaceRecognitionHelper {

    private static final float RECOGNITION_THRESHOLD = 0.9f; // Similarity threshold


    // Values explained:
    // 0.90+ = VERY STRICT (same person, same angle only)
    // 0.75-0.89 = STRICT (recommended - good balance)
    // 0.60-0.74 = MODERATE (may have false positives)
    // Below 0.60 = TOO LOOSE (security risk!)

    /**
     * Extract face features from detected face
     * This creates a simple feature vector based on face landmarks
     */
    public static List<Float> extractFaceFeatures(Face face) {
        List<Float> features = new ArrayList<>();

        // Get face bounding box normalized features
        Rect bounds = face.getBoundingBox();
        features.add((float) bounds.width());
        features.add((float) bounds.height());
        features.add((float) bounds.centerX());
        features.add((float) bounds.centerY());

        // Get euler angles (head pose)
        features.add(face.getHeadEulerAngleX());
        features.add(face.getHeadEulerAngleY());
        features.add(face.getHeadEulerAngleZ());

        // Get landmark positions (normalized)
        FaceLandmark leftEye = face.getLandmark(FaceLandmark.LEFT_EYE);
        if (leftEye != null) {
            features.add(leftEye.getPosition().x);
            features.add(leftEye.getPosition().y);
        } else {
            features.add(0f);
            features.add(0f);
        }

        FaceLandmark rightEye = face.getLandmark(FaceLandmark.RIGHT_EYE);
        if (rightEye != null) {
            features.add(rightEye.getPosition().x);
            features.add(rightEye.getPosition().y);
        } else {
            features.add(0f);
            features.add(0f);
        }

        FaceLandmark noseBase = face.getLandmark(FaceLandmark.NOSE_BASE);
        if (noseBase != null) {
            features.add(noseBase.getPosition().x);
            features.add(noseBase.getPosition().y);
        } else {
            features.add(0f);
            features.add(0f);
        }

        FaceLandmark mouthLeft = face.getLandmark(FaceLandmark.MOUTH_LEFT);
        if (mouthLeft != null) {
            features.add(mouthLeft.getPosition().x);
            features.add(mouthLeft.getPosition().y);
        } else {
            features.add(0f);
            features.add(0f);
        }

        FaceLandmark mouthRight = face.getLandmark(FaceLandmark.MOUTH_RIGHT);
        if (mouthRight != null) {
            features.add(mouthRight.getPosition().x);
            features.add(mouthRight.getPosition().y);
        } else {
            features.add(0f);
            features.add(0f);
        }

        FaceLandmark mouthBottom = face.getLandmark(FaceLandmark.MOUTH_BOTTOM);
        if (mouthBottom != null) {
            features.add(mouthBottom.getPosition().x);
            features.add(mouthBottom.getPosition().y);
        } else {
            features.add(0f);
            features.add(0f);
        }

        return features;
    }

    /**
     * Calculate normalized Euclidean distance between two feature vectors
     */
    public static float calculateSimilarity(List<Float> features1, List<Float> features2) {
        if (features1.size() != features2.size()) {
            return 0f;
        }

        // Calculate Euclidean distance
        float sumSquaredDiff = 0f;
        for (int i = 0; i < features1.size(); i++) {
            float diff = features1.get(i) - features2.get(i);
            sumSquaredDiff += diff * diff;
        }

        float distance = (float) Math.sqrt(sumSquaredDiff);

        // Normalize to similarity score (inverse of distance)
        // Lower distance = higher similarity
        float maxPossibleDistance = 1000f; // Adjust based on your feature scale
        float similarity = 1f - (distance / maxPossibleDistance);

        return Math.max(0f, Math.min(1f, similarity)); // Clamp between 0 and 1
    }

    /**
     * Match face against all registered users
     * Returns the best matching user or null if no match
     */
    public static FaceStorageHelper.RegisteredUser matchFace(List<Float> faceFeatures,
                                                             List<FaceStorageHelper.RegisteredUser> registeredUsers) {
        FaceStorageHelper.RegisteredUser bestMatch = null;
        float bestSimilarity = 0f;

        for (FaceStorageHelper.RegisteredUser user : registeredUsers) {
            float similarity = calculateSimilarity(faceFeatures, user.faceFeatures);

            Log.d("MyFaceRecognitionHelper", "similarity: " + similarity);

            if (similarity > bestSimilarity && similarity >= RECOGNITION_THRESHOLD) {
                Log.d("MyFaceRecognitionHelper", "Match found with similarity: " + similarity);
                bestSimilarity = similarity;
                bestMatch = user;
            }
        }

        return bestMatch;
    }

    /**
     * Check if eyes are closed (for blink detection)
     */
    public static boolean areEyesClosed(Face face) {
        Float leftEyeOpenProb = face.getLeftEyeOpenProbability();
        Float rightEyeOpenProb = face.getRightEyeOpenProbability();

        if (leftEyeOpenProb != null && rightEyeOpenProb != null) {
            // Eyes are considered closed if probability is less than 0.3
            return leftEyeOpenProb < 0.3f && rightEyeOpenProb < 0.3f;
        }

        return false;
    }

    /**
     * Check if eyes are open (for blink detection)
     */
    public static boolean areEyesOpen(Face face) {
        Float leftEyeOpenProb = face.getLeftEyeOpenProbability();
        Float rightEyeOpenProb = face.getRightEyeOpenProbability();

        if (leftEyeOpenProb != null && rightEyeOpenProb != null) {
            // Eyes are considered open if probability is greater than 0.7
            return leftEyeOpenProb > 0.7f && rightEyeOpenProb > 0.7f;
        }

        return false;
    }
}
