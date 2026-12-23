package xyz.nikitacartes.easyauth.utils;

import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import xyz.nikitacartes.easyauth.config.ExtendedConfigV1.PremiumNicknameMode;
import xyz.nikitacartes.easyauth.storage.PlayerEntryV1;
import xyz.nikitacartes.easyauth.storage.PlayerEntryV1.OnlineAccount;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

import static xyz.nikitacartes.easyauth.EasyAuth.config;
import static xyz.nikitacartes.easyauth.EasyAuth.extendedConfig;
import static xyz.nikitacartes.easyauth.utils.EasyLogger.LogDebug;
import static xyz.nikitacartes.easyauth.utils.EasyLogger.LogError;
import static xyz.nikitacartes.easyauth.utils.EasyLogger.LogInfo;

/**
 * Gives a nickname of an offline player to the premium player with the same nickname.
 * See {@link PremiumNicknameMode} for the modes.
 */
public class MigrationService {

    public enum Kind {
        /**
         * A verified premium player joins in the offline account with the same nickname.
         * The player enters the offline password with /login, or starts over with /claim.
         */
        CONTESTED,
        /**
         * An offline player lost the nickname to a premium player.
         * The player can only move the account to a new nickname with /migrate.
         */
        DISPLACED
    }

    /**
     * Takeover state of one connection. The login phase sets it, and the player keeps it for the session.
     *
     * @param premiumUuid Mojang UUID of a CONTESTED player, null for DISPLACED
     * @param premiumName nickname of a CONTESTED player in the letter case of the Mojang account, null for DISPLACED
     */
    public record Takeover(Kind kind, UUID premiumUuid, String premiumName) {
    }

    public enum Login {
        /** Skip the Mojang session check and use the offline profile. */
        OFFLINE,
        /** Continue with the vanilla Mojang session check. */
        ONLINE,
        /** Do the vanilla Mojang session check, then use the offline profile. */
        CONTESTED,
        /** Use the offline profile in the DISPLACED state. */
        DISPLACED,
        /** Disconnect: the nickname belongs to a premium account. */
        KICK
    }

    /**
     * @param store new value of {@link PlayerEntryV1#onlineAccount}, null to keep the stored value
     */
    public record Decision(Login login, OnlineAccount store) {
    }

    public interface MojangLookup {
        UUID premiumUuid() throws IOException;
    }

    private static final Pattern MOJANG_NAME = Pattern.compile("^[a-zA-Z0-9_]{1,16}$");

    /**
     * @param to       UUID that gets the player data
     * @param commit   changes of the entries, applied after all files moved
     * @param rollback changes of the entries, applied when the files stay with the old UUID
     */
    private record PendingMigration(UUID to, Runnable commit, Runnable rollback) {
    }

    // Accessed only on the server thread
    private static final Map<UUID, PendingMigration> pendingMigrations = new HashMap<>();

    public static PremiumNicknameMode mode() {
        // offline-by-default treats premium players as offline players until they use /account online
        if (config.offlineByDefault) {
            return PremiumNicknameMode.ALLOW;
        }
        return extendedConfig.offlinePlayersWithPremiumNicknames;
    }

    /**
     * Whether new takeovers can start: CONTESTED sessions (/claim), and DISPLACED sessions of MIGRATE_ALWAYS.
     * After an earlier /claim, the DISPLACED session (/migrate) starts even when this method returns false.
     */
    public static boolean takeoversEnabled() {
        // forced-offline-uuid gives the files of the offline player to the premium player.
        // A global password that is not single-use is not the password of one account.
        return !extendedConfig.forcedOfflineUuid && !(config.enableGlobalPassword && !config.singleUseGlobalPassword);
    }

    /**
     * Whether the entry belongs to an offline player that logged in at least once.
     */
    private static boolean hasAccount(PlayerEntryV1 row) {
        if (row == null) {
            return false;
        }
        if (!row.password.isEmpty()) {
            return true;
        }
        // With a global password that is not single-use, accounts have no own password
        return config.enableGlobalPassword && !config.singleUseGlobalPassword && !row.lastIp.isEmpty();
    }

    /**
     * UUID of the offline player data of the account with this nickname, for a premium player without own files
     * and for a premium player with forced-offline-uuid:
     * the forced UUID of the entry, or the offline UUID of the nickname in the letter case of the entry.
     */
    public static UUID offlineDataUuid(String name) {
        PlayerEntryV1 row = PlayersCache.get(name);
        if (row == null) {
            return UUIDUtil.createOfflinePlayerUUID(name);
        }
        if (row.forcedUuid != null && !row.forcedUuid.isEmpty()) {
            try {
                return UUID.fromString(row.forcedUuid);
            } catch (IllegalArgumentException e) {
                // The login logs the invalid forced UUID
            }
        }
        return UUIDUtil.createOfflinePlayerUUID(row.username);
    }

