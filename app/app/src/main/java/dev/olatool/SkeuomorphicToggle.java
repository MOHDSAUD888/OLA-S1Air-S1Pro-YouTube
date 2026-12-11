package dev.olatool;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.PathInterpolator;

/**
 * Native Android View faithfully implementing the ThreeUI
 * {@code SkeuomorphicToggleCollection} ("skeuomorphic-toggle") control.
 *
 * <p>Reproduces the inset micro-ribbed track with ambient glow halo, outer
 * slate bezel collar, recessed top/bottom shadows, raised gradient sliding
 * thumb with top specular highlight, centered thumb label, and the exact
 * {@code 350ms cubic-bezier(0.22, 1, 0.36, 1)} slide transition.
 */
public final class SkeuomorphicToggle extends View {

    public interface OnCheckedChangeListener {
        void onCheckedChanged(SkeuomorphicToggle toggle, boolean checked);
    }

    // Dark-mode palette from NeuformBatchEffects.skeuomorphicToggle.patch + HTML source.
    private static final int TRACK_ON_TOP = 0xFF1E3A8A;
    private static final int TRACK_ON_BOT = 0xFF172554;
    private static final int TRACK_OFF_TOP = 0xFF1E293B;
    private static final int TRACK_OFF_BOT = 0xFF0F172A;

    private static final int BORDER_ON = 0xFF3B82F6;
    private static final int BORDER_OFF = 0xFF334155;

    private static final int BEZEL_RING = 0xF50F172A; // rgba(15,23,42,0.96)
    private static final int GLOW_ON = 0xFF3B82F6;
    private static final int GLOW_OFF = 0xFF1E40AF;

    private static final int TRACK_BOTTOM_HILITE_ON = 0xFF93C5FD;
    private static final int TRACK_BOTTOM_HILITE_OFF = 0xFF94A3B8;

    private static final int THUMB_TOP_ON = 0xFFFFFFFF;
    private static final int THUMB_BOT_ON = 0xFFE2E8F0;
    private static final int THUMB_TOP_OFF = 0xFFE2E8F0;
    private static final int THUMB_BOT_OFF = 0xFF94A3B8;
    private static final int THUMB_BORDER = 0xFF64748B;
    private static final int THUMB_TEXT_ON = 0xFF0F172A;
    private static final int THUMB_TEXT_OFF = 0xFF334155;

    private static final long SLIDE_MS = 350L;
    private static final PathInterpolator SLIDE_EASE =
            new PathInterpolator(0.22f, 1f, 0.36f, 1f);

    private final float density;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF trackRect = new RectF();
    private final RectF bezelRect = new RectF();
    private final RectF glowRect = new RectF();
    private final RectF thumbRect = new RectF();
    private final Path trackClip = new Path();
    private final Path thumbClip = new Path();

    private Shader topShadowShader;
    private Shader thumbSpecShader;
    private Shader trackShader;
    private Shader thumbShader;
    private float cachedProgress = -1f;
    private int cachedW;
    private int cachedH;

    private boolean checked;
    private float progress; // 0f = off, 1f = on
    private String onLabel = "Live Sync";
    private String offLabel = "Paused";
    private ValueAnimator animator;
    private OnCheckedChangeListener listener;

    public SkeuomorphicToggle(Context c) {
        super(c);
        this.density = c.getResources().getDisplayMetrics().density;

        setClickable(true);
        setFocusable(true);
        setHapticFeedbackEnabled(true);

        strokePaint.setStyle(Paint.Style.STROKE);

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textPaint.setTextSize(12.5f * density);
    }

    public SkeuomorphicToggle labels(String onText, String offText) {
        this.onLabel = onText == null ? "ON" : onText;
        this.offLabel = offText == null ? "OFF" : offText;
        requestLayout();
        invalidate();
        return this;
    }

    public SkeuomorphicToggle labels(String singleLabel) {
        return labels(singleLabel, singleLabel);
    }

