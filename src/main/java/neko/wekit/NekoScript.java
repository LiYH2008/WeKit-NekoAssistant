package neko.wekit;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/** BeanShell 入口通过公开方法连接脚本引擎和独立 Java 实现。 */
public final class NekoScript {
    static final String COMMAND = "/猫娘设置";
    private static final String TAG = "WeKitNeko";
    private static final String FOOTER = "com.tencent.mm.pluginsdk.ui.chat.ChatFooter";
    private static final String PARAM = "dev.ujhhgtg.wekit.loader.abc.IHookBridge$IMemberHookParam";

    private final NekoStore store;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<View, String> recipients = new WeakHashMap<>();
    private final NekoSettings settings = new NekoSettings(this);
    private Class<?> footerType;
    private Method readText;
    private Method writeText;
    private Method quoteId;
    private Method recipientMethod;
    private Consumer<Object> observer;
    private volatile State state;
    private volatile boolean active = true;
    private volatile boolean recipientHook;
    private NekoMenu menu;
    private boolean updatingDraft;
    private boolean configurationRecovered;

    public NekoScript(File directory, ClassLoader hostLoader) {
        store = new NekoStore(directory.toPath());
        NekoConfig config;
        try {
            config = store.load();
        } catch (IOException | RuntimeException e) {
            configurationRecovered = true;
            log("配置读取失败，已停用转换");
            config = new NekoConfig();
        }
        state = new State(config);
        try {
            bindFooter(hostLoader);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            log("会话绑定接口不可用，已停用自动转换");
        }
        main.post(() -> {
            if (active) menu = NekoMenu.register(this);
        });
    }

    private void bindFooter(ClassLoader hostLoader) throws ReflectiveOperationException {
        footerType = hostLoader.loadClass(FOOTER);
        readText = footerType.getMethod("getLastText");
        writeText = footerType.getMethod("setLastText", String.class);
        quoteId = footerType.getMethod("getLastQuoteMsgId");
        Class<?> param = getClass().getClassLoader().loadClass(PARAM);
        Method getOwner = param.getMethod("getThisObject");
        Method getArgs = param.getMethod("getArgs");
        Method getThrowable = param.getMethod("getThrowable");
        Method candidate = null;
        for (Method method : footerType.getDeclaredMethods()) {
            if (!method.getName().equals("setUserName") || method.getParameterCount() == 0
                    || method.getParameterTypes()[0] != String.class) continue;
            if (candidate != null) throw new NoSuchMethodException("ambiguous setUserName");
            candidate = method;
        }
        if (candidate == null) throw new NoSuchMethodException("ChatFooter.setUserName");
        observer = event -> {
            if (!active) return;
            try {
                if (getThrowable.invoke(event) != null) return;
                View footer = (View) getOwner.invoke(event);
                String id = (String) ((Object[]) getArgs.invoke(event))[0];
                synchronized (recipients) {
                    if (NekoConfig.validChat(id)) recipients.put(footer, id);
                    else recipients.remove(footer);
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                recipientHook = false;
            }
        };
        recipientMethod = candidate;
    }

    public Method recipientMethod() {
        return recipientMethod;
    }

    public Consumer<Object> recipientObserver() {
        return observer;
    }

    public void recipientHookInstalled() {
        recipientHook = true;
    }

    public boolean needsCallback(String text) {
        return active && (COMMAND.equals(text) || recipientHook && state.config.enabled);
    }

    public boolean onSendClick(Activity activity, String text, String currentId) {
        if (!active || updatingDraft) return false;
        boolean settingsCommand = COMMAND.equals(text);
        try {
            if (!usable(activity)) return settingsCommand;
            State snapshot = state;
            if (!settingsCommand && (!activity.hasWindowFocus() || !recipientHook || !snapshot.config.appliesTo(currentId)
                    || NekoEngine.skip(text))) return false;
            View[] candidate = new View[1];
            if (footerType != null && findFooter(activity.getWindow().getDecorView(), candidate)) {
                View footer = candidate[0];
                if (footer != null && text.equals(readText.invoke(footer))) {
                    String bound = recipientFor(footer);
                    boolean plain = (Long) quoteId.invoke(footer) == 0L;
                    if (settingsCommand) {
                        openSettings(activity, currentId != null && currentId.equals(bound) ? bound : null);
                        if (plain) updateDraft(footer, text, "");
                    } else if (plain && currentId.equals(bound)) {
                        String changed = snapshot.engine.convert(text, ThreadLocalRandom.current());
                        if (!changed.equals(text) && active && text.equals(readText.invoke(footer))) {
                            updateDraft(footer, text, changed);
                        }
                    }
                    return settingsCommand;
                }
            }
            if (settingsCommand) openSettings(activity, null);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            log("发送前处理未完成");
        }
        return settingsCommand;
    }

    private void updateDraft(View footer, String original, String updated) throws ReflectiveOperationException {
        updatingDraft = true;
        try {
            writeText.invoke(footer, updated);
            if (!updated.equals(readText.invoke(footer))) writeText.invoke(footer, original);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            try {
                writeText.invoke(footer, original);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                log("输入框回退失败");
            }
            throw e;
        } finally {
            updatingDraft = false;
        }
    }

    private boolean findFooter(View view, View[] candidate) {
        if (!view.isShown()) return true;
        if (footerType.isInstance(view)) {
            if (candidate[0] != null) return false;
            candidate[0] = view;
        } else if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (!findFooter(group.getChildAt(i), candidate)) return false;
            }
        }
        return true;
    }

    String recipientFor(Object footer) {
        synchronized (recipients) {
            return recipients.get(footer);
        }
    }

    void openSettings(Activity activity, String id) {
        if (active && usable(activity)) settings.open(activity, id);
    }

    private static boolean usable(Activity activity) {
        return Looper.myLooper() == Looper.getMainLooper()
                && activity != null && !activity.isFinishing() && !activity.isDestroyed();
    }

    NekoConfig config() {
        return state.config.copy();
    }

    void save(NekoConfig proposed) throws IOException {
        if (!active) throw new IOException("脚本已卸载");
        NekoConfig copy = proposed.copy();
        NekoConfig.validate(copy);
        State next = new State(copy);
        store.save(copy);
        state = next;
        configurationRecovered = false;
    }

    String status() {
        if (configurationRecovered) return "配置读取失败，当前已停用。保存设置可重建配置。";
        if (!recipientHook) return "会话绑定未就绪，自动转换暂停。可继续预览与编辑。";
        return "若聊天已打开，请退出后重新进入该会话。";
    }

    public void close() {
        active = false;
        synchronized (recipients) {
            recipients.clear();
        }
        main.post(() -> {
            settings.close();
            if (menu != null) menu.close();
            menu = null;
        });
    }

    static void log(String message) {
        Log.w(TAG, message);
    }

    static void toast(Activity activity, String message) {
        Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
    }

    private static final class State {
        final NekoConfig config;
        final NekoEngine engine;

        State(NekoConfig config) {
            this.config = config;
            this.engine = new NekoEngine(config);
        }
    }
}
