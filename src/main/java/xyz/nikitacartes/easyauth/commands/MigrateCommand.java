package xyz.nikitacartes.easyauth.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import xyz.nikitacartes.easyauth.event.AuthEventHandler;
import xyz.nikitacartes.easyauth.integrations.AuthPermissions;
import xyz.nikitacartes.easyauth.integrations.MojangApi;
import xyz.nikitacartes.easyauth.interfaces.PlayerAuth;
import xyz.nikitacartes.easyauth.storage.PlayerEntryV1;
import xyz.nikitacartes.easyauth.utils.AuthHelper;
import xyz.nikitacartes.easyauth.utils.IpLimitManager;
import xyz.nikitacartes.easyauth.utils.MigrationService;
import xyz.nikitacartes.easyauth.utils.PlayersCache;
import xyz.nikitacartes.easyauth.utils.StoneCutterUtils;

import java.io.IOException;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

//? if >=26.4 {
import static net.minecraft.commands.arguments.StringArgument.getString;
import static net.minecraft.commands.arguments.StringArgument.string;
import static net.minecraft.commands.arguments.StringArgument.word;
//?} else {
/*import static com.mojang.brigadier.arguments.StringArgumentType.getString;
import static com.mojang.brigadier.arguments.StringArgumentType.string;
import static com.mojang.brigadier.arguments.StringArgumentType.word;
*///?}
import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;
import static xyz.nikitacartes.easyauth.EasyAuth.*;
import static xyz.nikitacartes.easyauth.utils.EasyLogger.LogInfo;

/**
 * {@code /migrate <new nickname> <password>}: an offline player in a DISPLACED session moves the account
 * and its player data to a new nickname.
 */
public class MigrateCommand {
    // The entry of a DISPLACED player can belong to the premium player, thus the counters of the entry are not used.
    // ponytail: in-memory counters, a server restart resets them
    private static final Map<String, Integer> tries = new HashMap<>();
    private static final Map<String, ZonedDateTime> kickedDates = new HashMap<>();

    public static void registerCommand(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(literal("migrate")
                .requires(AuthPermissions.require("easyauth.commands.migrate", true))
                .then(argument("nickname", word())
                        .then(argument("password", string())
                                .executes(ctx -> migrate(ctx.getSource(), getString(ctx, "nickname"), getString(ctx, "password")))))
                .executes(ctx -> {
                    ((PlayerAuth) ctx.getSource().getPlayerOrException()).easyAuth$sendAuthMessage();
                    return 0;
                }));
    }

    private static int migrate(CommandSourceStack source, String newName, String password) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        PlayerAuth playerAuth = (PlayerAuth) player;
        MigrationService.Takeover takeover = playerAuth.easyAuth$getTakeover();
        if (takeover == null || takeover.kind() != MigrationService.Kind.DISPLACED) {
            langConfig.takeoverCommandUnavailable.send(source);
            return 0;
        }

        String oldName = StoneCutterUtils.getUsername(player);
        String key = oldName.toLowerCase(Locale.ROOT);
        ZonedDateTime kickedDate = kickedDates.get(key);
        if (kickedDate != null && kickedDate.plusSeconds(config.resetLoginAttemptsTimeout).isAfter(ZonedDateTime.now())) {
            player.connection.disconnect(langConfig.loginTriesExceeded.get());
            return 0;
        }
        if (!AuthEventHandler.usernamePattern.matcher(newName).matches()) {
            langConfig.disallowedUsername.send(source, extendedConfig.usernameRegexp);
            return 0;
        }
        if (newName.equalsIgnoreCase(oldName)) {
            langConfig.migrateNameTaken.send(source, newName);
            return 0;
        }

