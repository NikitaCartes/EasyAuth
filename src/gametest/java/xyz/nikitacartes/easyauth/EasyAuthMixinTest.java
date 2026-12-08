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
    /*@GameTest(maxTicks = 20000)
    public void registrationAndLoginCommands(GameTestHelper helper) {
        var player = helper.makeMockServerPlayerInLevel();
        var auth = (xyz.nikitacartes.easyauth.interfaces.PlayerAuth) player;
        // The embedded player skips the network login hook that normally creates this row.
        var entry = EasyAuth.DB.getUserDataOrCreate("ea" + java.util.UUID.randomUUID().toString().substring(0, 12));
        auth.easyAuth$setPlayerEntryV1(entry);
        auth.easyAuth$setAuthenticated(false);
        auth.easyAuth$setLoginDialogSuppressed(true);
        auth.easyAuth$setKickTimer(40000);
        var source = player.createCommandSourceStack();
        var commands = source.getServer().getCommands();
        var password = "GameTestOnly_826";

        commands.performPrefixedCommand(source, "register " + password + " NoMatch");
        helper.assertFalse(auth.easyAuth$isAuthenticated(), "Mismatched confirmation was accepted");
        commands.performPrefixedCommand(source, "register " + password + " " + password);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    var stored = EasyAuth.DB.getUserData(entry.username);
                    helper.assertTrue(stored != null && !stored.password.isEmpty(), "Registration was not persisted");
                    helper.assertFalse(stored.password.equals(password), "Password was stored in plaintext");
                    helper.assertTrue(auth.easyAuth$isAuthenticated(), "Registration did not authenticate the player");
                })
                .thenExecute(() -> {
                    auth.easyAuth$setAuthenticated(false);
                    commands.performPrefixedCommand(source, "login WrongGameTestPassword");
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(entry.loginTries == 1, "Wrong login attempt did not count");
                    helper.assertFalse(auth.easyAuth$isAuthenticated(), "Wrong password authenticated the player");
                })
                .thenExecute(() -> commands.performPrefixedCommand(source, "login " + password))
                .thenWaitUntil(() -> {
                    helper.assertTrue(auth.easyAuth$isAuthenticated(), "Correct password did not authenticate the player");
                    helper.assertTrue(entry.loginTries == 0, "Successful login did not reset retries");
                })
                .thenExecute(() -> EasyAuth.DB.deleteUserData(entry.username))
                .thenSucceed();
    }

    @GameTest
    public void retryLimitDisconnectsPlayer(GameTestHelper helper) {
        var player = helper.makeMockServerPlayerInLevel();
        var auth = (xyz.nikitacartes.easyauth.interfaces.PlayerAuth) player;
        var entry = EasyAuth.DB.getUserDataOrCreate("ea" + java.util.UUID.randomUUID().toString().substring(0, 12));
        auth.easyAuth$setPlayerEntryV1(entry);
        auth.easyAuth$setAuthenticated(false);
        auth.easyAuth$setLoginDialogSuppressed(true);
        auth.easyAuth$setKickTimer(40000);
        helper.assertTrue(player.connection.isAcceptingMessages(), "Test player must start connected");
        entry.loginTries = EasyAuth.config.maxLoginTries - 1;
        xyz.nikitacartes.easyauth.commands.LoginCommand.recordFailedAttempt(player, entry);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    helper.assertFalse(player.connection.isAcceptingMessages(), "Retry limit did not disconnect the player");
                    helper.assertTrue(entry.loginTries == 0, "Retry counter did not reset");
                    helper.assertFalse(auth.easyAuth$isAuthenticated(), "Retry-limit failure authenticated the player");
                    var stored = EasyAuth.DB.getUserData(entry.username);
                    helper.assertTrue(stored != null && stored.lastKickedDate.isAfter(EasyAuth.getUnixZero()),
                            "Retry-limit kick was not persisted");
                })
                .thenExecute(() -> EasyAuth.DB.deleteUserData(entry.username))
                .thenSucceed();
    }

    @GameTest
    public void unauthenticatedPlayerTimesOut(GameTestHelper helper) {
        var player = helper.makeMockServerPlayerInLevel();
        var auth = (xyz.nikitacartes.easyauth.interfaces.PlayerAuth) player;
        auth.easyAuth$setPlayerEntryV1(EasyAuth.DB.getUserDataOrCreate("test-mock-player"));
        auth.easyAuth$setAuthenticated(false);
        auth.easyAuth$setLoginDialogSuppressed(true);
        helper.assertTrue(player.connection.isAcceptingMessages(), "Test player must start connected");
        auth.easyAuth$setKickTimer(0);
        player.doTick();
        helper.succeedWhen(() -> helper.assertFalse(player.connection.isAcceptingMessages(),
                "Login timeout did not disconnect the player"));
    }

    @GameTest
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