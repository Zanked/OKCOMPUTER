package com.retrotech.client;

import java.nio.file.Files;
import java.nio.file.Path;

public class SaveIo {
    public static int writes;

    public static void write(Path f, String s) {
        writes++;
        try {
            Files.createDirectories(f.getParent());
            Files.writeString(f, s);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
