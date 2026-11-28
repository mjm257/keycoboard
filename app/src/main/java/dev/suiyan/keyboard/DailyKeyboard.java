package dev.suiyan.keyboard;

import android.content.Context;
import android.graphics.Color;
import android.view.View;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;

/** Shared key surfaces. The IME owns composition, focus, and editor mutations. */
final class DailyKeyboard {
    interface Actions {
        void open(KeyboardMode.Panel next);
        void type(String key);
        void punctuate(String text);
        void erase();
        void space();
        void enter();
        void toggleLanguage();
        void shift();
        void dictate();
    }

    private final Context context;
    private final Actions actions;
    private final boolean english;
    private final boolean upper;

    DailyKeyboard(Context context, Actions actions, boolean english, boolean upper) {
        this.context = context;
        this.actions = actions;
        this.english = english;
        this.upper = upper;
    }

    void toolbar(LinearLayout panel) {
        LinearLayout row = Ui.row(context);
        panel.addView(row);
        key(row, "工具箱", 1, true, () -> actions.open(KeyboardMode.Panel.TOOLS));
        key(row, "键盘", 1, true, () -> actions.open(KeyboardMode.Panel.LAYOUTS));
        key(row, "AI 改写", 1, true, () -> actions.open(KeyboardMode.Panel.AI));
    }

    void drawKeys(LinearLayout panel, KeyboardMode.Layout layout) {
        if (layout == KeyboardMode.Layout.NINE) {
            String[] groups = {"1", "2 ABC", "3 DEF", "4 GHI", "5 JKL", "6 MNO",
                    "7 PQRS", "8 TUV", "9 WXYZ"};
            for (int start = 0; start < groups.length; start += 3) {
                LinearLayout row = Ui.row(context);
                panel.addView(row);
                for (int i = start; i < start + 3; i++) {
                    String group = groups[i];
                    String digit = group.substring(0,1);
                    key(row, group, 1, false, () -> actions.type(digit));
                }
            }
        } else if (layout == KeyboardMode.Layout.QWERTY) {
            for (String letters : new String[]{"qwertyuiop", "asdfghjkl", "zxcvbnm"}) {
                LinearLayout row = Ui.row(context);
                panel.addView(row);
                if (english && letters.length() == 7)
                    key(row, upper ? "⇧✓" : "⇧", 1.3f, true, actions::shift).setContentDescription("切换大小写");
                for (char c : letters.toCharArray()) {
                    String letter = String.valueOf(c);
                    String upperLetter = letter.toUpperCase(java.util.Locale.ROOT);
                    key(row, upper ? upperLetter : letter, 1, false,
                            () -> actions.type(upper ? upperLetter : letter));
                }
            }
        }
        footer(panel);
    }

    void drawCharacters(LinearLayout panel, boolean numbers) {
        String[] rows = numbers ? new String[]{"123", "456", "789", ".0-"}
                                : new String[]{"，。？！", "、：；…", "（）《》", "@#%&"};
        for (String chars : rows) {
            LinearLayout row = Ui.row(context);
            panel.addView(row);
            chars.codePoints().forEach(cp -> {
                String value = new String(Character.toChars(cp));
                key(row, value, 1, false, () -> actions.punctuate(value));
            });
        }
        footer(panel);
    }

    LinearLayout candidateBar(LinearLayout panel) {
        HorizontalScrollView scroll = new HorizontalScrollView(context);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout bar = Ui.row(context);
        scroll.addView(bar);
        panel.addView(scroll, -1, Ui.dp(context, 40));
        return bar;
    }

    private void footer(LinearLayout panel) {
        LinearLayout row = Ui.row(context);
        panel.addView(row);
        key(row, "符", 1, true, () -> actions.open(KeyboardMode.Panel.SYMBOLS));
        key(row, "123", 1, true, () -> actions.open(KeyboardMode.Panel.NUMBERS));
        key(row, "语音", 2, true, actions::dictate).setContentDescription("语音转文字");
        key(row, "空格", 1.4f, false, actions::space);
        key(row, english ? "英" : "中", 1, true, actions::toggleLanguage);
        key(row, "⌫", 1, true, actions::erase).setContentDescription("退格");
        key(row, "↵", 1, true, actions::enter).setContentDescription("回车");
    }

    Button key(LinearLayout row, String label, float weight, boolean function, Runnable action) {
        Button button = Ui.button(context, label, false, action);
        button.setMinimumWidth(0);
        button.setMinWidth(0);
        button.setPadding(0,0,0,0);
        button.setTextSize(english && label.length() == 1 ? 17 : 14);
        if (!function) button.setBackground(Ui.shape(Color.WHITE, Ui.dp(context, 10)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(context, 43), weight);
        lp.setMargins(Ui.dp(context, 2), Ui.dp(context, 2), Ui.dp(context, 2), Ui.dp(context, 2));
        row.addView(button, lp);
        return button;
    }
}
