package kr.ivlis.ivlyricsandroid;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The part of a release's Markdown notes that a person updating wants to read: what changed, in the app's
 * language. Version numbers, file lists and checksums stay on the release page.
 */
final class ReleaseNotes {
    static final int TEXT = 0;
    static final int HEADING = 1;
    static final int ITEM = 2;

    static final class Block {
        final int kind;
        /** An item's lead, or an empty string. */
        final String title;
        final String text;

        Block(int kind, String title, String text) {
            this.kind = kind;
            this.title = title;
            this.text = text;
        }
    }

    private static final List<String> SUMMARY = Arrays.asList("요약", "summary");
    private static final List<String> SKIPPED = Arrays.asList(
            "다운로드", "downloads", "download", "유지 관리", "maintenance", "apk sha-256");

    private ReleaseNotes() {}

    static List<Block> parse(String markdown, String language) {
        String[] lines = (markdown == null ? "" : markdown).replace("\r", "").split("\n");
        boolean korean = language != null && language.startsWith("ko");
        List<Block> own = section(lines, korean ? "한국어" : "English");
        if (own.isEmpty()) own = section(lines, korean ? "English" : "한국어");
        return own.isEmpty() ? section(lines, null) : own;
    }

    /** The blocks under one "## name" heading, or of the whole text without a name. */
    private static List<Block> section(String[] lines, String name) {
        List<Block> blocks = new ArrayList<>();
        boolean inside = name == null;
        boolean skipped = false;
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("# ")) continue;
            if (line.startsWith("## ")) {
                String heading = plain(line.substring(3));
                if (name != null) inside = heading.equalsIgnoreCase(name);
                skipped = SKIPPED.contains(heading.toLowerCase(java.util.Locale.ROOT));
                if (name == null && !skipped) blocks.add(new Block(HEADING, "", heading));
                continue;
            }
            if (!inside) continue;
            if (line.startsWith("#")) {
                String heading = plain(line.replaceFirst("^#+", ""));
                String key = heading.toLowerCase(java.util.Locale.ROOT);
                skipped = SKIPPED.contains(key);
                if (!skipped && !SUMMARY.contains(key)) blocks.add(new Block(HEADING, "", heading));
                continue;
            }
            if (skipped) continue;
            if (line.startsWith("- ") || line.startsWith("* ")) {
                String item = line.substring(2).trim();
                int end = item.startsWith("**") ? item.indexOf("**", 2) : -1;
                String title = end < 0 ? "" : plain(item.substring(2, end));
                String text = plain(end < 0 ? item : item.substring(end + 2).replaceFirst("^\\s*:\\s*", ""));
                if (!title.isEmpty() || !text.isEmpty()) blocks.add(new Block(ITEM, title, text));
                continue;
            }
            blocks.add(new Block(TEXT, "", plain(line)));
        }
        // A heading with nothing under it says nothing.
        List<Block> kept = new ArrayList<>();
        for (int index = 0; index < blocks.size(); index++) {
            boolean empty = blocks.get(index).kind == HEADING
                    && (index == blocks.size() - 1 || blocks.get(index + 1).kind == HEADING);
            if (!empty) kept.add(blocks.get(index));
        }
        return kept;
    }

    private static String plain(String value) {
        return value.replaceAll("\\[([^\\]]*)]\\([^)]*\\)", "$1").replace("**", "").replace("`", "").trim();
    }
}
