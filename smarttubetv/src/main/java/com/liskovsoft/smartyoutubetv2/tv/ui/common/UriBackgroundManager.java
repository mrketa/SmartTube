package com.liskovsoft.smartyoutubetv2.tv.ui.common;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.net.Uri;
import android.os.Handler;
import android.util.DisplayMetrics;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.leanback.app.BackgroundManager;
import com.bumptech.glide.Glide;
import com.bumptech.glide.request.RequestOptions;
import com.bumptech.glide.request.target.SimpleTarget;
import com.bumptech.glide.request.transition.Transition;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

public class UriBackgroundManager {
    private static final String TAG = UriBackgroundManager.class.getSimpleName();
    private static final int BACKGROUND_UPDATE_DELAY_MS = 300;
    private static final int AMBIENT_UPDATE_DELAY_MS = 140;
    private static final int AMBIENT_ANIM_MS = 380;
    private static final int DEFAULT_AMBIENT_COLOR = 0xFF142238;
    private Uri mBackgroundURI;
    private Drawable mDefaultBackground;
    private DisplayMetrics mMetrics;
    private Runnable mBackgroundTask;
    private Runnable mAmbientTask;
    private String mPendingAmbientUrl;
    private String mLastAmbientUrl;
    private int mAmbientColor = DEFAULT_AMBIENT_COLOR;
    private LayerDrawable mAmbientLayer;
    private GradientDrawable mPrimaryGlow;
    private GradientDrawable mSecondaryGlow;
    private ValueAnimator mAmbientAnimator;
    private BackgroundManager mBackgroundManager;
    private final Activity mActivity;
    private final Handler mHandler;
    private int mBackgroundColor = -1;

    public UriBackgroundManager(Activity activity) {
        mActivity = activity;
        mHandler = new Handler();
        prepareBackgroundManager();
        setDefaultBackground();
    }

    private void prepareBackgroundManager() {
        mBackgroundManager = BackgroundManager.getInstance(mActivity);
        mBackgroundManager.attach(mActivity.getWindow());
        mDefaultBackground = ContextCompat.getDrawable(mActivity, Helpers.getThemeAttr(mActivity, R.attr.shelfBackground));
        mBackgroundTask = new UpdateBackgroundTask();
        mAmbientTask = this::loadAmbientGlow;
        mMetrics = new DisplayMetrics();
        mActivity.getWindowManager().getDefaultDisplay().getMetrics(mMetrics);
        initAmbientLayer();
    }

    private void initAmbientLayer() {
        int radiusMain = Math.round(Math.max(mMetrics.widthPixels, mMetrics.heightPixels) * 0.78f);
        int radiusSub = Math.round(Math.max(mMetrics.widthPixels, mMetrics.heightPixels) * 0.50f);

        mPrimaryGlow = new GradientDrawable();
        mPrimaryGlow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        mPrimaryGlow.setGradientCenter(0.28f, 0.14f);
        mPrimaryGlow.setGradientRadius(radiusMain);

        mSecondaryGlow = new GradientDrawable();
        mSecondaryGlow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        mSecondaryGlow.setGradientCenter(0.86f, 0.10f);
        mSecondaryGlow.setGradientRadius(radiusSub);

        mAmbientLayer = new LayerDrawable(new Drawable[] {
                new ColorDrawable(Color.BLACK),
                mPrimaryGlow,
                mSecondaryGlow
        });
        applyAmbientColor(mAmbientColor);
    }

    private void applyAmbientColor(int color) {
        if (mPrimaryGlow == null || mSecondaryGlow == null) {
            return;
        }
        mAmbientColor = color;
        int mainStart = ColorUtils.setAlphaComponent(color, 185);
        int mainMid = ColorUtils.setAlphaComponent(color, 72);
        mPrimaryGlow.setColors(new int[] { mainStart, mainMid, Color.TRANSPARENT });

        int subColor = shiftHue(color, 26f);
        int subStart = ColorUtils.setAlphaComponent(subColor, 95);
        mSecondaryGlow.setColors(new int[] { subStart, Color.TRANSPARENT });
        mAmbientLayer.invalidateSelf();
    }

