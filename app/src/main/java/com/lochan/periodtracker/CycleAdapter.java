package com.lochan.periodtracker; // Ensure this matches your package name

import android.content.Context;
import android.content.DialogInterface;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

// Assuming MainActivity.CycleEntry is accessible.
// If CycleEntry is its own public class:
// import com.yourpackage.model.CycleEntry; // Adjust if CycleEntry is in a different package

public class CycleAdapter extends RecyclerView.Adapter<CycleAdapter.CycleViewHolder> {

    private Context context;
    private List<MainActivity.CycleEntry> cycleEntries; // Or List<CycleEntry> if it's a separate class
    private OnItemInteractionListener listener;

    // Define an interface for click/delete events
    public interface OnItemInteractionListener {
        void onDeleteClicked(int position);
        // void onItemClicked(int position); // Uncomment if you need normal item clicks too
    }

    public CycleAdapter(Context context, List<MainActivity.CycleEntry> cycleEntries, OnItemInteractionListener listener) {
        this.context = context;
        this.cycleEntries = cycleEntries;
        this.listener = listener;
    }

    @NonNull
    @Override
    public CycleViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        // Replace 'R.layout.custom_list_view' with your actual item layout file name
        View view = LayoutInflater.from(context).inflate(R.layout.custom_list_view, parent, false);
        return new CycleViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull CycleViewHolder holder, int position) {
        MainActivity.CycleEntry currentEntry = cycleEntries.get(position);

        if (currentEntry != null) {
            holder.startDateText.setText("Start: " + currentEntry.getStartDateString());
            holder.endDateText.setText("End: " + currentEntry.getEndDateString());
            holder.durationText.setText("Duration: " + currentEntry.getCycleDurationString());
        } else {
            // Handle cases where currentEntry might be null, if that's possible in your logic
            holder.startDateText.setText("N/A");
            holder.endDateText.setText("N/A");
            holder.durationText.setText("N/A");
            Log.e("CycleAdapter", "currentEntry is null at position: " + position);
        }


        holder.deleteButton.setOnClickListener(v -> {
            if (listener != null) {
                // Show a confirmation dialog before deleting
                new AlertDialog.Builder(context)
                        .setTitle("Delete Entry")
                        .setMessage("Are you sure you want to delete this cycle entry?")
                        .setPositiveButton(android.R.string.yes, (dialog, which) -> {
                            // Use holder.getAdapterPosition() for the most accurate position
                            int currentPosition = holder.getAdapterPosition();
                            if (currentPosition != RecyclerView.NO_POSITION) {
                                listener.onDeleteClicked(currentPosition);
                            }
                        })
                        .setNegativeButton(android.R.string.no, null)
                        .setIcon(android.R.drawable.ic_dialog_alert) // Standard alert icon
                        .show();
            } else {
                Log.e("CycleAdapter", "OnItemInteractionListener is null. Cannot process delete.");
            }
        });

        // Example for handling normal item clicks (uncomment if needed)
        /*
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                int currentPosition = holder.getAdapterPosition();
                if (currentPosition != RecyclerView.NO_POSITION) {
                    listener.onItemClicked(currentPosition);
                }
            }
        });
        */
    }

    @Override
    public int getItemCount() {
        return cycleEntries != null ? cycleEntries.size() : 0;
    }

    // Method to update the list if you replace the whole list (less efficient for RecyclerView)
    // For RecyclerView, it's often better to modify the list and use specific notify methods
    // like notifyItemInserted, notifyItemRemoved, notifyItemChanged.
    public void updateData(List<MainActivity.CycleEntry> newEntries) {
        if (newEntries != null) {
            this.cycleEntries.clear();
            this.cycleEntries.addAll(newEntries);
            notifyDataSetChanged(); // Notifies the entire dataset has changed
        }
    }

    static class CycleViewHolder extends RecyclerView.ViewHolder {
        TextView startDateText;
        TextView endDateText;
        TextView durationText;
        ImageButton deleteButton; // Or Button, if you used a regular Button

        public CycleViewHolder(@NonNull View itemView) {
            super(itemView);
            // Replace with your actual IDs from your item layout file
            startDateText = itemView.findViewById(R.id.textViewStartDate);
            endDateText = itemView.findViewById(R.id.textViewEndDate);
            durationText = itemView.findViewById(R.id.textViewCycleDuration);
            deleteButton = itemView.findViewById(R.id.buttonDeleteItem);
        }
    }
}
