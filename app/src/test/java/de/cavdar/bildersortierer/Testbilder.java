package de.cavdar.bildersortierer;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;

/** Erzeugt kleine echte PNG-Dateien. Die Tests benutzen nie fremde Bilder. */
public final class Testbilder {
    public static byte[] png(int rgb) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(new byte[]{(byte) 137, 'P', 'N', 'G', 13, 10, 26, 10});
        chunk(out, "IHDR", new byte[]{0, 0, 0, 8, 0, 0, 0, 8, 8, 2, 0, 0, 0});
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        try (DeflaterOutputStream z = new DeflaterOutputStream(data)) {
            for (int y = 0; y < 8; y++) {
                z.write(0);
                for (int x = 0; x < 8; x++) {
                    z.write(rgb >> 16);
                    z.write(rgb >> 8);
                    z.write(rgb);
                }
            }
        }
        chunk(out, "IDAT", data.toByteArray());
        chunk(out, "IEND", new byte[0]);
        return out.toByteArray();
    }

    private static void chunk(ByteArrayOutputStream out, String type, byte[] data) throws IOException {
        DataOutputStream d = new DataOutputStream(out);
        d.writeInt(data.length);
        CRC32 crc = new CRC32();
        crc.update(type.getBytes("US-ASCII"));
        crc.update(data);
        d.writeBytes(type);
        d.write(data);
        d.writeInt((int) crc.getValue());
    }

    public static File write(File dir, String name, int rgb) throws IOException {
        dir.mkdirs();
        File f = new File(dir, name);
        Files.write(f.toPath(), png(rgb));
        return f;
    }
}
