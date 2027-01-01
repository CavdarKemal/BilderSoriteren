package de.cavdar.bildersortierer.core;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Suchen, Filtern, Sortieren. Ändert nur, was zu sehen ist; verschoben wird dann auch nur das Sichtbare. */
public final class Sicht {
    public static final String[] ORDERS = {"Name A–Z", "Name Z–A", "Neueste zuerst", "Älteste zuerst",
            "Größte zuerst", "Kleinste zuerst", "Meiste Bilder zuerst", "Wenigste Bilder zuerst"};
    /** Oberfläche: wonach, dazu die Richtung. Gespeichert bleibt die eine Zahl {@link #order}. */
    public static final String[] BY = {"Name", "Datum", "Größe", "Anzahl Bilder"};
    private static final int[][] ORDER = {{0, 1}, {3, 2}, {5, 4}, {7, 6}}; // aufwärts, abwärts
    private static final String[][] DIRECTION = {{"↑ A–Z", "↓ Z–A"}, {"↑ älteste", "↓ neueste"},
            {"↑ kleinste", "↓ größte"}, {"↑ wenigste", "↓ meiste"}};

    public static int order(int by, boolean descending) {
        return ORDER[by][descending ? 1 : 0];
    }

    public int by() {
        for (int i = 0; i < ORDER.length; i++) if (ORDER[i][0] == order || ORDER[i][1] == order) return i;
        return 0;
    }

    public boolean descending() {
        return ORDER[by()][1] == order;
    }

    public String direction() {
        return DIRECTION[by()][descending() ? 1 : 0];
    }
    public static final String[] TYPES = {"Alle Dateiarten", "JPG", "PNG", "GIF", "WEBP", "HEIC", "Andere"};
    public static final String[] PERIODS = {"Jeder Zeitraum", "Heute", "Dieser Monat", "Dieses Jahr"};

    /** Vergleichsschlüssel merken: sie werden bei jedem Tastendruck wieder gebraucht */
    private final java.util.Map<String, String> folded = new java.util.HashMap<>();

    private String fold(String s) {
        return folded.computeIfAbsent(s, Namen::fold);
    }

    public String query = "";
    public int order;
    public int type;
    public int period;
    public boolean unassigned;

    /** Wird etwas ausgeblendet? */
    public boolean narrowed() {
        return !query.trim().isEmpty() || type != 0 || period != 0 || unassigned;
    }

    /** Wie viele Filter aus dem Dialog aktiv sind (ohne das Suchfeld). */
    public int filters() {
        return (type != 0 ? 1 : 0) + (period != 0 ? 1 : 0) + (unassigned ? 1 : 0);
    }

    public void showAll() {
        query = "";
        type = 0;
        period = 0;
        unassigned = false;
    }

    public boolean matches(Bild e, long now) {
        String q = query.isEmpty() ? "" : fold(query);
        if (!q.isEmpty() && !fold(e.name()).contains(q) && !fold(e.group).contains(q)
                && !fold(e.path).contains(q)) return false;
        if (type != 0 && type(e.name()) != type) return false;
        if (unassigned && !e.group.isEmpty()) return false;
        return period == 0 || e.modified >= since(period, now);
    }

    /** Die letzten Suchen samt Filtern, eine je Zeile, neueste zuerst. */
    public static final int REMEMBER = 10;

    /** Die jetzige Suche mit ihren Filtern als eine Zeile, "" wenn nichts eingeschränkt ist. */
    public String snapshot() {
        if (!narrowed()) return "";
        return query.replaceAll("[\\t\\n\\r]", " ").trim() + "\t" + type + "\t" + period + "\t" + (unassigned ? 1 : 0);
    }

    public void restore(String line) {
        String[] f = line.split("\t", -1);
        if (f.length != 4) return;
        try {
            int t = Integer.parseInt(f[1]);
            int p = Integer.parseInt(f[2]);
            query = f[0];
            type = t >= 0 && t < TYPES.length ? t : 0;
            period = p >= 0 && p < PERIODS.length ? p : 0;
            unassigned = f[3].equals("1");
        } catch (NumberFormatException ignored) {
            // beschädigte Zeile
        }
    }

