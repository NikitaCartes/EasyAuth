package xyz.nikitacartes.easyauth.commands;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.DimensionArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.arguments.coordinates.RotationArgument;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
//? if >= 1.21.11 {
import net.minecraft.resources.Identifier;
//?} else {
/*import net.minecraft.resources.ResourceLocation;
*///?}
import net.minecraft.server.level.ServerPlayer;
import xyz.nikitacartes.easyauth.config.deprecated.AuthConfig;
import xyz.nikitacartes.easyauth.event.AuthEventHandler;
import xyz.nikitacartes.easyauth.integrations.AuthPermissions;
import xyz.nikitacartes.easyauth.storage.PlayerEntryV1;
import xyz.nikitacartes.easyauth.utils.AuthHelper;
import xyz.nikitacartes.easyauth.interfaces.PlayerAuth;
import xyz.nikitacartes.easyauth.utils.StoneCutterUtils;

import java.io.IOException;
import java.time.ZonedDateTime;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

//? if >=26.4 {
import static net.minecraft.commands.arguments.BooleanArgument.bool;
import static net.minecraft.commands.arguments.BooleanArgument.getBool;
import static net.minecraft.commands.arguments.StringArgument.*;
//?} else {
/*import static com.mojang.brigadier.arguments.BoolArgumentType.bool;
import static com.mojang.brigadier.arguments.BoolArgumentType.getBool;
import static com.mojang.brigadier.arguments.StringArgumentType.*;
*///?}
import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;
import static xyz.nikitacartes.easyauth.EasyAuth.*;
import static xyz.nikitacartes.easyauth.integrations.MojangApi.isValidUsername;
import static xyz.nikitacartes.easyauth.utils.StoneCutterUtils.getUsername;

