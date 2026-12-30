package neko.wekit;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.regex.Pattern;

final class NekoEngine {
    static final int MAX_TEXT = 4096;

    private static final String END = "。！？!?；;｡…";
    private static final String CLOSERS = "）)】]」』》〉”’»\"'";
    private static final Pattern URL = Pattern.compile(
            "(?iu)(?:[a-z][a-z0-9+.-]{1,20}://|\\b(?:www\\.|mailto:|tel:|magnet:)|"
                    + "(?<![a-z0-9_])[a-z0-9](?:[a-z0-9-]{0,62}\\.)"
                    + "(?:[a-z]{2,24}|xn--[a-z0-9-]{2,59})"
                    + "(?![a-z0-9-])|\\b\\d{1,3}(?:\\.\\d{1,3}){3}\\b)");
    private static final Pattern CODE_OR_COMMAND = Pattern.compile(
            "(?im)(?:^\\h*(?:[/!#$>:：＞.／＃＄][\\p{L}\\p{N}_]|\\$\\h+|"
                    + "(?:git|adb|curl|wget|npm|npx|pnpm|pip|python[0-9]*|java[c]?|sudo|cd|"
                    + "ssh|scp|docker|kubectl|powershell|pwsh|cmd|ffmpeg)\\h+\\S|"
                    + "(?:def|class|import|from|function|return|package|public|private)\\h+[A-Za-z_]"
                    + "|[A-Za-z_$][\\w.$]*\\h*=(?!=)|(?: {4}|\\t)\\S)|"
                    + "[A-Za-z_$][\\w.$]*\\([^\\r\\n]{0,120}\\);?|=>|</?[a-zA-Z][^<>\\r\\n]*>"
                    + "|\\{\\h*\"[^\"\\r\\n]+\"\\h*:|[A-Z]:[\\\\/]|\\\\\\\\[\\w.]+\\\\)");
    private static final Pattern WECHAT_TOKEN = Pattern.compile(
            "(?i)@|\\[AtWx=|\\|WA\\||\\[微信红包\\]|\\[转账\\]|\\[文件\\]|\\[链接\\]");
    private static final Set<String> ABBREVIATIONS = new HashSet<>(Arrays.asList(
            "mr", "mrs", "ms", "dr", "vs", "e.g", "i.e", "sr", "jr", "no"));

    private final NekoConfig.Mode mode;
    private final int strength;
    private final List<String> words;
    private final Set<String> knownEndings = new HashSet<>();
    private final Map<Character, List<NekoConfig.Rule>> rules = new HashMap<>();

    NekoEngine(NekoConfig config) {
        mode = config.mode;
        strength = config.strength;
        words = new ArrayList<>(config.words(mode));
        for (NekoConfig.Mode item : NekoConfig.Mode.values()) {
            knownEndings.addAll(item.words);
            knownEndings.addAll(config.words(item));
        }
        knownEndings.addAll(Arrays.asList("喵~", "喵嗷", "喵喵", "nya", "meow"));
        for (NekoConfig.Rule rule : config.rules) index(rule);
        if (!config.address.isEmpty()) {
            index(new NekoConfig.Rule("你", Arrays.asList(config.address), -101));
        }
        for (List<NekoConfig.Rule> list : rules.values()) {
            // 同起点先比较优先级，再取最长原词，同级同长保持配置顺序。
            list.sort(Comparator.comparingInt((NekoConfig.Rule rule) -> rule.priority).reversed()
                    .thenComparing(Comparator.comparingInt((NekoConfig.Rule rule) -> rule.source.length())
                            .reversed()));
        }
    }

    private void index(NekoConfig.Rule rule) {
        rules.computeIfAbsent(rule.source.charAt(0), key -> new ArrayList<>()).add(rule);
    }

    static boolean skip(String text) {
        if (text == null || text.isEmpty() || text.length() > MAX_TEXT
                || text.indexOf((char) 96) >= 0 || text.indexOf('\uFFFC') >= 0
                || WECHAT_TOKEN.matcher(text).find() || URL.matcher(text).find()
                || CODE_OR_COMMAND.matcher(text).find()) return true;
        boolean letters = false;
        for (int i = 0; i < text.length();) {
            int cp = text.codePointAt(i);
            if ((Character.isISOControl(cp) && cp != '\r' && cp != '\n' && cp != '\t')
                    || (cp >= 0xD800 && cp <= 0xDFFF)) return true;
            letters |= Character.isLetterOrDigit(cp) && !keycapAt(text, i);
            i += Character.charCount(cp);
        }
        return !letters;
    }