    /** Wie die Zeile in der Liste heißt, z. B. „anna · PNG · Heute“. */
    public static String label(String line) {
        Sicht s = new Sicht();
        s.restore(line);
        List<String> parts = new ArrayList<>();
        if (!s.query.isEmpty()) parts.add("„" + s.query + "“");
        if (s.type != 0) parts.add(TYPES[s.type]);
        if (s.period != 0) parts.add(PERIODS[s.period]);
        if (s.unassigned) parts.add("ohne Zuordnung");
        return String.join(" · ", parts);
    }

    /** Setzt die jetzige Suche an den Anfang des Verlaufs. */
    public String remember(String history) {
        String now = snapshot();
        if (now.isEmpty()) return history;
        List<String> out = new ArrayList<>();
        out.add(now);
        for (String line : history.split("\n")) {
            if (!line.isEmpty() && !line.equals(now) && out.size() < REMEMBER) out.add(line);
        }
        return String.join("\n", out);
    }

    public List<Bild> apply(List<Bild> in, long now) {
        if (!narrowed()) return new ArrayList<>(in);
        List<Bild> out = new ArrayList<>();
        for (Bild e : in) if (matches(e, now)) out.add(e);
        return out;
    }

    private static int type(String name) {
        String x = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        switch (x) {
            case "jpg": case "jpeg": case "jfif": return 1;
            case "png": return 2;
            case "gif": return 3;
            case "webp": return 4;
            case "heic": case "heif": return 5;
            default: return 6;
        }
    }

    private static long since(int period, long now) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        if (period >= 2) c.set(Calendar.DAY_OF_MONTH, 1);
        if (period == 3) c.set(Calendar.MONTH, Calendar.JANUARY);
        return c.getTimeInMillis();
    }

    private static Comparator<String> german() {
        Collator de = Collator.getInstance(Locale.GERMAN);
        return (a, b) -> {
            int c = de.compare(a, b);
            return c != 0 ? c : a.compareTo(b);
        };
    }

    /** Reihenfolge der Bilder; „Meiste Bilder“ gilt nur für Gruppen, Bilder stehen dann nach Namen. */
    public Comparator<Bild> images() {
        Comparator<String> names = german();
        Comparator<Bild> byName = (a, b) -> names.compare(a.name(), b.name());
        switch (order) {
            case 1: return byName.reversed();
            case 2: return Comparator.<Bild>comparingLong(e -> -e.modified).thenComparing(byName);
            case 3: return Comparator.<Bild>comparingLong(e -> e.modified).thenComparing(byName);
            case 4: return Comparator.<Bild>comparingLong(e -> -e.size).thenComparing(byName);
            case 5: return Comparator.<Bild>comparingLong(e -> e.size).thenComparing(byName);
            default: return byName;
        }
    }

    /** Namen der Gruppen in der gewählten Reihenfolge ("" = ohne Zuordnung bleibt Sache des Aufrufers). */
    public List<String> groups(java.util.Map<String, List<Bild>> groups) {
        Comparator<String> names = german();
        Comparator<String> by;
        switch (order) {
            case 1: by = names.reversed(); break;
            case 2: by = Comparator.<String>comparingLong(g -> -newest(groups.get(g))).thenComparing(names); break;
            case 3: by = Comparator.<String>comparingLong(g -> oldest(groups.get(g))).thenComparing(names); break;
            case 4: by = Comparator.<String>comparingLong(g -> -bytes(groups.get(g))).thenComparing(names); break;
            case 5: by = Comparator.<String>comparingLong(g -> bytes(groups.get(g))).thenComparing(names); break;
            case 6: by = Comparator.<String>comparingInt(g -> -groups.get(g).size()).thenComparing(names); break;
            case 7: by = Comparator.<String>comparingInt(g -> groups.get(g).size()).thenComparing(names); break;
            default: by = names;
        }
        List<String> out = new ArrayList<>(groups.keySet());
        out.sort(by);
        return out;
    }

    private static long newest(List<Bild> files) {
        long n = 0;
        for (Bild e : files) n = Math.max(n, e.modified);
        return n;
    }

    private static long oldest(List<Bild> files) {
        long n = Long.MAX_VALUE;
        for (Bild e : files) n = Math.min(n, e.modified);
        return n;
    }

    private static long bytes(List<Bild> files) {
        long n = 0;
        for (Bild e : files) n += e.size;
        return n;
    }
}
