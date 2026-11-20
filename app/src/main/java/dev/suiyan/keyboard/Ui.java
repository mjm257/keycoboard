package dev.suiyan.keyboard;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.*;

final class Ui {
    static final int INK=Color.rgb(29,45,38), MUTED=Color.rgb(100,117,107), GREEN=Color.rgb(23,107,84), BG=Color.rgb(243,245,241);
    static int dp(Context c,int n) { return Math.round(n*c.getResources().getDisplayMetrics().density); }
    static LinearLayout column(Context c) { LinearLayout v=new LinearLayout(c); v.setOrientation(LinearLayout.VERTICAL); return v; }
    static LinearLayout row(Context c) { LinearLayout v=new LinearLayout(c); v.setOrientation(LinearLayout.HORIZONTAL); v.setGravity(android.view.Gravity.CENTER_VERTICAL); return v; }
    static GradientDrawable shape(int color,int radius) { GradientDrawable g=new GradientDrawable(); g.setColor(color); g.setCornerRadius(radius); return g; }
    static TextView text(Context c,String s,int size,int color) { TextView t=new TextView(c);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(0,dp(c,6),0,dp(c,6));return t; }
    static TextView title(Context c,String s,int size) { TextView t=text(c,s,size,INK);t.setTypeface(null,Typeface.BOLD);return t; }
    static Button button(Context c,String s,boolean primary,Runnable action) {
        Button b=new Button(c);b.setText(s);b.setTextSize(14);b.setAllCaps(false);b.setTextColor(primary?Color.WHITE:GREEN);
        b.setBackground(shape(primary?GREEN:Color.rgb(226,235,226),dp(c,14)));b.setMinHeight(dp(c,44));
        b.setPadding(dp(c,8),0,dp(c,8),0);b.setOnClickListener(v->action.run());
        b.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(c,46)));return b;
    }
    static void addButton(LinearLayout row,Button b) { LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(row.getContext(),44),1);lp.setMargins(dp(row.getContext(),3),dp(row.getContext(),4),dp(row.getContext(),3),dp(row.getContext(),4));row.addView(b,lp); }
    static LinearLayout card(Context c) { LinearLayout v=column(c);int p=dp(c,16);v.setPadding(p,p,p,p);v.setBackground(shape(Color.WHITE,dp(c,20)));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(c,8),0,dp(c,8));v.setLayoutParams(lp);return v; }
    static EditText field(Context c,String hint,int lines) { EditText e=new EditText(c);e.setTextSize(16);e.setTextColor(INK);e.setHintTextColor(MUTED);e.setHint(hint);e.setGravity(android.view.Gravity.TOP);e.setMinLines(lines);e.setMaxLines(Math.max(lines,6));e.setBackground(shape(Color.rgb(245,247,243),dp(c,10)));int p=dp(c,12);e.setPadding(p,p,p,p);return e; }
}
