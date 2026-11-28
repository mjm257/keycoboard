package dev.suiyan.keyboard;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.inputmethodservice.InputMethodService;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.*;
import android.text.InputType;
import android.view.View;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class KeyboardService extends InputMethodService {
    private static final int TEXT_LIMIT = 12000;
    private static final String[] LANGUAGES = {"不翻译", "英语", "简体中文", "繁体中文", "日语", "韩语", "法语", "德语", "西班牙语"};
    private final ExecutorService network = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final int[] style = {2, 2, 2, 2, 2, 1};
    private LinearLayout panel;
    private TextView feedback;
    private TextView preview;
    private Button record;
    private SpeechRecognizer recognizer;
    private long generation;
    private int selectionStart, selectionEnd;
    private String draft = "", output = "", originalSelection = "";
    private int anchorStart, anchorEnd;
    private String anchorPackage = "";
    private int language;
    private boolean busy;
    private KeyboardMode keyboardMode;
    private boolean english;
    private boolean upper;
    private boolean directDictation;
    private TextView keyboardStatus;
    private final ExecutorService localInput = Executors.newSingleThreadExecutor();
    private final StringBuilder composition = new StringBuilder();
    private volatile long inputRevision;
    private java.util.List<String> candidates = java.util.Collections.emptyList();
    private LinearLayout candidateRow;
    private InkPad inkPad;
    private java.util.concurrent.Future<?> pending;

    private void cancelRequest() {
        if (pending != null) pending.cancel(true);
        pending = null;
        busy = false;
    }

    @Override public boolean onEvaluateFullscreenMode() { return false; }

    @Override public void onCreate() {
        super.onCreate();
        keyboardMode = new KeyboardMode(getSharedPreferences("keyboard", MODE_PRIVATE).getString("layout", null));
    }

    @Override public View onCreateInputView() {
        panel = Ui.column(this);
        panel.setBackgroundColor(Ui.BG);
        int pad = Ui.dp(this, 8);
        if (android.os.Build.VERSION.SDK_INT >= 35) {
            android.view.WindowManager manager = getSystemService(android.view.WindowManager.class);
            android.graphics.Insets bars = manager.getCurrentWindowMetrics().getWindowInsets()
                    .getInsetsIgnoringVisibility(android.view.WindowInsets.Type.navigationBars());
            panel.setPadding(pad + bars.left, pad, pad + bars.right, pad + bars.bottom);
            panel.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets nav = android.graphics.Insets.max(bars,
                        insets.getInsetsIgnoringVisibility(android.view.WindowInsets.Type.navigationBars()));
                view.setPadding(pad + nav.left, pad, pad + nav.right, pad + nav.bottom);
                return insets;
            });
        } else panel.setPadding(pad, pad, pad, pad);
        render();
        return panel;
    }

    @Override public void onStartInput(EditorInfo info, boolean restarting) {
        super.onStartInput(info, restarting);
        reset();
        upper = false;
        keyboardMode.closePanel();
        clearComposition();
        selectionStart = info.initialSelStart;
        selectionEnd = info.initialSelEnd;
    }

    @Override public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        render();
    }

    @Override public void onFinishInputView(boolean finishingInput) {
        clearComposition();
        reset();
        super.onFinishInputView(finishingInput);
    }

    @Override public void onFinishInput() {
        reset();
        super.onFinishInput();
    }

    @Override public void onDestroy() {
        reset();
        network.shutdownNow();
        localInput.shutdownNow();
        super.onDestroy();
    }

    private boolean allowed() {
        EditorInfo info = getCurrentInputEditorInfo();
        if (info == null) return false;
        int type = info.inputType & InputType.TYPE_MASK_CLASS;
        int variant = info.inputType & InputType.TYPE_MASK_VARIATION;
        if (type != InputType.TYPE_CLASS_TEXT) return false;
        return variant != InputType.TYPE_TEXT_VARIATION_PASSWORD
                && variant != InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                && variant != InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD;
    }

    @Override public void onUpdateSelection(int oldStart, int oldEnd, int newStart, int newEnd,
                                             int candidatesStart, int candidatesEnd) {
        super.onUpdateSelection(oldStart, oldEnd, newStart, newEnd, candidatesStart, candidatesEnd);
        if (selectionStart != newStart || selectionEnd != newEnd) {
            boolean hadDraft = !draft.isEmpty();
            clearComposition();
            reset();
            selectionStart = newStart;
            selectionEnd = newEnd;
            render();
            if (hadDraft && allowed()) message("输入位置已变化，请重新选中文字或听写");
        }
    }

    private void reset() {
        generation++;
        directDictation = false;
        draft = "";
        output = "";
        originalSelection = "";
        anchorPackage = "";
        cancelRequest();
        stopRecognizer();
        if (preview != null) preview.setText("");
    }

    private void stopRecognizer() {
        if (recognizer != null) {
            SpeechRecognizer old = recognizer;
            recognizer = null;
            old.cancel();
            old.destroy();
        }
    }

    private String selectedText() {
        InputConnection ic = getCurrentInputConnection();
        CharSequence selection = ic == null ? null : ic.getSelectedText(0);
        return selection == null ? "" : selection.toString();
    }

    private boolean anchor() {
        if (!allowed() || selectionStart < 0 || selectionEnd < 0 || getCurrentInputConnection() == null) {
            message("此输入框没有提供可用的光标位置");
            return false;
        }
        String selected = selectedText();
        if (Math.abs(selectionEnd - selectionStart) != selected.length()) {
            message("应用没有提供完整选区，请重新选择");
            return false;
        }
        if (selected.length() > TEXT_LIMIT) {
            message("选区过长，请分段处理");
            return false;
        }
        anchorStart = selectionStart;
        anchorEnd = selectionEnd;
        anchorPackage = getCurrentInputEditorInfo().packageName;
        originalSelection = selected;
        return true;
    }

    private boolean targetValid() {
        return allowed() && Core.sameTarget(anchorPackage, anchorStart, anchorEnd, originalSelection,
                getCurrentInputEditorInfo().packageName, selectionStart, selectionEnd, selectedText());
    }

    private void render() {
        if (panel == null) return;
        panel.removeAllViews();
        keyboardStatus = null;
        if (keyboardMode.panel() != KeyboardMode.Panel.AI || !allowed()) {
            renderDaily();
            return;
        }
        LinearLayout top = Ui.row(this);
        panel.addView(top);
        top.addView(Ui.title(this, "随言", 19), new LinearLayout.LayoutParams(0,-2,1));
        Button switcher = Ui.button(this, "返回键盘", false, () -> {
            reset();
            keyboardMode.closePanel();
            render();
        });
        top.addView(switcher, new LinearLayout.LayoutParams(Ui.dp(this,86),Ui.dp(this,40)));
        if (!allowed()) {
            panel.addView(Ui.text(this, "此输入框已关闭听写与 AI，请切换到常用键盘。", 14, Ui.MUTED));
            return;
        }
        feedback = Ui.text(this, busy ? "正在生成…" : "选中一段文字，或开始听写", 14, Ui.MUTED);
        feedback.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        panel.addView(feedback);
        ScrollView previewScroll = new ScrollView(this);
        previewScroll.setBackground(Ui.shape(0xffffffff, Ui.dp(this,12)));
        preview = Ui.text(this, output.isEmpty() ? draft : output, 16, Ui.INK);
        preview.setPadding(Ui.dp(this,10),Ui.dp(this,6),Ui.dp(this,10),Ui.dp(this,6));
        previewScroll.addView(preview);
        panel.addView(previewScroll, -1, Ui.dp(this,60));
        LinearLayout first = Ui.row(this);
        panel.addView(first);
        record = Ui.button(this, recognizer == null ? "听写" : "结束听写", false, this::listen);
        Ui.addButton(first, record);
        Ui.addButton(first, Ui.button(this, "读取选区", false, this::readSelection));
        final ScrollView controls = new ScrollView(this);
        Ui.addButton(first, Ui.button(this, "风格 / 翻译", false, () ->
                controls.setVisibility(controls.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE)));
        LinearLayout choices = Ui.column(this);
        controls.addView(choices);
        LinearLayout presets = Ui.row(this);
        choices.addView(presets);
        addPreset(presets, "日常", new int[]{2,1,1,2,1,1});
        addPreset(presets, "正式", new int[]{2,3,3,1,0,1});
        addPreset(presets, "精简", new int[]{0,2,2,1,0,1});
        for (int i = 0; i < style.length; i++) addSlider(choices, i);
        Button lang = Ui.button(this, "翻译：" + LANGUAGES[language], false, () -> {});
        lang.setOnClickListener(view -> {
            PopupMenu menu = new PopupMenu(this, lang);
            for (int i = 0; i < LANGUAGES.length; i++) menu.getMenu().add(0, i, i, LANGUAGES[i]);
            menu.setOnMenuItemClickListener(item -> {
                language = item.getItemId();
                styleChanged();
                lang.setText("翻译：" + LANGUAGES[language]);
                return true;
            });
            menu.show();
        });
        choices.addView(lang);
        controls.setVisibility(View.GONE);
        panel.addView(controls, -1, Ui.dp(this,115));
        LinearLayout second = Ui.row(this);
        panel.addView(second);
        Ui.addButton(second, Ui.button(this, "生成", true, this::generate));
        Ui.addButton(second, Ui.button(this, "确认填入", false, this::insert));
    }

    private void renderDaily() {
        candidateRow = null;
        inkPad = null;
        DailyKeyboard keyboard = new DailyKeyboard(this, new DailyKeyboard.Actions() {
            public void open(KeyboardMode.Panel next) {
                if (!allowed() && (next == KeyboardMode.Panel.AI || next == KeyboardMode.Panel.TOOLS)) return;
                if (next != KeyboardMode.Panel.NUMBERS && next != KeyboardMode.Panel.SYMBOLS) clearComposition();
                keyboardMode.open(keyboardMode.panel() == next ? KeyboardMode.Panel.KEYS : next);
                render();
                if (keyboardMode.panel() == KeyboardMode.Panel.AI && selectionStart != selectionEnd) readSelection();
            }
            public void type(String key) {
                if (!allowed() || english && keyboardMode.layout() == KeyboardMode.Layout.QWERTY) {
                    commitDaily(key);
                } else if ("1".equals(key)) {
                    open(KeyboardMode.Panel.SYMBOLS);
                } else if (composition.length() < 48) {
                    composition.append(key);
                    updateCandidates();
                }
            }
            public void punctuate(String text) {
                if (!candidates.isEmpty()) commitDaily(candidates.get(0) + text);
                else if (composition.length() == 0) commitDaily(text);
                else message("请先选择候选词或清除拼音");
            }
            public void erase() {
                if (inkPad != null && inkPad.hasInk()) {
                    clearComposition();
                    inkPad.clear();
                    showCandidates();
                    return;
                }
                if (composition.length() > 0) {
                    composition.setLength(composition.length() - 1);
                    updateCandidates();
                    return;
                }
                InputConnection ic = getCurrentInputConnection();
                if (ic == null) return;
                CharSequence selected = ic.getSelectedText(0);
                if (selected != null && selected.length() > 0) ic.commitText("", 1);
                else ic.deleteSurroundingTextInCodePoints(1, 0);
            }
            public void space() {
                if (!candidates.isEmpty()) commitDaily(candidates.get(0));
                else if (composition.length() == 0 && (inkPad == null || !inkPad.hasInk())) commitDaily(" ");
            }
            public void enter() {
                if (!candidates.isEmpty()) commitDaily(candidates.get(0));
                else if (composition.length() == 0 && !sendDefaultEditorAction(true)) sendKeyChar('\n');
            }
            public void toggleLanguage() {
                clearComposition();
                upper = false;
                english = !english;
                if (english) keyboardMode.choose(KeyboardMode.Layout.QWERTY);
                else keyboardMode.choose(new KeyboardMode(getSharedPreferences("keyboard", MODE_PRIVATE)
                        .getString("layout", null)).layout());
                render();
            }
            public void shift() { upper = !upper; render(); }
            public void dictate() {
                if (!allowed()) { message("此输入框不能使用语音输入"); return; }
                if (recognizer != null) { recognizer.stopListening(); return; }
                clearComposition();
                showCandidates();
                listen();
                directDictation = recognizer != null;
            }
        }, english || !allowed(), upper);
        if (allowed()) keyboard.toolbar(panel);
        else panel.addView(Ui.button(this, "切换系统输入法", false,
                () -> getSystemService(InputMethodManager.class).showInputMethodPicker()));
        switch (keyboardMode.panel()) {
            case LAYOUTS -> {
                LinearLayout row = Ui.row(this);
                panel.addView(row);
                addLayoutOption(keyboard, row, "九键", KeyboardMode.Layout.NINE);
                addLayoutOption(keyboard, row, "26 键", KeyboardMode.Layout.QWERTY);
                addLayoutOption(keyboard, row, "手写", KeyboardMode.Layout.HANDWRITING);
            }
            case TOOLS, PHRASES -> renderTools(keyboard);
            default -> { }
        }
        keyboardStatus = Ui.text(this, "", 13, Ui.MUTED);
        panel.addView(keyboardStatus);
        keyboardStatus.setVisibility(View.GONE);
        if (keyboardMode.panel() == KeyboardMode.Panel.NUMBERS || keyboardMode.panel() == KeyboardMode.Panel.SYMBOLS) {
            keyboard.drawCharacters(panel, keyboardMode.panel() == KeyboardMode.Panel.NUMBERS);
        } else {
            if (allowed()) {
                candidateRow = keyboard.candidateBar(panel);
                showCandidates();
            }
            if (allowed() && keyboardMode.layout() == KeyboardMode.Layout.HANDWRITING) {
                inkPad = new InkPad(this, this::recognizeInk);
                panel.addView(inkPad, -1, Ui.dp(this, 138));
            }
            keyboard.drawKeys(panel, allowed() ? keyboardMode.layout() : KeyboardMode.Layout.QWERTY);
        }
    }

    private void recognizeInk(java.util.List<java.util.List<android.graphics.PointF>> strokes) {
        long revision = ++inputRevision;
        candidates = java.util.Collections.emptyList();
        showCandidates();
        localInput.execute(() -> {
            if (revision != inputRevision) return;
            try {
                var result = InkRecognizer.recognize(getApplicationContext(), strokes);
                main.post(() -> {
                    if (revision != inputRevision) return;
                    candidates = result;
                    showCandidates();
                });
            } catch (Exception | LinkageError error) {
                main.post(() -> { if (revision == inputRevision) message("无法识别手写，请清空后重试"); });
            }
        });
    }

    private void clearComposition() {
        inputRevision++;
        composition.setLength(0);
        candidates = java.util.Collections.emptyList();
    }

    private void updateCandidates() {
        long revision = ++inputRevision;
        String code = composition.toString();
        candidates = java.util.Collections.emptyList();
        showCandidates();
        if (code.isEmpty()) return;
        boolean nine = keyboardMode.layout() == KeyboardMode.Layout.NINE;
        localInput.execute(() -> {
            if (revision != inputRevision) return;
            try {
                var result = PinyinEngine.candidates(getApplicationContext(), nine, code);
                main.post(() -> {
                    if (revision != inputRevision) return;
                    candidates = result;
                    showCandidates();
                    if (keyboardStatus != null) keyboardStatus.setVisibility(View.GONE);
                });
            } catch (java.io.IOException | LinkageError | RuntimeException e) {
                main.post(() -> { if (revision == inputRevision) message("拼音引擎暂不可用，请重试"); });
            }
        });
    }

    private void showCandidates() {
        if (candidateRow == null) return;
        candidateRow.removeAllViews();
        if (composition.length() > 0) candidateRow.addView(Ui.text(this, composition.toString() + "  ", 14, Ui.MUTED));
        for (String candidate : candidates) {
            Button button = Ui.button(this, candidate, false, () -> commitDaily(candidate));
            candidateRow.addView(button, -2, Ui.dp(this, 38));
        }
    }

    private void addLayoutOption(DailyKeyboard view, LinearLayout row, String name, KeyboardMode.Layout layout) {
        view.key(row, name, 1, true, () -> {
            clearComposition();
            english = false;
            keyboardMode.choose(layout);
            getSharedPreferences("keyboard", MODE_PRIVATE).edit().putString("layout", layout.name()).apply();
            render();
        });
    }

    private void renderTools(DailyKeyboard view) {
        LinearLayout row = Ui.row(this);
        panel.addView(row);
        view.key(row, "剪贴板", 1, true, () -> {
            if (!allowed()) return;
            android.content.ClipboardManager clipboard = getSystemService(android.content.ClipboardManager.class);
            android.content.ClipData clip = clipboard.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0 || clip.getItemAt(0).getText() == null) {
                message("剪贴板没有可粘贴的文字");
                return;
            }
            commitDaily(clip.getItemAt(0).getText().toString());
            keyboardMode.closePanel();
            render();
        });
        view.key(row, "快捷短语", 1, true, () -> {
            keyboardMode.open(keyboardMode.panel() == KeyboardMode.Panel.PHRASES
                    ? KeyboardMode.Panel.TOOLS : KeyboardMode.Panel.PHRASES);
            render();
        });
        if (keyboardMode.panel() == KeyboardMode.Panel.PHRASES) {
            var prefs = getSharedPreferences("keyboard", MODE_PRIVATE);
            LinearLayout phrases = view.candidateBar(panel);
            int shown = 0;
            for (String phrase : prefs.getString("phrases", "好的\n稍后回复你\n谢谢").split("\\r?\\n")) {
                String value = phrase.trim();
                if (value.isEmpty()) continue;
                Button button = Ui.button(this, value, false, () -> {
                    commitDaily(value);
                    keyboardMode.closePanel();
                    render();
                });
                phrases.addView(button, -2, Ui.dp(this, 38));
                if (++shown >= 40) break;
            }
            if (shown == 0) phrases.addView(Ui.text(this, "在随言设置中添加快捷短语", 14, Ui.MUTED));
        }
    }

    private void commitDaily(String text) {
        clearComposition();
        if (inkPad != null) inkPad.clear();
        showCandidates();
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) ic.commitText(text, 1);
    }

    private void addPreset(LinearLayout row, String name, int[] values) {
        Ui.addButton(row, Ui.button(this, name, false, () -> {
            System.arraycopy(values, 0, style, 0, style.length);
            styleChanged();
            render();
            message("已应用「" + name + "」，点生成查看结果");
        }));
    }

    private void addSlider(LinearLayout options, int index) {
        LinearLayout line = Ui.row(this);
        options.addView(line);
        TextView label = Ui.text(this, "", 14, Ui.INK);
        label.setText(Core.DIMENSIONS[index] + " · " + Core.VALUES[index][style[index]]);
        line.addView(label, new LinearLayout.LayoutParams(Ui.dp(this,114),-2));
        SeekBar slider = new SeekBar(this);
        slider.setContentDescription(Core.DIMENSIONS[index]);
        slider.setMax(Core.VALUES[index].length - 1);
        slider.setProgress(style[index]);
        line.addView(slider, new LinearLayout.LayoutParams(0, Ui.dp(this,40),1));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int value, boolean user) {
                if (!user) return;
                style[index] = value;
                label.setText(Core.DIMENSIONS[index] + " · " + Core.VALUES[index][value]);
                styleChanged();
            }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
        });
    }

    private void styleChanged() {
        if (recognizer == null) generation++;
        cancelRequest();
        output = "";
        preview.setText(draft);
        message("风格已更新，点生成查看结果");
    }

    private void readSelection() {
        reset();
        if (!anchor()) return;
        draft = originalSelection;
        render();
        message(draft.isEmpty() ? "请先在输入框中选中文字" : "已读取选区，可调整风格并生成");
    }

    private void generate() {
        if (busy || recognizer != null) {
            message(busy ? "正在生成，请稍等…" : "请先结束听写");
            return;
        }
        if (draft.isEmpty()) readSelection();
        if (draft.isEmpty()) return;
        if (draft.trim().isEmpty()) {
            message("选区只有空白，请重新选中文字");
            return;
        }
        if (!targetValid()) {
            reset();
            render();
            message("选区已变化，请重新选中文字并点「读取选区」");
            return;
        }
        Config config = new Config(this);
        if (!config.hasKey()) { message("请先打开随言应用，保存接口和 API Key"); return; }
        Config.Connection connection;
        try {
            connection = config.snapshot();
        } catch (Exception error) {
            message("无法读取连接配置，请重新保存 Key");
            return;
        }
        String source = draft;
        long request = ++generation;
        busy = true;
        int[] settings = style.clone();
        String target = LANGUAGES[language];
        message("正在生成…");
        pending = network.submit(() -> {
            try {
                String result = AiClient.rewrite(connection, source, settings, target);
                main.post(() -> {
                    if (request != generation) return;
                    busy = false;
                    if (!targetValid()) {
                        reset();
                        render();
                        message("选区已变化，请重新选中文字后生成");
                        return;
                    }
                    output = result;
                    preview.setText(result);
                    message("生成完成，确认后填入");
                });
            } catch (Exception error) {
                main.post(() -> {
                    if (request != generation) return;
                    busy = false;
                    message(error instanceof java.io.IOException || error instanceof IllegalArgumentException
                            ? "生成失败：" + error.getLocalizedMessage() : "未收到可用结果，请检查接口和模型");
                });
            }
        });
    }

    private void insert() {
        if (busy || recognizer != null) { message("请等待处理结束"); return; }
        String value = output.isEmpty() ? draft : output;
        if (value.isEmpty()) { message("请先听写或读取选区"); return; }
        if (!targetValid()) { reset(); render(); message("输入位置已改变，请重新读取"); return; }
        InputConnection ic = getCurrentInputConnection();
        if (ic != null && ic.commitText(value, 1)) { reset(); render(); message("已填入"); }
        else message("当前应用拒绝写入");
    }

    private void listen() {
        if (recognizer != null) { recognizer.stopListening(); return; }
        if (!allowed()) return;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            message("请打开随言应用，点「允许语音输入」");
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            message("手机未提供系统语音识别，可使用常用输入法听写后选中改写");
            return;
        }
        reset();
        if (!anchor()) return;
        long request = generation;
        try {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this);
            recognizer.setRecognitionListener(new RecognitionListener() {
                private boolean current() { return request == generation && recognizer != null; }
                public void onReadyForSpeech(Bundle params) { if (current()) message("请讲话…"); }
                public void onBeginningOfSpeech() {}
                public void onRmsChanged(float level) {}
                public void onBufferReceived(byte[] data) {}
                public void onEndOfSpeech() { if (current()) message("正在识别…"); }
                public void onEvent(int event, Bundle params) {}
                public void onPartialResults(Bundle params) {}
                public void onError(int error) {
                    if (!current()) return;
                    stopRecognizer();
                    render();
                    message("听写失败（" + error + "），请检查语音服务、网络或麦克风");
                }
                public void onResults(Bundle params) {
                    if (!current()) return;
                    stopRecognizer();
                    ArrayList<String> results = params.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (!targetValid() || results == null || results.isEmpty()) { reset(); render(); return; }
                    String text = results.get(0);
                    if (text == null || text.trim().isEmpty() || text.length() > TEXT_LIMIT) {
                        render();
                        message("结果为空或过长，请重新听写");
                        return;
                    }
                    draft = text;
                    if (directDictation) {
                        directDictation = false;
                        insert();
                        return;
                    }
                    render();
                    message("听写完成，可直接填入或生成润色结果");
                }
            });
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN");
            recognizer.startListening(intent);
            if (keyboardMode.panel() == KeyboardMode.Panel.AI && record != null) record.setText("结束听写");
            message("正在启动语音服务…");
        } catch (RuntimeException error) {
            stopRecognizer();
            render();
            message("无法启动系统语音服务");
        }
    }

    private void message(String text) {
        if (keyboardMode.panel() == KeyboardMode.Panel.AI && feedback != null) feedback.setText(text);
        else if (keyboardStatus != null) {
            keyboardStatus.setText(text);
            keyboardStatus.setVisibility(View.VISIBLE);
        }
    }
}
