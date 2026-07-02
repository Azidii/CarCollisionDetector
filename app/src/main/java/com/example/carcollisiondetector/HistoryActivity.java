package com.example.carcollisiondetector;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class HistoryActivity extends AppCompatActivity implements CollisionAdapter.OnCollisionClickListener {

    private static final String TAG = "HistoryActivity";

    private RecyclerView recyclerView;
    private LinearLayout emptyState;
    private CollisionAdapter adapter;
    private List<Collision> collisionList;

    private DatabaseReference historyRef;
    private ValueEventListener historyListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history);

        initViews();
        setupToolbar();
        setupRecyclerView();
        loadHistory();
    }

    private void initViews() {
        recyclerView = findViewById(R.id.recyclerView);
        emptyState = findViewById(R.id.emptyState);
    }

    private void setupToolbar() {
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> onBackPressed());
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_clear_all) {
                confirmClearAll();
                return true;
            }
            return false;
        });
    }

    private void confirmClearAll() {
        if (collisionList.isEmpty()) {
            Toast.makeText(this, "No history to clear", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Clear All History")
                .setMessage("Are you sure you want to delete all " + collisionList.size() + " collision records? This cannot be undone.")
                .setPositiveButton("Delete All", (dialog, which) -> {
                    if (historyRef != null) {
                        historyRef.removeValue()
                                .addOnSuccessListener(aVoid -> Toast.makeText(this, "History cleared", Toast.LENGTH_SHORT).show())
                                .addOnFailureListener(e -> Toast.makeText(this, "Failed to clear history", Toast.LENGTH_SHORT).show());
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void setupRecyclerView() {
        collisionList = new ArrayList<>();
        adapter = new CollisionAdapter(collisionList, this);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        recyclerView.setAdapter(adapter);
    }

    private void loadHistory() {
        historyRef = FirebaseDatabase.getInstance().getReference("collisions/history");
        historyListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                collisionList.clear();
                if (snapshot.exists()) {
                    for (DataSnapshot child : snapshot.getChildren()) {
                        Collision collision = child.getValue(Collision.class);
                        if (collision != null) {
                            collision.setKey(child.getKey());
                            collisionList.add(collision);
                        }
                    }
                    // Sort by timestamp descending (most recent first)
                    Collections.sort(collisionList,
                            (a, b) -> Long.compare(b.getTimestampMillis(), a.getTimestampMillis()));
                }

                adapter.notifyDataSetChanged();
                updateEmptyState();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e(TAG, "Failed to load history", error.toException());
                Toast.makeText(HistoryActivity.this, "Failed to load history", Toast.LENGTH_SHORT).show();
            }
        };
        historyRef.addValueEventListener(historyListener);
    }

    private void updateEmptyState() {
        if (collisionList.isEmpty()) {
            recyclerView.setVisibility(View.GONE);
            emptyState.setVisibility(View.VISIBLE);
        } else {
            recyclerView.setVisibility(View.VISIBLE);
            emptyState.setVisibility(View.GONE);
        }
    }

    @Override
    public void onCollisionClick(Collision collision) {
        if (collision.hasValidLocation()) {
            String uri = String.format(Locale.US,
                    "geo:%f,%f?q=%f,%f(Collision)",
                    collision.getLatitude(),
                    collision.getLongitude(),
                    collision.getLatitude(),
                    collision.getLongitude());
            Intent mapIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(uri));
            mapIntent.setPackage("com.google.android.apps.maps");
            if (mapIntent.resolveActivity(getPackageManager()) != null) {
                startActivity(mapIntent);
            } else {
                // Fallback: open in browser
                String webUri = String.format(Locale.US,
                        "https://www.google.com/maps?q=%f,%f",
                        collision.getLatitude(),
                        collision.getLongitude());
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(webUri)));
            }
        } else {
            Toast.makeText(this, R.string.location_unavailable, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onDeleteClick(Collision collision) {
        String severity = collision.getSeverity() != null ? collision.getSeverity() : "Unknown";
        new AlertDialog.Builder(this)
                .setTitle("Delete Collision")
                .setMessage("Delete this " + severity + " collision record?")
                .setPositiveButton("Delete", (dialog, which) -> {
                    if (collision.getKey() != null && historyRef != null) {
                        historyRef.child(collision.getKey()).removeValue()
                                .addOnSuccessListener(aVoid -> Toast.makeText(this, "Deleted", Toast.LENGTH_SHORT).show())
                                .addOnFailureListener(e -> Toast.makeText(this, "Failed to delete", Toast.LENGTH_SHORT).show());
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (historyRef != null && historyListener != null) {
            historyRef.removeEventListener(historyListener);
        }
    }
}