public class AuthCommand {
    /**
     * Registers the "/auth" command
     *
     * @param dispatcher
     */
    public static void registerCommand(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(literal("auth")
                .requires(AuthPermissions.require("easyauth.commands.auth.root", 3))
                .then(literal("reload")
                        .requires(AuthPermissions.require("easyauth.commands.auth.reload", 3))
                        .executes(ctx -> reloadConfig(ctx.getSource()))
                )
                .then(literal("setGlobalPassword")
                        .requires(AuthPermissions.require("easyauth.commands.auth.setGlobalPassword", 4))
                        .then(argument("password", string())
                                .executes(ctx -> setGlobalPassword(
                                        ctx.getSource(),
                                        getString(ctx, "password"),
                                        false
                                ))
                                .then(argument("singleUse", bool())
                                        .executes(ctx -> setGlobalPassword(
                                                ctx.getSource(),
                                                getString(ctx, "password"),
                                                getBool(ctx, "singleUse")
                                        ))
                                )
                        )
                )
                .then(literal("setSpawn")
                        .requires(AuthPermissions.require("easyauth.commands.auth.setSpawn", 3))
                        .executes(ctx -> setSpawn(
                                ctx.getSource(),
                                //? if >= 1.21.11 {
                                StoneCutterUtils.getWorld(ctx.getSource().getEntityOrException()).dimension().identifier(),
                                //?} else {
                                /*StoneCutterUtils.getWorld(ctx.getSource().getEntityOrException()).dimension().location(),
                                *///?}
                                ctx.getSource().getEntityOrException().getX(),
                                ctx.getSource().getEntityOrException().getY(),
                                ctx.getSource().getEntityOrException().getZ(),
                                ctx.getSource().getEntityOrException().getYRot(),
                                ctx.getSource().getEntityOrException().getXRot()
                        ))
                            .then(argument("dimension", DimensionArgument.dimension())
                                .then(argument("position", BlockPosArgument.blockPos())
                                        .executes(ctx -> setSpawn(
                                                        ctx.getSource(),
                                                        //? if >= 1.21.11 {
                                                        DimensionArgument.getDimension(ctx, "dimension").dimension().identifier(),
                                                        //?} else {
                                                        /*DimensionArgument.getDimension(ctx, "dimension").dimension().location(),
                                                        *///?}
                                                        BlockPosArgument.getLoadedBlockPos(ctx, "position").getX(),
                                                        // +1 to not spawn player in ground
                                                        BlockPosArgument.getLoadedBlockPos(ctx, "position").getY(),
                                                        BlockPosArgument.getLoadedBlockPos(ctx, "position").getZ(),
                                                        90,
                                                        0
                                                )
                                        )
                                    .then(argument("angle", RotationArgument.rotation())
                                                .executes(ctx -> setSpawn(
                                                                ctx.getSource(),
                                                                //? if >= 1.21.11 {
                                                                DimensionArgument.getDimension(ctx, "dimension").dimension().identifier(),
                                                                //?} else {
                                                                /*DimensionArgument.getDimension(ctx, "dimension").dimension().location(),
                                                                *///?}
                                                                 BlockPosArgument.getLoadedBlockPos(ctx, "position").getX(),
                                                                // +1 to not spawn player in ground
                                                                BlockPosArgument.getLoadedBlockPos(ctx, "position").getY(),
                                                                BlockPosArgument.getLoadedBlockPos(ctx, "position").getZ(),
                                                                //? if >= 1.21.2 {
                                                                RotationArgument.getRotation(ctx, "angle").getRotation(ctx.getSource()).y,
                                                                RotationArgument.getRotation(ctx, "angle").getRotation(ctx.getSource()).x
                                                                //?} else {
                                                                /*RotationArgument.getRotation(ctx, "angle").getRotation(ctx.getSource()).y,
                                                                RotationArgument.getRotation(ctx, "angle").getRotation(ctx.getSource()).x
                                                                *///?}
                                                        )
                                                )
                                        )
                                )
                        )
                )
                .then(literal("remove")
                        .requires(AuthPermissions.require("easyauth.commands.auth.remove", 3))
                        .then(argument("username", word())
                                .executes(ctx -> removeAccount(
                                        ctx.getSource(),
                                        getString(ctx, "username")
                                ))
                        )
                )
                .then(literal("register")
                        .requires(AuthPermissions.require("easyauth.commands.auth.register", 3))
                        .then(argument("username", word())
                                .then(argument("password", string())
                                        .executes(ctx -> registerUser(
                                                ctx.getSource(),
                                                getString(ctx, "username"),
                                                getString(ctx, "password")
                                        ))
                                )
                        )
                )
                .then(literal("update")
                        .requires(AuthPermissions.require("easyauth.commands.auth.update", 3))
                        .then(argument("username", word())
                                .then(argument("password", string())
                                        .executes(ctx -> updatePassword(
                                                ctx.getSource(),
                                                getString(ctx, "username"),
                                                getString(ctx, "password")
                                        ))
                                )
                        )
                )
                .then(literal("list")
                        .requires(AuthPermissions.require("easyauth.commands.auth.list", 3))
                        .executes(ctx -> getRegisteredPlayers(ctx.getSource()))
                )
                .then(literal("markAsOffline")
                        .requires(AuthPermissions.require("easyauth.commands.auth.markAsOffline", 3))
                        .then(argument("username", word())
                                .executes(ctx -> markAsOffline(
                                        ctx.getSource(),
                                        getString(ctx, "username")
                                ))
                        )
                )
                .then(literal("markAsOnline")
                        .requires(AuthPermissions.require("easyauth.commands.auth.markAsOnline", 3))
                        .then(argument("username", word())
                                .executes(ctx -> markAsOnline(
                                        ctx.getSource(),
                                        getString(ctx, "username")
                                ))
                        )
                )
                .then(literal("getPlayerInfo")
                        .requires(AuthPermissions.require("easyauth.commands.auth.getPlayerInfo", 3))
                        .then(argument("username", word())
                                .executes(ctx -> getPlayerInfo(
                                        ctx.getSource(),
                                        getString(ctx, "username")
                                ))
                        )
                )
                .then(literal("getOnlinePlayers")
                        .requires(AuthPermissions.require("easyauth.commands.auth.getOnlinePlayers", 3))
                        .executes(ctx -> getOnlinePlayers(ctx.getSource()))
                )
                .then(literal("setUuid")
                        .requires(AuthPermissions.require("easyauth.commands.auth.setUuid", 4))
                        .then(argument("username", word())
                                .then(argument("uuid", string())
                                        .executes(ctx -> setUuid(
                                                ctx.getSource(),
                                                getString(ctx, "username"),
                                                getString(ctx, "uuid")
                                        ))
                                )
                        )
                )
                .then(literal("clearUuid")
                        .requires(AuthPermissions.require("easyauth.commands.auth.clearUuid", 4))
                        .then(argument("username", word())
                                .executes(ctx -> clearUuid(
                                        ctx.getSource(),
                                        getString(ctx, "username")
                                ))
                        )
                )
                .then(literal("getUuid")
                        .requires(AuthPermissions.require("easyauth.commands.auth.getUuid", 3))
                        .then(argument("username", word())
                                .executes(ctx -> getUuid(
                                        ctx.getSource(),
                                        getString(ctx, "username")
                                ))
                        )
                )
        );
    }

