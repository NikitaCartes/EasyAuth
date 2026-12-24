package xyz.nikitacartes.easyauth.integrations;

import net.minecraft.commands.CommandSourceStack;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.minecraft.resources.Identifier;
import net.minecraft.server.permissions.PermissionLevel;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;
import java.util.function.Predicate;

/**
 * Permission checks for EasyAuth commands ({@code easyauth.commands.*}) through {@code fabric-permission-api-v1}.
 * When no provider gives an answer, the check uses the default value or the vanilla op level.
 */
public class AuthPermissions {

    public static @NotNull Predicate<CommandSourceStack> require(@NotNull String permission, boolean defaultValue) {
        return PermissionPredicates.require(id(permission), defaultValue);
    }

    public static @NotNull Predicate<CommandSourceStack> require(@NotNull String permission, int defaultRequiredLevel) {
        return PermissionPredicates.require(id(permission), PermissionLevel.byId(defaultRequiredLevel));
    }

    // LuckPerms reads "easyauth:commands/auth/root" as "easyauth.commands.auth.root" and ignores case,
    // so the node names stay the same as before 26.4. Identifier paths must be lowercase.
    private static Identifier id(String permission) {
        int dot = permission.indexOf('.');
        return Identifier.fromNamespaceAndPath(permission.substring(0, dot), permission.substring(dot + 1).replace('.', '/').toLowerCase(Locale.ENGLISH));
    }
}
