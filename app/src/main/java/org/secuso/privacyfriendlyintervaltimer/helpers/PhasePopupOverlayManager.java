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

package org.secuso.privacyfriendlyintervaltimer.helpers;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.PixelFormat;
import android.os.Build;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.TextView;

import org.secuso.privacyfriendlyintervaltimer.R;

/**
 * Manages the full-color floating top phase-change popup banner (Option 2B) via WindowManager
 * when SYSTEM_ALERT_WINDOW permission is granted.
 */
public class PhasePopupOverlayManager {

    public interface Callback {
        void onTogglePauseClicked();
        void onDismissClicked();
        void onBannerClicked();
    }

    private final Context context;
    private final WindowManager windowManager;
    private final Callback callback;

    private View rootView = null;
    private View bannerCard = null;
    private TextView bannerTextView = null;
    private ImageView pauseButton = null;
    private boolean attached = false;

    public PhasePopupOverlayManager(Context context, Callback callback) {
        this.context = context.getApplicationContext();
        this.windowManager = (WindowManager) this.context.getSystemService(Context.WINDOW_SERVICE);
        this.callback = callback;
    }

    public static boolean canDrawOverlays(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return Settings.canDrawOverlays(context);
        }
        return true;
    }

    @SuppressLint("ClickableViewAccessibility")
    public void showOrUpdate(String text, int backgroundDrawableRes, boolean isPaused) {
        if (windowManager == null || !canDrawOverlays(context)) {
            return;
        }

        if (!attached || rootView == null) {
            LayoutInflater inflater = LayoutInflater.from(context);
            rootView = inflater.inflate(R.layout.view_floating_phase_banner, null);
            bannerCard = rootView.findViewById(R.id.overlay_banner_card);
            bannerTextView = rootView.findViewById(R.id.overlay_banner_text);
            pauseButton = rootView.findViewById(R.id.overlay_btn_pause);
            View closeButton = rootView.findViewById(R.id.overlay_btn_close);

            pauseButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (callback != null) {
                        callback.onTogglePauseClicked();
                    }
                }
            });

            closeButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dismiss();
                    if (callback != null) {
                        callback.onDismissClicked();
                    }
                }
            });

            attachSwipeAndTapListener(bannerCard);

            int overlayType = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    : WindowManager.LayoutParams.TYPE_PHONE;

            DisplayMetrics dm = context.getResources().getDisplayMetrics();
            int topMarginPx = (int) (8 * dm.density);

            WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    overlayType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
            );
            params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            params.y = topMarginPx;

            try {
                windowManager.addView(rootView, params);
                attached = true;
            } catch (Exception ignored) {
                attached = false;
                rootView = null;
                return;
            }
        }

        if (bannerCard != null) {
            bannerCard.setTranslationX(0f);
            bannerCard.setTranslationY(0f);
            bannerCard.setAlpha(1f);
            bannerCard.setBackgroundResource(backgroundDrawableRes);
        }
        if (bannerTextView != null) {
            bannerTextView.setText(text);
        }
        if (pauseButton != null) {
            pauseButton.setImageResource(
                    isPaused ? R.drawable.ic_play_dark_24dp : R.drawable.ic_pause_dark_24dp
            );
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private void attachSwipeAndTapListener(final View card) {
        if (card == null) {
            return;
        }
        final float density = context.getResources().getDisplayMetrics().density;
        final float swipeThresholdPx = 56f * density;
        final float clickSlopPx = 10f * density;

        card.setOnTouchListener(new View.OnTouchListener() {
            float downRawX;
            float downRawY;
            boolean dragging;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downRawX = event.getRawX();
                        downRawY = event.getRawY();
                        dragging = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = event.getRawX() - downRawX;
                        float dy = Math.min(0f, event.getRawY() - downRawY);
                        if (Math.abs(dx) > clickSlopPx || Math.abs(dy) > clickSlopPx) {
                            dragging = true;
                        }
                        if (dragging) {
                            v.setTranslationX(dx);
                            v.setTranslationY(dy);
                            float progress = Math.min(1f, (Math.abs(dx) + Math.abs(dy)) / (swipeThresholdPx * 2.5f));
                            v.setAlpha(1f - 0.6f * progress);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        float totalDx = event.getRawX() - downRawX;
                        float totalDy = event.getRawY() - downRawY;
                        if (Math.abs(totalDx) >= swipeThresholdPx || totalDy <= -swipeThresholdPx) {
                            dismiss();
                            if (callback != null) {
                                callback.onDismissClicked();
                            }
                        } else {
                            v.animate().translationX(0f).translationY(0f).alpha(1f).setDuration(150).start();
                            if (!dragging && callback != null) {
                                dismiss();
                                callback.onBannerClicked();
                            }
                        }
                        return true;
                }
                return false;
            }
        });
    }

    public boolean isShowing() {
        return attached && rootView != null;
    }

    public void dismiss() {
        if (attached && rootView != null && windowManager != null) {
            try {
                windowManager.removeView(rootView);
            } catch (Exception ignored) {
            }
        }
        attached = false;
        rootView = null;
        bannerCard = null;
        bannerTextView = null;
        pauseButton = null;
    }
}
