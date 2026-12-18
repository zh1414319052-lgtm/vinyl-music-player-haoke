package com.poupa.vinylmusicplayer.model.lyrics;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

class SynchronizedLyricsLRC extends AbsSynchronizedLyrics {
    private static final Pattern LRC_LINE_PATTERN = Pattern.compile("((?:\\[.*?\\])+)(.*)");
    private static final Pattern LRC_TIME_PATTERN = Pattern.compile("\\[(\\d+):(\\d{2}(?:\\.\\d+)?)\\]");
    private static final Pattern LRC_ATTRIBUTE_PATTERN = Pattern.compile("\\[(\\D+):(.+)\\]");

    private static final float LRC_SECONDS_TO_MS_MULTIPLIER = 1000f;
    private static final int LRC_MINUTES_TO_MS_MULTIPLIER = 60000;

    @Override
    public SynchronizedLyricsLRC parse(boolean check) {
        if (this.parsed || this.data == null || this.data.isEmpty()) {
            return this;
        }

        String[] lines = this.data.split("\r?\n");

        for (String line : lines) {
            line = line.trim();
            if (line.isEmpty()) {
                continue;
            }

            Matcher matcher = SynchronizedLyricsLRC.LRC_LINE_PATTERN.matcher(line);
            boolean matchedTimedLine = false;
            if (matcher.find()) {
                String timePart = matcher.group(1);
                String text = matcher.group(2) != null ? matcher.group(2).trim() : "";

                Matcher timeMatcher = SynchronizedLyricsLRC.LRC_TIME_PATTERN.matcher(timePart);
                while (timeMatcher.find()) {
                    matchedTimedLine = true;
                    int m = 0;
                    float s = 0f;
                    try {
                        m = Integer.parseInt(timeMatcher.group(1));
                        s = Float.parseFloat(timeMatcher.group(2));
                    } catch (NumberFormatException ex) {
                        ex.printStackTrace();
                    }
                    int ms = (int) (s * LRC_SECONDS_TO_MS_MULTIPLIER) + m * LRC_MINUTES_TO_MS_MULTIPLIER;

                    this.valid = true;
                    if (check) return this;

                    // Merge bilingual lines sharing the same timestamp instead of overwriting
                    final String existing = this.lines.get(ms);
                    if (existing != null && !existing.isEmpty()) {
                        if (!text.isEmpty() && !existing.equals(text) && !existing.contains("\n" + text)) {
                            this.lines.put(ms, existing + "\n" + text);
                        }
                    } else {
                        this.lines.put(ms, text);
                    }
                }
            }
            if (!matchedTimedLine) {
                Matcher attrMatcher = SynchronizedLyricsLRC.LRC_ATTRIBUTE_PATTERN.matcher(line);
                if (attrMatcher.find()) {
                    try {
                        String attr = attrMatcher.group(1).toLowerCase().trim();
                        String value = attrMatcher.group(2).toLowerCase().trim();
                        if ("offset".equals(attr)) {
                            this.offset = Integer.parseInt(value);
                        }
                    } catch (Exception ex) {
                        ex.printStackTrace();
                    }
                }
            }
        }

        this.parsed = true;

        return this;
    }
}