    public void setOnCheckedChangeListener(OnCheckedChangeListener l) {
        this.listener = l;
    }

    public boolean isChecked() {
        return checked;
    }

    public void setChecked(boolean value) {
        setChecked(value, true);
    }

    public void setChecked(boolean value, boolean animate) {
        if (this.checked == value && !animate && Float.compare(progress, value ? 1f : 0f) == 0) {
            return;
        }
        this.checked = value;
        float target = value ? 1f : 0f;
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        if (!animate || !isAttachedToWindow()) {
            progress = target;
            invalidate();
            return;
        }
        animator = ValueAnimator.ofFloat(progress, target);
        animator.setDuration(SLIDE_MS);
        animator.setInterpolator(SLIDE_EASE);
        animator.addUpdateListener(a -> {
            progress = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override
    public boolean performClick() {
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY,
                HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
        boolean next = !checked;
        setChecked(next, true);
        if (listener != null) {
            listener.onCheckedChanged(this, next);
        }
        super.performClick();
        return true;
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (isEnabled()) {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    animate().scaleX(0.97f).scaleY(0.97f).setDuration(80).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    animate().scaleX(1f).scaleY(1f).setDuration(140).start();
                    break;
                default:
                    break;
            }
        }
        return super.onTouchEvent(ev);
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(android.widget.Switch.class.getName());
        info.setCheckable(true);
        info.setChecked(checked);
        info.setText(checked ? onLabel : offLabel);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float maxTextW = Math.max(textPaint.measureText(onLabel), textPaint.measureText(offLabel));
        int minThumbW = Math.round(maxTextW + dp(24));
        // Ratio matches ThreeUI 116px thumb inside 192px track (~60%) plus 6dp halo padding.
        int desiredTrackW = Math.max(dp(136), Math.round(minThumbW / 0.58f));
        int desiredW = desiredTrackW + dp(12);
        int desiredH = dp(56); // 44dp track + 6dp glow margin top/bottom

        setMeasuredDimension(
                resolveSize(desiredW, widthMeasureSpec),
                resolveSize(desiredH, heightMeasureSpec));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0 || h <= 0) {
            return;
        }
        float glowPad = dp(6);
        float thumbPad = dp(4);
        float trackTop = glowPad;
        float thumbTop = trackTop + thumbPad;
        topShadowShader = new LinearGradient(
                0, trackTop, 0, trackTop + dp(12),
                0x85000000, 0x00000000, Shader.TileMode.CLAMP);
        thumbSpecShader = new LinearGradient(
                0, thumbTop, 0, thumbTop + dp(5),
                0xEEFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP);
        cachedW = w;
        cachedH = h;
        cachedProgress = -1f;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        float p = progress;
        float glowPad = dp(6);
        trackRect.set(glowPad, glowPad, w - glowPad, h - glowPad);
        float trackRadius = trackRect.height() * 0.5f;

        // 1. Ambient outer glow halo (soft multi-ring decay matching CSS box-shadow glow).
        int glowColor = lerpColor(GLOW_OFF, GLOW_ON, p);
        float maxAlpha = lerpFloat(0.20f, 0.42f, p);
        for (int i = 4; i >= 1; i--) {
            float spread = dp(1.4f * i);
            float factor = (5 - i) / 4f;
            int a = Math.round(255f * maxAlpha * factor * factor * 0.45f);
            strokePaint.setColor(withAlpha(glowColor, a));
            strokePaint.setStrokeWidth(dp(2.4f));
            glowRect.set(trackRect.left - spread, trackRect.top - spread,
                    trackRect.right + spread, trackRect.bottom + spread);
            float gr = glowRect.height() * 0.5f;
            canvas.drawRoundRect(glowRect, gr, gr, strokePaint);
        }

        // 2. Outer slate bezel ring (0 0 0 6px rgba(15,23,42,0.96)).
        float bezelW = dp(3.5f);
        bezelRect.set(trackRect.left - bezelW * 0.5f, trackRect.top - bezelW * 0.5f,
                trackRect.right + bezelW * 0.5f, trackRect.bottom + bezelW * 0.5f);
        strokePaint.setColor(BEZEL_RING);
        strokePaint.setStrokeWidth(bezelW);
        float br = bezelRect.height() * 0.5f;
        canvas.drawRoundRect(bezelRect, br, br, strokePaint);

        if (w != cachedW || h != cachedH || trackShader == null || Float.compare(p, cachedProgress) != 0) {
            int trackTopC = lerpColor(TRACK_OFF_TOP, TRACK_ON_TOP, p);
            int trackBotC = lerpColor(TRACK_OFF_BOT, TRACK_ON_BOT, p);
            int thumbTopC = lerpColor(THUMB_TOP_OFF, THUMB_TOP_ON, p);
            int thumbBotC = lerpColor(THUMB_BOT_OFF, THUMB_BOT_ON, p);
            float trackTop = dp(6);
            float trackBot = h - dp(6);
            float thumbPad = dp(4);
            trackShader = new LinearGradient(
                    0, trackTop, 0, trackBot,
                    trackTopC, trackBotC, Shader.TileMode.CLAMP);
            thumbShader = new LinearGradient(
                    0, trackTop + thumbPad, 0, trackBot - thumbPad,
                    thumbTopC, thumbBotC, Shader.TileMode.CLAMP);
            cachedW = w;
            cachedH = h;
            cachedProgress = p;
        }

        // 3. Recessed track gradient fill.
        paint.setAlpha(255);
        paint.setShader(trackShader);
        canvas.drawRoundRect(trackRect, trackRadius, trackRadius, paint);
        paint.setShader(null);

        // 4. Micro-rib texture + inset top/bottom shadows clipped to track pill.
        trackClip.reset();
        trackClip.addRoundRect(trackRect, trackRadius, trackRadius, Path.Direction.CW);
        int save = canvas.save();
        canvas.clipPath(trackClip);

        // Vertical micro-ribs every 4dp.
        int ribAlpha = Math.round(lerpFloat(7f, 10f, p));
        paint.setColor(Color.argb(ribAlpha, 255, 255, 255));
        float ribStep = dp(4);
        float ribW = dp(1.5f);
        for (float x = trackRect.left; x < trackRect.right; x += ribStep) {
            canvas.drawRect(x, trackRect.top, x + ribW, trackRect.bottom, paint);
        }

        // Inset top shadow (deep recessed groove).
        float shadowDepth = dp(12);
        paint.setAlpha(255);
        paint.setShader(topShadowShader);
        canvas.drawRect(trackRect.left, trackRect.top, trackRect.right,
                trackRect.top + shadowDepth, paint);
        paint.setShader(null);

        // Inset bottom specular rim inside track.
        int botHilite = lerpColor(TRACK_BOTTOM_HILITE_OFF, TRACK_BOTTOM_HILITE_ON, p);
        int botAlpha = Math.round(lerpFloat(0x1F, 0x3D, p));
        strokePaint.setColor(withAlpha(botHilite, botAlpha));
        strokePaint.setStrokeWidth(dp(1.5f));
        glowRect.set(trackRect.left + dp(1), trackRect.top + dp(1),
                trackRect.right - dp(1), trackRect.bottom - dp(0.5f));
        canvas.drawRoundRect(glowRect, trackRadius, trackRadius, strokePaint);

        canvas.restoreToCount(save);

        // Track rim stroke.
        strokePaint.setColor(lerpColor(BORDER_OFF, BORDER_ON, p));
        strokePaint.setStrokeWidth(dp(1));
        canvas.drawRoundRect(trackRect, trackRadius, trackRadius, strokePaint);

        // 5. Raised sliding thumb (~60% of track width).
        float thumbPad = dp(4);
        float innerW = trackRect.width() - thumbPad * 2f;
        float thumbW = Math.max(trackRect.height() - thumbPad * 2f, innerW * 0.604f);
        float thumbH = trackRect.height() - thumbPad * 2f;
        float travel = Math.max(0f, innerW - thumbW);
        float thumbLeft = trackRect.left + thumbPad + p * travel;
        float thumbTop = trackRect.top + thumbPad;
        thumbRect.set(thumbLeft, thumbTop, thumbLeft + thumbW, thumbTop + thumbH);
        float thumbR = thumbH * 0.5f;

        // Soft drop shadow beneath thumb.
        int thumbShadowColor = lerpColor(0xFF0F172A, 0xFF2563EB, p);
        for (int i = 3; i >= 1; i--) {
            float off = dp(i * 1.1f);
            float spread = dp(i * 0.8f);
            int sa = Math.round(lerpFloat(22f, 34f, p) * ((4 - i) / 3f));
            paint.setColor(withAlpha(thumbShadowColor, sa));
            glowRect.set(thumbRect.left - spread * 0.4f, thumbRect.top + off,
                    thumbRect.right + spread * 0.4f, thumbRect.bottom + off + spread * 0.5f);
            canvas.drawRoundRect(glowRect, thumbR, thumbR, paint);
        }

        // Thumb metallic top-to-bottom fill (reset alpha after soft drop shadow).
        paint.setAlpha(255);
        paint.setShader(thumbShader);
        canvas.drawRoundRect(thumbRect, thumbR, thumbR, paint);
        paint.setShader(null);

        // Thumb top specular inner edge + bottom bevel.
        thumbClip.reset();
        thumbClip.addRoundRect(thumbRect, thumbR, thumbR, Path.Direction.CW);
        int saveThumb = canvas.save();
        canvas.clipPath(thumbClip);
        paint.setAlpha(255);
        paint.setShader(thumbSpecShader);
        canvas.drawRect(thumbRect.left, thumbRect.top, thumbRect.right,
                thumbRect.top + dp(5), paint);
        paint.setShader(null);
        canvas.restoreToCount(saveThumb);

        // Thumb rim border.
        strokePaint.setColor(lerpColor(0xFF475569, THUMB_BORDER, p));
        strokePaint.setStrokeWidth(dp(1));
        canvas.drawRoundRect(thumbRect, thumbR, thumbR, strokePaint);

        // Centered label inside thumb.
        String label = checked ? onLabel : offLabel;
        int labelColor = lerpColor(THUMB_TEXT_OFF, THUMB_TEXT_ON, p);
        int labelAlpha = Math.round(lerpFloat(195f, 255f, p));
        textPaint.setColor(withAlpha(labelColor, labelAlpha));
        textPaint.setShadowLayer(dp(1), 0, dp(0.7f), 0xCCFFFFFF);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float textY = thumbRect.centerY() - (fm.ascent + fm.descent) * 0.5f;
        canvas.drawText(label, thumbRect.centerX(), textY, textPaint);
    }

    private int dp(int v) {
        return Math.round(v * density);
    }

    private float dp(float v) {
        return v * density;
    }

    private static float lerpFloat(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static int lerpColor(int a, int b, float t) {
        float clamped = Math.max(0f, Math.min(1f, t));
        int aa = (a >>> 24) & 0xFF;
        int ar = (a >>> 16) & 0xFF;
        int ag = (a >>> 8) & 0xFF;
        int ab = a & 0xFF;

        int ba = (b >>> 24) & 0xFF;
        int br = (b >>> 16) & 0xFF;
        int bg = (b >>> 8) & 0xFF;
        int bb = b & 0xFF;

        return Color.argb(
                Math.round(aa + (ba - aa) * clamped),
                Math.round(ar + (br - ar) * clamped),
                Math.round(ag + (bg - ag) * clamped),
                Math.round(ab + (bb - ab) * clamped));
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((Math.max(0, Math.min(255, alpha)) & 0xFF) << 24);
    }
}
