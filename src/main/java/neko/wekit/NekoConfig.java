package neko.wekit;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class NekoConfig {
    static final int MAX_RULES = 48;
    static final int MAX_CHATS = 256;
    static final int MAX_WORDS = 24;

    enum Mode {
        NORMAL("普通猫娘", "喵", "喵呜", "喵呀", "呜喵"),
        SOFT("软萌撒娇", "嘛喵", "软乎喵", "呼噜喵", "喵咪"),
        PROUD("傲娇猫娘", "哼喵", "才没有喵", "勉强算喵", "喵哼"),
        LIGHT("轻度猫娘", "喵", "喵啦"),
        CUSTOM("自定义", "喵");

        final String label;
        final List<String> words;

        Mode(String label, String... words) {
            this.label = label;
            this.words = Collections.unmodifiableList(Arrays.asList(words));
        }
    }

    enum ChatPolicy {
        ON("单独启用"), OFF("单独关闭"), ALLOW("白名单"), BLOCK("黑名单");

        final String label;

        ChatPolicy(String label) {
            this.label = label;
        }
    }

    static final class Rule {
        final String source;
        final List<String> alternatives;
        final int priority;

        Rule(String source, List<String> alternatives, int priority) {
            this.source = source;
            this.alternatives = Collections.unmodifiableList(new ArrayList<>(alternatives));
            this.priority = priority;
        }
    }

    boolean enabled;
    boolean privateChats = true;
    boolean groupChats;
    boolean whitelistOnly;
    Mode mode = Mode.NORMAL;
    int strength = 65;
    String address = "";
    final Map<Mode, List<String>> wordOverrides = new LinkedHashMap<>();
    final List<Rule> rules = new ArrayList<>();
    final Map<String, ChatPolicy> chats = new LinkedHashMap<>();

    NekoConfig copy() {
        NekoConfig result = new NekoConfig();
        result.enabled = enabled;
        result.privateChats = privateChats;
        result.groupChats = groupChats;
        result.whitelistOnly = whitelistOnly;
        result.mode = mode;
        result.strength = strength;
        result.address = address;
        wordOverrides.forEach((key, words) -> result.wordOverrides.put(key, new ArrayList<>(words)));
        result.rules.addAll(rules);
        result.chats.putAll(chats);
        return result;
    }

    List<String> words(Mode selected) {
        return wordOverrides.getOrDefault(selected, selected.words);
    }

    boolean appliesTo(String id) {
        if (!enabled || !validChat(id)) return false;
        ChatPolicy policy = chats.get(id);
        if (policy == ChatPolicy.BLOCK || policy == ChatPolicy.OFF) return false;
        if (policy == ChatPolicy.ALLOW) return true;
        if (whitelistOnly) return false;
        if (policy == ChatPolicy.ON) return true;
        return id.endsWith("@chatroom") ? groupChats : privateChats;
    }

    static boolean validChat(String id) {
        // 仅接受常见私聊标识或群 ID。特殊会话不自动处理。
        return id != null && !id.startsWith("gh_")
                && !Arrays.asList("filehelper", "weixin", "fmessage", "newsapp", "medianote",
                        "floatbottle", "notifymessage", "weixinreminder", "qqmail", "tmessage",
                        "qmessage", "weibo", "officialaccounts", "mphelper", "brandsessionholder")
                    .contains(id)
                && id.matches("[A-Za-z0-9_-]{1,128}(@chatroom)?");
    }

    static void validate(NekoConfig config) {
        if (config.strength < 0 || config.strength > 100 || !singleLine(config.address, 32)) {
            throw new IllegalArgumentException("请检查强度或称呼长度");
        }
        if (config.rules.size() > MAX_RULES || config.chats.size() > MAX_CHATS) {
            throw new IllegalArgumentException("规则或会话数量超出上限");
        }
        for (List<String> words : config.wordOverrides.values()) {
            validateOptions(words, 24);
            for (String word : words) {
                if (!word.codePoints().allMatch(Character::isLetterOrDigit)) {
                    throw new IllegalArgumentException("语气词只接受字母、汉字和数字");
                }
            }
        }
        for (Rule rule : config.rules) {
            if (rule.source.trim().isEmpty() || !singleLine(rule.source, 64)
                    || rule.priority < -100 || rule.priority > 100) {
                throw new IllegalArgumentException("原词需为 1–64 字符，优先级为 -100 至 100");
            }
            validateOptions(rule.alternatives, 96);
        }
        for (String chat : config.chats.keySet()) {
            if (!validChat(chat)) throw new IllegalArgumentException("会话 ID 无效或不受支持");
        }
    }

    private static boolean singleLine(String value, int limit) {
        return value.length() <= limit && value.codePoints().noneMatch(cp ->
                Character.isISOControl(cp) || Character.getType(cp) == Character.LINE_SEPARATOR
                        || Character.getType(cp) == Character.PARAGRAPH_SEPARATOR);
    }

    private static void validateOptions(List<String> options, int limit) {
        if (options.isEmpty() || options.size() > MAX_WORDS) {
            throw new IllegalArgumentException("请填写 1–24 个候选项");
        }
        for (String option : options) {
            if (option.trim().isEmpty() || !singleLine(option, limit)) {
                throw new IllegalArgumentException("候选项必须是单行非空文本，单项最多 " + limit + " 字符");
            }
        }
    }
}
