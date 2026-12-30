package neko.wekit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.Objects;
import java.util.Random;

public final class NekoTest {
    private static int checks;

    public static void main(String[] args) throws Exception {
        modes();
        protection();
        rules();
        sessions();
        persistence();
        System.out.println("PASS  JVM engine, policies and persistence: " + checks + " checks");
    }

    private static void modes() {
        NekoConfig c = fixed();
        eq("中文", "收到喵！", convert(c, "收到！"));
        eq("英文", "Hello 喵!", convert(c, "Hello!"));
        eq("多句与换行", "早安喵！  晚安喵。\r\n\nHello 喵!", convert(c, "早安！  晚安。\r\n\nHello!"));
        eq("缩写和小数", "Ask Dr. Li 喵. 版本 1.2 喵。", convert(c, "Ask Dr. Li. 版本 1.2。"));
        eq("已有语气词", "收到喵呜！", convert(c, "收到喵呜！"));
        eq("其他模式词", "收到才没有喵！", convert(c, "收到才没有喵！"));
        eq("已处理和新句混合", "收到喵呀！好哒喵！", convert(c, "收到喵呀！好哒！"));
        eq("英文词边界", "surnameow 喵!", convert(c, "surnameow!"));
        eq("英文猫语", "little meow!", convert(c, "little meow!"));
        eq("表情和引号", "「你好喵😸！」", convert(c, "「你好😸！」"));
        eq("Emoji 序列", "太好喵 👩🏽‍💻 🇨🇳 1️⃣", convert(c, "太好 👩🏽‍💻 🇨🇳 1️⃣"));
        eq("Emoji 前去重", "太好喵 👩🏽‍💻 🇨🇳 1️⃣", convert(c, "太好喵 👩🏽‍💻 🇨🇳 1️⃣"));
        eq("键帽不单独处理", "1️⃣！早上好喵！", convert(c, "1️⃣！早上好！"));
        eq("特殊标点", "太好喵？！……\u2028很棒喵～  ", convert(c, "太好？！……\u2028很棒～  "));
        c.mode = NekoConfig.Mode.LIGHT;
        c.wordOverrides.put(c.mode, Collections.singletonList("喵啦"));
        eq("轻度末句", "好！\n都好喵啦。", convert(c, "好！\n都好。"));
        eq("轻度末句去重", "好！\n都好喵啦。", convert(c, "好！\n都好喵啦。"));
        c.mode = NekoConfig.Mode.SOFT;
        c.wordOverrides.put(c.mode, Collections.singletonList("软乎喵"));
        eq("软萌分句", "来吃饭软乎喵，菜好啦软乎喵。", convert(c, "来吃饭，菜好啦。"));
        c.mode = NekoConfig.Mode.PROUD;
        c.wordOverrides.put(c.mode, Collections.singletonList("哼喵"));
        eq("傲娇首句", "还好哼喵！没事。\n行吧哼喵！再见。", convert(c, "还好！没事。\n行吧！再见。"));
        eq("傲娇首句去重", "还好哼喵！没事。", convert(c, "还好哼喵！没事。"));
        c.mode = NekoConfig.Mode.CUSTOM;
        c.wordOverrides.put(c.mode, Arrays.asList("米呜", "呼噜"));
        eq("自定义去重", "晚安米呜。", convert(c, "晚安米呜。"));
        eq("随机语气词", "晚安米呜。", convert(c, "晚安。"));
        c.strength = 0;
        eq("0% 不加词", "晚安。", convert(c, "晚安。"));
        c.strength = 50;
        NekoEngine engine = new NekoEngine(c);
        Random random = new Random(272);
        int changed = 0;
        for (int i = 0; i < 1000; i++) if (!"你好".equals(engine.convert("你好", random))) changed++;
        check(changed >= 450 && changed <= 550, "50% 概率分布");
    }

    private static void protection() {
        NekoConfig c = fixed();
        for (String value : Arrays.asList(null, "", " \n\t ", "😀🤍👨‍👩‍👧‍👦", "1️⃣", "##！？",
                " https://example.com/世界 ", "请看www.example.com", "链接example.org", "104.0.0.1:8080",
                "git status", "/猫娘设置", "!help", "$ uptime", "sudo ls", "／help", "测试\nadb shell",
                "测试 " + (char) 96 + "x + y" + (char) 96, "def hello():\n    pass", "x=3",
                "console.log(x);", "<msg><appmsg>信息</appmsg></msg>", "{\"id\":1}", "C:\\test",
                "@朋友 晚好", "[AtWx=test] 收到", "[微信红包]请查收", "[文件]内容", "[转账]内容",
                "坏控制字符\u0001", "坏代理项\uD83D")) {
            eq("受保护文本 " + checks, value, convert(c, value));
        }
        String max = repeat("甲", NekoEngine.MAX_TEXT);
        eq("输出超长", max, convert(c, max));
        String oversized = repeat("😀", NekoEngine.MAX_TEXT);
        eq("输入超长", oversized, convert(c, oversized));
        String nearly = repeat("甲", NekoEngine.MAX_TEXT - 2);
        eq("接近上限", nearly + "喵！", convert(c, nearly + "！"));
    }

