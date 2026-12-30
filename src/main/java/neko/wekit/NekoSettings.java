package neko.wekit;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

final class NekoSettings {
    private static final int PINK = Color.rgb(151, 36, 84);
    private static final int ROSE = Color.rgb(255, 242, 247);
    private static final int INK = Color.rgb(57, 34, 46);
    private final NekoScript script;
    private AlertDialog dialog;

    NekoSettings(NekoScript script) {
        this.script = script;
    }

    void close() {
        if (dialog != null) dialog.dismiss();
        dialog = null;
    }

    void open(Activity activity, String currentId) {
        new Panel(activity, currentId).home();
    }

    private final class Panel {
        private final Activity activity;
        private final String id;

        Panel(Activity activity, String id) {
            this.activity = activity;
            this.id = id;
        }

        void home() {
            NekoConfig config = script.config();
            LinearLayout body = layout();
            label(body, script.status());
            toggle(body, "自动猫娘化", config.enabled, (next, value) -> next.enabled = value);
            row(body, "模式 · " + config.mode.label, this::modes);
            row(body, "猫娘化强度 · " + config.strength + "%", this::strength);
            row(body, "称呼与词库", this::vocabulary);
            row(body, "会话管理", this::conversations);
            row(body, "转换效果预览", this::preview);
            row(body, "恢复默认配置", this::reset);
            page("猫娘化助手", body, null, null);
        }

        void modes() {
            NekoConfig.Mode[] modes = NekoConfig.Mode.values();
            String[] labels = Arrays.stream(modes).map(mode -> mode.label).toArray(String[]::new);
            show(new AlertDialog.Builder(activity).setTitle("猫娘化模式")
                    .setSingleChoiceItems(labels, script.config().mode.ordinal(), (unused, which) ->
                            apply(next -> next.mode = modes[which], this::home))
                    .setNegativeButton("返回", (unused, which) -> home()));
        }

