package xyz.nikitacartes.easyauth;

//? if >= 1.21.5 {
import net.fabricmc.fabric.api.gametest.v1.GameTest;
//?} else {
/*import net.minecraft.gametest.framework.GameTest;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
*///?}
import net.minecraft.gametest.framework.GameTestHelper;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
//? if >= 1.21.2 {
import net.minecraft.network.protocol.login.ClientboundLoginFinishedPacket;
//?} else {
/*import net.minecraft.network.protocol.login.ClientboundGameProfilePacket;
*///?}
//? if >= 1.20.2 {
import net.minecraft.network.protocol.login.ServerboundHelloPacket;
//?}
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
//? if >= 1.21.9 {
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetHealthPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.UserWhiteList;
import net.minecraft.server.players.UserWhiteListEntry;
import xyz.nikitacartes.easyauth.event.AuthEventHandler;
import xyz.nikitacartes.easyauth.interfaces.PlayerAuth;
import xyz.nikitacartes.easyauth.utils.AuthHelper;
import java.net.InetSocketAddress;
//?}
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import xyz.nikitacartes.easyauth.config.ExtendedConfigV1.PremiumNicknameMode;
import xyz.nikitacartes.easyauth.storage.PlayerEntryV1;
import xyz.nikitacartes.easyauth.storage.PlayerEntryV1.OnlineAccount;
import xyz.nikitacartes.easyauth.utils.MigrationService;
import xyz.nikitacartes.easyauth.utils.MigrationService.Login;
import xyz.nikitacartes.easyauth.utils.PlayersCache;
import xyz.nikitacartes.easyauth.utils.StoneCutterUtils;

