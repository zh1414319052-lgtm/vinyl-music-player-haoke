package com.poupa.vinylmusicplayer.model.lyrics;

import android.util.SparseArray;

public abstract class AbsSynchronizedLyrics extends Lyrics {
    private static final int TIME_OFFSET_MS = 500; // time adjustment to display line before it actually starts

    protected final SparseArray<String> lines = new SparseArray<>();
    protected int offset = 0;

    public String getLine(int time) {
        return getLine(time, 0);
    }

    public String getLine(int time, int extraOffsetMs) {
        if (lines.size() == 0) {
            return "";
        }
        final int idx = findLineIndex(time, extraOffsetMs);
        return idx >= 0 ? lines.valueAt(idx) : "";
    }

    public int findLineIndex(int time, int extraOffsetMs) {
        if (lines.size() == 0) {
            return -1;
        }
        final int adjusted = time + offset + extraOffsetMs + AbsSynchronizedLyrics.TIME_OFFSET_MS;
        int lastIdx = 0;
        for (int i = 0; i < lines.size(); i++) {
            final int lineTime = lines.keyAt(i);
            if (adjusted >= lineTime) {
                lastIdx = i;
            } else {
                break;
            }
        }
        return lastIdx;
    }

    public int getLineCount() {
        return lines.size();
    }

    public int getLineTime(int index) {
        return lines.keyAt(index);
    }

    public String getLineText(int index) {
        final String text = lines.valueAt(index);
        return text != null ? text : "";
    }

    public boolean isSynchronized() {
        return true;
    }

    public boolean isValid() {
        parse(true);
        return valid;
    }

    @Override
    public String getText() {
        parse(false);

        if (valid) {
            StringBuilder sb = new StringBuilder();

            for (int i = 0; i < lines.size(); i++) {
                String line = lines.valueAt(i);
                sb.append(line).append("\r\n");
            }

            return sb.toString().trim().replaceAll("(\r?\n){3,}", "\r\n\r\n");
        }

        return super.getText();
    }
}
