package xyz.nikitacartes.easyauth.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import xyz.nikitacartes.easyauth.integrations.AuthPermissions;
import xyz.nikitacartes.easyauth.interfaces.PlayerAuth;
import xyz.nikitacartes.easyauth.storage.PlayerEntryV1;
import xyz.nikitacartes.easyauth.utils.IpLimitManager;
import xyz.nikitacartes.easyauth.utils.MigrationService;
import xyz.nikitacartes.easyauth.utils.StoneCutterUtils;

import static net.minecraft.commands.Commands.literal;
import static xyz.nikitacartes.easyauth.EasyAuth.langConfig;
import static xyz.nikitacartes.easyauth.utils.EasyLogger.LogInfo;

/**
 * {@code /claim}: a premium player in a CONTESTED session takes the nickname without the offline progress.
 * The offline account waits for {@code /migrate} from its owner.
 */
public class ClaimCommand {

    public static void registerCommand(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(literal("claim")
                .requires(AuthPermissions.require("easyauth.commands.claim", true))
                .executes(ctx -> claim(ctx.getSource())));
    }

    private static int claim(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        PlayerAuth playerAuth = (PlayerAuth) player;
        MigrationService.Takeover takeover = playerAuth.easyAuth$getTakeover();
        if (takeover == null || takeover.kind() != MigrationService.Kind.CONTESTED) {
            langConfig.takeoverCommandUnavailable.send(source);
            return 0;
        }

        PlayerEntryV1 playerData = playerAuth.easyAuth$getPlayerEntryV1();
        LogInfo("Premium player " + StoneCutterUtils.getUsername(player) + " (" + takeover.premiumUuid() + ") claimed the nickname. The offline account waits for /migrate");
        playerData.onlineAccount = PlayerEntryV1.OnlineAccount.TRUE;
        playerData.premiumUuid = takeover.premiumUuid();
        playerData.offlinePassword = playerData.password;
        playerData.password = "";
        playerData.loginTries = 0;
        String oldIp = playerData.lastIp;
        playerData.lastIp = "";
        playerData.update();
        IpLimitManager.invalidateCache(oldIp);

        // The session uses the offline UUID. The next join uses the premium UUID with new player data.
        player.connection.disconnect(langConfig.premiumClaimFresh.get());
        return 1;
    }
}
