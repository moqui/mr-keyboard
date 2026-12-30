import org.futo.inputmethod.keyboard.ProximityInfo;
import org.futo.inputmethod.latin.BinaryDictionary;
import org.futo.inputmethod.latin.DicTraverseSession;
import org.futo.inputmethod.latin.xlm.LanguageModel;
import java.util.*;

/** Ask the native dictionary and model for candidates, as the keyboard does, on a plain QWERTY layout. */
public class Candidates {
    static final class WordCand {
        final String word; final int score, flags; final float lmProb;
        WordCand(String word, int score, int flags, float lmProb) {
            this.word = word; this.score = score; this.flags = flags; this.lmProb = lmProb;
        }
    }

    static class KeyRect {
        char ch; int x, y, w, h;
        KeyRect(char ch, int x, int y, int w, int h) { this.ch = ch; this.x = x; this.y = y; this.w = w; this.h = h; }
        int cx() { return x + w / 2; }
        int cy() { return y + h / 2; }
    }

    static class KeyboardModel {
        final int width = 1080;
        final List<KeyRect> keys = new ArrayList<>();
        final Map<Character, KeyRect> map = new HashMap<>();
        long proximityHandle;

        KeyboardModel() {
            int rowY = 0, numH = 110, letH = 150;
            String row0 = "1234567890";
            for (int i = 0; i < 10; i++) addKey(row0.charAt(i), i * 108, rowY, 108, numH);
            rowY += numH;
            String row1 = "qwertyuiop";
            for (int i = 0; i < 10; i++) addKey(row1.charAt(i), i * 108, rowY, 108, letH);
            rowY += letH;
            String row2 = "asdfghjkl";
            for (int i = 0; i < 9; i++) addKey(row2.charAt(i), 54 + i * 108, rowY, 108, letH);
            rowY += letH;
            String row3 = "zxcvbnm";
            for (int i = 0; i < 7; i++) addKey(row3.charAt(i), 162 + i * 108, rowY, 108, letH);
            rowY += letH;
            addKey(' ', 270, rowY, 540, letH);

            int totalH = rowY + letH;
            int gridW = 32, gridH = 16, maxProx = 16;
            int[] proxChars = new int[gridW * gridH * maxProx];
            Arrays.fill(proxChars, -1);
            int cellW = (width + gridW - 1) / gridW;
            int cellH = (totalH + gridH - 1) / gridH;
            int thresh = (int)(108 * 1.2);
            for (int gx = 0; gx < gridW; gx++) {
                int cx = gx * cellW + cellW / 2;
                for (int gy = 0; gy < gridH; gy++) {
                    int cy = gy * cellH + cellH / 2;
                    List<KeyRect> near = new ArrayList<>();
                    for (KeyRect k : keys) {
                        int dx = Math.max(0, Math.max(k.x - cx, cx - (k.x + k.w)));
                        int dy = Math.max(0, Math.max(k.y - cy, cy - (k.y + k.h)));
                        if (dx * dx + dy * dy <= thresh * thresh) near.add(k);
                    }
                    near.sort(Comparator.comparingInt(k -> (k.cx() - cx) * (k.cx() - cx) + (k.cy() - cy) * (k.cy() - cy)));
                    int base = (gy * gridW + gx) * maxProx;
                    for (int i = 0; i < Math.min(near.size(), maxProx); i++) proxChars[base + i] = near.get(i).ch;
                }
            }
            int n = keys.size();
            int[] kx = new int[n], ky = new int[n], kw = new int[n], kh = new int[n], kc = new int[n];
            for (int i = 0; i < n; i++) {
                KeyRect k = keys.get(i);
                kx[i] = k.x; ky[i] = k.y; kw[i] = k.w; kh[i] = k.h; kc[i] = k.ch;
            }
            proximityHandle = ProximityInfo.setProximityInfoNative(
                width, totalH, gridW, gridH, 108, letH, proxChars, n,
                kx, ky, kw, kh, kc, null, null, null);
        }

        void addKey(char c, int x, int y, int w, int h) {
            KeyRect r = new KeyRect(c, x, y, w, h);
            keys.add(r); map.put(c, r);
        }

        int[] coordsX(String word) {
            int[] out = new int[word.length()];
            for (int i = 0; i < out.length; i++) {
                KeyRect k = map.get(Character.toLowerCase(word.charAt(i)));
                out[i] = k != null ? k.cx() : -1;
            }
            return out;
        }
        int[] coordsY(String word) {
            int[] out = new int[word.length()];
            for (int i = 0; i < out.length; i++) {
                KeyRect k = map.get(Character.toLowerCase(word.charAt(i)));
                out[i] = k != null ? k.cy() : -1;
            }
            return out;
        }
    }

    static int[] toCodePoints(String s) {
        int[] cp = new int[s.length()];
        for (int i = 0; i < s.length(); i++) cp[i] = s.charAt(i);
        return cp;
    }

    static List<WordCand> queryDict(long dict, long session, long prox, String ctx, String typed, int[] xs, int[] ys) {
        int len = typed.length();
        int[] times = new int[len], pids = new int[len], cps = toCodePoints(typed);
        int[] opts = new int[] { 0, 1, 0, 0, 1000 };
        String[] prevWords = ctx.trim().isEmpty() ? new String[0] : ctx.trim().split("\\s+");
        int prevCount = Math.min(2, prevWords.length);
        int[][] prevCps = new int[prevCount][];
        boolean[] bos = new boolean[prevCount];
        for (int i = 0; i < prevCount; i++) {
            prevCps[i] = toCodePoints(prevWords[prevWords.length - 1 - i]);
            bos[i] = (prevWords.length - 1 - i == 0);
        }
        int[] prevCps0 = prevCount > 0 ? prevCps[0] : null;
        DicTraverseSession.initDicTraverseSessionNative(session, dict, prevCps0, prevCps0 != null ? prevCps0.length : 0);
        int[] outCount = new int[1], outCps = new int[40 * 48], outScores = new int[40], outIndices = new int[40], outTypes = new int[40], outConf = new int[1];
        float[] weight = new float[] { -1.0f };
        BinaryDictionary.getSuggestionsNative(dict, prox, session, xs, ys, times, pids, cps, len, opts,
                prevCps, bos, prevCount, outCount, outCps, outScores, outIndices, outTypes, outConf, weight);
        List<WordCand> res = new ArrayList<>();
        for (int j = 0; j < outCount[0]; j++) {
            int start = j * 48, wlen = 0;
            while (wlen < 48 && outCps[start + wlen] != 0) wlen++;
            if (wlen > 0) {
                res.add(new WordCand(new String(outCps, start, wlen), outScores[j], outTypes[j], 0f));
            }
        }
        res.sort((a, b) -> Integer.compare(b.score, a.score));
        return res;
    }

    static List<WordCand> queryLMRaw(LanguageModel lm, long lmState, long prox, String ctx, String typed, int[] xs, int[] ys) {
        String[] outStrings = new String[128];
        float[] outProbs = new float[128];
        lm.getSuggestionsNative(lmState, prox, ctx, typed, 0, xs, ys, 4.0f, new String[0], outStrings, outProbs);
        List<WordCand> merged = new ArrayList<>();
        for (int i = 0; i < 127; i++) {
            if (outStrings[i] == null) continue;
            String w = outStrings[i].trim();
            if (w.isEmpty()) continue;
            float p = Math.max(0f, outProbs[i]);
            merged.add(new WordCand(w, (int)(p * 500000 + 100000), 8, p));
        }
        merged.sort((a, b) -> Float.compare(b.lmProb, a.lmProb));
        return merged;
    }
}