import java.io.IOException;
import java.lang.reflect.Field;
//? if >= 1.20.2 {
import java.lang.reflect.Method;
//?}
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
//? if >=26.4 {
import java.util.Arrays;
//?}
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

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

    //? if >= 1.21.9 {
    // #292: the client of a dead player shows the death screen only after it gets the health
    @GameTest
    public void deadPlayerJoinSendsHealth(GameTestHelper context) {
        MinecraftServer server = context.getLevel().getServer();
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "dead-join"), false);
        ServerPlayer player = new ServerPlayer(server, context.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        player.setHealth(0.0F);
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);

        boolean authenticated = ((PlayerAuth) player).easyAuth$isAuthenticated();
        boolean healthSent = channel.outboundMessages().stream()
                .anyMatch(packet -> packet instanceof ClientboundSetHealthPacket health && health.getHealth() == 0.0F);
        server.getPlayerList().remove(player);

        context.assertFalse(authenticated, Component.literal("Player is authenticated at join"));
        context.assertTrue(healthSent, Component.literal("Dead player got no health packet at join"));
        context.succeed();
    }

    // The server kicks the old session of a player that joins again, thus the IP limit does not count it
    @GameTest
    public void rejoinIgnoresIpLimit(GameTestHelper context) {
        MinecraftServer server = context.getLevel().getServer();
        InetSocketAddress address = new InetSocketAddress("10.0.0.1", 25565);
        ServerPlayer player = joinFakePlayer(context, "Rejoin", "10.0.0.1");
        ServerPlayer neighbour = null;

        boolean enabled = EasyAuth.extendedConfig.ipLimit.enabled;
        int max = EasyAuth.extendedConfig.ipLimit.maxConcurrentSessionsPerIp;
        Component rejoin;
        Component other;
        Component otherIp;
        try {
            EasyAuth.extendedConfig.ipLimit.enabled = true;
            EasyAuth.extendedConfig.ipLimit.maxConcurrentSessionsPerIp = 1;
            rejoin = AuthEventHandler.checkCanPlayerJoinServer(new NameAndId(player.getUUID(), "Rejoin"), server.getPlayerList(), address);
            other = AuthEventHandler.checkCanPlayerJoinServer(new NameAndId(UUIDUtil.createOfflinePlayerUUID("Other1"), "Other1"), server.getPlayerList(), address);
            // The old session is on another IP: the join adds a session to the full IP
            ((PlayerAuth) player).easyAuth$setIpAddress("10.0.0.2");
            neighbour = joinFakePlayer(context, "Other2", "10.0.0.1");
            otherIp = AuthEventHandler.checkCanPlayerJoinServer(new NameAndId(player.getUUID(), "Rejoin"), server.getPlayerList(), address);
        } finally {
            EasyAuth.extendedConfig.ipLimit.enabled = enabled;
            EasyAuth.extendedConfig.ipLimit.maxConcurrentSessionsPerIp = max;
            server.getPlayerList().remove(player);
            if (neighbour != null) {
                server.getPlayerList().remove(neighbour);
            }
        }

        String limit = EasyAuth.langConfig.sessionLimitExceeded.getNonTranslatable().getString();
        context.assertTrue(rejoin == null, Component.literal("Rejoin from the same IP was rejected: " + rejoin));
        context.assertTrue(other != null && other.getString().equals(limit), Component.literal("Another player passed the IP limit: " + other));
        context.assertTrue(otherIp != null && otherIp.getString().equals(limit), Component.literal("Rejoin to a full IP passed the IP limit: " + otherIp));
        context.succeed();
    }

    // A player that joins with the new nickname before the move would overwrite the moved files
    @GameTest
    public void migrationBlocksNewNickname(GameTestHelper context) throws IOException {
        MinecraftServer server = context.getLevel().getServer();
        InetSocketAddress address = new InetSocketAddress("10.0.0.3", 25565);
        NameAndId newProfile = new NameAndId(UUIDUtil.createOfflinePlayerUUID("MigrateNew"), "MigrateNew");
        ServerPlayer player = joinFakePlayer(context, "MigrateOld", "10.0.0.3");
        Path data = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
        Path oldFile = data.resolve(player.getUUID() + ".dat");
        Path newFile = data.resolve(newProfile.id() + ".dat");
        List<String> result = new ArrayList<>();
        try {
            MigrationService.scheduleMigration(player.getUUID(), newProfile.id(), () -> result.add("commit"), () -> result.add("rollback"));
            Component early = AuthEventHandler.checkCanPlayerJoinServer(newProfile, server.getPlayerList(), address);
            check("join before the move is rejected", early != null);
            // Saves the player, the same as a disconnect
            server.getPlayerList().remove(player);
            check("player saved", Files.exists(oldFile));
            MigrationService.movePendingData(player);
            check("commit runs once: " + result, result.equals(List.of("commit")));
            check("player data moved", Files.exists(newFile) && !Files.exists(oldFile));
            Component late = AuthEventHandler.checkCanPlayerJoinServer(newProfile, server.getPlayerList(), address);
            check("join after the move is allowed: " + late, late == null);
        } finally {
            if (server.getPlayerList().getPlayer(player.getUUID()) != null) {
                server.getPlayerList().remove(player);
            }
            Files.deleteIfExists(oldFile);
            Files.deleteIfExists(newFile);
        }
        context.succeed();
    }

    // /migrate must not lock a whitelisted player out, and must not let other players in
    @GameTest
    public void migrateCopiesWhitelistEntry(GameTestHelper context) {
        MinecraftServer server = context.getLevel().getServer();
        UserWhiteList whitelist = server.getPlayerList().getWhiteList();
        ServerPlayer player = joinFakePlayer(context, "WhitelistOld", "10.0.0.4");
        NameAndId oldProfile = new NameAndId(player.getGameProfile());
        NameAndId newProfile = new NameAndId(UUIDUtil.createOfflinePlayerUUID("WhitelistNew"), "WhitelistNew");
        try {
            StoneCutterUtils.copyWhitelistEntry(player, newProfile.id(), newProfile.name());
            check("player without an entry gets no entry", !whitelist.isWhiteListed(newProfile));
            whitelist.add(new UserWhiteListEntry(oldProfile));
            StoneCutterUtils.copyWhitelistEntry(player, newProfile.id(), newProfile.name());
            check("new nickname is in the whitelist", whitelist.isWhiteListed(newProfile));
            check("old nickname stays in the whitelist", whitelist.isWhiteListed(oldProfile));
        } finally {
            whitelist.remove(oldProfile);
            whitelist.remove(newProfile);
            server.getPlayerList().remove(player);
        }
        context.succeed();
    }

    // After the link, the next join uses the premium UUID: the vanilla whitelist compares UUIDs
    @GameTest
    public void linkWithLoginCopiesWhitelistEntry(GameTestHelper context) {
        MinecraftServer server = context.getLevel().getServer();
        UserWhiteList whitelist = server.getPlayerList().getWhiteList();
        // The offline account and the Mojang account can differ in the letter case
        ServerPlayer player = joinFakePlayer(context, "linkedplayer", "10.0.0.5");
        PlayerAuth playerAuth = (PlayerAuth) player;
        PlayerEntryV1 playerData = playerAuth.easyAuth$getPlayerEntryV1();
        NameAndId oldProfile = new NameAndId(player.getGameProfile());
        NameAndId premiumProfile = new NameAndId(UUID.randomUUID(), "LinkedPlayer");
        MigrationService.Takeover takeover = new MigrationService.Takeover(MigrationService.Kind.CONTESTED, premiumProfile.id(), premiumProfile.name());
        boolean option = EasyAuth.extendedConfig.whitelistMigratedNickname;
        try {
            playerData.password = AuthHelper.hashPassword("secret".toCharArray());
            whitelist.add(new UserWhiteListEntry(oldProfile));

            EasyAuth.extendedConfig.whitelistMigratedNickname = false;
            playerAuth.easyAuth$setTakeover(takeover);
            server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "login secret");
            check("linked with the option off", playerAuth.easyAuth$isAuthenticated() && premiumProfile.id().equals(playerData.premiumUuid));
            check("whitelist unchanged with the option off", !whitelist.isWhiteListed(premiumProfile));

            EasyAuth.extendedConfig.whitelistMigratedNickname = true;
            playerAuth.easyAuth$setAuthenticated(false);
            playerAuth.easyAuth$setTakeover(takeover);
            server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "login wrong");
            check("wrong password does not change the whitelist", !whitelist.isWhiteListed(premiumProfile));
            server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "login secret");
            check("premium UUID is in the whitelist", whitelist.isWhiteListed(premiumProfile));
            check("entry has the nickname of the Mojang account", List.of(whitelist.getUserList()).contains("LinkedPlayer"));
        } finally {
            EasyAuth.extendedConfig.whitelistMigratedNickname = option;
            whitelist.remove(oldProfile);
            whitelist.remove(premiumProfile);
            server.getPlayerList().remove(player);
            // The next run must not load the linked entry
            playerData.password = "";
            playerData.onlineAccount = OnlineAccount.UNKNOWN;
            playerData.premiumUuid = null;
            playerData.update();
        }
        context.succeed();
    }

    private static ServerPlayer joinFakePlayer(GameTestHelper context, String name, String ip) {
        MinecraftServer server = context.getLevel().getServer();
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUIDUtil.createOfflinePlayerUUID(name), name), false);
        ServerPlayer player = new ServerPlayer(server, context.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        ((PlayerAuth) player).easyAuth$setIpAddress(ip);
        return player;
    }
    //?}

    //? if >= 1.21.5 {
    @GameTest
    //?} else {
    /*@GameTest(template = EMPTY_STRUCTURE)
    *///?}
    public void premiumNicknameDecisions(GameTestHelper context) {
        String name = "Steve";
        UUID offline = UUIDUtil.createOfflinePlayerUUID(name);
        UUID premium = UUID.randomUUID();
        MigrationService.MojangLookup found = () -> premium;
        MigrationService.MojangLookup missing = () -> null;
        MigrationService.MojangLookup down = () -> {
            throw new IOException("test");
        };
        MigrationService.MojangLookup never = () -> {
            throw new IllegalStateException("Unexpected Mojang lookup");
        };

        // New nicknames
        expect("new premium", MigrationService.decide(PremiumNicknameMode.ALLOW, true, null, name, premium, found), Login.ONLINE, OnlineAccount.TRUE);
        expect("new offline", MigrationService.decide(PremiumNicknameMode.MIGRATE_ON_PREMIUM_JOIN, true, null, name, offline, found), Login.OFFLINE, OnlineAccount.FALSE);
        expect("new offline, always", MigrationService.decide(PremiumNicknameMode.MIGRATE_ALWAYS, true, null, name, offline, found), Login.KICK, null);
        expect("no premium account", MigrationService.decide(PremiumNicknameMode.MIGRATE_ALWAYS, true, null, name, offline, missing), Login.OFFLINE, OnlineAccount.FALSE);
        expect("Mojang API down", MigrationService.decide(PremiumNicknameMode.MIGRATE_ALWAYS, true, null, name, offline, down), Login.ONLINE, null);
        expect("Mojang API down, registered", MigrationService.decide(PremiumNicknameMode.MIGRATE_ALWAYS, true, entry(name, OnlineAccount.UNKNOWN, "hash"), name, offline, down), Login.OFFLINE, null);
        expect("old client without UUID, always", MigrationService.decide(PremiumNicknameMode.MIGRATE_ALWAYS, true, null, name, null, found), Login.KICK, null);
        expect("not a Mojang name", MigrationService.decide(PremiumNicknameMode.MIGRATE_ALWAYS, true, null, "a-b", offline, never), Login.OFFLINE, OnlineAccount.FALSE);

        // A registered offline account
        PlayerEntryV1 offlineRow = entry(name, OnlineAccount.FALSE, "hash");
        expect("offline owner", MigrationService.decide(PremiumNicknameMode.MIGRATE_ON_PREMIUM_JOIN, true, offlineRow, name, offline, never), Login.OFFLINE, null);
        expect("premium joins", MigrationService.decide(PremiumNicknameMode.MIGRATE_ON_PREMIUM_JOIN, true, offlineRow, name, premium, found), Login.CONTESTED, null);
        expect("premium joins, allow", MigrationService.decide(PremiumNicknameMode.ALLOW, true, offlineRow, name, premium, never), Login.OFFLINE, null);
        expect("offline owner, always", MigrationService.decide(PremiumNicknameMode.MIGRATE_ALWAYS, true, offlineRow, name, offline, found), Login.DISPLACED, null);
        expect("unchecked entry, allow", MigrationService.decide(PremiumNicknameMode.ALLOW, true, entry(name, OnlineAccount.UNKNOWN, "hash"), name, premium, found), Login.OFFLINE, OnlineAccount.FALSE);
        expect("offline owner, old client without UUID", MigrationService.decide(PremiumNicknameMode.MIGRATE_ON_PREMIUM_JOIN, true, offlineRow, name, null, never), Login.OFFLINE, null);
        expect("unregistered entry, always", MigrationService.decide(PremiumNicknameMode.MIGRATE_ALWAYS, true, entry(name, OnlineAccount.FALSE, ""), name, offline, found), Login.KICK, null);
        expect("unregistered entry", MigrationService.decide(PremiumNicknameMode.MIGRATE_ON_PREMIUM_JOIN, true, entry(name, OnlineAccount.FALSE, ""), name, premium, found), Login.ONLINE, OnlineAccount.TRUE);

        // BLOCK_REGISTRATION
        expect("block, new offline", MigrationService.decide(PremiumNicknameMode.BLOCK_REGISTRATION, true, null, name, offline, found), Login.KICK, null);
        expect("block, unregistered entry", MigrationService.decide(PremiumNicknameMode.BLOCK_REGISTRATION, true, entry(name, OnlineAccount.FALSE, ""), name, offline, found), Login.KICK, null);
        expect("block, offline owner", MigrationService.decide(PremiumNicknameMode.BLOCK_REGISTRATION, true, offlineRow, name, offline, never), Login.OFFLINE, null);
        expect("block, unchecked owner", MigrationService.decide(PremiumNicknameMode.BLOCK_REGISTRATION, true, entry(name, OnlineAccount.UNKNOWN, "hash"), name, offline, found), Login.OFFLINE, OnlineAccount.FALSE);
        expect("block, premium joins", MigrationService.decide(PremiumNicknameMode.BLOCK_REGISTRATION, true, offlineRow, name, premium, found), Login.CONTESTED, null);
        expect("block, no premium account", MigrationService.decide(PremiumNicknameMode.BLOCK_REGISTRATION, true, null, name, offline, missing), Login.OFFLINE, OnlineAccount.FALSE);

        // /auth markAsOffline
        PlayerEntryV1 forcedOfflineRow = entry(name, OnlineAccount.FALSE, "hash");
        forcedOfflineRow.forcedOffline = true;
        expect("forced offline, premium joins", MigrationService.decide(PremiumNicknameMode.MIGRATE_ON_PREMIUM_JOIN, true, forcedOfflineRow, name, premium, never), Login.OFFLINE, null);
        expect("forced offline, always", MigrationService.decide(PremiumNicknameMode.MIGRATE_ALWAYS, true, forcedOfflineRow, name, offline, never), Login.OFFLINE, null);

        // Premium owner of an entry with a different letter case
        PlayerEntryV1 linkedRow = entry("steve", OnlineAccount.TRUE, "hash");
        check("premium owner, other case", MigrationService.isPremiumOwner(linkedRow, name, premium));
        check("offline client is not the owner", !MigrationService.isPremiumOwner(linkedRow, name, offline));
        linkedRow.premiumUuid = UUID.randomUUID();
        check("other premium player is not the owner", !MigrationService.isPremiumOwner(linkedRow, name, premium));
        check("offline entry has no premium owner", !MigrationService.isPremiumOwner(offlineRow, name, premium));

        // forced-offline-uuid or a global password: no /claim and no /migrate
        expect("no takeovers, premium joins", MigrationService.decide(PremiumNicknameMode.MIGRATE_ON_PREMIUM_JOIN, false, offlineRow, name, premium, never), Login.OFFLINE, null);
        expect("no takeovers, unchecked owner", MigrationService.decide(PremiumNicknameMode.BLOCK_REGISTRATION, false, entry(name, OnlineAccount.UNKNOWN, "hash"), name, premium, found), Login.OFFLINE, OnlineAccount.FALSE);
        expect("no takeovers, offline owner, always", MigrationService.decide(PremiumNicknameMode.MIGRATE_ALWAYS, false, offlineRow, name, offline, never), Login.OFFLINE, null);
        expect("no takeovers, new offline, always", MigrationService.decide(PremiumNicknameMode.MIGRATE_ALWAYS, false, null, name, offline, found), Login.KICK, null);
        // A global password that is not single-use: an entry with a last IP is registered
        boolean globalPassword = EasyAuth.config.enableGlobalPassword;
        boolean singleUse = EasyAuth.config.singleUseGlobalPassword;
        try {
            EasyAuth.config.enableGlobalPassword = true;
            EasyAuth.config.singleUseGlobalPassword = false;
            PlayerEntryV1 globalRow = entry(name, OnlineAccount.FALSE, "");
            globalRow.lastIp = "127.0.0.1";
            expect("global password, logged in before", MigrationService.decide(PremiumNicknameMode.MIGRATE_ALWAYS, false, globalRow, name, offline, never), Login.OFFLINE, null);
        } finally {
            EasyAuth.config.enableGlobalPassword = globalPassword;
            EasyAuth.config.singleUseGlobalPassword = singleUse;
        }

        // After /claim
        PlayerEntryV1 claimedRow = entry(name, OnlineAccount.TRUE, "");
        claimedRow.premiumUuid = premium;
        claimedRow.offlinePassword = "hash";
        expect("claimed, premium", MigrationService.decide(PremiumNicknameMode.MIGRATE_ON_PREMIUM_JOIN, true, claimedRow, name, premium, never), Login.ONLINE, null);
        expect("claimed, offline", MigrationService.decide(PremiumNicknameMode.MIGRATE_ON_PREMIUM_JOIN, true, claimedRow, name, offline, never), Login.DISPLACED, null);
        expect("claimed, old client without UUID", MigrationService.decide(PremiumNicknameMode.MIGRATE_ON_PREMIUM_JOIN, true, claimedRow, name, null, never), Login.DISPLACED, null);
        claimedRow.offlinePassword = null;
        expect("migrated", MigrationService.decide(PremiumNicknameMode.MIGRATE_ON_PREMIUM_JOIN, true, claimedRow, name, offline, never), Login.ONLINE, null);
        context.succeed();
    }

    // #294: the UUID in the login packet must be the UUID that the server uses
    //? if >= 1.21.5 {
    @GameTest
    //?} else {
    /*@GameTest(template = EMPTY_STRUCTURE)
    *///?}
    public void forcedOfflineUuidReachesClient(GameTestHelper context) throws ReflectiveOperationException {
        MinecraftServer server = context.getLevel().getServer();
        String name = "ForcedOffline";
        UUID offline = UUIDUtil.createOfflinePlayerUUID(name);
        UUID premium = UUID.randomUUID();
        UUID custom = UUID.randomUUID();
        boolean option = EasyAuth.extendedConfig.forcedOfflineUuid;
        boolean authentication = server.usesAuthentication();
        try {
            check("premium UUID with the option off", premiumLogin(server, premium, name).equals(premium));
            EasyAuth.extendedConfig.forcedOfflineUuid = true;
            check("offline UUID", premiumLogin(server, premium, name).equals(offline));

            // /auth setUuid
            PlayerEntryV1 row = EasyAuth.DB.getUserDataOrCreate(name);
            row.onlineAccount = OnlineAccount.FALSE;
            row.forcedUuid = custom.toString();
            row.update();
            PlayersCache.put(name, row);
            check("forced UUID, premium player", premiumLogin(server, premium, name).equals(custom));
            //? if >= 1.20.2 {
            server.setUsesAuthentication(true);
            EmbeddedChannel channel = new EmbeddedChannel();
            ServerLoginPacketListenerImpl listener = loginListener(server, channel);
            listener.handleHello(new ServerboundHelloPacket(name, offline));
            check("forced UUID, offline player", finishLogin(server, listener, channel).equals(custom));
            //?}
        } finally {
            EasyAuth.extendedConfig.forcedOfflineUuid = option;
            server.setUsesAuthentication(authentication);
            EasyAuth.DB.deleteUserData(name);
            PlayersCache.put(name, null);
        }
        context.succeed();
    }

    private static ServerLoginPacketListenerImpl loginListener(MinecraftServer server, EmbeddedChannel channel) {
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        channel.pipeline().addLast(connection);
        channel.pipeline().fireChannelActive();
        //? if >= 1.20.5 {
        return new ServerLoginPacketListenerImpl(server, connection, false);
        //?} else {
        /*return new ServerLoginPacketListenerImpl(server, connection);
        *///?}
    }

    /**
     * Logs in with a profile that passed the Mojang session check. Returns the UUID that the client gets.
     */
    private static UUID premiumLogin(MinecraftServer server, UUID uuid, String name) throws ReflectiveOperationException {
        EmbeddedChannel channel = new EmbeddedChannel();
        ServerLoginPacketListenerImpl listener = loginListener(server, channel);
        GameProfile profile = new GameProfile(uuid, name);
        Field state = ServerLoginPacketListenerImpl.class.getDeclaredField("state");
        state.setAccessible(true);
        //? if >=26.4 {
        Method method = Arrays.stream(ServerLoginPacketListenerImpl.class.getDeclaredMethods()).filter(m -> m.getName().equals("applyConnectionEncryption")).findFirst().orElseThrow();
        method.setAccessible(true);
        method.invoke(listener, profile, null);
        state.set(listener, ServerLoginPacketListenerImpl.State.VERIFYING);
        //?} elif >= 1.20.2 {
        /*Method method = ServerLoginPacketListenerImpl.class.getDeclaredMethod("startClientVerification", GameProfile.class);
        method.setAccessible(true);
        method.invoke(listener, profile);
        *///?} else {
        /*listener.gameProfile = profile;
        state.set(listener, ServerLoginPacketListenerImpl.State.READY_TO_ACCEPT);
        *///?}
        return finishLogin(server, listener, channel);
    }

    private static UUID finishLogin(MinecraftServer server, ServerLoginPacketListenerImpl listener, EmbeddedChannel channel) {
        listener.tick();
        //? if >=26.4 {
        UUID serverUuid = StoneCutterUtils.getId(listener.resolvedUserProfile);
        //?} elif >= 1.20.2 {
        /*UUID serverUuid = StoneCutterUtils.getId(listener.authenticatedProfile);
        *///?} else {
        /*UUID serverUuid = StoneCutterUtils.getId(listener.gameProfile);
        // On these versions, the login listener also adds the player to the world.
        // On 1.19.4, that step fails after the login packet, because the test server has no profile cache.
        var player = server.getPlayerList().getPlayer(serverUuid);
        if (player != null) {
            server.getPlayerList().remove(player);
        }
        *///?}
        UUID clientUuid = channel.outboundMessages().stream()
                //? if >= 1.21.2 {
                .filter(ClientboundLoginFinishedPacket.class::isInstance)
                .map(packet -> StoneCutterUtils.getId(((ClientboundLoginFinishedPacket) packet).gameProfile()))
                //?} elif >= 1.20.5 {
                /*.filter(ClientboundGameProfilePacket.class::isInstance)
                .map(packet -> StoneCutterUtils.getId(((ClientboundGameProfilePacket) packet).gameProfile()))
                *///?} else {
                /*.filter(ClientboundGameProfilePacket.class::isInstance)
                .map(packet -> StoneCutterUtils.getId(((ClientboundGameProfilePacket) packet).getGameProfile()))
                *///?}
                .findFirst().orElseThrow(() -> new IllegalStateException("No login packet: " + channel.outboundMessages()));
        check("client has " + clientUuid + ", server has " + serverUuid, clientUuid.equals(serverUuid));
        return clientUuid;
    }

    // The player constructor loads the advancements and the statistics, thus EasyAuth copies them at canPlayerLogin
    //? if >= 1.21.5 {
    @GameTest
    //?} else {
    /*@GameTest(template = EMPTY_STRUCTURE)
    *///?}
    public void premiumPlayerGetsOfflineFiles(GameTestHelper context) throws IOException {
        MinecraftServer server = context.getLevel().getServer();
        String name = "CopyFiles";
        UUID offline = UUIDUtil.createOfflinePlayerUUID(name);
        UUID premium = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        Path[] dirs = {
                server.getWorldPath(LevelResource.PLAYER_DATA_DIR),
                server.getWorldPath(LevelResource.PLAYER_ADVANCEMENTS_DIR),
                server.getWorldPath(LevelResource.PLAYER_STATS_DIR)};
        String[] suffixes = {".dat", ".json", ".json"};
        for (int i = 0; i < dirs.length; i++) {
            Files.createDirectories(dirs[i]);
            Files.writeString(dirs[i].resolve(offline + suffixes[i]), "offline");
        }
        // The premium player already has statistics: EasyAuth keeps them
        Files.writeString(dirs[2].resolve(premium + ".json"), "premium");

        PlayerEntryV1 row = entry(name, OnlineAccount.TRUE, "hash");
        row.premiumUuid = premium;
        boolean authentication = server.usesAuthentication();
        try {
            PlayersCache.put(name, row);
            server.setUsesAuthentication(true);
            MigrationService.copyOfflineData(server, name, premium);
            // Another premium player with the same nickname is not the owner
            MigrationService.copyOfflineData(server, name, other);
            check("player data copied", Files.readString(dirs[0].resolve(premium + ".dat")).equals("offline"));
            check("advancements copied", Files.readString(dirs[1].resolve(premium + ".json")).equals("offline"));
            check("own statistics kept", Files.readString(dirs[2].resolve(premium + ".json")).equals("premium"));
            check("offline files kept", Files.exists(dirs[0].resolve(offline + ".dat")));
            check("no files for another player", !Files.exists(dirs[1].resolve(other + ".json")));
        } finally {
            server.setUsesAuthentication(authentication);
            PlayersCache.put(name, null);
            for (int i = 0; i < dirs.length; i++) {
                Files.deleteIfExists(dirs[i].resolve(offline + suffixes[i]));
                Files.deleteIfExists(dirs[i].resolve(premium + suffixes[i]));
                Files.deleteIfExists(dirs[i].resolve(other + suffixes[i]));
            }
        }
        context.succeed();
    }

    // /migrate must not lose the files of the player or the files that the new nickname already has
    //? if >= 1.21.5 {
    @GameTest
    //?} else {
    /*@GameTest(template = EMPTY_STRUCTURE)
    *///?}
    public void migrateKeepsAllFiles(GameTestHelper context) throws IOException {
        Path dir = Files.createTempDirectory("easyauth-migrate");
        Path oldData = dir.resolve("old.dat");
        Path newData = dir.resolve("new.dat");
        Path oldStats = dir.resolve("old.json");
        Path newStats = dir.resolve("new.json");
        try {
            Files.writeString(oldData, "player");
            Files.writeString(newData, "other");
            Files.writeString(oldStats, "stats");

            // The second copy fails: its target directory does not exist
            boolean moved = MigrationService.moveFiles(List.of(new Path[]{oldData, newData}, new Path[]{oldStats, dir.resolve("missing/new.json")}));
            check("failed copy reported", !moved);
            check("originals kept after a failure", Files.readString(oldData).equals("player") && Files.readString(oldStats).equals("stats"));
            check("target restored after a failure", Files.readString(newData).equals("other"));
            check("no backup left after a failure", backups(dir).isEmpty());

            // new.json has no source: it belongs to the previous owner of the nickname too
            Files.delete(oldStats);
            Files.writeString(newStats, "other stats");
            moved = MigrationService.moveFiles(List.of(new Path[]{oldData, newData}, new Path[]{oldStats, newStats}));
            check("files moved", moved && Files.readString(newData).equals("player") && !Files.exists(oldData));
            check("statistics of the previous owner not used", !Files.exists(newStats));
            check("previous files kept", backups(dir).equals(List.of("other", "other stats")));
        } finally {
            try (Stream<Path> files = Files.list(dir)) {
                for (Path file : files.toList()) {
                    Files.delete(file);
                }
            }
            Files.delete(dir);
        }
        context.succeed();
    }

    private static List<String> backups(Path dir) throws IOException {
        List<String> contents = new ArrayList<>();
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : files.filter(path -> path.getFileName().toString().contains("_replaced_")).sorted().toList()) {
                contents.add(Files.readString(file));
            }
        }
        return contents;
    }

    private static PlayerEntryV1 entry(String name, OnlineAccount account, String password) {
        PlayerEntryV1 entry = new PlayerEntryV1(name);
        entry.onlineAccount = account;
        entry.password = password;
        return entry;
    }

    private static void check(String test, boolean condition) {
        if (!condition) {
            throw new IllegalStateException(test);
        }
    }

    private static void expect(String test, MigrationService.Decision actual, Login login, OnlineAccount store) {
        if (actual.login() != login || actual.store() != store) {
            throw new IllegalStateException(test + ": expected " + login + " and " + store + ", got " + actual);
        }
    }
}