        PlayerEntryV1 playerData = playerAuth.easyAuth$getPlayerEntryV1();
        // After /claim, the entry belongs to the premium player and keeps the offline password separately
        String hash = playerData.offlinePassword != null ? playerData.offlinePassword : playerData.password;
        MinecraftServer server = player.server;
        THREADPOOL.submit(() -> {
            boolean correct = AuthHelper.verifyPassword(password.toCharArray(), hash);
            UUID premiumUuid = null;
            boolean lookupFailed = false;
            PlayerEntryV1 stored = null;
            if (correct) {
                try {
                    premiumUuid = MojangApi.getUuid(newName);
                } catch (IOException e) {
                    lookupFailed = true;
                }
                stored = DB.getUserData(newName);
            }
            UUID finalPremiumUuid = premiumUuid;
            boolean finalLookupFailed = lookupFailed;
            PlayerEntryV1 finalStored = stored;
            server.execute(() -> finish(source, player, newName, hash, correct, finalLookupFailed, finalPremiumUuid, finalStored));
        });
        return 1;
    }

    private static void finish(CommandSourceStack source, ServerPlayer player, String newName, String hash,
                               boolean correct, boolean lookupFailed, UUID premiumUuid, PlayerEntryV1 stored) {
        // The first /migrate disconnects the player, but a second one can arrive before the disconnect
        if (player.hasDisconnected() || MigrationService.hasPendingMigration(player.getUUID())) {
            return;
        }
        String oldName = StoneCutterUtils.getUsername(player);
        if (!correct) {
            String key = oldName.toLowerCase(Locale.ROOT);
            int count = tries.merge(key, 1, Integer::sum);
            if (config.maxLoginTries != -1 && count >= config.maxLoginTries) {
                tries.remove(key);
                kickedDates.put(key, ZonedDateTime.now());
                player.connection.disconnect(langConfig.loginTriesExceeded.get());
                return;
            }
            langConfig.wrongPassword.send(source);
            return;
        }
        if (lookupFailed) {
            langConfig.migrateFailed.send(source);
            return;
        }
        if (premiumUuid != null) {
            langConfig.migratePremiumName.send(source, newName);
            return;
        }
        PlayerEntryV1 target = PlayersCache.get(newName);
        if (target == null) {
            target = stored;
        }
        // An entry without a password and without a player is free: an offline player joined but did not register.
        // A forced UUID would give the player data of another UUID to the entry.
        if (target != null && (!target.password.isEmpty()
                || target.onlineAccount == PlayerEntryV1.OnlineAccount.TRUE
                || target.forcedUuid != null
                || AuthEventHandler.getOnlinePlayer(player.server.getPlayerList(), target.username) != null)) {
            langConfig.migrateNameTaken.send(source, newName);
            return;
        }

        PlayerEntryV1 playerData = ((PlayerAuth) player).easyAuth$getPlayerEntryV1();
        boolean isNew = target == null;
        PlayerEntryV1 entry = isNew ? new PlayerEntryV1(newName) : target;
        UUID newUuid = UUIDUtil.createOfflinePlayerUUID(entry.username);
        entry.password = hash;
        entry.onlineAccount = PlayerEntryV1.OnlineAccount.FALSE;
        entry.registrationDate = playerData.registrationDate;
        entry.loginTries = 0;
        entry.uuid = newUuid;

        // Reserve the new nickname at once.
        // ponytail: a login with the new nickname before the database write ends replaces the reservation in the cache.
        // The window is the time of one database write. Write synchronously if this ever happens.
        PlayersCache.put(entry.username, entry);
        THREADPOOL.execute(() -> {
            if (isNew) {
                DB.registerUser(entry);
            } else {
                DB.updateUserData(entry);
            }
        });

        LogInfo("Player " + oldName + " migrated to " + entry.username + ". The player data moves from " + player.getUUID() + " to " + newUuid + " at disconnect");
        // Until the files move, the old entry keeps them away from the premium player
        MigrationService.scheduleMigration(player.getUUID(), newUuid, () -> {
            if (playerData.onlineAccount == PlayerEntryV1.OnlineAccount.TRUE) {
                // The premium player used /claim and keeps the entry
                playerData.offlinePassword = null;
            } else {
                // MIGRATE_ALWAYS: the premium player gets the nickname at the next join
                playerData.password = "";
                playerData.onlineAccount = PlayerEntryV1.OnlineAccount.UNKNOWN;
                IpLimitManager.invalidateCache(playerData.lastIp);
                playerData.lastIp = "";
            }
            playerData.update();
            StoneCutterUtils.copyWhitelistEntry(player, newUuid, entry.username);
        }, () -> {
            // The new nickname is free again: the player can use /migrate again from the old nickname
            entry.password = "";
            entry.update();
        });
        player.connection.disconnect(langConfig.migrateSuccess.get(entry.username));
    }
}
