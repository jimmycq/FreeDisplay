package com.n1tools.box.airplay.view;

import android.content.Context;
import android.graphics.Matrix;
import android.util.AttributeSet;
import android.view.TextureView;

/**
 * Hardware-accelerated video view backed by {@link TextureView} so scaling and active-content
 * cropping never require overflowing parent bounds or creating a separate SurfaceView window.
 */
public class PlaySurfaceView extends TextureView {

    public static final int SCALE_FIT = 0;              // 比例适应：原画居中，留黑边，无变形
    public static final int SCALE_ZOOM = 1;             // 等比充满：撑满屏幕，等比例放大居中，消黑边，无拉伸变形
    public static final int SCALE_FILL = 2;             // 强制拉伸全屏：强制填满屏幕
    public static final int SCALE_ORIGINAL = 3;         // 1:1 原生点对点：原始像素点对点显示

    private int mScaleMode = SCALE_FIT;
    private float mWidth = 1920f;
    private float mHeight = 1080f;
    // Active content sub-rectangle inside the video stream (normalized 0..1),
    // e.g. excluding baked-in black pillarboxes for portrait phone mirroring in 16:9 Miracast.
    private float mContentLeft = 0f;
    private float mContentTop = 0f;
    private float mContentRight = 1f;
    private float mContentBottom = 1f;

    private final Matrix mVideoMatrix = new Matrix();
    private boolean mHasVideoMatrix = false;

    public PlaySurfaceView(Context context) {
        super(context);
        init();
    }

    public PlaySurfaceView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public PlaySurfaceView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setOpaque(false);
    }

    public void setScaleMode(int mode) {
        if (this.mScaleMode != mode) {
            this.mScaleMode = mode;
            applyTransformOnUiThread();
        }
    }

    public int getScaleMode() {
        return mScaleMode;
    }

    public float getVideoWidth() {
        return mWidth;
    }

    public float getVideoHeight() {
        return mHeight;
    }

    public void setMeasure(final int width, final int height) {
        if (width > 0 && height > 0) {
            if ((int) mWidth == width && (int) mHeight == height) {
                return;
            }
            mWidth = width;
            mHeight = height;
            applyTransformOnUiThread();
        }
    }

    public void setContentBounds(float leftFrac, float topFrac, float rightFrac, float bottomFrac) {
        float l = Math.max(0f, Math.min(0.95f, leftFrac));
        float t = Math.max(0f, Math.min(0.95f, topFrac));
        float r = Math.max(l + 0.05f, Math.min(1f, rightFrac));
        float b = Math.max(t + 0.05f, Math.min(1f, bottomFrac));
        if (Math.abs(mContentLeft - l) < 0.001f &&
            Math.abs(mContentTop - t) < 0.001f &&
            Math.abs(mContentRight - r) < 0.001f &&
            Math.abs(mContentBottom - b) < 0.001f) {
            return;
        }
        mContentLeft = l;
        mContentTop = t;
        mContentRight = r;
        mContentBottom = b;
        applyTransformOnUiThread();
    }

    public void resetContentBounds() {
        setContentBounds(0f, 0f, 1f, 1f);
    }

    public void updateVideoTransform() {
        int viewW = getWidth();
        int viewH = getHeight();
        if (viewW <= 0 || viewH <= 0) {
            return;
        }

        float videoW = mWidth > 0 ? mWidth : 1920f;
        float videoH = mHeight > 0 ? mHeight : 1080f;
        float fracW = Math.max(0.05f, mContentRight - mContentLeft);
        float fracH = Math.max(0.05f, mContentBottom - mContentTop);
        float contentW = videoW * fracW;
        float contentH = videoH * fracH;

        float dispW;
        float dispH;

        if (mScaleMode == SCALE_FILL) {
            dispW = viewW;
            dispH = viewH;
        } else if (mScaleMode == SCALE_ZOOM) {
            float scale = Math.max((float) viewW / contentW, (float) viewH / contentH);
            dispW = contentW * scale;
            dispH = contentH * scale;
        } else if (mScaleMode == SCALE_ORIGINAL) {
            if (contentW <= viewW && contentH <= viewH) {
                dispW = contentW;
                dispH = contentH;
            } else {
                float scale = Math.min((float) viewW / contentW, (float) viewH / contentH);
                dispW = contentW * scale;
                dispH = contentH * scale;
            }
        } else {
            // SCALE_FIT
            float scale = Math.min((float) viewW / contentW, (float) viewH / contentH);
            dispW = contentW * scale;
            dispH = contentH * scale;
        }

        float srcCenterX = ((mContentLeft + mContentRight) * 0.5f) * viewW;
        float srcCenterY = ((mContentTop + mContentBottom) * 0.5f) * viewH;
        float sx = dispW / (fracW * viewW);
        float sy = dispH / (fracH * viewH);

        Matrix matrix = new Matrix();
        matrix.setScale(sx, sy, srcCenterX, srcCenterY);
        matrix.postTranslate(viewW * 0.5f - srcCenterX, viewH * 0.5f - srcCenterY);
        mVideoMatrix.set(matrix);
        mHasVideoMatrix = true;
        setTransform(matrix);
        invalidate();
    }

    /**
     * Maps a touch point in this view's visible coordinate space back into the un-transformed
     * [0..width, 0..height] video frame space so reverse touch matches cropped/scaled video.
     */
    public float[] mapTouchToVideoViewSpace(float x, float y) {
        if (mHasVideoMatrix) {
            Matrix inverse = new Matrix();
            if (mVideoMatrix.invert(inverse)) {
                float[] pts = new float[] { x, y };
                inverse.mapPoints(pts);
                return pts;
            }
        }
        return new float[] { x, y };
    }

    private void applyTransformOnUiThread() {
        post(new Runnable() {
            @Override
            public void run() {
                updateVideoTransform();
            }
        });
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        updateVideoTransform();
    }
}
