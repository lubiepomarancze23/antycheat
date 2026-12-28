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

    void grace(long ms) {
        graceUntil = Math.max(graceUntil, System.currentTimeMillis() + ms);
        resetMovement();
    }

    void resetMovement() {
        airTicks = flyBuffer = speedBuffer = jesusBuffer = 0;
        fallDistance = avgSpeed = 0;
    }
}
