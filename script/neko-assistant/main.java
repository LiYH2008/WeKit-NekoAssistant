import neko.wekit.NekoScript;

// 此文件由 WeKit 的 BeanShell 解释，主体由同目录的 Java DEX 提供。
nekoRuntime = null;
nekoRecipientHook = null;

void onLoad() {
    loadDex("neko.dex");
    nekoRuntime = new NekoScript(pluginDir, hostLoader);
    try {
        if (nekoRuntime.recipientMethod() != null) {
            nekoRecipientHook = hookAfter(nekoRuntime.recipientMethod(), nekoRuntime.recipientObserver());
            if (nekoRecipientHook != null) nekoRuntime.recipientHookInstalled();
        }
    } catch (Throwable ignored) {
        android.util.Log.w("WeKitNeko", "会话绑定注册失败");
    }
}

// JavaEngine 直接读取 BshMethod 的返回对象，需要装箱的 Boolean。
Boolean onClickSendBtn(String text) {
    if (nekoRuntime == null || !nekoRuntime.needsCallback(text)) return Boolean.FALSE;
    try {
        return Boolean.valueOf(nekoRuntime.onSendClick(getTopActivity(), text, getTargetTalker()));
    } catch (Throwable ignored) {
        return Boolean.valueOf("/猫娘设置".equals(text));
    }
}

void onUnload() {
    if (nekoRuntime != null) nekoRuntime.close();
    if (nekoRecipientHook != null) unhook(nekoRecipientHook);
    nekoRuntime = null;
    nekoRecipientHook = null;
}
