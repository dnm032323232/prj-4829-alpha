package com.povrax.aicompanion.core;

import net.minecraft.world.damagesource.DamageSource;

/** Shared orchestration for module execution and entity-state telemetry. */
public final class CompanionSystemLog {
    private CompanionSystemLog() {
    }

    /** Run one module with before/after state capture and preserve its original failure. */
    public static void moduleTick(CompanionModule module, CompanionBlackboard board, CompanionPlayer self) {
        String moduleName = module.getClass().getName();
        CompanionBlackboard.Snapshot before = board.snapshot();
        CompanionDebugEvents.traceAt(moduleName, "tick", "EXEC", "module=" + moduleName);
        try {
            module.tick(board, self);
        } catch (RuntimeException error) {
            CompanionDebugEvents.traceExceptionAt(moduleName, "tick", "CRASH", error);
            throw error;
        } finally {
            CompanionBlackboard.Snapshot after = board.snapshot();
            if (CompanionDebugEvents.isSystemLogEnabled()) {
                for (String change : board.diff(before, after, moduleName)) {
                    CompanionDebugEvents.traceMessageAt(moduleName, "tick", change);
                }
            }
        }
    }

    /** Add the same entity snapshot to every aquatic decision. */
    public static void aquatic(CompanionPlayer self, String decision, String details) {
        if (!CompanionDebugEvents.isSystemLogEnabled()) return;
        String state = "pose=" + self.getPose() + " position=" + self.position()
                + " velocity=" + self.getDeltaMovement() + " air=" + self.getAirSupply()
                + " inputs=zza=" + self.zza + ",xxa=" + self.xxa + ",yya=" + self.yya
                + ",jump=" + self.companionJumping() + ",sprint=" + self.isSprinting()
                + ",shift=" + self.isShiftKeyDown();
        CompanionDebugEvents.trace(decision, details + " | " + state);
    }

    public static void aquaticHeartbeat(CompanionPlayer self, String decision, String details) {
        if (CompanionDebugEvents.isSystemLogEnabled() && CompanionDebugEvents.currentTick() % 5 == 0) {
            aquatic(self, decision, details);
        }
    }

    /** Log an intent while returning the very same object to the caller. */
    public static <T> T intent(CompanionPlayer self, T intent) {
        if (!CompanionDebugEvents.isSystemLogEnabled()) return intent;
        aquatic(self, "INTENT", String.valueOf(intent));
        return intent;
    }

    public static void hurt(CompanionPlayer self, DamageSource source, float amount) {
        if (!CompanionDebugEvents.isSystemLogEnabled()) return;
        aquatic(self, "HURT", "msgId=" + source.getMsgId() + " amount=" + amount);
    }
}