    private static void rules() {
        NekoConfig c = fixed();
        c.strength = 0;
        c.address = "旅伴";
        c.rules.add(rule("今天", 1, "今日"));
        c.rules.add(rule("今天见", 1, "刚碰见"));
        c.rules.add(rule("今天见", 1, "较晚的同级规则"));
        c.rules.add(rule("刚碰见", 50, "递归产生的文本"));
        c.rules.add(rule("cat", 1, "猫"));
        eq("最长优先、同级保序、不递归", "刚碰见旅伴和猫。", convert(c, "今天见你和cat。"));
        eq("独立英文单词", "scat 猫 猫咪", convert(c, "scat cat cat咪"));
        c.rules.add(rule("今天", 7, "优先"));
        eq("数字优先级", "优先见你们。", convert(c, "今天见你们。"));
        c.rules.add(rule("你", 0, "客人"));
        eq("规则覆盖称呼", "客人真棒!", convert(c, "你真棒!"));
        c.rules.add(rule("行", 0, "甲", "乙"));
        eq("随机候选", "乙", convert(c, "行"));
        c.rules.add(rule("捷径", 0, "/help"));
        eq("跳过替换生成的命令", "捷径", convert(c, "捷径"));
        c.rules.add(rule("星", 0, repeat("甲", 96)));
        String many = repeat("星", 55);
        eq("替换扩张回退", many, convert(c, many));
        c.rules.add(rule("👩", 0, "小猫"));
        eq("替换保留完整 ZWJ 序列", "晚安👩🏽‍💻 小猫", convert(c, "晚安👩🏽‍💻 👩"));
        c.rules.add(rule("🇨", 0, "甲"));
        eq("替换保留完整旗帜", "晚安🇨🇳", convert(c, "晚安🇨🇳"));
    }

    private static void sessions() {
        NekoConfig c = new NekoConfig();
        String friend = "wxid_alice", group = "42@chatroom";
        check(!c.appliesTo(friend), "总开关默认关闭");
        c.enabled = true;
        check(c.appliesTo(friend) && !c.appliesTo(group), "私聊默认开，群默认关");
        c.chats.put(group, NekoConfig.ChatPolicy.ON);
        check(c.appliesTo(group), "群单独启用");
        c.chats.put(friend, NekoConfig.ChatPolicy.BLOCK);
        check(!c.appliesTo(friend), "黑名单");
        c.whitelistOnly = true;
        check(!c.appliesTo(group), "普通启用不进入仅白名单");
        c.chats.put(group, NekoConfig.ChatPolicy.ALLOW);
        check(c.appliesTo(group), "白名单覆盖群默认");
        c.chats.put(group, NekoConfig.ChatPolicy.OFF);
        check(!c.appliesTo(group), "单独关闭");
        c.chats.put(group, NekoConfig.ChatPolicy.ALLOW);
        c.enabled = false;
        check(!c.appliesTo(group), "总开关覆盖白名单");
        c.enabled = true;
        check(!c.appliesTo("gh_aabbcc") && !c.appliesTo("filehelper")
                && !c.appliesTo("some@openim") && !c.appliesTo(null), "跳过系统与异常会话");
    }

    private static void persistence() throws IOException {
        Path directory = Files.createTempDirectory("neko-test-");
        Path file = directory.resolve("neko-settings.properties");
        try {
            NekoStore store = new NekoStore(directory);
            check(!store.load().enabled, "首次加载默认");
            NekoConfig c = fixed();
            c.enabled = true;
            c.mode = NekoConfig.Mode.CUSTOM;
            c.wordOverrides.put(c.mode, Arrays.asList("小猫音", "爪喵"));
            c.address = "旅伴";
            c.chats.put("wxid_alice", NekoConfig.ChatPolicy.OFF);
            c.chats.put("42@chatroom", NekoConfig.ChatPolicy.ALLOW);
            c.rules.add(rule("等等", -3, "稍候", "稍微等一下"));
            store.save(c);
            NekoConfig restored = store.load();
            eq("词库持久化", c.words(c.mode), restored.words(restored.mode));
            eq("称呼持久化", c.address, restored.address);
            eq("规则持久化", c.rules.get(0).alternatives, restored.rules.get(0).alternatives);
            eq("优先级持久化", -3, restored.rules.get(0).priority);
            check(restored.appliesTo("42@chatroom") && !restored.appliesTo("wxid_alice"), "会话持久化");
            c.strength = 101;
            try {
                store.save(c);
                throw new AssertionError("非法值被保存");
            } catch (IllegalArgumentException expected) {
                eq("失败保存保留前值", 100, store.load().strength);
            }
            store.save(new NekoConfig());
            restored = store.load();
            check(!restored.enabled && restored.chats.isEmpty() && restored.rules.isEmpty()
                    && restored.wordOverrides.isEmpty() && restored.address.isEmpty(), "恢复默认配置");
            Files.write(file, Collections.singletonList("schema=broken"), StandardCharsets.UTF_8);
            try {
                store.load();
                throw new AssertionError("未知配置格式被读取");
            } catch (IOException expected) {
                checks++;
            }
        } finally {
            Files.deleteIfExists(file);
            Files.delete(directory);
        }
    }

    private static NekoConfig fixed() {
        NekoConfig c = new NekoConfig();
        c.strength = 100;
        c.wordOverrides.put(c.mode, Collections.singletonList("喵"));
        return c;
    }

    private static NekoConfig.Rule rule(String source, int priority, String... candidates) {
        return new NekoConfig.Rule(source, Arrays.asList(candidates), priority);
    }

    private static String convert(NekoConfig c, String text) {
        return new NekoEngine(c).convert(text, new Random(42));
    }

    private static String repeat(String piece, int times) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < times; i++) text.append(piece);
        return text.toString();
    }

    private static void eq(String label, Object expected, Object actual) {
        check(Objects.equals(expected, actual), label + "\n预期: " + expected + "\n实际: " + actual);
    }

    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
        checks++;
    }
}