    /**
     * Whether a player with this UUID is the premium player that owns the nickname of the entry.
     */
    public static boolean isPremiumOwner(PlayerEntryV1 row, String name, UUID uuid) {
        return row != null && row.onlineAccount == OnlineAccount.TRUE
                && !uuid.equals(UUIDUtil.createOfflinePlayerUUID(name))
                && !uuid.toString().equals(row.forcedUuid)
                && (row.premiumUuid == null || row.premiumUuid.equals(uuid));
    }

    /**
     * Selects how a player logs in on a server with online-mode=true.
     *
     * @param takeovers value of {@link #takeoversEnabled()}
     * @param row       stored entry of the nickname, null for a new nickname
     * @param sentUuid  UUID that the client sent in the hello packet, null when the client sent none
     * @param mojang    lookup of the Mojang UUID of the nickname, called only when necessary
     */
    public static Decision decide(PremiumNicknameMode mode, boolean takeovers, PlayerEntryV1 row, String name, UUID sentUuid, MojangLookup mojang) {
        OnlineAccount account = row == null ? OnlineAccount.UNKNOWN : row.onlineAccount;
        boolean registered = hasAccount(row);

        if (account == OnlineAccount.TRUE) {
            // After /claim, a client that is not the premium player is the offline player that waits for /migrate
            if (row.offlinePassword != null && !Objects.equals(row.premiumUuid, sentUuid)) {
                return new Decision(Login.DISPLACED, null);
            }
            return new Decision(Login.ONLINE, null);
        }
        if (!MOJANG_NAME.matcher(name).matches()) {
            return new Decision(Login.OFFLINE, OnlineAccount.FALSE);
        }
        if (!takeovers) {
            // The premium player logs in with the offline password, the same as ALLOW.
            // The blocking modes still kick new offline players.
            mode = mode == PremiumNicknameMode.ALLOW || mode == PremiumNicknameMode.MIGRATE_ON_PREMIUM_JOIN
                    ? PremiumNicknameMode.ALLOW : PremiumNicknameMode.BLOCK_REGISTRATION;
        }
        if (account == OnlineAccount.FALSE) {
            // An offline client sends the offline UUID, thus it cannot be the premium player
            boolean offlineClient = sentUuid == null || sentUuid.equals(UUIDUtil.createOfflinePlayerUUID(name));
            // BLOCK_REGISTRATION checks an unregistered entry again: the player must not register the nickname
            boolean keepsNickname = mode == PremiumNicknameMode.MIGRATE_ON_PREMIUM_JOIN
                    || (mode == PremiumNicknameMode.BLOCK_REGISTRATION && registered);
            // /auth markAsOffline keeps the premium player in the offline account
            if (mode == PremiumNicknameMode.ALLOW || row.forcedOffline || (offlineClient && keepsNickname)) {
                return new Decision(Login.OFFLINE, null);
            }
        }

        UUID premiumUuid;
        try {
            premiumUuid = mojang.premiumUuid();
        } catch (IOException e) {
            // Keep the entry unchanged: the next join checks again.
            // A registered player logs in with the password. Other players must pass the Mojang session check.
            LogError("Failed to check nickname " + name + " for a premium account", e);
            return new Decision(registered ? Login.OFFLINE : Login.ONLINE, null);
        }

        if (premiumUuid == null) {
            return new Decision(Login.OFFLINE, OnlineAccount.FALSE);
        }
        if (premiumUuid.equals(sentUuid)) {
            if (!registered) {
                return new Decision(Login.ONLINE, OnlineAccount.TRUE);
            }
            // The offline account has a password: the premium player must not get its data without the password
            return mode == PremiumNicknameMode.ALLOW || !takeovers ? new Decision(Login.OFFLINE, OnlineAccount.FALSE) : new Decision(Login.CONTESTED, null);
        }
        if (mode == PremiumNicknameMode.MIGRATE_ALWAYS) {
            return new Decision(registered ? Login.DISPLACED : Login.KICK, null);
        }
        if (mode == PremiumNicknameMode.BLOCK_REGISTRATION && !registered) {
            return new Decision(Login.KICK, null);
        }
        return new Decision(Login.OFFLINE, OnlineAccount.FALSE);
    }

    /**
     * After /claim, the files with the offline UUID belong to the offline player that waits for /migrate.
     * The premium player must not load them.
     */
    public static boolean shouldSkipOfflineFallback(String name) {
        PlayerEntryV1 row = PlayersCache.get(name);
        return row != null && row.offlinePassword != null;
    }

    public static boolean hasPendingMigration(UUID player) {
        return pendingMigrations.containsKey(player);
    }

    /**
     * Whether the files of another player move to this UUID soon. A player that joins with this UUID before the move
     * would overwrite the moved files at the next save.
     */
    public static boolean isMigrationTarget(UUID player) {
        return pendingMigrations.values().stream().anyMatch(migration -> migration.to().equals(player));
    }

