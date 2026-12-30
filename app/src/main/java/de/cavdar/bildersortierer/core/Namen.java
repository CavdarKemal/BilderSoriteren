package de.cavdar.bildersortierer.core;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Namenserkennung, portiert aus tokens, fold und regroup der Web-Vorlage. */
public final class Namen {
    /** Wortzahl 0 bedeutet "automatisch". */
    public static final int AUTO = 0;

    private static final Pattern MARKS = Pattern.compile("\\p{M}");
    private static final Pattern SPACES = // Android nutzt die ICU-Regex: Flags wie (?U) gibt es dort nicht
            Pattern.compile("[\\s\\p{Z}]+");
    private static final Pattern EXTENSION = Pattern.compile("\\.[^.]+$");
    private static final Pattern SPLIT = Pattern.compile("[^\\p{L}\\p{N}\\p{M}'’]+");
    private static final Pattern HASH = Pattern.compile("\\p{L}\\d+\\p{L}+\\d");
    private static final Pattern HEX = Pattern.compile("^[0-9a-fA-F]{12,}$");
    private static final Pattern CAMEL = Pattern.compile("(\\p{Ll})(\\p{Lu})");
    private static final Pattern WORD = Pattern.compile("\\p{L}[\\p{L}\\p{M}'’]*");
    private static final Pattern NOT_LETTER = Pattern.compile("[^\\p{L}]");

    public static final class Token {
        public final String word;
        public final String key;

        Token(String word, String key) {
            this.word = word;
            this.key = key;
        }
    }

    public static String fold(String s) {
        String t = MARKS.matcher(Normalizer.normalize(s, Normalizer.Form.NFD)).replaceAll("");
        t = t.replace("ı", "i").replace("ß", "ss").toLowerCase(Locale.ROOT).trim();
        return SPACES.matcher(t).replaceAll(" ");
    }

    public static List<Token> tokens(String name) {
        String base = Normalizer.normalize(EXTENSION.matcher(name).replaceFirst(""), Normalizer.Form.NFC);
        List<Token> out = new ArrayList<>();
        for (String part : SPLIT.split(base)) {
            if (HASH.matcher(part).find() || HEX.matcher(part).matches()) continue; // Hash oder ID
            Matcher m = WORD.matcher(CAMEL.matcher(part).replaceAll("$1 $2"));
            while (m.find()) {
                String k = fold(m.group());
                if (k.length() > 1 && !Listen.NOISE.contains(k)) out.add(new Token(m.group(), k));
            }
        }
        return out;
    }

    private static String nice(String w) {
        Locale de = Locale.GERMAN;
        if (w.equals(w.toLowerCase(de)) || w.equals(w.toUpperCase(de))) {
            return w.substring(0, 1).toUpperCase(de) + w.substring(1).toLowerCase(de);
        }
        return w;
    }

    private static final class Own {
        final String label;
        final String key;

        Own(String label) {
            this.label = label;
            this.key = fold(label);
        }
    }

    private static final class Info {
        List<Token> all;
        List<Token> fromName;
        boolean known;
        String key;
    }

    /** Setzt die Gruppe aller nicht verschobenen Bilder neu; von Hand zugeordnete bleiben. */
    public static void regroup(List<Bild> entries, int mode, String ownList) {
        List<Own> own = new ArrayList<>();
        for (String s : ownList.split("\\n|,|;")) {
            if (!s.trim().isEmpty()) own.add(new Own(s.trim()));
        }
        Collections.sort(own, (a, b) -> b.key.length() - a.key.length());

        Map<String, Integer> uni = new HashMap<>();
        Map<String, Integer> bi = new HashMap<>();
        Map<String, Set<String>> before = new HashMap<>();
        Map<Bild, Info> infos = new HashMap<>();
        for (Bild e : entries) {
            if (e.trashed) continue;
            Info info = new Info();
            info.all = tokens(e.name());
            int i = 0;
            while (i < info.all.size() && !Listen.FIRST.contains(info.all.get(i).key)) i++;
            info.known = i < info.all.size();
            info.fromName = info.all.subList(info.known ? i : 0, info.all.size());
            infos.put(e, info);
            List<Token> s = info.fromName;
            if (s.isEmpty()) continue;
            uni.merge(s.get(0).key, 1, Integer::sum);
            if (s.size() > 1) {
                bi.merge(s.get(0).key + " " + s.get(1).key, 1, Integer::sum);
                before.computeIfAbsent(s.get(1).key, k -> new HashSet<>()).add(s.get(0).key);
            }
        }

        Map<String, Map<String, Integer>> forms = new HashMap<>();
        for (Bild e : entries) {
            if (e.trashed || e.manual) continue;
            Info info = infos.get(e);
            List<Token> s = info.fromName;
            StringBuilder flat = new StringBuilder(" ");
            for (Token t : info.all) flat.append(t.key).append(' ');
            String tight = NOT_LETTER.matcher(fold(e.name())).replaceAll("");
            Own hit = null;
            for (Own o : own) {
                if (flat.indexOf(" " + o.key + " ") >= 0) { hit = o; break; }
            }
            if (hit == null) {
                for (Own o : own) {
                    if (o.key.length() > 3 && tight.contains(NOT_LETTER.matcher(o.key).replaceAll(""))) { hit = o; break; }
                }
            }
            if (hit != null) {
                e.group = hit.label;
                continue;
            }
            e.group = "";
            if (s.isEmpty()) continue;
            int n = mode == AUTO ? 1 : mode;
            if (mode == AUTO && s.size() > 1) {
                Integer pairs = bi.get(s.get(0).key + " " + s.get(1).key);
                if (pairs != null && pairs > 1 && before.get(s.get(1).key).size() == 1) n = 2;
            }
            if (!info.known && uni.get(s.get(0).key) < 2) continue;
            StringBuilder key = new StringBuilder();
            StringBuilder form = new StringBuilder();
            for (Token t : s.subList(0, Math.min(n, s.size()))) {
                if (key.length() > 0) { key.append(' '); form.append(' '); }
                key.append(t.key);
                form.append(nice(t.word));
            }
            info.key = key.toString();
            forms.computeIfAbsent(info.key, k -> new LinkedHashMap<>()).merge(form.toString(), 1, Integer::sum);
        }
        // häufigste Schreibweise je Name; bei Gleichstand die zuerst gesehene
        for (Bild e : entries) {
            if (e.trashed || e.manual) continue;
            String key = infos.get(e).key;
            if (key == null) continue;
            String best = null;
            int count = 0;
            for (Map.Entry<String, Integer> f : forms.get(key).entrySet()) {
                if (f.getValue() > count) { best = f.getKey(); count = f.getValue(); }
            }
            e.group = best;
        }
        // gleiche Namen mit anderer Schreibweise zusammenführen
        Map<String, String> canon = new HashMap<>();
        for (Bild e : entries) {
            if (e.trashed || e.group.isEmpty()) continue;
            String first = canon.putIfAbsent(fold(e.group), e.group);
            if (first != null) e.group = first;
        }
    }

    private Namen() {}
}
