package com.povrax.aicompanion.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import com.povrax.aicompanion.core.CompanionBlackboard;
import net.minecraft.commands.CommandSourceStack;
import org.junit.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class CompanionAttitudeCommandTest {
    @Test
    public void viewerColorsMatchAttitudeGroups() {
        assertEquals("§c", CompanionTargets.color(CompanionBlackboard.Attitude.ENEMY));
        assertEquals("§e", CompanionTargets.color(CompanionBlackboard.Attitude.NEUTRAL));
        assertEquals("§a", CompanionTargets.color(CompanionBlackboard.Attitude.ALLY));
    }

    @Test
    public void allAttitudeCommandsAreRegisteredForNamesAndSelectors() {
        CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
        CompanionCommand.register(dispatcher);
        CommandNode<CommandSourceStack> companion = dispatcher.getRoot().getChild("companion");
        assertNotNull(companion);
        for (String name : List.of("sit", "stand", "state", "playerstate", "attack", "stop")) {
            assertNotNull(name, companion.getChild(name));
        }
        assertNotNull(companion.getChild("sit").getChild("@a"));
        assertNotNull(companion.getChild("attack").getChild("@s"));
    }

    @Test
    public void stopCommandBaselineClearsCombatAndViewerOverrides() {
        CompanionBlackboard board = new CompanionBlackboard();
        UUID viewer = UUID.randomUUID();
        board.sitting = true;
        board.sitting = false;
        board.busyWithCombat = true;
        board.forcedAttackViewer = viewer;
        board.perPlayerAttitudes.put(viewer, CompanionBlackboard.Attitude.ENEMY);
        board.stopCombat();
        assertTrue(!board.sitting);
        assertTrue(!board.busyWithCombat);
        assertTrue(board.perPlayerAttitudes.isEmpty());
        assertEquals(null, board.forcedAttackViewer);
    }
}