    /**
     * Reloads the config file.
     *
     * @param sender executioner of the command
     * @return 0
     */
    public static int reloadConfig(CommandSourceStack sender) {
        reloadConfigs(sender.getServer());

        langConfig.configurationReloaded.send(sender);

        return Command.SINGLE_SUCCESS;
    }

    /**
     * Sets global password.
     *
     * @param source   executioner of the command
     * @param password password that will be set
     * @param singleUse whether the global password is single-use
     * @return 0
     */
    private static int setGlobalPassword(CommandSourceStack source, String password, boolean singleUse) {
        // Writing the global pass to config
        technicalConfig.globalPassword = AuthHelper.hashPassword(password.toCharArray());
        config.enableGlobalPassword = true;
        config.singleUseGlobalPassword = singleUse;
        technicalConfig.save();
        config.save();

        reloadConfigs(source.getServer());

        langConfig.globalPasswordSet.send(source);
        return 1;
    }

    /**
     * Sets {@link AuthConfig.MainConfig.WorldSpawn global spawn}.
     *
     * @param source executioner of the command
     * @param world  world id of global spawn
     * @param x      x coordinate of the global spawn
     * @param y      y coordinate of the global spawn
     * @param z      z coordinate of the global spawn
     * @param yaw    player yaw (y rotation)
     * @param pitch  player pitch (x rotation)
     * @return 0
     */
    //? if >= 1.21.11 {
    private static int setSpawn(CommandSourceStack source, Identifier world, double x, double y, double z, float yaw, float pitch) {
    //?} else {
    /*private static int setSpawn(CommandSourceStack source, ResourceLocation world, double x, double y, double z, float yaw, float pitch) {
    *///?}
        // Setting config values and saving
        // Different thread to avoid lag spikes
        THREADPOOL.submit(() -> {
            config.worldSpawn.dimension = String.valueOf(world);
            config.worldSpawn.x = x;
            config.worldSpawn.y = y;
            config.worldSpawn.z = z;
            config.worldSpawn.yaw = yaw;
            config.worldSpawn.pitch = pitch;
            config.hidePlayerCoords = true;
            config.save();
        });

        langConfig.worldSpawnSet.send(source);
        return 1;
    }

