package dev.frost.util;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;

/** Saves/loads an object's public fields (int, long, float, boolean, String) as a .properties file. */
public final class PropsMapper {
    private PropsMapper() {}

    public static void save(Object o, Path file) throws IOException {
        Properties p = new Properties();
        try {
            for (Field f : o.getClass().getFields()) {
                if (Modifier.isStatic(f.getModifiers()) || Modifier.isFinal(f.getModifiers())) continue;
                p.setProperty(f.getName(), String.valueOf(f.get(o)));
            }
        } catch (IllegalAccessException e) { throw new IOException(e); }
        if (file.getParent() != null) Files.createDirectories(file.getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) { p.store(w, "Frost Client"); }
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Tolerant: missing or unparsable keys keep their default. Returns number of bad values. */
    public static int load(Object o, Path file) throws IOException {
        if (!Files.exists(file)) return 0;
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) { p.load(r); }
        int bad = 0;
        for (Field f : o.getClass().getFields()) {
            if (Modifier.isStatic(f.getModifiers()) || Modifier.isFinal(f.getModifiers())) continue;
            String v = p.getProperty(f.getName());
            if (v == null) continue;
            try {
                Class<?> t = f.getType();
                if (t == int.class) f.setInt(o, Integer.parseInt(v.trim()));
                else if (t == long.class) f.setLong(o, Long.parseLong(v.trim()));
                else if (t == float.class) f.setFloat(o, Float.parseFloat(v.trim()));
                else if (t == boolean.class) {
                    String s = v.trim().toLowerCase();
                    if (!s.equals("true") && !s.equals("false")) throw new NumberFormatException(v);
                    f.setBoolean(o, Boolean.parseBoolean(s));
                } else if (t == String.class) f.set(o, v);
            } catch (ReflectiveOperationException | NumberFormatException e) { bad++; }
        }
        return bad;
    }
}
