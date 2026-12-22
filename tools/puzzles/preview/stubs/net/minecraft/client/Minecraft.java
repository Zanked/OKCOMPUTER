package net.minecraft.client;

public class Minecraft {
    public static class Level {
        public long getDayTime() {
            return 6000;
        }
    }

    public Level level;

    public static Minecraft getInstance() {
        return new Minecraft();
    }
}
