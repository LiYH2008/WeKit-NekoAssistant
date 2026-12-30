package neko.wekit;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collections;

/** 原生菜单 API 目前属于 WeKit 内部 ABI，缺失时由本地设置指令接管。 */
final class NekoMenu {
    private static final String API = "dev.ujhhgtg.wekit.features.api.ui.WeChatInputBarMenuApi";
    private final Object owner;
    private final Object provider;
    private final Method remove;

    private NekoMenu(Object owner, Object provider, Method remove) {
        this.owner = owner;
        this.provider = provider;
        this.remove = remove;
    }

    static NekoMenu register(NekoScript script) {
        try {
            ClassLoader loader = NekoMenu.class.getClassLoader();
            Class<?> api = loader.loadClass(API);
            Class<?> providerType = loader.loadClass(API + "$IActionItemsProvider");
            Class<?> actionType = loader.loadClass(API + "$ActionItem");
            Class<?> imageVector = loader.loadClass("androidx.compose.ui.graphics.vector.ImageVector");
            Class<?> fn2 = loader.loadClass("kotlin.jvm.functions.Function2");
            Object unit = loader.loadClass("kotlin.Unit").getField("INSTANCE").get(null);
            Object owner = api.getField("INSTANCE").get(null);
            Class<?> extension = loader.loadClass("dev.ujhhgtg.wekit.extensions.ScriptDepsPack");
            Object icon = extension.getMethod("getIcon").invoke(extension.getField("INSTANCE").get(null));
            Object supported = proxy(fn2, "invoke", args -> activity((Context) args[0]) != null);
            Object click = proxy(fn2, "invoke", args -> {
                script.openSettings(activity((Context) args[0]), script.recipientFor(args[1]));
                return unit;
            });
            Object item = actionType.getConstructor(String.class, imageVector, String.class,
                    fn2, fn2, fn2).newInstance("neko_assistant.settings", icon, "猫娘化助手",
                    supported, click, null);
            Object provider = proxy(providerType, "getActionItems", args -> Collections.singletonList(item));
            Method remove = api.getMethod("removeProvider", providerType);
            api.getMethod("addProvider", providerType).invoke(owner, provider);
            return new NekoMenu(owner, provider, remove);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            NekoScript.log("输入栏菜单接口不可用，可使用 /猫娘设置");
            return null;
        }
    }

    void close() {
        try {
            remove.invoke(owner, provider);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            NekoScript.log("输入栏菜单撤销失败");
        }
    }

    private static Activity activity(Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) return (Activity) context;
            Context base = ((ContextWrapper) context).getBaseContext();
            if (base == context) break;
            context = base;
        }
        return null;
    }

    private interface Call {
        Object invoke(Object[] args);
    }

    private static Object proxy(Class<?> type, String entry, Call action) {
        InvocationHandler handler = (proxy, method, args) -> {
            switch (method.getName()) {
                case "equals": return proxy == args[0];
                case "hashCode": return System.identityHashCode(proxy);
                case "toString": return "NekoAssistant/" + entry;
                default:
                    if (method.getName().equals(entry)) return action.invoke(args);
                    throw new UnsupportedOperationException(method.getName());
            }
        };
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }
}
