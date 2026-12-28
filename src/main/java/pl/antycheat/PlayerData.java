package pl.antycheat;

import org.bukkit.Location;
import java.util.ArrayDeque;
import java.util.UUID;

public class PlayerData {
    Location safe;          // ostatnia poprawna pozycja na ziemi
    Location setbackTarget; // cel naszego cofniecia
    long graceUntil, lastAlert, lastFallDamage, lastAttack;
    int airTicks, flyBuffer, speedBuffer, jesusBuffer, angleBuffer, hitboxBuffer, wallBuffer;
    double fallDistance, avgSpeed;
    UUID lastTarget;
    final ArrayDeque<Long> attacks = new ArrayDeque<>();
    double vl;
    long frozenUntil;
    double lastDy;
    long placeLockUntil;
    int gravBuffer, scaffoldBuffer, nukerBuffer;
    final ArrayDeque<Long> places = new ArrayDeque<>(), breaks = new ArrayDeque<>(), bridge = new ArrayDeque<>();
    final ArrayDeque<org.bukkit.util.BoundingBox> history = new ArrayDeque<>(); // pozycje z ostatnich tickow

    void grace(long ms) {
        graceUntil = Math.max(graceUntil, System.currentTimeMillis() + ms);
        resetMovement();
    }

    void resetMovement() {
        airTicks = flyBuffer = speedBuffer = jesusBuffer = gravBuffer = 0;
        lastDy = 0;
        fallDistance = avgSpeed = 0;
    }
}
