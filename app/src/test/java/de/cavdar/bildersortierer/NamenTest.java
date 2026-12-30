package de.cavdar.bildersortierer;

import static org.junit.Assert.assertEquals;

import de.cavdar.bildersortierer.core.Bild;
import de.cavdar.bildersortierer.core.Namen;
import de.cavdar.bildersortierer.core.Ordner;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class NamenTest {
    private static List<Bild> group(int mode, String own, String... names) {
        List<Bild> list = new ArrayList<>();
        for (String n : names) list.add(new Bild(new File("/nirgends", n), ""));
        Namen.regroup(list, mode, own);
        return list;
    }

    private static void all(String expected, List<Bild> list) {
        for (Bild e : list) assertEquals(e.name(), expected, e.group);
    }

    @Test
    public void schreibweisenEinerPerson() {
        all("Anna Schmidt", group(Namen.AUTO, "", "anna_schmidt_02.jpg", "AnnaSchmidt3.jpg",
                "IMG_2024_Anna-Schmidt (1).jpg"));
    }

    @Test
    public void tuerkischUndUmlaute() {
        assertEquals(Namen.fold("Çiğdem"), Namen.fold("CIGDEM"));
        assertEquals("strasse", Namen.fold("Straße"));
        assertEquals("ilayda", Namen.fold("İlayda"));
        List<Bild> l = group(Namen.AUTO, "", "Çiğdem_1.jpg", "CIGDEM 2.jpg", "cigdem3.jpg");
        assertEquals(l.get(0).group, l.get(1).group);
        assertEquals(l.get(0).group, l.get(2).group);
        assertEquals("cigdem", Namen.fold(l.get(0).group));
    }

    @Test
    public void ohneNamen() {
        all("", group(Namen.AUTO, "", "IMG_20240101_120000.jpg", "DSC0001.jpg",
                "Screenshot_2024.png", "3f2a9c4b7d1e8a6f.jpg", "Xyzzy.jpg"));
    }

    @Test
    public void unbekannterNameAbZweiBildern() {
        all("Zorka", group(Namen.AUTO, "", "zorka_1.jpg", "Zorka_2.jpg"));
    }

    @Test
    public void wortzahl() {
        all("Anna", group(1, "", "anna_schmidt_1.jpg", "anna_schmidt_2.jpg"));
        all("Anna Maria Schmidt", group(3, "", "anna_maria_schmidt.jpg"));
    }

    @Test
    public void eigeneListeHatVorrang() {
        all("Frau Özdemir", group(Namen.AUTO, "Frau Özdemir\nx", "frau_ozdemir_anna.jpg", "FrauOezdemir.jpg".replace("Oe", "O")));
    }

    @Test
    public void handzuordnungBleibt() {
        List<Bild> l = group(Namen.AUTO, "", "anna_1.jpg");
        l.get(0).group = "Berta";
        l.get(0).manual = true;
        Namen.regroup(l, Namen.AUTO, "");
        assertEquals("Berta", l.get(0).group);
    }

    @Test
    public void ordnernamen() {
        assertEquals("a_b", Ordner.folderName("a/b."));
        assertEquals("con_", Ordner.folderName("con"));
        assertEquals("_.x", Ordner.folderName(".x"));
    }
}
