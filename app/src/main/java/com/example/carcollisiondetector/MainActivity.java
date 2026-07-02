package com.example.carcollisiondetector;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.google.firebase.messaging.FirebaseMessaging;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "MainActivity";
    private static final int NOTIFICATION_PERMISSION_CODE = 100;

    // UI Elements
    private View statusDot;
    private TextView tvFirebaseStatus;
    private MaterialCardView cardCollision;
    private TextView tvSeverity;
    private TextView tvTime;
    private TextView tvDate;
    private TextView tvCoordinates;
    private MaterialButton btnViewMap;
    private LinearLayout emptyState;

    // Firebase
    private DatabaseReference latestRef;
    private DatabaseReference connectedRef;
    private ValueEventListener latestListener;
    private ValueEventListener connectionListener;

    // Current collision data
    private Collision currentCollision;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        initViews();
        setupToolbar();
        requestNotificationPermission();
        subscribeToCollisionTopic();
        setupFirebaseListeners();
    }

    private void initViews() {
        statusDot = findViewById(R.id.statusDot);
        tvFirebaseStatus = findViewById(R.id.tvFirebaseStatus);
        cardCollision = findViewById(R.id.cardCollision);
        tvSeverity = findViewById(R.id.tvSeverity);
        tvTime = findViewById(R.id.tvTime);
        tvDate = findViewById(R.id.tvDate);
        tvCoordinates = findViewById(R.id.tvCoordinates);
        btnViewMap = findViewById(R.id.btnViewMap);
        emptyState = findViewById(R.id.emptyState);

        btnViewMap.setOnClickListener(v -> openMapForCurrentCollision());
    }

    private void setupToolbar() {
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_history) {
                startActivity(new Intent(this, HistoryActivity.class));
                return true;
            }
            return false;
        });
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.POST_NOTIFICATIONS},
                        NOTIFICATION_PERMISSION_CODE);
            }
        }
    }

    private void subscribeToCollisionTopic() {
        FirebaseMessaging.getInstance().subscribeToTopic("collision_alerts")
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful()) {
                        Log.d(TAG, "Subscribed to collision_alerts topic");
                    } else {
                        Log.e(TAG, "Failed to subscribe to topic", task.getException());
                    }
                });
    }

    private void setupFirebaseListeners() {
        FirebaseDatabase database = FirebaseDatabase.getInstance();

        // Connection status listener
        connectedRef = database.getReference(".info/connected");
        connectionListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                boolean connected = Boolean.TRUE.equals(snapshot.getValue(Boolean.class));
                updateConnectionStatus(connected);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e(TAG, "Connection listener cancelled", error.toException());
                updateConnectionStatus(false);
            }
        };
        connectedRef.addValueEventListener(connectionListener);

        // Latest collision listener
        latestRef = database.getReference("collisions/latest");
        latestListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (snapshot.exists()) {
                    currentCollision = snapshot.getValue(Collision.class);
                    if (currentCollision != null) {
                        displayCollision(currentCollision);
                    } else {
                        showEmptyState();
                    }
                } else {
                    showEmptyState();
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e(TAG, "Latest collision listener cancelled", error.toException());
                Toast.makeText(MainActivity.this, "Failed to read data", Toast.LENGTH_SHORT).show();
            }
        };
        latestRef.addValueEventListener(latestListener);
    }

    private void updateConnectionStatus(boolean connected) {
        if (connected) {
            tvFirebaseStatus.setText(R.string.firebase_status_connected);
            tvFirebaseStatus.setTextColor(ContextCompat.getColor(this, R.color.status_connected));
            GradientDrawable dot = new GradientDrawable();
            dot.setShape(GradientDrawable.OVAL);
            dot.setColor(ContextCompat.getColor(this, R.color.status_connected));
            statusDot.setBackground(dot);
        } else {
            tvFirebaseStatus.setText(R.string.firebase_status_disconnected);
            tvFirebaseStatus.setTextColor(ContextCompat.getColor(this, R.color.status_disconnected));
            GradientDrawable dot = new GradientDrawable();
            dot.setShape(GradientDrawable.OVAL);
            dot.setColor(ContextCompat.getColor(this, R.color.status_disconnected));
            statusDot.setBackground(dot);
        }
    }

    private void displayCollision(Collision collision) {
        cardCollision.setVisibility(View.VISIBLE);
        emptyState.setVisibility(View.GONE);

        // Set severity text and color
        String severity = collision.getSeverity() != null ? collision.getSeverity() : "UNKNOWN";
        tvSeverity.setText(severity);

        int severityColor;
        int severityBgColor;
        switch (severity.toUpperCase()) {
            case "MILD":
                severityColor = ContextCompat.getColor(this, R.color.severity_mild);
                severityBgColor = ContextCompat.getColor(this, R.color.severity_mild_bg);
                break;
            case "MODERATE":
                severityColor = ContextCompat.getColor(this, R.color.severity_moderate);
                severityBgColor = ContextCompat.getColor(this, R.color.severity_moderate_bg);
                break;
            case "SEVERE":
            default:
                severityColor = ContextCompat.getColor(this, R.color.severity_severe);
                severityBgColor = ContextCompat.getColor(this, R.color.severity_severe_bg);
                break;
        }

        tvSeverity.setTextColor(severityColor);
        GradientDrawable badge = new GradientDrawable();
        badge.setCornerRadius(8 * getResources().getDisplayMetrics().density);
        badge.setColor(severityBgColor);
        tvSeverity.setBackground(badge);
        tvSeverity.setPadding(
                (int) (16 * getResources().getDisplayMetrics().density),
                (int) (6 * getResources().getDisplayMetrics().density),
                (int) (16 * getResources().getDisplayMetrics().density),
                (int) (6 * getResources().getDisplayMetrics().density)
        );

        // Set time and date
        tvTime.setText(collision.getFormattedTime());
        tvDate.setText(collision.getFormattedDate());

        // Set coordinates
        tvCoordinates.setText(collision.getLocationString());

        // Configure map button
        btnViewMap.setEnabled(collision.hasValidLocation());
        btnViewMap.setAlpha(collision.hasValidLocation() ? 1.0f : 0.5f);
    }

    private void showEmptyState() {
        cardCollision.setVisibility(View.GONE);
        emptyState.setVisibility(View.VISIBLE);
        currentCollision = null;
    }

    private void openMapForCurrentCollision() {
        if (currentCollision != null && currentCollision.hasValidLocation()) {
            String uri = String.format(java.util.Locale.US,
                    "geo:%f,%f?q=%f,%f(Collision)",
                    currentCollision.getLatitude(),
                    currentCollision.getLongitude(),
                    currentCollision.getLatitude(),
                    currentCollision.getLongitude());
            Intent mapIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(uri));
            mapIntent.setPackage("com.google.android.apps.maps");
            if (mapIntent.resolveActivity(getPackageManager()) != null) {
                startActivity(mapIntent);
            } else {
                // Fallback: open in browser
                String webUri = String.format(java.util.Locale.US,
                        "https://www.google.com/maps?q=%f,%f",
                        currentCollision.getLatitude(),
                        currentCollision.getLongitude());
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(webUri)));
            }
        } else {
            Toast.makeText(this, R.string.location_unavailable, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // Remove Firebase listeners to prevent memory leaks
        if (latestRef != null && latestListener != null) {
            latestRef.removeEventListener(latestListener);
        }
        if (connectedRef != null && connectionListener != null) {
            connectedRef.removeEventListener(connectionListener);
        }
    }
}
