package com.example.carcollisiondetector;

import android.util.Log;
import com.google.firebase.database.Exclude;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Data model representing a collision event detected by the ESP32 sensor.
 * Fields map directly to the Firebase Realtime Database structure.
 *
 * Handles BOTH timestamp formats:
 *   - String from NTP (new): "2026-07-02 22:10:50"
 *   - Long epoch seconds (old): 1751500250
 */
public class Collision {

    private static final String TAG = "Collision";
    private static final String NTP_FORMAT = "yyyy-MM-dd HH:mm:ss";

    private String severity;
    private double latitude;
    private double longitude;
    private Object timestamp;  // Can be String (NTP) or Long (epoch)
    private boolean gpsFixed;
    
    @Exclude
    private String key;

    // Required empty constructor for Firebase deserialization
    public Collision() {
    }

    public Collision(String severity, double latitude, double longitude, Object timestamp, boolean gpsFixed) {
        this.severity = severity;
        this.latitude = latitude;
        this.longitude = longitude;
        this.timestamp = timestamp;
        this.gpsFixed = gpsFixed;
    }

    // --- Getters ---

    public String getSeverity() {
        return severity;
    }

    public double getLatitude() {
        return latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    public Object getTimestamp() {
        return timestamp;
    }

    public boolean isGpsFixed() {
        return gpsFixed;
    }

    @Exclude
    public String getKey() {
        return key;
    }

    @Exclude
    public void setKey(String key) {
        this.key = key;
    }

    // --- Setters (required for Firebase) ---

    public void setSeverity(String severity) {
        this.severity = severity;
    }

    public void setLatitude(double latitude) {
        this.latitude = latitude;
    }

    public void setLongitude(double longitude) {
        this.longitude = longitude;
    }

    public void setTimestamp(Object timestamp) {
        this.timestamp = timestamp;
    }

    public void setGpsFixed(boolean gpsFixed) {
        this.gpsFixed = gpsFixed;
    }

    // --- Helper Methods ---

    /**
     * Converts the timestamp (String or Long) into a Date object.
     * Handles both NTP strings ("yyyy-MM-dd HH:mm:ss") and epoch seconds (long).
     * Returns null if parsing fails or timestamp is null.
     */
    private Date parseTimestamp() {
        if (timestamp == null) return null;

        // Case 1: String from NTP (e.g., "2026-07-02 22:10:50")
        if (timestamp instanceof String) {
            String tsString = (String) timestamp;
            if (tsString.isEmpty()) return null;
            try {
                SimpleDateFormat sdf = new SimpleDateFormat(NTP_FORMAT, Locale.getDefault());
                return sdf.parse(tsString);
            } catch (ParseException e) {
                Log.e(TAG, "Failed to parse NTP timestamp: " + tsString, e);
                return null;
            }
        }

        // Case 2: Long epoch seconds (e.g., 1751500250)
        if (timestamp instanceof Long) {
            long epoch = (Long) timestamp;
            if (epoch == 0) return null;
            return new Date(epoch * 1000L);
        }

        // Case 3: Integer (Firebase may deserialize small numbers as Integer)
        if (timestamp instanceof Number) {
            long epoch = ((Number) timestamp).longValue();
            if (epoch == 0) return null;
            return new Date(epoch * 1000L);
        }

        Log.e(TAG, "Unknown timestamp type: " + timestamp.getClass().getSimpleName());
        return null;
    }

    /**
     * Returns the epoch millis for sorting purposes.
     * Returns 0 if parsing fails.
     */
    public long getTimestampMillis() {
        Date date = parseTimestamp();
        return date != null ? date.getTime() : 0;
    }

    /**
     * Returns the formatted time string (e.g., "22:10:50").
     */
    public String getFormattedTime() {
        Date date = parseTimestamp();
        if (date == null) return "--:--:--";
        SimpleDateFormat sdf = new SimpleDateFormat("HH:mm:ss", Locale.getDefault());
        return sdf.format(date);
    }

    /**
     * Returns the formatted date string (e.g., "Jul 2, 2026").
     */
    public String getFormattedDate() {
        Date date = parseTimestamp();
        if (date == null) return "---";
        SimpleDateFormat sdf = new SimpleDateFormat("MMM d, yyyy", Locale.getDefault());
        return sdf.format(date);
    }

    /**
     * Returns the formatted date and time string (e.g., "Jul 2, 2026 — 22:10:50").
     */
    public String getFormattedDateTime() {
        return getFormattedDate() + " — " + getFormattedTime();
    }

    /**
     * Returns the location string. If GPS has no fix, returns "Location unavailable".
     */
    public String getLocationString() {
        if (!gpsFixed) {
            return "Location unavailable";
        }
        return String.format(Locale.US, "%.4f, %.4f", latitude, longitude);
    }

    /**
     * Returns true if valid coordinates are available for map display.
     */
    public boolean hasValidLocation() {
        return gpsFixed && (latitude != 0 || longitude != 0);
    }
}
