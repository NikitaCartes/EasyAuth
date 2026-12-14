package xyz.nikitacartes.easyauth;

//? if >= 1.21.5 {
import net.fabricmc.fabric.api.gametest.v1.GameTest;
//?} else {
/*import net.minecraft.gametest.framework.GameTest;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
*///?}
import net.minecraft.gametest.framework.GameTestHelper;
//? if >= 1.21.9 {
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSetHealthPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import xyz.nikitacartes.easyauth.interfaces.PlayerAuth;
//?}
import net.minecraft.core.UUIDUtil;
import xyz.nikitacartes.easyauth.config.ExtendedConfigV1.PremiumNicknameMode;
import xyz.nikitacartes.easyauth.storage.PlayerEntryV1;
import xyz.nikitacartes.easyauth.storage.PlayerEntryV1.OnlineAccount;
import xyz.nikitacartes.easyauth.utils.MigrationService;
import xyz.nikitacartes.easyauth.utils.MigrationService.Login;

import java.io.IOException;
import java.util.UUID;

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
