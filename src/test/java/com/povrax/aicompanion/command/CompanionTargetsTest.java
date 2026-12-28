package com.povrax.aicompanion.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import net.minecraft.commands.CommandSourceStack;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertFalse;

public class CompanionTargetsTest {

    @Test
    public void unquotedSelectorsAndFollowingValuesRemainParseable() {
        CommandDispatcher<CommandSourceStack> dispatcher = dispatcher();
        for (String command : List.of(
                "companion followdistance @a 10",
                "companion followrange @e 12",
                "companion changeskin @p Alex",
                "companion changemodel @n wide",
                "companion kill @r",
                "companion kill @s")) {
            assertFullyParsed(dispatcher, command);
        }
    }

    @Test
    public void quotedNamesRemainParseableWithStringArgumentType() {
        CommandDispatcher<CommandSourceStack> dispatcher = dispatcher();
        assertFullyParsed(dispatcher, "companion kill \"Alex\"");
        assertFullyParsed(dispatcher, "companion changeskin \"Alex Smith\" Alex");
    }

    private static CommandDispatcher<CommandSourceStack> dispatcher() {
        CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
        CompanionCommand.register(dispatcher);
        return dispatcher;
    }

    private static void assertFullyParsed(CommandDispatcher<CommandSourceStack> dispatcher, String command) {
        ParseResults<CommandSourceStack> result = dispatcher.parse(command, null);
        assertFalse(command + " was not fully parsed: " + result.getExceptions(), result.getReader().canRead());
    }
}
