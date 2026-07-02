package com.example.carcollisiondetector;

import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class CollisionAdapter extends RecyclerView.Adapter<CollisionAdapter.CollisionViewHolder> {

    public interface OnCollisionClickListener {
        void onCollisionClick(Collision collision);
        void onDeleteClick(Collision collision);
    }

    private final List<Collision> collisions;
    private final OnCollisionClickListener listener;

    public CollisionAdapter(List<Collision> collisions, OnCollisionClickListener listener) {
        this.collisions = collisions;
        this.listener = listener;
    }

    @NonNull
    @Override
    public CollisionViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_collision, parent, false);
        return new CollisionViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull CollisionViewHolder holder, int position) {
        Collision collision = collisions.get(position);
        holder.bind(collision, listener);
    }

    @Override
    public int getItemCount() {
        return collisions.size();
    }

    static class CollisionViewHolder extends RecyclerView.ViewHolder {

        private final View severityBar;
        private final TextView tvItemSeverity;
        private final TextView tvItemDateTime;
        private final TextView tvItemCoordinates;
        private final ImageButton btnDelete;

        CollisionViewHolder(@NonNull View itemView) {
            super(itemView);
            severityBar = itemView.findViewById(R.id.severityBar);
            tvItemSeverity = itemView.findViewById(R.id.tvItemSeverity);
            tvItemDateTime = itemView.findViewById(R.id.tvItemDateTime);
            tvItemCoordinates = itemView.findViewById(R.id.tvItemCoordinates);
            btnDelete = itemView.findViewById(R.id.btnDelete);
        }

        void bind(Collision collision, OnCollisionClickListener listener) {
            String severity = collision.getSeverity() != null ? collision.getSeverity() : "UNKNOWN";
            tvItemSeverity.setText(severity);
            tvItemDateTime.setText(collision.getFormattedDateTime());
            tvItemCoordinates.setText(collision.getLocationString());

            // Apply severity colors
            int severityColor;
            int severityBgColor;
            switch (severity.toUpperCase()) {
                case "MILD":
                    severityColor = ContextCompat.getColor(itemView.getContext(), R.color.severity_mild);
                    severityBgColor = ContextCompat.getColor(itemView.getContext(), R.color.severity_mild_bg);
                    break;
                case "MODERATE":
                    severityColor = ContextCompat.getColor(itemView.getContext(), R.color.severity_moderate);
                    severityBgColor = ContextCompat.getColor(itemView.getContext(), R.color.severity_moderate_bg);
                    break;
                case "SEVERE":
                default:
                    severityColor = ContextCompat.getColor(itemView.getContext(), R.color.severity_severe);
                    severityBgColor = ContextCompat.getColor(itemView.getContext(), R.color.severity_severe_bg);
                    break;
            }

            // Severity bar color
            GradientDrawable barDrawable = new GradientDrawable();
            barDrawable.setCornerRadius(2 * itemView.getResources().getDisplayMetrics().density);
            barDrawable.setColor(severityColor);
            severityBar.setBackground(barDrawable);

            // Severity badge
            tvItemSeverity.setTextColor(severityColor);
            GradientDrawable badge = new GradientDrawable();
            float density = itemView.getResources().getDisplayMetrics().density;
            badge.setCornerRadius(6 * density);
            badge.setColor(severityBgColor);
            tvItemSeverity.setBackground(badge);
            tvItemSeverity.setPadding(
                    (int) (10 * density),
                    (int) (3 * density),
                    (int) (10 * density),
                    (int) (3 * density)
            );

            // Click listener
            itemView.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onCollisionClick(collision);
                }
            });

            btnDelete.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onDeleteClick(collision);
                }
            });
        }
    }
}
