package com.povrax.aicompanion.combat;

import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionDebugEvents;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;

/** Dedicated file telemetry plus the common server-to-HUD debug event stream. */
public final class CombatDebugLogger {
    private static PrintWriter writer;
    private static boolean failed;
    private static String lastBranch = "";
    private static String lastTarget = "";
    private static String lastReason = "";

    private CombatDebugLogger() {
    }

    /** Emit an X-ray sample every combat/scan tick and a decision on a branch/target change. */
    public static synchronized void tick(CompanionPlayer self, LivingEntity target,
                                         CompanionBlackboard board, String branch, String reason) {
        tick(self, target, board, branch, reason, 0);
    }

    public static synchronized void tick(CompanionPlayer self, LivingEntity target,
                                         CompanionBlackboard board, String branch, String reason,
                                         int shieldHoldTicks) {
        String targetId = target == null ? "none" : target.getUUID().toString();
        String message = format(self, target, board, branch, reason, shieldHoldTicks);
        emit("COMBAT_XRAY", "[COMBAT_XRAY]", message);
        if (!branch.equals(lastBranch) || !targetId.equals(lastTarget) || !reason.equals(lastReason)) {
            emit("COMBAT_DECISION", "[COMBAT_DECISION]", message);
            lastBranch = branch;
            lastTarget = targetId;
            lastReason = reason;
        }
    }

    public static synchronized void scan(CompanionPlayer self, CompanionBlackboard board, String reason) {
        scan(self, board, reason, 0);
    }

    public static synchronized void scan(CompanionPlayer self, CompanionBlackboard board, String reason,
                                         int shieldHoldTicks) {
        tick(self, null, board, "SCAN_TARGETS", reason, shieldHoldTicks);
    }

    public static String format(CompanionPlayer self, LivingEntity target, CompanionBlackboard board,
                                String branch, String reason) {
        return format(self, target, board, branch, reason, 0);
    }

    public static String format(CompanionPlayer self, LivingEntity target, CompanionBlackboard board,
                                String branch, String reason, int shieldHoldTicks) {
        double distance = target == null || self == null ? Double.NaN : CombatDefenseAndWeapon.attackDistance(self, target);
        float health = target == null ? Float.NaN : target.getHealth();
        float cooldown = self == null ? Float.NaN : self.getAttackStrengthScale(0.5F);
        float yawDelta = self == null || target == null ? Float.NaN : CombatDefenseAndWeapon.yawDelta(self, target);
        String attitude = board == null ? "none" : board.state + "/" + board.playerState;
        String stance = board == null ? "none" : board.combatStand ? "COMBAT"
                : board.sitting ? "SIT" : board.standingHold ? "STAND" : "FOLLOW";
        String block = self == null ? "unknown" : self.horizontalCollision ? "horizontal-collision" : "none";
        String inputs = self == null ? "zza=NaN,xxa=NaN,yya=NaN,jump=false,sprint=false,shift=false"
                : "zza=" + self.zza + ",xxa=" + self.xxa + ",yya=" + self.yya + ",jump=" + self.companionJumping()
                + ",sprint=" + self.isSprinting() + ",shift=" + self.isShiftKeyDown();
        return String.format(Locale.ROOT,
                "xyz=%.3f,%.3f,%.3f yaw=%.2f pitch=%.2f target=%s hp=%.2f health=%.2f distance=%.3f "
                        + "attitude=%s stance=%s decision=%s branch=%s stall=%s block=%s cooldown=%.3f "
                        + "cooldownPct=%.1f%% shieldHoldTicks=%d yawDelta=%.2f %s reason=%s",
                self == null ? Double.NaN : self.getX(), self == null ? Double.NaN : self.getY(),
                self == null ? Double.NaN : self.getZ(), self == null ? Float.NaN : self.getYRot(),
                self == null ? Float.NaN : self.getXRot(), target == null ? "none" : target.getName().getString(),
                health, health, distance, attitude, stance, branch, branch, reason, block, cooldown,
                cooldown * 100.0F, shieldHoldTicks, yawDelta, inputs, reason);
    }

    private static void emit(String source, String tag, String message) {
        try {
            CompanionDebugEvents.log(source, message);
        } catch (RuntimeException ignored) {
            // A HUD listener must not interrupt combat or the dedicated file path.
        }
        write(tag, message);
    }

    private static void write(String tag, String message) {
        try {
            PrintWriter output = writer();
            if (output != null) {
                output.println(tag + " " + message);
                output.flush();
            }
        } catch (IOException | RuntimeException ignored) {
            failed = true;
            // Telemetry must never interrupt a combat tick.
        }
    }

    private static PrintWriter writer() throws IOException {
        if (failed) return null;
        if (writer == null) {
            Path path = Path.of(System.getProperty("aicompanion.combat.log", "combat.log")).toAbsolutePath();
            Path parent = path.getParent();
            if (parent != null) Files.createDirectories(parent);
            writer = new PrintWriter(Files.newBufferedWriter(path, StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND));
        }
        return writer;
    }

    public static synchronized void reset() {
        if (writer != null) writer.close();
        writer = null;
        failed = false;
        lastBranch = "";
        lastTarget = "";
        lastReason = "";
    }
}