    /**
     * Deletes (unregisters) player's account.
     *
     * @param source   executioner of the command
     * @param username username of the player to delete account for
     * @return 0
     */
    private static int removeAccount(CommandSourceStack source, String username) {
        THREADPOOL.submit(() -> {
            PlayerEntryV1 playerEntry = DB.getUserData(username);
            if (playerEntry == null) {
                langConfig.userNotRegistered.send(source);
                return;
            }

            if (DB.deleteUserData(username)) {
                langConfig.userdataDeleted.send(source);
            } else {
                langConfig.databaseError.send(source);
            }
        });

        ServerPlayer playerEntity = source.getServer().getPlayerList().getPlayerByName(username);
        if (playerEntity != null && getUsername(playerEntity).equals(username)) {
            ((PlayerAuth) playerEntity).easyAuth$setAuthenticated(false);
            ((PlayerAuth) playerEntity).easyAuth$setPlayerEntryV1(new PlayerEntryV1(username));
            playerEntity.connection.disconnect(langConfig.userdataDeleted.get());
        }

        return 1; // Success
    }

    /**
     * Creates account for player.
     *
     * @param source   executioner of the command
     * @param username username of the player to create account for
     * @param password new password for the player account
     * @return 0
     */
    private static int registerUser(CommandSourceStack source, String username, String password) {
        THREADPOOL.submit(() -> {
            PlayerEntryV1 playerData = DB.getUserDataOrCreate(username);
            playerData.password = AuthHelper.hashPassword(password.toCharArray());
            playerData.registrationDate = ZonedDateTime.now();
            playerData.update();

            langConfig.userdataUpdated.send(source);
        });
        return 0;
    }

    /**
     * Force-updates the player's password.
     *
     * @param source   executioner of the command
     * @param username username of the player to update data for
     * @param password new password for the player
     * @return 0
     */
    private static int updatePassword(CommandSourceStack source, String username, String password) {
        THREADPOOL.submit(() -> {
            PlayerEntryV1 playerData = DB.getUserData(username);
            if (playerData == null || playerData.password.isEmpty()) {
                langConfig.userNotRegistered.send(source);
                return;
            }
            String newPasswordHash = AuthHelper.hashPassword(password.toCharArray());
            playerData.password = newPasswordHash;
            playerData.update();
            
            // Also update the cached PlayerEntryV1 if the player is online
            ServerPlayer player = AuthEventHandler.getOnlinePlayer(source.getServer().getPlayerList(), username);
            if (player != null) {
                PlayerEntryV1 cachedEntry = ((PlayerAuth) player).easyAuth$getPlayerEntryV1();
                if (cachedEntry != null) {
                    cachedEntry.password = newPasswordHash;
                }
            }
            
            langConfig.userdataUpdated.send(source);
        });
        return 0;
    }

    /**
     * List of registered username
     *
     * @param source executioner of the command
     * @return 0
     */
    public static int getRegisteredPlayers(CommandSourceStack source) {
        THREADPOOL.submit(() -> {
            if (langConfig.registeredPlayers.enabled) {
                AtomicInteger i = new AtomicInteger();
                MutableComponent message = langConfig.registeredPlayers.get();
                DB.getAllData().forEach((username, playerData) -> {
                    if (playerData == null || playerData.password == null) {
                        return;
                    }
                    i.getAndIncrement();
                    message.append(Component.translatable(username)
                            //? if >= 1.21.5 {
                            .setStyle(Style.EMPTY.withClickEvent(new ClickEvent.CopyToClipboard(username)))
                            //?} else {
                            /*.setStyle(Style.EMPTY.withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, username)))
                            *///?}
                            .withStyle(ChatFormatting.YELLOW))
                            .append(", ");
                });
                source.sendSystemMessage(message);
            }
        });
        return 1;
    }

    /**
     * Set player as player with offline account
     *
     * @param source   executioner of the command
     * @param username player to add in list
     * @return 0
     */
    private static int markAsOffline(CommandSourceStack source, String username) {
        THREADPOOL.submit(() -> {
            PlayerEntryV1 entry = DB.getUserDataOrCreate(username);
            entry.onlineAccount = PlayerEntryV1.OnlineAccount.FALSE;
            entry.forcedOffline = true;
            entry.update();
        });

        langConfig.markAsOffline.send(source, username);
        return 1;
    }

