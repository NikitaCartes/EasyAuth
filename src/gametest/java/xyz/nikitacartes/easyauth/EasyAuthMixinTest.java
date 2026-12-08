package xyz.nikitacartes.easyauth;

//? if >= 1.21.5 {
import net.fabricmc.fabric.api.gametest.v1.GameTest;
//?} else {
/*import net.minecraft.gametest.framework.GameTest;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
*///?}
import net.minecraft.gametest.framework.GameTestHelper;

import org.spongepowered.asm.mixin.MixinEnvironment;

//? if >= 1.21.5 {
public class EasyAuthMixinTest {
@GameTest
//?} else {
/*public class EasyAuthMixinTest implements FabricGameTest {
@GameTest(template = EMPTY_STRUCTURE)
*///?}
    public void test(GameTestHelper context) {
        MixinEnvironment.getCurrentEnvironment().audit();
        context.succeed();
    }

    //? if >=26.4 {
    /*@GameTest
    public void buildsCommandSuggestionsForNonOperator(GameTestHelper helper) {
        var player = helper.makeMockServerPlayerInLevel();
        var source = player.createCommandSourceStack();
        var commands = source.getServer().getCommands();
        commands.suggestionBox().toPacket(player);

        helper.assertTrue(xyz.nikitacartes.easyauth.integrations.EasyAuthPermissions
                        .require("easyauth.commands.login", true).test(source),
                net.minecraft.network.chat.Component.literal("Non-operators must be allowed to log in"));
        helper.assertTrue(!xyz.nikitacartes.easyauth.integrations.EasyAuthPermissions
                        .require("easyauth.commands.auth.root", 3).test(source),
                net.minecraft.network.chat.Component.literal("Non-operators must not gain admin access"));
        helper.succeed();
    }
    *///?}
}