        void strength() {
            LinearLayout body = layout();
            label(body, "符合条件的句段按此概率添加语气词。词语替换单独生效。");
            TextView value = label(body, script.config().strength + "%");
            value.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            SeekBar slider = new SeekBar(activity);
            slider.setMax(100);
            slider.setProgress(script.config().strength);
            slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                    value.setText(progress + "%");
                }
                @Override public void onStartTrackingTouch(SeekBar bar) {}
                @Override public void onStopTrackingTouch(SeekBar bar) {}
            });
            body.addView(slider);
            page("猫娘化强度", body, this::home,
                    () -> apply(next -> next.strength = slider.getProgress(), this::home));
        }

        void vocabulary() {
            NekoConfig config = script.config();
            LinearLayout body = layout();
            row(body, config.address.isEmpty() ? "自定义称呼" : "自定义称呼 · " + config.address, this::address);
            for (NekoConfig.Mode mode : NekoConfig.Mode.values()) {
                row(body, mode.label + "词库 · " + config.words(mode).size() + " 项", () -> words(mode));
            }
            row(body, "词语替换规则 · " + config.rules.size() + " 条", this::rules);
            page("称呼与词库", body, this::home, null);
        }

        void address() {
            LinearLayout body = layout();
            label(body, "将「你」替换为指定称呼。留空停用，自定义替换规则优先。");
            EditText input = input(body, "称呼", script.config().address, false);
            page("自定义称呼", body, this::vocabulary,
                    () -> apply(next -> next.address = value(input), this::vocabulary));
        }

        void words(NekoConfig.Mode mode) {
            LinearLayout body = layout();
            label(body, "每行一个语气词，发送时等概率抽取。");
            EditText input = input(body, "每行一个语气词", String.join("\n", script.config().words(mode)), true);
            row(body, "恢复此模式的预设词库",
                    () -> apply(next -> next.wordOverrides.remove(mode), this::vocabulary));
            page(mode.label + "词库", body, this::vocabulary,
                    () -> apply(next -> next.wordOverrides.put(mode, lines(input)), this::vocabulary));
        }

        void rules() {
            LinearLayout body = layout();
            List<NekoConfig.Rule> rules = script.config().rules;
            row(body, "新增替换规则", () -> rule(-1));
            for (int i = 0; i < rules.size(); i++) {
                int index = i;
                NekoConfig.Rule entry = rules.get(i);
                row(body, entry.source + " → " + entry.alternatives.get(0) + " · " + entry.priority,
                        () -> rule(index));
            }
            page("词语替换规则", body, this::vocabulary, null);
        }

        void rule(int index) {
            LinearLayout body = layout();
            NekoConfig.Rule entry = index < 0 ? null : script.config().rules.get(index);
            label(body, "同一位置按优先级、原词长度和规则顺序选取。多行候选等概率抽取。");
            EditText source = input(body, "原词", entry == null ? "" : entry.source, false);
            EditText target = input(body, "每行一个替换结果",
                    entry == null ? "" : String.join("\n", entry.alternatives), true);
            EditText priority = input(body, "优先级 -100 至 100",
                    entry == null ? "0" : Integer.toString(entry.priority), false);
            if (entry != null) row(body, "删除这条规则", () -> apply(next -> next.rules.remove(index), this::rules));
            page(entry == null ? "新增规则" : "编辑规则", body, this::rules, () -> {
                int rank;
                try {
                    rank = Integer.parseInt(value(priority));
                } catch (NumberFormatException e) {
                    NekoScript.toast(activity, "请输入整数优先级");
                    return;
                }
                NekoConfig.Rule edited = new NekoConfig.Rule(value(source), lines(target), rank);
                apply(next -> {
                    if (index < 0) next.rules.add(edited);
                    else next.rules.set(index, edited);
                }, this::rules);
            });
        }

        void conversations() {
            NekoConfig config = script.config();
            LinearLayout body = layout();
            toggle(body, "默认处理私聊", config.privateChats, (next, value) -> next.privateChats = value);
            toggle(body, "默认处理群聊", config.groupChats, (next, value) -> next.groupChats = value);
            toggle(body, "仅处理白名单", config.whitelistOnly, (next, value) -> next.whitelistOnly = value);
            if (id != null) row(body, "管理当前会话", () -> chat(id));
            row(body, "按会话 ID 添加", () -> chat(null));
            config.chats.forEach((chat, policy) -> row(body, chat + " · " + policy.label, () -> chat(chat)));
            page("会话管理", body, this::home, null);
        }

        void chat(String selected) {
            LinearLayout body = layout();
            label(body, "白名单覆盖私聊和群聊默认开关。仅白名单模式下，请用白名单启用指定会话。");
            EditText input = input(body, "好友 wxid 或群 ID", selected == null ? "" : selected, false);
            input.setEnabled(selected == null);
            NekoConfig.ChatPolicy current = script.config().chats.get(selected);
            for (NekoConfig.ChatPolicy policy : NekoConfig.ChatPolicy.values()) {
                row(body, policy.label + (policy == current ? " ✓" : ""),
                        () -> apply(next -> next.chats.put(value(input), policy), this::conversations));
            }
            if (current != null) row(body, "移除单独设置",
                    () -> apply(next -> next.chats.remove(selected), this::conversations));
            page("会话规则", body, this::conversations, null);
        }

        void preview() {
            LinearLayout body = layout();
            EditText input = input(body, "输入测试文本", "今天见到你很开心！\nSee you tomorrow 😺", true);
            TextView output = label(body, "");
            output.setTextIsSelectable(true);
            Runnable render = () -> {
                String before = input.getText().toString();
                String after = new NekoEngine(script.config()).convert(before, ThreadLocalRandom.current());
                output.setText(before.equals(after) ? "原样保留\n" + after : after);
            };
            row(body, "生成预览", render);
            render.run();
            page("转换效果预览", body, this::home, null);
        }

        void reset() {
            show(new AlertDialog.Builder(activity).setTitle("恢复默认配置")
                    .setMessage("将清空自定义词库、称呼、规则和会话设置，并关闭自动转换。")
                    .setNegativeButton("取消", (unused, which) -> home())
                    .setPositiveButton("恢复", (unused, which) -> {
                        save(new NekoConfig());
                        home();
                    }));
        }

        private void apply(Consumer<NekoConfig> change, Runnable done) {
            NekoConfig next = script.config();
            change.accept(next);
            if (save(next)) done.run();
        }

        private boolean save(NekoConfig config) {
            try {
                script.save(config);
                return true;
            } catch (IllegalArgumentException e) {
                NekoScript.toast(activity, e.getMessage());
            } catch (IOException | SecurityException e) {
                NekoScript.toast(activity, "设置保存失败，请检查脚本目录是否可写");
            }
            return false;
        }

        private void page(String title, LinearLayout body, Runnable back, Runnable save) {
            ScrollView scroll = new ScrollView(activity);
            scroll.addView(body);
            AlertDialog.Builder builder = new AlertDialog.Builder(activity).setTitle(title).setView(scroll);
            if (back != null) builder.setNegativeButton("返回", (unused, which) -> back.run());
            if (back == null || save != null) builder.setPositiveButton(save == null ? "完成" : "保存", null);
            AlertDialog shown = show(builder);
            if (save != null) shown.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> save.run());
        }

        private LinearLayout layout() {
            LinearLayout body = new LinearLayout(activity);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setBackgroundColor(ROSE);
            body.setPadding(dp(body, 20), dp(body, 12), dp(body, 20), dp(body, 12));
            return body;
        }

        private void toggle(LinearLayout body, String name, boolean checked, Change change) {
            Switch toggle = new Switch(activity);
            toggle.setText(name);
            toggle.setTextColor(INK);
            toggle.setMinHeight(dp(toggle, 48));
            toggle.setChecked(checked);
            toggle.setOnClickListener(view -> {
                NekoConfig next = script.config();
                change.set(next, toggle.isChecked());
                if (!save(next)) toggle.setChecked(!toggle.isChecked());
            });
            body.addView(toggle);
        }

        private void row(LinearLayout body, String title, Runnable action) {
            Button button = new Button(activity);
            button.setAllCaps(false);
            button.setTextColor(PINK);
            button.setText(title);
            button.setOnClickListener(view -> action.run());
            body.addView(button);
        }

        private TextView label(LinearLayout body, String value) {
            TextView text = new TextView(activity);
            text.setText(value);
            text.setTextColor(INK);
            text.setTextSize(14);
            text.setPadding(0, dp(text, 8), 0, dp(text, 8));
            body.addView(text);
            return text;
        }

        private EditText input(LinearLayout body, String hint, String value, boolean multi) {
            EditText edit = new EditText(activity);
            edit.setTextColor(INK);
            edit.setHintTextColor(PINK);
            edit.setHint(hint);
            edit.setSingleLine(!multi);
            if (multi) edit.setMinLines(3);
            edit.setText(value);
            body.addView(edit);
            return edit;
        }
    }

    private AlertDialog show(AlertDialog.Builder builder) {
        close();
        AlertDialog shown = builder.show();
        dialog = shown;
        shown.setOnDismissListener(unused -> {
            if (dialog == shown) dialog = null;
        });
        for (int button : new int[]{AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE}) {
            if (dialog.getButton(button) != null) dialog.getButton(button).setTextColor(PINK);
        }
        return dialog;
    }

    private interface Change {
        void set(NekoConfig config, boolean value);
    }

    private static String value(EditText edit) {
        return edit.getText().toString().trim();
    }

    private static List<String> lines(EditText edit) {
        LinkedHashSet<String> values = new LinkedHashSet<>();
        for (String line : edit.getText().toString().split("\\R")) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty()) values.add(trimmed);
        }
        return new ArrayList<>(values);
    }

    private static int dp(View view, int value) {
        return Math.round(value * view.getResources().getDisplayMetrics().density);
    }
}