    /**
     * Set player as player with online account
     *
     * @param source   executioner of the command
     * @param username player to add in list
     * @return 0
     */
    private static int markAsOnline(CommandSourceStack source, String username) {
        THREADPOOL.submit(() -> {
            try {
                if (!isValidUsername(username)) {
                    langConfig.accountNotFound.send(source);
                    return;
                }
            } catch (IOException e) {
                langConfig.accountCheckFailed.send(source);
                return;
            }

            ServerPlayer player = AuthEventHandler.getOnlinePlayer(source.getServer().getPlayerList(), username);
            PlayerEntryV1 entry;
            if (player != null) {
                entry = ((PlayerAuth) player).easyAuth$getPlayerEntryV1();
            } else {
                entry = DB.getUserDataOrCreate(username);
            }
            entry.onlineAccount = PlayerEntryV1.OnlineAccount.TRUE;
            entry.forcedOffline = false;
            entry.update();

            langConfig.markAsOnline.send(source, username);
        });
        return 1;
    }

    /**
     * Retrieves information about a player from the database.
     *
     * @param source   executioner of the command
     * @param username username of the player to get information for
     * @return 0
     */
    private static int getPlayerInfo(CommandSourceStack source, String username) {
        THREADPOOL.submit(() -> {
            PlayerEntryV1 playerData = DB.getUserData(username);
            if (playerData == null) {
                langConfig.userNotRegistered.send(source);
                return;
            }
            // Send player information to the source
            source.sendSystemMessage(Component.literal("Player Info: " + playerData.toJson()));
        });
        return 1;
    }

    /**
     * Gets info about all online players
     *
     * @param source executioner of the command
     */
    private static int getOnlinePlayers(CommandSourceStack source) {
        THREADPOOL.submit(() -> {
            MutableComponent message = Component.literal("");
            source.getServer().getPlayerList().getPlayers().forEach(player -> {
                String username = getUsername(player);
                PlayerEntryV1 playerData = DB.getUserData(username);
                PlayerAuth playerAuth = (PlayerAuth) player;

                message.append(Component.translatable(username).withStyle(ChatFormatting.YELLOW)).append(": ");
                if (playerData == null) {
                    message.append(Component.literal("No data found\n"));
                    return;
                }
                message.append(Component.literal("authenticated: " + playerAuth.easyAuth$isAuthenticated() + "; Mojang account: " + playerAuth.easyAuth$isUsingMojangAccount() + "\n"));
            });
            source.sendSystemMessage(message);
        });
        return 1;
    }

    /**
     * Sets a forced UUID for a player.
     * This UUID will be used instead of the default offline/online UUID when the player joins.
     *
     * @param source   executioner of the command
     * @param username username of the player
     * @param uuidStr  the UUID to force for this player
     * @return 1 on success
     */
    private static int setUuid(CommandSourceStack source, String username, String uuidStr) {
        THREADPOOL.submit(() -> {
            // Validate UUID format
            UUID uuid;
            try {
                uuid = UUID.fromString(uuidStr);
            } catch (IllegalArgumentException e) {
                langConfig.invalidUuid.send(source, uuidStr);
                return;
            }

            PlayerEntryV1 entry = DB.getUserDataOrCreate(username);
            entry.forcedUuid = uuid.toString();
            entry.update();

            langConfig.uuidSet.send(source, username, uuid.toString());

            // Kick the player if online so they rejoin with the new UUID
            ServerPlayer player = AuthEventHandler.getOnlinePlayer(source.getServer().getPlayerList(), username);
            if (player != null) {
                player.connection.disconnect(langConfig.uuidChanged.get());
            }
        });
        return 1;
    }

