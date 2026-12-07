package wellatleastitried.mediagarrdServer.utilities;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class BraceExpansion {

    private final char[] chars;
    private final boolean[] escaped;
    private final int limit;
    private final String pattern;

    private BraceExpansion(String pattern, int limit) {
        this.pattern = pattern;
        this.limit = limit;
        char[] raw = new char[pattern.length()];
        boolean[] flags = new boolean[pattern.length()];
        int length = 0;
        for (int i = 0; i < pattern.length(); i++) {
            char c = pattern.charAt(i);
            if (c == '\\' && i + 1 < pattern.length() && "{},\\".indexOf(pattern.charAt(i + 1)) >= 0) {
                raw[length] = pattern.charAt(++i);
                flags[length++] = true;
            } else {
                raw[length++] = c;
            }
        }
        this.chars = Arrays.copyOf(raw, length);
        this.escaped = Arrays.copyOf(flags, length);
    }

    public static List<String> expand(String pattern, int limit) {
        BraceExpansion expansion = new BraceExpansion(pattern, limit);
        expansion.requireBalanced();
        return expansion.expand(0, expansion.chars.length);
    }

    private boolean isOpen(int i) {
        return chars[i] == '{' && !escaped[i];
    }

    private boolean isClose(int i) {
        return chars[i] == '}' && !escaped[i];
    }

    private boolean isComma(int i) {
        return chars[i] == ',' && !escaped[i];
    }

    private void requireBalanced() {
        int depth = 0;
        for (int i = 0; i < chars.length; i++) {
            if (isOpen(i)) {
                depth++;
            } else if (isClose(i) && --depth < 0) {
                break;
            }
        }
        if (depth != 0) {
            throw new IllegalArgumentException("Unbalanced braces in path: " + pattern);
        }
    }

    private List<String> expand(int from, int to) {
        for (int open = from; open < to; open++) {
            if (!isOpen(open)) {
                continue;
            }
            List<Integer> commas = new ArrayList<>();
            int depth = 0;
            int close = -1;
            for (int i = open; i < to; i++) {
                if (isOpen(i)) {
                    depth++;
                } else if (isClose(i) && --depth == 0) {
                    close = i;
                    break;
                } else if (depth == 1 && isComma(i)) {
                    commas.add(i);
                }
            }
            if (close < 0 || commas.isEmpty()) {
                continue;
            }
            return combine(literal(from, open), alternatives(open, close, commas), expand(close + 1, to));
        }
        return List.of(literal(from, to));
    }

    private List<String> alternatives(int open, int close, List<Integer> commas) {
        List<String> results = new ArrayList<>();
        int start = open + 1;
        for (int i = 0; i <= commas.size(); i++) {
            int end = i < commas.size() ? commas.get(i) : close;
            results.addAll(expand(start, end));
            requireWithinLimit(results.size());
            start = end + 1;
        }
        return results;
    }

    private List<String> combine(String prefix, List<String> alternatives, List<String> suffixes) {
        requireWithinLimit((long) alternatives.size() * suffixes.size());
        List<String> results = new ArrayList<>();
        for (String alternative : alternatives) {
            for (String suffix : suffixes) {
                results.add(prefix + alternative + suffix);
            }
        }
        return results;
    }

    private void requireWithinLimit(long count) {
        if (count > limit) {
            throw new IllegalArgumentException("Path expands to more than " + limit + " paths: " + pattern);
        }
    }

    private String literal(int from, int to) {
        return new String(chars, from, to - from);
    }
}
