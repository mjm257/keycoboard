package dev.suiyan.keyboard;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;

public final class MainActivity extends Activity {
    private record ModelPreset(String name, String endpoint, String model) {}

    private static final ModelPreset[] FREE_MODELS = {
        new ModelPreset("OpenRouter · 免费模型自动选择", "https://openrouter.ai/api/v1", "openrouter/free"),
        new ModelPreset("OpenRouter · Gemma 4 31B 免费版", "https://openrouter.ai/api/v1", "google/gemma-4-31b-it:free"),
        new ModelPreset("Groq · GPT-OSS 20B 免费额度", "https://api.groq.com/openai/v1", "openai/gpt-oss-20b")
    };

    private TextView status;
    private Config config;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        config = new Config(this);
        ScrollView scroll = new ScrollView(this);
        LinearLayout page = Ui.column(this);
        page.setFocusableInTouchMode(true);
        int padding = Ui.dp(this, 18);
        page.setPadding(padding, padding, padding, padding);
        scroll.setBackgroundColor(Ui.BG);
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            scroll.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets bars = insets.getInsets(android.view.WindowInsets.Type.systemBars()
                        | android.view.WindowInsets.Type.ime());
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return insets;
            });
        }
        scroll.addView(page);
        setContentView(scroll);

        page.addView(Ui.title(this, "随言 AI 键盘", 29));
        LinearLayout start = Ui.card(this);
        page.addView(start);
        start.addView(Ui.title(this, "启用键盘", 19));
        start.addView(Ui.text(this, "先在系统中启用随言，再切换输入法。使用听写时，请允许麦克风权限。", 15, Ui.MUTED));
        LinearLayout buttons = Ui.row(this);
        start.addView(buttons);
        Ui.addButton(buttons, Ui.button(this, "启用输入法", true,
                () -> startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))));
        Ui.addButton(buttons, Ui.button(this, "切换键盘", false,
                () -> getSystemService(InputMethodManager.class).showInputMethodPicker()));
        start.addView(Ui.button(this, "允许语音输入", false, () -> {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                toast("麦克风权限已开启");
            else requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
        }));

        LinearLayout trial = Ui.card(this);
        page.addView(trial);
        trial.addView(Ui.title(this, "试写", 19));
        trial.addView(Ui.text(this, "长按选中下面的文字，在随言键盘点「读取选区」，或直接点「听写」。", 14, Ui.MUTED));
        EditText editor = Ui.field(this, "在这里试用随言键盘", 2);
        editor.setText("材料已经看完了，明天上午我们一起讨论。");
        trial.addView(editor);

        LinearLayout connection = Ui.card(this);
        page.addView(connection);
        connection.addView(Ui.title(this, "连接设置", 19));
        connection.addView(Ui.text(this, "点「生成」会将预览中的原文发给以下服务。听写由手机上的语音服务处理。", 14, Ui.MUTED));
        EditText base = setting(connection, "接口地址", config.base());
        EditText model = setting(connection, "模型名称", config.model());
        EditText key = setting(connection, "API Key", "");
        key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setSaveEnabled(false);
        key.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
        key.setHint(config.hasKey() ? "已保存，留空保留" : "输入服务商提供的 Key");
        status = Ui.text(this, "", 14, Ui.GREEN);
        Button freeModels = Ui.button(this, "选择免费模型", false, () -> chooseFreeModel(base, model, key));
        connection.addView(freeModels, 2);
        connection.addView(status);
        LinearLayout actions = Ui.row(this);
        connection.addView(actions);
        Ui.addButton(actions, Ui.button(this, "保存连接", true, () -> {
            try {
                config.save(base.getText().toString(), model.getText().toString(), key.getText().toString());
                key.setText("");
                key.setHint(config.hasKey() ? "已保存，留空保留" : "输入服务商提供的 Key");
                status.setText("连接配置已保存");
            } catch (Exception error) {
                status.setText(error instanceof IllegalArgumentException ? error.getMessage() : "未能保存，请重试");
            }
        }));
        Ui.addButton(actions, Ui.button(this, "清除 Key", false, () -> {
            config.clearKey();
            key.setText("");
            key.setHint("输入服务商提供的 Key");
            status.setText("Key 已清除");
        }));
    }

    private void chooseFreeModel(EditText base, EditText model, EditText key) {
        String[] labels = new String[FREE_MODELS.length];
        for (int i = 0; i < labels.length; i++) labels[i] = FREE_MODELS[i].name();
        new AlertDialog.Builder(this)
                .setTitle("免费模型")
                .setItems(labels, (dialog, choice) -> {
                    ModelPreset preset = FREE_MODELS[choice];
                    if (!sameEndpoint(base.getText().toString(), preset.endpoint())) key.setText("");
                    base.setText(preset.endpoint());
                    model.setText(preset.model());
                    boolean canReuse = config.hasKey() && sameEndpoint(config.base(), preset.endpoint());
                    key.setHint(canReuse ? "已保存，留空保留" : "输入此服务商的 API Key");
                    status.setText(canReuse
                            ? "已填好模型，可保留已保存的 Key。点保存连接应用。"
                            : "已填好地址和模型。请填写对应服务商的 Key，再保存。");
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private static boolean sameEndpoint(String first, String second) {
        try {
            return Core.endpoint(first).equals(Core.endpoint(second));
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    private EditText setting(LinearLayout parent, String label, String value) {
        parent.addView(Ui.text(this, label, 14, Ui.INK));
        EditText field = Ui.field(this, label, 1);
        field.setSingleLine(true);
        field.setText(value);
        parent.addView(field);
        return field;
    }

    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_SHORT).show(); }
}
