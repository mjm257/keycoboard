package dev.suiyan.keyboard;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

final class InkPad extends View {
    private final List<List<PointF>> strokes = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Consumer<List<List<PointF>>> changed;
    private List<PointF> current;

    InkPad(Context context, Consumer<List<List<PointF>>> changed) {
        super(context);
        this.changed = changed;
        setBackground(Ui.shape(Color.WHITE, Ui.dp(context, 12)));
        setContentDescription("中文手写区");
        paint.setColor(Ui.INK);
        paint.setStrokeWidth(Ui.dp(context, 4));
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (strokes.isEmpty()) {
            Paint hint = new Paint(Paint.ANTI_ALIAS_FLAG);
            hint.setColor(Ui.MUTED);
            hint.setTextAlign(Paint.Align.CENTER);
            hint.setTextSize(Ui.dp(getContext(), 16));
            canvas.drawText("在这里手写一个汉字", getWidth() / 2f, getHeight() / 2f, hint);
        }
        for (List<PointF> stroke : strokes) {
            PointF previous = null;
            for (PointF point : stroke) {
                if (previous == null) canvas.drawPoint(point.x, point.y, paint);
                else canvas.drawLine(previous.x, previous.y, point.x, point.y, paint);
                previous = point;
            }
        }
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                if (strokes.size() >= 24) return true;
                current = new ArrayList<>();
                strokes.add(current);
            }
            case MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> { }
            case MotionEvent.ACTION_CANCEL -> {
                if (current != null) strokes.remove(current);
                current = null;
                invalidate();
                return true;
            }
            default -> { return true; }
        }
        if (current == null) return true;
        current.add(new PointF(event.getX(), event.getY()));
        invalidate();
        if (event.getActionMasked() == MotionEvent.ACTION_UP) {
            current = null;
            changed.accept(snapshot());
            performClick();
        }
        return true;
    }

    @Override public boolean performClick() { super.performClick(); return true; }

    void clear() {
        strokes.clear();
        current = null;
        invalidate();
    }

    boolean hasInk() { return !strokes.isEmpty(); }

    private List<List<PointF>> snapshot() {
        List<List<PointF>> result = new ArrayList<>();
        for (List<PointF> stroke : strokes) result.add(new ArrayList<>(stroke));
        return result;
    }
}
