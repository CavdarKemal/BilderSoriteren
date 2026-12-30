package de.cavdar.bildersortierer;

import static org.junit.Assert.assertEquals;

import de.cavdar.bildersortierer.core.Bild;
import de.cavdar.bildersortierer.core.Namen;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/**
 * referenz.tsv enthält die Ergebnisse, die das JavaScript der Web-Vorlage für erfundene Dateinamen
 * liefert: Wortzahl, eigene Liste, Namen, Gruppen.
 */
public class VorlageTest {
    @Test
    public void gleicheGruppenWieDieWebVorlage() throws IOException {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(
                getClass().getResourceAsStream("/referenz.tsv"), StandardCharsets.UTF_8))) {
            int cases = 0;
            for (String line; (line = in.readLine()) != null; cases++) {
                String[] f = line.split("\t", -1);
                List<Bild> list = new ArrayList<>();
                for (String n : f[2].split("\\|")) list.add(new Bild(new File("/nirgends", n), ""));
                Namen.regroup(list, f[0].equals("auto") ? Namen.AUTO : Integer.parseInt(f[0]),
                        f[1].replace("\\n", "\n"));
                List<String> groups = new ArrayList<>();
                for (Bild e : list) groups.add(e.group);
                assertEquals("Fall " + cases + ": " + f[2], f[3], String.join("|", groups));
            }
            assertEquals(300, cases);
        }
    }
}