    /**
     * Clears the forced UUID for a player, reverting to default behavior.
     *
     * @param source   executioner of the command
     * @param username username of the player
     * @return 1 on success
     */
    private static int clearUuid(CommandSourceStack source, String username) {
        THREADPOOL.submit(() -> {
            PlayerEntryV1 entry = DB.getUserData(username);
            if (entry == null) {
                langConfig.userNotRegistered.send(source);
                return;
            }

            if (entry.forcedUuid == null || entry.forcedUuid.isEmpty()) {
                langConfig.noForcedUuid.send(source, username);
                return;
            }

            entry.forcedUuid = null;
            entry.update();

            langConfig.uuidCleared.send(source, username);

            // Kick the player if online so they rejoin with the default UUID
            ServerPlayer player = AuthEventHandler.getOnlinePlayer(source.getServer().getPlayerList(), username);
            if (player != null) {
                player.connection.disconnect(langConfig.uuidChanged.get());
            }
        });
        return 1;
    }

    /**
     * Gets UUID information for a player.
     *
     * @param source   executioner of the command
     * @param username username of the player
     * @return 1 on success
     */
    private static int getUuid(CommandSourceStack source, String username) {
        THREADPOOL.submit(() -> {
            PlayerEntryV1 entry = DB.getUserData(username);
            
            UUID offlineUuid = UUIDUtil.createOfflinePlayerUUID(username);
            
            MutableComponent message = Component.literal("");
            message.append(Component.literal("UUID info for ").withStyle(ChatFormatting.GRAY));
            message.append(Component.literal(username).withStyle(ChatFormatting.YELLOW));
            message.append(Component.literal(":\n").withStyle(ChatFormatting.GRAY));
            
            // Offline UUID
            message.append(Component.literal("  Offline UUID: ").withStyle(ChatFormatting.GRAY));
            message.append(Component.literal(offlineUuid.toString()).withStyle(ChatFormatting.WHITE)
                    //? if >= 1.21.5 {
                    .setStyle(Style.EMPTY.withClickEvent(new ClickEvent.CopyToClipboard(offlineUuid.toString())))
                    //?} else {
                    /*.setStyle(Style.EMPTY.withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, offlineUuid.toString())))
                    *///?}
            );
            message.append(Component.literal("\n"));
            
            // Forced UUID
            message.append(Component.literal("  Forced UUID: ").withStyle(ChatFormatting.GRAY));
            if (entry != null && entry.forcedUuid != null && !entry.forcedUuid.isEmpty()) {
                message.append(Component.literal(entry.forcedUuid).withStyle(ChatFormatting.GREEN)
                        //? if >= 1.21.5 {
                        .setStyle(Style.EMPTY.withClickEvent(new ClickEvent.CopyToClipboard(entry.forcedUuid)))
                        //?} else {
                        /*.setStyle(Style.EMPTY.withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, entry.forcedUuid)))
                        *///?}
                );
            } else {
                message.append(Component.literal("(none)").withStyle(ChatFormatting.DARK_GRAY));
            }
            message.append(Component.literal("\n"));
            
            // Current UUID (if online)
            ServerPlayer player = AuthEventHandler.getOnlinePlayer(source.getServer().getPlayerList(), username);
            message.append(Component.literal("  Current UUID: ").withStyle(ChatFormatting.GRAY));
            if (player != null) {
                String currentUuid = player.getStringUUID();
                message.append(Component.literal(currentUuid).withStyle(ChatFormatting.AQUA)
                        //? if >= 1.21.5 {
                        .setStyle(Style.EMPTY.withClickEvent(new ClickEvent.CopyToClipboard(currentUuid)))
                        //?} else {
                        /*.setStyle(Style.EMPTY.withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, currentUuid)))
                        *///?}
                );
            } else {
                message.append(Component.literal("(player offline)").withStyle(ChatFormatting.DARK_GRAY));
            }
            
            source.sendSystemMessage(message);
        });
        return 1;
    }
}