    String convert(String text, Random random) {
        if (skip(text)) return text;
        List<Segment> segments = split(text);
        int lastContent = -1;
        for (int i = 0; i < segments.size(); i++) {
            if (segments.get(i).content) lastContent = i;
        }
        StringBuilder out = new StringBuilder(text.length() + 16);
        boolean proudUsed = false;
        for (int i = 0; i < segments.size(); i++) {
            Segment segment = segments.get(i);
            String body = text.substring(segment.start, segment.end);
            if (segment.content && !endsWithWord(body, tailStart(body))) {
                body = replace(body, random);
                if (body == null) return text;
                boolean eligible = mode != NekoConfig.Mode.LIGHT || i == lastContent;
                if (mode == NekoConfig.Mode.PROUD) eligible = !proudUsed;
                int point = tailStart(body);
                if (eligible && point > 0 && !endsWithWord(body, point)
                        && strength > 0 && random.nextInt(100) < strength) {
                    int last = body.codePointBefore(point);
                    String spacing = asciiWord(last) ? " " : "";
                    String word = choose(words, random);
                    body = body.substring(0, point) + spacing + word + body.substring(point);
                }
            }
            out.append(body).append(text, segment.end, segment.next);
            proudUsed |= segment.content;
            if (segment.newline) proudUsed = false;
            if (out.length() > MAX_TEXT) return text;
        }
        String result = out.toString();
        return result.equals(text) || skip(result) ? text : result;
    }

    private List<Segment> split(String text) {
        List<Segment> result = new ArrayList<>();
        int start = 0;
        int i = 0;
        while (i < text.length()) {
            char ch = text.charAt(i);
            boolean newline = isNewline(ch);
            boolean punctuation = END.indexOf(ch) >= 0 || (ch == '.' && endsSentenceAtDot(text, i))
                    || (mode == NekoConfig.Mode.SOFT && ch == '，');
            if (!newline && !punctuation) {
                i++;
                continue;
            }
            int next = i + 1;
            if (newline && ch == '\r' && next < text.length() && text.charAt(next) == '\n') next++;
            if (punctuation) {
                while (next < text.length()
                        && (END + "." + CLOSERS + "~～").indexOf(text.charAt(next)) >= 0) next++;
            }
            result.add(new Segment(text, start, i, next, newline));
            start = next;
            i = next;
        }
        if (start < text.length()) result.add(new Segment(text, start, text.length(), text.length(), false));
        return result;
    }

    private static boolean endsSentenceAtDot(String text, int index) {
        int next = index + 1;
        while (next < text.length() && text.charAt(next) == '.') next++;
        if (next == text.length()) return true;
        char following = text.charAt(next);
        if (!Character.isWhitespace(following) && CLOSERS.indexOf(following) < 0) return false;
        int wordStart = index;
        while (wordStart > 0 && index - wordStart < 5
                && (asciiWord(text.charAt(wordStart - 1)) || text.charAt(wordStart - 1) == '.')) wordStart--;
        return !ABBREVIATIONS.contains(text.substring(wordStart, index).toLowerCase(java.util.Locale.ROOT));
    }

