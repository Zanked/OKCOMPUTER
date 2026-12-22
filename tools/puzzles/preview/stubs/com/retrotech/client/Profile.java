package com.retrotech.client;

import java.nio.file.Path;

public class Profile {
    public static Path dir = Path.of("/tmp/pz/profile");

    public static Path file(String name) {
        return dir.resolve(name);
    }
}
