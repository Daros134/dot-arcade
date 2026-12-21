package io.github.daros134.dotarcade;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Pixel font, 7 LEDs tall (capitals, digits, accented letters), and text scrolling. */
final class PixelText {
    private static final int N = 13, TOP = 3;
    private static final Map<Character, String[]> FONT = new HashMap<>();

    private static void put(String chars, String... glyphs) {
        for (int i = 0; i < glyphs.length; i++) FONT.put(chars.charAt(i), glyphs[i].split("/"));
    }

    static {
        put("ABCDEFGHIJKLM",
                ".###./#...#/#...#/#####/#...#/#...#/#...#", "####./#...#/#...#/####./#...#/#...#/####.",
                ".###./#...#/#..../#..../#..../#...#/.###.", "####./#...#/#...#/#...#/#...#/#...#/####.",
                "####/#.../#.../###./#.../#.../####", "####/#.../#.../###./#.../#.../#...",
                ".###./#...#/#..../#.###/#...#/#...#/.###.", "#...#/#...#/#...#/#####/#...#/#...#/#...#",
                "###/.#./.#./.#./.#./.#./###", "..##/...#/...#/...#/...#/#..#/.##.",
                "#...#/#..#./#.#../##.../#.#../#..#./#...#", "#.../#.../#.../#.../#.../#.../####",
                "#...#/##.##/#.#.#/#.#.#/#...#/#...#/#...#");
        put("NOPQRSTUVWXYZ",
                "#...#/##..#/##..#/#.#.#/#..##/#..##/#...#", ".###./#...#/#...#/#...#/#...#/#...#/.###.",
                "####./#...#/#...#/####./#..../#..../#....", ".###./#...#/#...#/#...#/#.#.#/#..#./.##.#",
                "####./#...#/#...#/####./#.#../#..#./#...#", ".####/#..../#..../.###./....#/....#/####.",
                "#####/..#../..#../..#../..#../..#../..#..", "#...#/#...#/#...#/#...#/#...#/#...#/.###.",
                "#...#/#...#/#...#/#...#/#...#/.#.#./..#..", "#...#/#...#/#...#/#.#.#/#.#.#/##.##/#...#",
                "#...#/#...#/.#.#./..#../.#.#./#...#/#...#", "#...#/#...#/.#.#./..#../..#../..#../..#..",
                "#####/....#/...#./..#../.#.../#..../#####");
        put("0123456789",
                ".##./#..#/#..#/#..#/#..#/#..#/.##.", ".#./##./.#./.#./.#./.#./###", ".##./#..#/...#/..#./.#../#.../####",
                ".##./#..#/...#/.##./...#/#..#/.##.", "..##/.#.#/#..#/#..#/####/...#/...#", "####/#.../###./...#/...#/#..#/.##.",
                ".##./#..#/#.../###./#..#/#..#/.##.", "####/...#/...#/..#./.#../.#../.#..", ".##./#..#/#..#/.##./#..#/#..#/.##.",
                ".##./#..#/#..#/.###/...#/#..#/.##.");
        put(" .,!?:;-+/()'\"&%@#*=_<>",
                ".../.../.../.../.../.../...", "./././././#/#", "../../../../.#/.#/#.", "#/#/#/#/#/./#", ".##./#..#/...#/..#./.#../..../.#..",
                "./#/#/./#/#/.", "../.#/.#/../.#/.#/#.", ".../.../.../###/.../.../...", ".../.../.#./###/.#./.../...",
                "..#/..#/.#./.#./.#./#../#..", ".#/#./#./#./#./#./.#", "#./.#/.#/.#/.#/.#/#.", "#/#/././././.",
                "#.#/#.#/.../.../.../.../...", ".##../#..#./#..#./.##../#.#.#/#..#./.##.#", "##..#/##..#/...#./..#../.#.../#..##/#..##",
                ".###./#...#/#.###/#.#.#/#.###/#..../.###.", ".#.#./.#.#./#####/.#.#./#####/.#.#./.#.#.", ".../#.#/.#./###/.#./#.#/...",
                ".../.../###/.../###/.../...", "..../..../..../..../..../..../####", "..#/.#./#../#../#../.#./..#",
                "#../.#./..#/..#/..#/.#./#..");
    }

    /** Accented letter: base glyph plus extra LEDs given as {dx from the centre, row}. */
    private static final String ACCENTED = "ĄĆĘŁŃÓŚŹŻÄÖÜ", BASE = "ACELNOSZZAOU";

    private static int[][] marks(char c) {
        switch (c) {
            case 'Ą': case 'Ę': return new int[][]{{1, 10}, {2, 11}};
            case 'Ł': return new int[][]{{0, 5}, {-1, 6}};
            case 'Ż': return new int[][]{{0, 1}};
            case 'Ä': case 'Ö': case 'Ü': return new int[][]{{-1, 1}, {1, 1}};
            default: return new int[][]{{1, 0}, {0, 1}};         // acute: Ć Ń Ó Ś Ź
        }
    }

    private static String normalize(String s) { return s.toUpperCase(Locale.ROOT).replace('–', '-').replace('—', '-').replace('’', '\''); }

    static boolean supported(char c) { return FONT.containsKey(c) || ACCENTED.indexOf(c) >= 0; }

    static String printable(String text) {
        StringBuilder b = new StringBuilder();
        for (char c : normalize(text).toCharArray()) if (supported(c)) b.append(c);
        return b.toString().trim();
    }

    private static List<int[]> columns(String text) {
        List<int[]> out = new ArrayList<>();
        for (char c : text.toCharArray()) {
            int accent = ACCENTED.indexOf(c);
            String[] g = FONT.get(accent < 0 ? c : BASE.charAt(accent));
            int w = g[0].length(), start = out.size();
            for (int x = 0; x < w; x++) {
                int[] col = new int[N];
                for (int y = 0; y < g.length; y++) if (g[y].charAt(x) == '#') col[TOP + y] = 255;
                out.add(col);
            }
            if (accent >= 0) for (int[] m : marks(c)) {
                int x = (c == 'Ł' ? 1 : w / 2) + m[0];
                if (x >= 0 && x < w) out.get(start + x)[m[1]] = 255;
            }
            out.add(new int[N]);
        }
        if (!out.isEmpty()) out.remove(out.size() - 1);
        return out;
    }

    /** 13x13 frames: short text is centred, longer text scrolls one LED per frame. */
    static List<int[]> frames(String raw) {
        List<int[]> cols = columns(printable(raw)), out = new ArrayList<>();
        int w = cols.size();
        if (w <= 11) {
            out.add(window(cols, -((N - w) / 2)));
            return out;
        }
        for (int t = 0; t < w + N; t++) out.add(window(cols, t - N));
        return out;
    }

    private static int[] window(List<int[]> cols, int from) {
        int[] f = new int[N * N];
        for (int x = 0; x < N; x++) {
            int i = from + x;
            if (i < 0 || i >= cols.size()) continue;
            for (int y = 0; y < N; y++) if (Toy.isLed(x, y)) f[y * N + x] = cols.get(i)[y];
        }
        return f;
    }
}