    private String replace(String text, Random random) {
        if (rules.isEmpty()) return text;
        StringBuilder result = new StringBuilder(text.length());
        for (int i = 0; i < text.length();) {
            NekoConfig.Rule match = null;
            List<NekoConfig.Rule> candidates = rules.get(text.charAt(i));
            if (candidates != null) {
                for (NekoConfig.Rule rule : candidates) {
                    int end = i + rule.source.length();
                    if (!text.startsWith(rule.source, i)) continue;
                    if (!tokenBoundary(text, i) || !tokenBoundary(text, end)) continue;
                    if (i > 0 && asciiWord(rule.source.charAt(0)) && asciiWord(text.charAt(i - 1))) continue;
                    if (end < text.length() && asciiWord(rule.source.charAt(rule.source.length() - 1))
                            && asciiWord(text.charAt(end))) continue;
                    if (rule.priority == -101 && end < text.length() && text.charAt(end) == '们') continue;
                    match = rule;
                    break;
                }
            }
            if (match == null) {
                int cp = text.codePointAt(i);
                result.appendCodePoint(cp);
                i += Character.charCount(cp);
            } else {
                // 只扫描原串，候选结果不会被第二条规则读取。
                result.append(choose(match.alternatives, random));
                i += match.source.length();
            }
            if (result.length() > MAX_TEXT) return null;
        }
        return result.toString();
    }

    private boolean endsWithWord(String body, int point) {
        for (String word : knownEndings) {
            int start = point - word.length();
            if (start < 0 || !body.regionMatches(true, start, word, 0, word.length())) continue;
            if (asciiWord(word.charAt(0)) && start > 0 && asciiWord(body.charAt(start - 1))) continue;
            return true;
        }
        return false;
    }

    private static int tailStart(String value) {
        // 去掉尾部表情及符号后再插词，保留 ZWJ、肤色、旗帜和键帽序列。
        int end = value.length();
        while (end > 0) {
            int cp = value.codePointBefore(end);
            int start = end - Character.charCount(cp);
            int type = Character.getType(cp);
            if (Character.isWhitespace(cp) || Character.isSpaceChar(cp) || CLOSERS.indexOf(cp) >= 0
                    || "~～*_".indexOf(cp) >= 0 || cp == 0x200D || cp == 0xFE0E || cp == 0xFE0F
                    || (cp >= 0xE0020 && cp <= 0xE007F)
                    || type == Character.OTHER_SYMBOL || type == Character.MODIFIER_SYMBOL) {
                end = start;
            } else if (cp == 0x20E3 && start > 0) {
                if (value.charAt(start - 1) == '\uFE0F') start--;
                end = Math.max(0, start - 1);
            } else {
                break;
            }
        }
        return end;
    }

    private static boolean keycapAt(String text, int index) {
        int next = index + 1;
        if (next < text.length() && text.charAt(next) == '\uFE0F') next++;
        return next < text.length() && text.charAt(next) == '\u20E3';
    }

    private static boolean tokenBoundary(String text, int index) {
        if (index == 0 || index == text.length()) return true;
        if (Character.isHighSurrogate(text.charAt(index - 1)) && Character.isLowSurrogate(text.charAt(index))) {
            return false;
        }
        int left = text.codePointBefore(index);
        int right = text.codePointAt(index);
        int type = Character.getType(right);
        return left != 0x200D && right != 0x200D && type != Character.NON_SPACING_MARK
                && type != Character.COMBINING_SPACING_MARK && type != Character.ENCLOSING_MARK
                && (right < 0x1F3FB || right > 0x1F3FF)
                && (right < 0xE0020 || right > 0xE007F)
                && !(regionalIndicator(left) && regionalIndicator(right));
    }

    private static boolean regionalIndicator(int cp) {
        return cp >= 0x1F1E6 && cp <= 0x1F1FF;
    }

    private static String choose(List<String> options, Random random) {
        return options.get(options.size() == 1 ? 0 : random.nextInt(options.size()));
    }

    private static boolean asciiWord(int cp) {
        return cp >= 'a' && cp <= 'z' || cp >= 'A' && cp <= 'Z' || cp >= '0' && cp <= '9' || cp == '_';
    }

    private static boolean isNewline(char ch) {
        return ch == '\r' || ch == '\n' || ch == '\u2028' || ch == '\u2029';
    }

    private static final class Segment {
        final int start;
        final int end;
        final int next;
        final boolean newline;
        final boolean content;

        Segment(String text, int start, int end, int next, boolean newline) {
            this.start = start;
            this.end = end;
            this.next = next;
            this.newline = newline;
            boolean found = false;
            for (int i = start; i < end && !found;) {
                int cp = text.codePointAt(i);
                found = Character.isLetterOrDigit(cp) && !keycapAt(text, i);
                i += Character.charCount(cp);
            }
            content = found;
        }
    }
}