    /**
     * Moves the files of the player to the new UUID when the player disconnects, then runs the commit.
     * The entries change only after the move: until then, the old entry keeps the files away from the premium player.
     * When the move fails, the old UUID keeps all files and the rollback runs.
     */
    public static void scheduleMigration(UUID from, UUID to, Runnable commit, Runnable rollback) {
        pendingMigrations.put(from, new PendingMigration(to, commit, rollback));
    }

    /**
     * Call after the server saved the player at disconnect.
     */
    public static void movePendingData(ServerPlayer player) {
        UUID from = player.getUUID();
        PendingMigration migration = pendingMigrations.remove(from);
        if (migration == null) {
            return;
        }
        UUID to = migration.to();
        // A forced UUID can already be the UUID of the new nickname
        if (from.equals(to) || moveFiles(playerFiles(player.server, from, to))) {
            migration.commit().run();
        } else {
            LogError("The migration of player " + StoneCutterUtils.getUsername(player) + " from " + from + " to " + to + " is cancelled");
            migration.rollback().run();
        }
    }

    /**
     * Copies all files, then deletes the originals. When a copy fails, the originals stay unchanged.
     * EasyAuth renames the existing target files and does not delete them: a nickname without a password can have
     * player data, for example after /auth remove.
     *
     * @param files pairs of a source file and a target file
     * @return false when a copy failed
     */
    public static boolean moveFiles(List<Path[]> files) {
        String backupSuffix = "_replaced_" + LocalDateTime.now().toString().replace(":", "-");
        // Targets that are free or contain a copy
        List<Path> targets = new ArrayList<>();
        try {
            for (Path[] file : files) {
                Path target = file[1];
                if (Files.exists(target)) {
                    Path backup = target.resolveSibling(target.getFileName() + backupSuffix);
                    Files.move(target, backup);
                    LogInfo("Renamed " + target + " to " + backup.getFileName() + ": /migrate replaces this file");
                }
                targets.add(target);
                if (Files.exists(file[0])) {
                    Files.copy(file[0], target);
                    // The original is deleted below: a power loss must not leave an empty copy
                    try (FileChannel copy = FileChannel.open(target, StandardOpenOption.WRITE)) {
                        copy.force(true);
                    }
                }
            }
        } catch (IOException e) {
            LogError("Failed to copy the player data", e);
            for (Path target : targets) {
                try {
                    Files.deleteIfExists(target);
                    Path backup = target.resolveSibling(target.getFileName() + backupSuffix);
                    if (Files.exists(backup)) {
                        Files.move(backup, target);
                    }
                } catch (IOException restoreError) {
                    LogError("Failed to restore " + target + ". The original is the file with the suffix " + backupSuffix, restoreError);
                }
            }
            return false;
        }
        for (Path[] file : files) {
            try {
                Files.deleteIfExists(file[0]);
            } catch (IOException e) {
                LogError("Failed to delete " + file[0] + ". Its copy is " + file[1] + ". Delete the original manually", e);
            }
        }
        return true;
    }

    /**
     * Copies the files of the offline account to the premium player that owns the nickname and has no files.
     * Call before the server creates the player: the constructor of the player loads the advancements and the statistics.
     */
    public static void copyOfflineData(MinecraftServer server, String name, UUID uuid) {
        if (!server.usesAuthentication() || extendedConfig.forcedOfflineUuid || shouldSkipOfflineFallback(name)
                || !isPremiumOwner(PlayersCache.get(name), name, uuid)) {
            return;
        }
        for (Path[] copy : playerFiles(server, offlineDataUuid(name), uuid)) {
            if (Files.exists(copy[0]) && !Files.exists(copy[1])) {
                try {
                    Files.copy(copy[0], copy[1]);
                    LogDebug("Copied " + copy[0] + " of player " + name + " to " + copy[1]);
                } catch (IOException e) {
                    LogError("Failed to copy " + copy[0] + " of player " + name + " to " + copy[1], e);
                }
            }
        }
    }

    /**
     * Pairs of the files of a player: the file of the UUID "from", then the file of the UUID "to".
     */
    private static List<Path[]> playerFiles(MinecraftServer server, UUID from, UUID to) {
        Path data = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
        Path advancements = server.getWorldPath(LevelResource.PLAYER_ADVANCEMENTS_DIR);
        Path stats = server.getWorldPath(LevelResource.PLAYER_STATS_DIR);
        return List.of(
                new Path[]{data.resolve(from + ".dat"), data.resolve(to + ".dat")},
                new Path[]{data.resolve(from + ".dat_old"), data.resolve(to + ".dat_old")},
                new Path[]{advancements.resolve(from + ".json"), advancements.resolve(to + ".json")},
                new Path[]{stats.resolve(from + ".json"), stats.resolve(to + ".json")});
    }
}
