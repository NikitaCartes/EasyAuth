package xyz.nikitacartes.easyauth.mixin;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.login.ServerboundHelloPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.nikitacartes.easyauth.EasyAuth;
import xyz.nikitacartes.easyauth.interfaces.TakeoverHolder;
import xyz.nikitacartes.easyauth.storage.PlayerEntryV1;
import xyz.nikitacartes.easyauth.utils.MigrationService;
import xyz.nikitacartes.easyauth.utils.PlayersCache;
import xyz.nikitacartes.easyauth.utils.StoneCutterUtils;

import java.util.UUID;

import static xyz.nikitacartes.easyauth.integrations.MojangApi.getUuid;
import static xyz.nikitacartes.easyauth.utils.EasyLogger.*;

@Mixin(ServerLoginPacketListenerImpl.class)
public abstract class ServerLoginPacketListenerImplMixin {
    //? if >=26.4 {
    @Shadow
    public GameProfile resolvedUserProfile;
    //?} elif >= 1.20.2 {
    /*@Shadow
    public GameProfile authenticatedProfile;
    *///?} else {
    /*@Shadow
    public GameProfile gameProfile;
    *///?}

    @Shadow
    private ServerLoginPacketListenerImpl.State state;

    @Final
    @Shadow
    private MinecraftServer server;

    @Final
    @Shadow
    private Connection connection;

    @Shadow
    public abstract void disconnect(Component component);

    @Unique
    private volatile boolean offlineProfileAfterAuthentication = false;

    /**
     * Checks whether the player has purchased an account.
     * If so, server is presented as online, and continues as in normal-online mode.
     * Otherwise, player is marked as ready to be accepted into the game.
     *
     * @param packet
     * @param ci
     */
    @Inject(
            method = "handleHello(Lnet/minecraft/network/protocol/login/ServerboundHelloPacket;)V",
            at = @At(
                    value = "INVOKE",
                    //? if >= 1.20.2 {
                    target = "Lnet/minecraft/server/MinecraftServer;usesAuthentication()Z"
                    //?} else {
                    /*target = "Lcom/mojang/authlib/GameProfile;<init>(Ljava/util/UUID;Ljava/lang/String;)V",
                    shift = At.Shift.AFTER,
                    remap = false
                    *///?}
            ),
            cancellable = true
    )
    private void checkPremium(ServerboundHelloPacket packet, CallbackInfo ci) {
        String username = packet.name();

        LogDebug("UUID of player " + username + " is " + packet.profileId());

        // Read the entry again at every login: admin commands change only the database.
        // Do not create an entry yet: the server can kick the player below.
        PlayerEntryV1 playerData = EasyAuth.DB.getUserData(username);
        // Null removes a stale entry of a deleted account
        PlayersCache.put(username, playerData);

        if (!server.usesAuthentication()) {
            return;
        }

        if (playerData == null && EasyAuth.config.offlineByDefault) {
            // offline-by-default creates new entries as offline accounts
            playerData = PlayersCache.loadOrRegister(username);
        }

        //? if >= 1.20.2 {
        UUID sentUuid = packet.profileId();
        //?} else {
        /*UUID sentUuid = packet.profileId().orElse(null);
        *///?}
        MigrationService.Decision decision = MigrationService.decide(MigrationService.mode(), MigrationService.takeoversEnabled(), playerData, username, sentUuid, () -> getUuid(username));
        LogDebug("Player " + username + " logs in as " + decision.login());

        if (decision.store() != null) {
            if (playerData == null) {
                playerData = PlayersCache.loadOrRegister(username);
            }
            playerData.onlineAccount = decision.store();
            playerData.update();
        }

        switch (decision.login()) {
            case ONLINE -> {
                // Authentication continues in the original method
            }
            case CONTESTED -> offlineProfileAfterAuthentication = true;
            case DISPLACED -> {
                ((TakeoverHolder) connection).easyAuth$setTakeover(new MigrationService.Takeover(MigrationService.Kind.DISPLACED, null, null));
                allowOfflineLogin(username, ci);
            }
            case OFFLINE -> {
                // A premium client cannot change the letter case of the nickname. It logs in to the offline account
                // in the letter case of the entry. An offline client gets the "different case" message.
                boolean premiumClient = sentUuid != null && !sentUuid.equals(UUIDUtil.createOfflinePlayerUUID(username));
                allowOfflineLogin(premiumClient && playerData != null ? playerData.username : username, ci);
            }
            case KICK -> {
                LogInfo("Offline player " + username + " cannot join with the nickname of a premium account");
                disconnect(EasyAuth.langConfig.premiumNicknameBlocked.getNonTranslatable());
                ci.cancel();
            }
        }
    }

