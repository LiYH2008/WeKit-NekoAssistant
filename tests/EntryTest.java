package neko.wekit;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

/** 在桌面解释器中替换 Android 实现，检查真实入口的调用形状。 */
public final class EntryTest {
    public static void main(String[] args) throws Exception {
        Class<?> bsh = Class.forName("bsh.Interpreter");
        Object interpreter = bsh.getConstructor().newInstance();
        Method eval = bsh.getMethod("eval", String.class);
        Method set = bsh.getMethod("set", String.class, Object.class);
        set.invoke(interpreter, "hostLoader", EntryTest.class.getClassLoader());
        set.invoke(interpreter, "pluginDir", new java.io.File("."));
        String fakeApis = "unhooked = false;"
                + "void loadDex(String path) { if (!\"neko.dex\".equals(path)) throw new Exception(); }"
                + "Object hookAfter(Object method, Object listener) { return listener; }"
                + "Object getTopActivity() { return null; }"
                + "String getTargetTalker() { return \"wxid_test\"; }"
                + "void unhook(Object handle) { unhooked = true; }";
        String source = new String(Files.readAllBytes(Paths.get(args[0])), StandardCharsets.UTF_8);
        String entry = source.replace("import neko.wekit.NekoScript;", "import neko.wekit.EntryTest.FakeScript;")
                .replace("new NekoScript(", "new FakeScript(");
        eval.invoke(interpreter, fakeApis + "\n" + entry);
        eq(false, click(bsh, interpreter, "hello"));
        eval.invoke(interpreter, "onLoad();");
        eq(true, FakeScript.hooked);
        eq(false, click(bsh, interpreter, "hello"));
        eq(true, click(bsh, interpreter, "/猫娘设置"));
        eval.invoke(interpreter, "onUnload();");
        eq(false, click(bsh, interpreter, "/猫娘设置"));
        eq(true, FakeScript.closed);
        eq(true, eval.invoke(interpreter, "return unhooked;"));
        System.out.println("PASS  BeanShell entry simulation: 7 checks");
    }

    private static Object click(Class<?> interpreterType, Object interpreter, String text) throws Exception {
        Object namespace = interpreterType.getMethod("getNameSpace").invoke(interpreter);
        Object method = namespace.getClass().getMethod("getMethod", String.class, Class[].class)
                .invoke(namespace, "onClickSendBtn", new Class<?>[]{String.class});
        return method.getClass().getMethod("invoke", Object[].class, interpreterType)
                .invoke(method, new Object[]{text}, interpreter);
    }

    private static void eq(boolean expected, Object actual) {
        if (!Boolean.valueOf(expected).equals(actual)) throw new AssertionError("入口返回值异常: " + actual);
    }

    public static final class FakeScript {
        static boolean closed;
        static boolean hooked;
        public FakeScript(java.io.File dir, ClassLoader loader) {}
        public Object recipientMethod() { return this; }
        public Object recipientObserver() { return this; }
        public void recipientHookInstalled() { hooked = true; }
        public boolean needsCallback(String text) { return true; }
        public boolean onSendClick(Object activity, String text, String talker) {
            return "/猫娘设置".equals(text) && "wxid_test".equals(talker);
        }
        public void close() { closed = true; }
    }
}
