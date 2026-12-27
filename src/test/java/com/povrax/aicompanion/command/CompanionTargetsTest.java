package com.povrax.aicompanion.command;

import com.mojang.brigadier.StringReader;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;

public class CompanionTargetsTest {

    @Test
    public void targetArgumentAcceptsSelectorsAndLeavesFollowingValue() throws Exception {
        for (String selector : List.of("@a", "@e", "@p", "@n", "@r", "@s")) {
            StringReader reader = new StringReader(selector + " 10");
            assertEquals(selector, CompanionTargets.targetArgument().parse(reader));
            assertEquals(" 10", reader.getRemaining());
        }
    }

    @Test
    public void targetArgumentAcceptsQuotedNames() throws Exception {
        StringReader reader = new StringReader("\"Alex\" 10");
        assertEquals("Alex", CompanionTargets.targetArgument().parse(reader));
        assertEquals(" 10", reader.getRemaining());
    }
}
