// Copy named methods out of a released source file into a test template, unchanged.
// The journeys then run the released method text against small fakes, with no Android build.
//
//   java Slice.java template.java.in out.java
//
// A template line "//@slice <source file> <method> [<method> ...]" is replaced by the full text of each method.
// A method that is missing, or that has more than one declaration, stops the build: the journey must be updated.
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

public class Slice {
    public static void main(String[] args) throws Exception {
        List<String> out = new ArrayList<>();
        for (String line : Files.readAllLines(Paths.get(args[0]), StandardCharsets.UTF_8)) {
            String t = line.trim();
            if (!t.startsWith("//@slice ")) { out.add(line); continue; }
            String[] f = t.substring(9).trim().split("\\s+");
            String source = new String(Files.readAllBytes(Paths.get(f[0])), StandardCharsets.UTF_8);
            for (int i = 1; i < f.length; i++) out.add(method(source, f[0], f[i]));
        }
        Files.write(Paths.get(args[1]), out, StandardCharsets.UTF_8);
    }

    static String method(String src, String file, String name) {
        Matcher m = Pattern.compile("(?m)^[ \\t]*(?:(?:public|private|protected|static|final|synchronized)\\s+)+"
                + "[\\w.<>\\[\\], ?]+\\s+" + Pattern.quote(name) + "\\s*\\(").matcher(src);
        if (!m.find()) throw new IllegalStateException(file + ": no method " + name);
        int start = m.start();
        if (m.find()) throw new IllegalStateException(file + ": more than one method " + name);
        int open = src.indexOf('{', start);
        if (open < 0 || src.substring(start, open).contains(";")) throw new IllegalStateException(file + ": " + name + " has no body");
        int depth = 0;
        for (int i = open; i < src.length(); i++) {
            char c = src.charAt(i);
            if (c == '"' || c == '\'') { i = skipLiteral(src, i, c); continue; }
            if (c == '/' && i + 1 < src.length() && src.charAt(i + 1) == '/') { i = src.indexOf('\n', i); continue; }
            if (c == '/' && i + 1 < src.length() && src.charAt(i + 1) == '*') { i = src.indexOf("*/", i) + 1; continue; }
            if (c == '{') depth++;
            else if (c == '}' && --depth == 0) return src.substring(start, i + 1);
        }
        throw new IllegalStateException(file + ": " + name + " has no end");
    }

    static int skipLiteral(String src, int i, char quote) {
        for (int j = i + 1; j < src.length(); j++) {
            char c = src.charAt(j);
            if (c == '\\') j++;
            else if (c == quote) return j;
        }
        throw new IllegalStateException("Unclosed literal");
    }
}
