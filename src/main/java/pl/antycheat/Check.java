package pl.antycheat;

public enum Check {
    FLY, SPEED, NOFALL, JESUS, REACH, KILLAURA, AUTOCLICKER, HITBOX, WALL, SCAFFOLD, NUKER;

    public String id() { return name().toLowerCase(java.util.Locale.ROOT); }

    public static Check byId(String s) {
        for (Check c : values()) if (c.id().equalsIgnoreCase(s)) return c;
        return null;
    }
}
