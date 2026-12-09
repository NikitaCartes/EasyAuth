package xyz.nikitacartes.easyauth.integrations;

import net.minecraft.commands.CommandSourceStack;
//? if fabric && >=26.4 {
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.minecraft.resources.Identifier;
import java.util.Locale;
//?} elif >=26.4 {
/*import net.minecraft.commands.Commands;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.PermissionProviderCheck;
*///?} elif fabric {
/*import static me.lucko.fabric.api.permissions.v0.Permissions.check;
import static xyz.nikitacartes.easyauth.EasyAuth.technicalConfig;
*///?} else {
/*import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.util.Tristate;
import net.minecraft.server.level.ServerPlayer;
import static xyz.nikitacartes.easyauth.EasyAuth.technicalConfig;
*///?}
//? if >=1.21.11 {
import net.minecraft.server.permissions.PermissionLevel;
//?}
//? if >=1.21.11 && (neoforge || <26.4) {
/*import net.minecraft.server.permissions.Permission;
*///?}
import org.jetbrains.annotations.NotNull;

import java.util.function.Predicate;

/**
 * Permission checks for EasyAuth commands. The nodes ({@code easyauth.commands.*}) are the same on all loaders.
 *   Fabric 26.4+: {@code fabric-permission-api-v1}.
 *   Fabric before 26.4: {@code fabric-permissions-api-v0} (lucko), when it is installed.
 *   NeoForge before 26.4: the LuckPerms API, when LuckPerms is installed.
 *   NeoForge 26.4+: vanilla op levels only. A 26.4 command node accepts only a vanilla {@code PermissionProviderCheck}.
 * When no provider gives an answer, the check uses the default value or the vanilla op level.
 */
public class AuthPermissions {

    // TODO: On NeoForge 26.4+, LuckPerms nodes have no effect and only the vanilla op level applies.
    //  NeoForge 26.4 and LuckPerms do not connect to the 26.4 command checks (PermissionProviderCheck) yet.
    //  When one of them does, add the LuckPerms check to the NeoForge 26.4 branches.
    public static @NotNull Predicate<CommandSourceStack> require(@NotNull String permission, boolean defaultValue) {
        //? if fabric && >=26.4 {
        return PermissionPredicates.require(id(permission), defaultValue);
        //?} elif >=26.4 {
        /*if (defaultValue) {
            return PermissionProviderCheck.ALWAYS_PASS.cast();
        }
        return require(permission, 4); // vanilla has no "always fail" check
        *///?} elif fabric {
        /*return technicalConfig.permissionsLoaded ? source -> check(source, permission, defaultValue) : source -> defaultValue;
        *///?} else {
        /*return technicalConfig.luckPermsLoaded ? source -> luckPerms(source, permission, defaultValue) : source -> defaultValue;
        *///?}
    }

    public static @NotNull Predicate<CommandSourceStack> require(@NotNull String permission, int defaultRequiredLevel) {
        //? if fabric && >=26.4 {
        return PermissionPredicates.require(id(permission), PermissionLevel.byId(defaultRequiredLevel));
        //?} elif >=26.4 {
        /*return Commands.hasPermission(new PermissionCheck.Require(new Permission.HasCommandLevel(PermissionLevel.byId(defaultRequiredLevel))));
        *///?} elif fabric {
        /*return technicalConfig.permissionsLoaded ? source -> check(source, permission, defaultRequiredLevel) : source -> isOp(source, defaultRequiredLevel);
        *///?} else {
        /*return technicalConfig.luckPermsLoaded ? source -> luckPerms(source, permission, isOp(source, defaultRequiredLevel)) : source -> isOp(source, defaultRequiredLevel);
        *///?}
    }

    //? if fabric && >=26.4 {
    // LuckPerms reads "easyauth:commands/auth/root" as "easyauth.commands.auth.root" and ignores case,
    // so the node names stay the same as before 26.4. Identifier paths must be lowercase.
    private static Identifier id(String permission) {
        int dot = permission.indexOf('.');
        return Identifier.fromNamespaceAndPath(permission.substring(0, dot), permission.substring(dot + 1).replace('.', '/').toLowerCase(Locale.ENGLISH));
    }
    //?}

    //? if <1.21.11 {
    /*private static boolean isOp(CommandSourceStack source, int level) {
        return source.hasPermission(level);
    }
    *///?} elif <26.4 {
    /*private static boolean isOp(CommandSourceStack source, int level) {
        return source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.byId(level)));
    }
    *///?}

    //? if neoforge && <26.4 {
    /*private static boolean luckPerms(CommandSourceStack source, String permission, boolean fallback) {
        try {
            ServerPlayer player = source.getPlayer();
            if (player == null) {
                // Console / command block / RCON: treat as fully privileged.
                return true;
            }
            var user = LuckPermsProvider.get().getUserManager().getUser(player.getUUID());
            if (user == null) {
                return fallback;
            }
            Tristate state = user.getCachedData().getPermissionData().checkPermission(permission);
            return state == Tristate.UNDEFINED ? fallback : state.asBoolean();
        } catch (Throwable t) {
            return fallback;
        }
    }
    *///?}
}
