package xyz.nikitacartes.easyauth.utils;

import com.mojang.authlib.GameProfile;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.entity.Relative;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.server.players.PlayerList;
import net.minecraft.server.players.UserWhiteList;
import net.minecraft.server.players.UserWhiteListEntry;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import net.minecraft.server.players.NameAndId;

import java.util.EnumSet;
import java.util.Objects;
import java.util.UUID;

import static xyz.nikitacartes.easyauth.EasyAuth.extendedConfig;
import static xyz.nikitacartes.easyauth.utils.EasyLogger.LogInfo;

public class StoneCutterUtils {

    public static String getUsername(ServerPlayer player) {
        return player.getScoreboardName();
    }

    public static Vec3 getPosition(ServerPlayer player) {
        return player.position();
    }

    public static void teleport(ServerPlayer player, LastLocation lastLocation, ServerLevel fallbackWorld) {
        ServerLevel targetWorld = Objects.requireNonNull(lastLocation.dimension == null ? fallbackWorld : player.server.getLevel(lastLocation.dimension));
        player.teleportTo(
            targetWorld,
                lastLocation.position.x,
                lastLocation.position.y,
                lastLocation.position.z,
                EnumSet.noneOf(Relative.class),
                lastLocation.yaw,
                lastLocation.pitch,
                true);
    }

    public static Level getWorld(Entity entity) {
        return entity.level();
    }

    public static ServerLevel getServerWorld(ServerPlayer player) {
        return player.level();
    }

    public static void killPlayer(ServerPlayer player) {
        player.kill(Objects.requireNonNull(StoneCutterUtils.getServerWorld(player)));

        StoneCutterUtils.getServerWorld(player).getScoreboard().forAllObjectives(ObjectiveCriteria.DEATH_COUNT, player, (score) -> score.set(score.get() - 1));
    }

    public static String getName(NameAndId profile) {
        return profile.name();
    }

    public static String getName(GameProfile profile) {
        return profile.name();
    }

    public static String getName(Player player) {
        return getName(player.getGameProfile());
    }

    public static UUID getId(NameAndId profile) {
        return profile.id();
    }

    public static UUID getId(GameProfile profile) {
        return profile.id();
    }

    public static void readRootVehicle(ServerPlayer player, ValueInput rootVehicle) {
        player.loadAndSpawnParentVehicle(Objects.requireNonNull(rootVehicle));
    }

    public static void startRiding(ServerPlayer player, Entity entity) {
        player.startRiding(Objects.requireNonNull(entity), true, false);
    }

    public static boolean isModLoaded(String modId) {
        return FabricLoader.getInstance().isModLoaded(modId);
    }

    public static boolean isAdministrator(PlayerList playerManager, ServerPlayer player) {
        return isAdministrator(playerManager, player.getGameProfile());
    }

    public static boolean isAdministrator(PlayerList playerManager, GameProfile profile) {
        ServerOpListEntry operatorEntry = playerManager.getOps().get(new NameAndId(Objects.requireNonNull(profile)));
        return isAdministrator(operatorEntry);
    }

    private static boolean isAdministrator(ServerOpListEntry operatorEntry) {
        if (operatorEntry == null) {
            return false;
        }

        return operatorEntry.permissions() == LevelBasedPermissionSet.GAMEMASTER ||
            operatorEntry.permissions() == LevelBasedPermissionSet.ADMIN ||
            operatorEntry.permissions() == LevelBasedPermissionSet.OWNER;
    }

    public static boolean isOperator(PlayerList playerManager, ServerPlayer player) {
        return isOperator(playerManager, player.getGameProfile());
    }

    public static boolean isOperator(PlayerList playerManager, GameProfile profile) {
        ServerOpListEntry operatorEntry = playerManager.getOps().get(new NameAndId(Objects.requireNonNull(profile)));
        return isOperator(operatorEntry);
    }

    private static boolean isOperator(ServerOpListEntry operatorEntry) {
        if (operatorEntry == null) {
            return false;
        }

        return operatorEntry.permissions() == LevelBasedPermissionSet.ADMIN ||
            operatorEntry.permissions() == LevelBasedPermissionSet.OWNER;
    }

    /**
     * Adds the profile of the next join to the whitelist when the player passes the whitelist with the current profile.
     * The old entry stays: EasyWhitelist compares nicknames, and after /migrate the premium player uses the old nickname.
     */
    public static void copyWhitelistEntry(ServerPlayer player, UUID newUuid, String newName) {
        if (!extendedConfig.whitelistMigratedNickname) {
            return;
        }
        PlayerList playerManager = player.server.getPlayerList();
        NameAndId oldProfile = new NameAndId(player.getGameProfile());
        NameAndId newProfile = new NameAndId(newUuid, newName);
        UserWhiteList whitelist = playerManager.getWhiteList();
        // Operators pass the whitelist without an entry
        if (whitelist.isWhiteListed(oldProfile) || playerManager.isOp(oldProfile)) {
            whitelist.add(new UserWhiteListEntry(newProfile));
            LogInfo("Added " + newName + " (" + newUuid + ") to the whitelist. The player joined as " + getUsername(player) + " (" + player.getUUID() + ")");
        }
    }

}
