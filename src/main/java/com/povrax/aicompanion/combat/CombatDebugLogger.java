package com.povrax.aicompanion.combat;

import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;

/** Dedicated, server-thread combat telemetry; no Minecraft client classes are involved. */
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
        String targetId = target == null ? "none" : target.getUUID().toString();
        write("[COMBAT_XRAY]", format(self, target, board, branch, reason));
        if (!branch.equals(lastBranch) || !targetId.equals(lastTarget) || !reason.equals(lastReason)) {
            write("[COMBAT_DECISION]", format(self, target, board, branch, reason));
            lastBranch = branch;
            lastTarget = targetId;
            lastReason = reason;
        }
    }

    public static synchronized void scan(CompanionPlayer self, CompanionBlackboard board, String reason) {
        tick(self, null, board, "SCAN_TARGETS", reason);
    }

    public static String format(CompanionPlayer self, LivingEntity target, CompanionBlackboard board,
                                String branch, String reason) {
        double distance = target == null || self == null ? Double.NaN : self.distanceTo(target);
        float health = target == null ? Float.NaN : target.getHealth();
        float cooldown = self == null ? Float.NaN : self.getAttackStrengthScale(0.5F);
        float yawDelta = self == null || target == null ? Float.NaN
                : CombatDefenseAndWeapon.yawDelta(self, target);
        String attitude = board == null ? "none" : board.state + "/" + board.playerState;
        String inputs = self == null ? "zza=NaN,xxa=NaN,jump=false,sprint=false"
                : "zza=" + self.zza + ",xxa=" + self.xxa + ",jump=" + self.companionJumping()
                + ",sprint=" + self.isSprinting();
        return String.format(Locale.ROOT,
                "target=%s distance=%.3f health=%.2f attitude=%s branch=%s cooldown=%.3f yawDelta=%.2f %s reason=%s",
                target == null ? "none" : target.getName().getString(), distance, health, attitude,
                branch, cooldown, yawDelta, inputs, reason);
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
