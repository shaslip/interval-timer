/**
 * This file is part of Privacy Friendly Interval Timer.
 * Privacy Friendly Interval Timer is free software:
 * you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation,
 * either version 3 of the License, or any later version.
 * Privacy Friendly Interval Timer is distributed in the hope
 * that it will be useful, but WITHOUT ANY WARRANTY; without even
 * the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 * You should have received a copy of the GNU General Public License
 * along with Privacy Friendly Interval Timer. If not, see <http://www.gnu.org/licenses/>.
 */

package org.secuso.privacyfriendlyintervaltimer.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.PopupMenu;
import androidx.recyclerview.widget.RecyclerView;

import org.secuso.privacyfriendlyintervaltimer.R;
import org.secuso.privacyfriendlyintervaltimer.models.SavedWorkout;

import java.util.List;
import java.util.Locale;

/**
 * RecyclerView adapter displaying saved workout presets on the home screen with one-touch START.
 */
public class SavedWorkoutsAdapter extends RecyclerView.Adapter<SavedWorkoutsAdapter.ViewHolder> {

    public interface OnPresetActionListener {
        void onStartPreset(SavedWorkout workout);
        void onEditPreset(SavedWorkout workout, int position);
        void onLoadIntoQuickstart(SavedWorkout workout);
        void onDuplicatePreset(SavedWorkout workout);
        void onDeletePreset(SavedWorkout workout, int position);
        void onSharePreset(SavedWorkout workout);
        void onMovePreset(int fromPosition, int toPosition);
    }

    private List<SavedWorkout> items;
    private final OnPresetActionListener listener;
    private boolean editMode = false;

    public SavedWorkoutsAdapter(List<SavedWorkout> items, OnPresetActionListener listener) {
        this.items = items;
        this.listener = listener;
    }

    public void setItems(List<SavedWorkout> newItems) {
        this.items = newItems;
        notifyDataSetChanged();
    }

    public List<SavedWorkout> getItems() {
        return items;
    }

    public boolean isEditMode() {
        return editMode;
    }

    public void setEditMode(boolean editMode) {
        this.editMode = editMode;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.card_saved_workout, parent, false);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        SavedWorkout workout = items.get(position);
        holder.nameText.setText(workout.getName());
        holder.totalTimeText.setText(workout.getFormattedTotalDuration());
        holder.setsValueText.setText(String.format(Locale.US, "%dx", workout.getSets()));
        holder.workValueText.setText(workout.getFormattedWorkTime());
        holder.restValueText.setText(workout.getFormattedRestTime());
        if (holder.startInRow != null && holder.startInValueText != null) {
            if (workout.getStartTime() > 0) {
                holder.startInRow.setVisibility(View.VISIBLE);
                holder.startInValueText.setText(workout.getFormattedStartTime());
            } else {
                holder.startInRow.setVisibility(View.GONE);
            }
        }

        holder.editModeActions.setVisibility(editMode ? View.VISIBLE : View.GONE);
        holder.moveUpButton.setAlpha(position > 0 ? 1.0f : 0.3f);
        holder.moveUpButton.setEnabled(position > 0);
        holder.moveDownButton.setAlpha(position < items.size() - 1 ? 1.0f : 0.3f);
        holder.moveDownButton.setEnabled(position < items.size() - 1);
    }

    @Override
    public int getItemCount() {
        return items != null ? items.size() : 0;
    }

    public class ViewHolder extends RecyclerView.ViewHolder
            implements View.OnClickListener, PopupMenu.OnMenuItemClickListener {

        final TextView nameText;
        final TextView totalTimeText;
        final TextView setsValueText;
        final TextView workValueText;
        final TextView restValueText;
        final View startInRow;
        final TextView startInValueText;
        final ImageButton moreButton;
        final ImageButton shareButton;
        final LinearLayout editModeActions;
        final ImageButton moveUpButton;
        final ImageButton moveDownButton;
        final ImageButton deleteInlineButton;
        final LinearLayout startButton;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            nameText = itemView.findViewById(R.id.preset_name);
            totalTimeText = itemView.findViewById(R.id.preset_total_time);
            setsValueText = itemView.findViewById(R.id.preset_sets_value);
            workValueText = itemView.findViewById(R.id.preset_work_value);
            restValueText = itemView.findViewById(R.id.preset_rest_value);
            startInRow = itemView.findViewById(R.id.preset_start_in_row);
            startInValueText = itemView.findViewById(R.id.preset_start_in_value);
            moreButton = itemView.findViewById(R.id.preset_btn_more);
            shareButton = itemView.findViewById(R.id.preset_btn_share);
            editModeActions = itemView.findViewById(R.id.preset_edit_mode_actions);
            moveUpButton = itemView.findViewById(R.id.preset_btn_move_up);
            moveDownButton = itemView.findViewById(R.id.preset_btn_move_down);
            deleteInlineButton = itemView.findViewById(R.id.preset_btn_delete_inline);
            startButton = itemView.findViewById(R.id.preset_btn_start);

            itemView.setOnClickListener(this);
            moreButton.setOnClickListener(this);
            shareButton.setOnClickListener(this);
            moveUpButton.setOnClickListener(this);
            moveDownButton.setOnClickListener(this);
            deleteInlineButton.setOnClickListener(this);
            startButton.setOnClickListener(this);
        }

        private void showOverflowMenu(View anchor, Context context) {
            PopupMenu popup = new PopupMenu(context, anchor);
            MenuInflater inflater = popup.getMenuInflater();
            inflater.inflate(R.menu.menu_card_saved_workout, popup.getMenu());
            popup.setOnMenuItemClickListener(this);
            popup.show();
        }

        @Override
        public void onClick(View v) {
            int pos = getAdapterPosition();
            if (pos == RecyclerView.NO_POSITION || listener == null || items == null || pos >= items.size()) {
                return;
            }
            SavedWorkout workout = items.get(pos);
            int id = v.getId();
            if (id == R.id.preset_btn_start) {
                listener.onStartPreset(workout);
            } else if (id == R.id.card_saved_workout_root) {
                if (editMode) {
                    listener.onEditPreset(workout, pos);
                } else {
                    listener.onStartPreset(workout);
                }
            } else if (id == R.id.preset_btn_more) {
                showOverflowMenu(v, v.getContext());
            } else if (id == R.id.preset_btn_share) {
                listener.onSharePreset(workout);
            } else if (id == R.id.preset_btn_move_up && pos > 0) {
                listener.onMovePreset(pos, pos - 1);
            } else if (id == R.id.preset_btn_move_down && pos < items.size() - 1) {
                listener.onMovePreset(pos, pos + 1);
            } else if (id == R.id.preset_btn_delete_inline) {
                listener.onDeletePreset(workout, pos);
            }
        }

        @Override
        public boolean onMenuItemClick(MenuItem item) {
            int pos = getAdapterPosition();
            if (pos == RecyclerView.NO_POSITION || listener == null || items == null || pos >= items.size()) {
                return false;
            }
            SavedWorkout workout = items.get(pos);
            int itemId = item.getItemId();
            if (itemId == R.id.menu_preset_edit) {
                listener.onEditPreset(workout, pos);
                return true;
            } else if (itemId == R.id.menu_preset_load_quickstart) {
                listener.onLoadIntoQuickstart(workout);
                return true;
            } else if (itemId == R.id.menu_preset_duplicate) {
                listener.onDuplicatePreset(workout);
                return true;
            } else if (itemId == R.id.menu_preset_delete) {
                listener.onDeletePreset(workout, pos);
                return true;
            }
            return false;
        }
    }
}
