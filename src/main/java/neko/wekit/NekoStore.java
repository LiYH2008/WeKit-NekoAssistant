package neko.wekit;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

final class NekoStore {
    private final Path file;

    NekoStore(Path directory) {
        file = directory.resolve("neko-settings.properties");
    }

    NekoConfig load() throws IOException {
        NekoConfig config = new NekoConfig();
        if (Files.notExists(file)) return config;
        if (Files.size(file) > 1024 * 1024) throw new IOException("配置文件超出大小上限");
        Properties props = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            props.load(reader);
        }
        if (!"1".equals(props.getProperty("schema"))) throw new IOException("不支持的配置格式");
        config.enabled = flag(props, "enabled");
        config.privateChats = flag(props, "private");
        config.groupChats = flag(props, "groups");
        config.whitelistOnly = flag(props, "whitelistOnly");
        config.mode = NekoConfig.Mode.valueOf(required(props, "mode"));
        config.strength = Integer.parseInt(required(props, "strength"));
        config.address = required(props, "address");
        for (NekoConfig.Mode mode : NekoConfig.Mode.values()) {
            String prefix = "words." + mode.name();
            if (props.containsKey(prefix + ".count")) config.wordOverrides.put(mode, readList(props, prefix));
        }
        for (int i = 0, count = count(props, "rules", NekoConfig.MAX_RULES); i < count; i++) {
            String key = "rule." + i;
            config.rules.add(new NekoConfig.Rule(required(props, key + ".source"), readList(props, key),
                    Integer.parseInt(required(props, key + ".priority"))));
        }
        for (String key : props.stringPropertyNames()) {
            if (key.startsWith("chat.")) {
                config.chats.put(key.substring(5), NekoConfig.ChatPolicy.valueOf(required(props, key)));
            }
        }
        NekoConfig.validate(config);
        return config;
    }

    void save(NekoConfig config) throws IOException {
        NekoConfig.validate(config);
        Properties props = new Properties();
        props.setProperty("schema", "1");
        props.setProperty("enabled", Boolean.toString(config.enabled));
        props.setProperty("private", Boolean.toString(config.privateChats));
        props.setProperty("groups", Boolean.toString(config.groupChats));
        props.setProperty("whitelistOnly", Boolean.toString(config.whitelistOnly));
        props.setProperty("mode", config.mode.name());
        props.setProperty("strength", Integer.toString(config.strength));
        props.setProperty("address", config.address);
        config.wordOverrides.forEach((mode, words) -> writeList(props, "words." + mode.name(), words));
        props.setProperty("rules.count", Integer.toString(config.rules.size()));
        for (int i = 0; i < config.rules.size(); i++) {
            NekoConfig.Rule rule = config.rules.get(i);
            String key = "rule." + i;
            props.setProperty(key + ".source", rule.source);
            props.setProperty(key + ".priority", Integer.toString(rule.priority));
            writeList(props, key, rule.alternatives);
        }
        config.chats.forEach((id, policy) -> props.setProperty("chat." + id, policy.name()));
        // 写完临时文件再提交。写入失败时保留上一份设置。
        Path temp = Files.createTempFile(file.getParent(), "neko-settings-", ".tmp");
        try {
            try (Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                props.store(writer, "Neko Assistant");
            }
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static List<String> readList(Properties props, String key) throws IOException {
        int count = count(props, key, NekoConfig.MAX_WORDS);
        List<String> result = new ArrayList<>(count);
        for (int i = 0; i < count; i++) result.add(required(props, key + "." + i));
        return result;
    }

    private static void writeList(Properties props, String key, List<String> values) {
        props.setProperty(key + ".count", Integer.toString(values.size()));
        for (int i = 0; i < values.size(); i++) props.setProperty(key + "." + i, values.get(i));
    }

    private static int count(Properties props, String key, int max) throws IOException {
        int value = Integer.parseInt(required(props, key + ".count"));
        if (value < 0 || value > max) throw new IOException("配置条目数量异常");
        return value;
    }

    private static boolean flag(Properties props, String key) throws IOException {
        String value = required(props, key);
        if (!"true".equals(value) && !"false".equals(value)) throw new IOException("配置开关异常");
        return "true".equals(value);
    }

    private static String required(Properties props, String key) throws IOException {
        String value = props.getProperty(key);
        if (value == null) throw new IOException("配置字段缺失");
        return value;
    }
}