    /**
     * A CONTESTED player passed the Mojang session check. Replace the premium profile with the offline profile
     * before the server reads it: the player then joins in the offline account and must enter its password.
     */
    @Inject(method = "tick()V", at = @At("HEAD"))
    private void useOfflineProfileAfterAuthentication(CallbackInfo ci) {
        if (!offlineProfileAfterAuthentication || state != getReadyState()) {
            return;
        }
        offlineProfileAfterAuthentication = false;
        //? if >=26.4 {
        GameProfile premiumProfile = this.resolvedUserProfile;
        //?} elif >= 1.20.2 {
        /*GameProfile premiumProfile = this.authenticatedProfile;
        *///?} else {
        /*GameProfile premiumProfile = this.gameProfile;
        *///?}
        String username = StoneCutterUtils.getName(premiumProfile);
        ((TakeoverHolder) connection).easyAuth$setTakeover(new MigrationService.Takeover(MigrationService.Kind.CONTESTED, StoneCutterUtils.getId(premiumProfile), username));
        // With allow-case-insensitive-username=false, the letter case of the offline account can differ
        PlayerEntryV1 playerData = PlayersCache.get(username);
        String offlineName = playerData != null ? playerData.username : username;
        LogInfo("Premium player " + username + " joins in the offline account " + offlineName);
        //? if >=26.4 {
        this.resolvedUserProfile = getGameProfile(offlineName);
        //?} elif >= 1.20.2 {
        /*this.authenticatedProfile = getGameProfile(offlineName);
        *///?} else {
        /*this.gameProfile = getGameProfile(offlineName);
        *///?}
    }

    @Unique
    private void allowOfflineLogin(String name, CallbackInfo ci) {
        //? if >=26.4 {
        this.resolvedUserProfile = getGameProfile(name);
        //?} elif >= 1.20.2 {
        /*this.authenticatedProfile = getGameProfile(name);
        *///?} else {
        /*this.gameProfile = getGameProfile(name);
        *///?}
        // Set the state after the profile: tick() on the server thread reads the profile when it sees the state
        state = getReadyState();
        ci.cancel();
    }

    // forced-offline-uuid: replace the profile before tick() reads it and sends it to the client.
    // QUERY_START of Fabric API is too late: since 1.20.2, tick() reads the profile before that event.
    //? if >=26.4 {
    @ModifyVariable(method = {"startOfflineClientVerification", "applyConnectionEncryption"}, at = @At("HEAD"), argsOnly = true, require = 2)
    private GameProfile easyauth$forceOfflineUuid(GameProfile profile) {
        return EasyAuth.extendedConfig.forcedOfflineUuid ? getOfflineProfile(profile) : profile;
    }
    //?} elif >= 1.20.2 {
    /*@ModifyVariable(method = "startClientVerification", at = @At("HEAD"), argsOnly = true)
    private GameProfile easyauth$forceOfflineUuid(GameProfile profile) {
        return EasyAuth.extendedConfig.forcedOfflineUuid ? getOfflineProfile(profile) : profile;
    }
    *///?} else {
    /*@Inject(method = "tick()V", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/network/ServerLoginPacketListenerImpl;handleAcceptedLogin()V"))
    private void easyauth$forceOfflineUuid(CallbackInfo ci) {
        if (EasyAuth.extendedConfig.forcedOfflineUuid) {
            this.gameProfile = getOfflineProfile(this.gameProfile);
        }
    }
    *///?}

    @Unique
    private static GameProfile getOfflineProfile(GameProfile profile) {
        String name = StoneCutterUtils.getName(profile);
        return new GameProfile(MigrationService.offlineDataUuid(name), name);
    }

    @Unique
    private GameProfile getGameProfile(String name) {
        // Check if player has a forced UUID set
        PlayerEntryV1 playerData = PlayersCache.get(name);
        if (playerData != null && playerData.forcedUuid != null && !playerData.forcedUuid.isEmpty()) {
            try {
                UUID forcedUuid = UUID.fromString(playerData.forcedUuid);
                LogInfo("Using forced UUID " + forcedUuid + " for player " + name);
                return new GameProfile(forcedUuid, name);
            } catch (IllegalArgumentException e) {
                LogError("Invalid forced UUID for player " + name + ": " + playerData.forcedUuid, e);
            }
        }
        //? if >= 1.20.2 {
        return new GameProfile(UUIDUtil.createOfflinePlayerUUID(name), name);
        //?} else {
        /*return new GameProfile(null, name);
        *///?}
    }

    @Unique
    private ServerLoginPacketListenerImpl.State getReadyState() {
        //? if >= 1.20.2 {
        return ServerLoginPacketListenerImpl.State.VERIFYING;
        //?} else {
        /*return ServerLoginPacketListenerImpl.State.READY_TO_ACCEPT;
        *///?}
    }
}
