package com.es4rak.facernd;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

public class FaceStorageHelper {
    private static final String PREF_NAME = "FaceAttendancePrefs";
    private static final String KEY_USER_COUNT = "user_count";
    private static final String KEY_USER_PREFIX = "user_";
    private static final String KEY_NAME_SUFFIX = "_name";
    private static final String KEY_FACE_DATA_SUFFIX = "_face_data";
    
    private SharedPreferences preferences;
    private Context context;
    
    public FaceStorageHelper(Context context) {
        this.context = context;
        this.preferences = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }
    
    /**
     * Save user face data with name
     */
    public boolean saveUser(String userName, List<Float> faceFeatures, Bitmap faceBitmap) {
        try {
            int userCount = preferences.getInt(KEY_USER_COUNT, 0);
            int newUserId = userCount;
            
            SharedPreferences.Editor editor = preferences.edit();
            
            // Save user name
            editor.putString(KEY_USER_PREFIX + newUserId + KEY_NAME_SUFFIX, userName);
            
            // Save face features as comma-separated string
            StringBuilder featuresStr = new StringBuilder();
            for (int i = 0; i < faceFeatures.size(); i++) {
                featuresStr.append(faceFeatures.get(i));
                if (i < faceFeatures.size() - 1) {
                    featuresStr.append(",");
                }
            }
            editor.putString(KEY_USER_PREFIX + newUserId + KEY_FACE_DATA_SUFFIX, featuresStr.toString());
            
            // Increment user count
            editor.putInt(KEY_USER_COUNT, userCount + 1);
            
            return editor.commit();
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }
    
    /**
     * Get all registered users
     */
    public List<RegisteredUser> getAllUsers() {
        List<RegisteredUser> users = new ArrayList<>();
        int userCount = preferences.getInt(KEY_USER_COUNT, 0);
        
        for (int i = 0; i < userCount; i++) {
            String name = preferences.getString(KEY_USER_PREFIX + i + KEY_NAME_SUFFIX, null);
            String featuresStr = preferences.getString(KEY_USER_PREFIX + i + KEY_FACE_DATA_SUFFIX, null);
            
            if (name != null && featuresStr != null) {
                List<Float> features = parseFaceFeatures(featuresStr);
                users.add(new RegisteredUser(i, name, features));
            }
        }
        
        return users;
    }
    
    /**
     * Parse face features from string
     */
    private List<Float> parseFaceFeatures(String featuresStr) {
        List<Float> features = new ArrayList<>();
        String[] parts = featuresStr.split(",");
        for (String part : parts) {
            try {
                features.add(Float.parseFloat(part.trim()));
            } catch (NumberFormatException e) {
                e.printStackTrace();
            }
        }
        return features;
    }
    
    /**
     * Clear all registered users
     */
    public void clearAll() {
        preferences.edit().clear().apply();
    }
    
    /**
     * Get user count
     */
    public int getUserCount() {
        return preferences.getInt(KEY_USER_COUNT, 0);
    }
    
    /**
     * Inner class to hold registered user data
     */
    public static class RegisteredUser {
        public int id;
        public String name;
        public List<Float> faceFeatures;
        
        public RegisteredUser(int id, String name, List<Float> faceFeatures) {
            this.id = id;
            this.name = name;
            this.faceFeatures = faceFeatures;
        }
    }
}