    private static int shiftHue(int color, float delta) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        hsv[0] = (hsv[0] + delta) % 360f;
        return Color.HSVToColor(hsv);
    }

    private static int extractAmbientColor(Bitmap bmp) {
        int bestColor = DEFAULT_AMBIENT_COLOR;
        float bestScore = -1f;
        float[] hsv = new float[3];
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int px = bmp.getPixel(x, y);
                if (Color.alpha(px) < 200) {
                    continue;
                }
                Color.colorToHSV(px, hsv);
                float sat = hsv[1];
                float val = hsv[2];
                if (val < 0.18f || val > 0.96f) {
                    continue;
                }
                float score = sat * 2.2f + (1f - Math.abs(val - 0.55f));
                if (score > bestScore) {
                    bestScore = score;
                    bestColor = px;
                }
            }
        }
        Color.colorToHSV(bestColor, hsv);
        if (hsv[1] < 0.22f) {
            return DEFAULT_AMBIENT_COLOR;
        }
        hsv[1] = Math.min(0.85f, Math.max(0.55f, hsv[1]));
        hsv[2] = 0.36f;
        return Color.HSVToColor(hsv);
    }

    private void animateAmbientTo(int targetColor) {
        if (mBackgroundManager == null || mAmbientLayer == null) {
            return;
        }
        if (mAmbientAnimator != null) {
            mAmbientAnimator.cancel();
        }
        mBackgroundManager.setDrawable(mAmbientLayer);
        int startColor = mAmbientColor;
        mAmbientAnimator = ValueAnimator.ofObject(new ArgbEvaluator(), startColor, targetColor);
        mAmbientAnimator.setDuration(AMBIENT_ANIM_MS);
        mAmbientAnimator.addUpdateListener(anim -> {
            if (mAmbientLayer != null) {
                applyAmbientColor((int) anim.getAnimatedValue());
            }
        });
        mAmbientAnimator.start();
    }

    private void loadAmbientGlow() {
        final String url = mPendingAmbientUrl;
        if (url == null || mActivity == null || mActivity.isDestroyed() || mActivity.isFinishing()) {
            return;
        }
        Glide.with(mActivity)
                .asBitmap()
                .load(url)
                .apply(ViewUtil.glideOptions().override(24, 24).centerCrop())
                .into(new SimpleTarget<Bitmap>(24, 24) {
                    @Override
                    public void onResourceReady(@NonNull Bitmap resource, Transition<? super Bitmap> transition) {
                        if (mActivity == null || mActivity.isDestroyed() || mActivity.isFinishing()) {
                            return;
                        }
                        if (!url.equals(mPendingAmbientUrl)) {
                            return;
                        }
                        animateAmbientTo(extractAmbientColor(resource));
                    }
                });
    }

    private void startBackgroundTimer(Uri backgroundURI) {
        mBackgroundURI = backgroundURI;
        mHandler.removeCallbacks(mBackgroundTask);
        mHandler.postDelayed(mBackgroundTask, BACKGROUND_UPDATE_DELAY_MS);
    }

    public void startBackgroundTimer(String bgImageUrl) {
        if (bgImageUrl != null) {
            startBackgroundTimer(Uri.parse(bgImageUrl));
        }
    }

    public void setBackgroundFrom(Video item) {
        if (item == null || item.cardImageUrl == null || mBackgroundManager == null) {
            return;
        }
        if (item.cardImageUrl.equals(mLastAmbientUrl)) {
            return;
        }
        mLastAmbientUrl = item.cardImageUrl;
        mPendingAmbientUrl = item.cardImageUrl;
        mHandler.removeCallbacks(mAmbientTask);
        mHandler.postDelayed(mAmbientTask, AMBIENT_UPDATE_DELAY_MS);
    }

    public void onStart() {
        if (mBackgroundURI != null) {
            showBackground(mBackgroundURI.toString());
        } else if (mBackgroundColor != -1) {
            setBackgroundColor(mBackgroundColor);
        } else if (mAmbientLayer != null) {
            mBackgroundManager.setDrawable(mAmbientLayer);
        } else {
            setDefaultBackground();
        }
    }

    public void onStop() {
        mHandler.removeCallbacks(mAmbientTask);
        if (mAmbientAnimator != null) {
            mAmbientAnimator.cancel();
        }
        mBackgroundManager.release();
    }

    public void onDestroy() {
        mHandler.removeCallbacks(mBackgroundTask);
        mHandler.removeCallbacks(mAmbientTask);
        if (mAmbientAnimator != null) {
            mAmbientAnimator.cancel();
            mAmbientAnimator = null;
        }
        mBackgroundManager = null;
    }

    public void removeBackground() {
        mBackgroundManager.setDrawable(null);
    }

    public void setDefaultBackground() {
        mBackgroundManager.setDrawable(mDefaultBackground);
    }

    public void setBackgroundColor(int color) {
        mBackgroundColor = color;
        mBackgroundManager.setColor(color);
    }

    private class UpdateBackgroundTask implements Runnable {
        @Override
        public void run() {
            if (mBackgroundURI != null) {
                showBackground(mBackgroundURI.toString());
            }
        }
    }

    public BackgroundManager getBackgroundManager() {
        return mBackgroundManager;
    }

    public void showBackground(String uri) {
        View videoView = mActivity.findViewById(R.id.video_surface);

        if (videoView != null) {
            videoView.setVisibility(uri == null ? View.VISIBLE : View.INVISIBLE);
        }

        if (uri == null) {
            removeBackground();
            return;
        }

        int width = mMetrics.widthPixels;
        int height = mMetrics.heightPixels;

        RequestOptions options = ViewUtil.glideOptions()
                .centerCrop()
                .error(mDefaultBackground);

        Glide.with(mActivity)
                .asBitmap()
                .load(uri)
                .apply(options)
                .into(new SimpleTarget<Bitmap>(width, height) {
                    @Override
                    public void onResourceReady(
                            @NonNull Bitmap resource,
                            Transition<? super Bitmap> transition) {
                        mBackgroundManager.setBitmap(resource);
                    }
                });
    }

    public void showBackgroundColor(int colorResId) {
        try {
            showBackgroundColorInternal(colorResId);
        } catch (NullPointerException e) {
            // Likely caused by OOM in View.setVisibility
            Log.w(TAG, "showBackgroundColor: NPE swallowed", e);
        }
    }

    private void showBackgroundColorInternal(int colorResId) {
        View videoView = mActivity.findViewById(R.id.video_surface);

        if (videoView != null) {
            videoView.setVisibility(colorResId == -1 ? View.VISIBLE : View.INVISIBLE);
        }

        if (colorResId == -1) {
            removeBackground();
            return;
        }

        if (mBackgroundManager != null) {
            mBackgroundManager.setColor(ContextCompat.getColor(mActivity, colorResId));
        }
    }
}
