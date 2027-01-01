package xyz.nikitacartes.easyauth;

import com.mojang.authlib.GameProfile;
//? if >= 1.21.5 {
import net.fabricmc.fabric.api.gametest.v1.GameTest;
//?} else {
/*import net.minecraft.gametest.framework.GameTest;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
*///?}
//? if >= 1.21.6 {
import io.netty.channel.ChannelFutureListener;
//?} else {
/*import net.minecraft.network.PacketSendListener;
*///?}
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
//? if >= 1.21.6 {
import net.minecraft.network.protocol.game.ServerboundChangeGameModePacket;
//?}
import net.minecraft.server.MinecraftServer;
//? if >= 1.20.2 {
import net.minecraft.server.level.ClientInformation;
//?}
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
//? if >= 1.20.2 {
import net.minecraft.server.network.CommonListenerCookie;
//?}
import net.minecraft.server.network.ServerGamePacketListenerImpl;
//? if >= 1.21.11 {
import net.minecraft.server.permissions.LevelBasedPermissionSet;
//?} else {
/*import net.minecraft.server.players.ServerOpListEntry;
*///?}
//? if >= 1.21.9 {
import net.minecraft.server.players.NameAndId;
//?}
import net.minecraft.server.players.PlayerList;
//? if >= 1.21.6 {
import net.minecraft.world.level.GameType;
import xyz.nikitacartes.easyauth.event.AuthEventHandler;
//?}
import xyz.nikitacartes.easyauth.interfaces.PlayerAuth;

import java.util.ArrayList;
import java.util.List;
//? if >= 1.21.11 {
import java.util.Optional;
//?}
import java.util.UUID;

//? if >= 1.21.5 {
public class UnauthenticatedGameModeTest {
//?} else {
/*public class UnauthenticatedGameModeTest implements FabricGameTest {
*///?}

    //? if >= 1.21.5 {
    @GameTest
    //?} else {
    /*@GameTest(template = EMPTY_STRUCTURE)
    *///?}
    public void unauthenticatedOpReceivesZeroPermissionLevel(GameTestHelper context) {
        ServerLevel level = context.getLevel();
        MinecraftServer server = level.getServer();
        PlayerList playerList = server.getPlayerList();
        GameProfile profile = new GameProfile(UUID.randomUUID(), "TestAdminPerm");
        List<Packet<?>> sentPackets = new ArrayList<>();

        ServerPlayer player = createPlayerWithCapturingConnection(server, level, profile, sentPackets);
        opPlayer(playerList, profile);
        try {
            PlayerAuth auth = (PlayerAuth) player;
            if (auth.easyAuth$isAuthenticated()) {
                throw new AssertionError("Fresh ServerPlayer should start unauthenticated");
            }

            // 1. Unauthenticated op must receive permission level 0 (entity event 24) so F3+F4 / F3+N cannot open.
            sentPackets.clear();
            playerList.sendPlayerPermissionLevel(player);
            byte unauthEvent = requireLastEntityEvent(sentPackets, "unauthenticated sendPlayerPermissionLevel");
            if (unauthEvent != 24) {
                throw new AssertionError("Expected permission entity event 24 (level 0) while unauthenticated, got " + unauthEvent);
            }

            // 2. Authenticating must immediately restore the op's real permission level (>= 26).
            sentPackets.clear();
            auth.easyAuth$setAuthenticated(true);
            byte authEvent = requireLastEntityEvent(sentPackets, "authenticated easyAuth$setAuthenticated(true)");
            if (authEvent < 26) {
                throw new AssertionError("Expected op permission entity event >= 26 after authentication, got " + authEvent);
            }

            // 3. Logging out must immediately revoke the client permission level back to 0 (entity event 24).
            sentPackets.clear();
            auth.easyAuth$setAuthenticated(false);
            byte logoutEvent = requireLastEntityEvent(sentPackets, "logout easyAuth$setAuthenticated(false)");
            if (logoutEvent != 24) {
                throw new AssertionError("Expected permission entity event 24 (level 0) after logout, got " + logoutEvent);
            }

            context.succeed();
        } finally {
            deopPlayer(playerList, profile);
        }
    }

    //? if >= 1.21.6 {
    @GameTest
    public void unauthenticatedOpCannotChangeGameModePacket(GameTestHelper context) {
        ServerLevel level = context.getLevel();
        MinecraftServer server = level.getServer();
        PlayerList playerList = server.getPlayerList();
        GameProfile profile = new GameProfile(UUID.randomUUID(), "TestAdminGm");
        List<Packet<?>> sentPackets = new ArrayList<>();

        ServerPlayer player = createPlayerWithCapturingConnection(server, level, profile, sentPackets);
        opPlayer(playerList, profile);
        boolean prevAllowAll = EasyAuth.extendedConfig.allowAllPackets;
        try {
            // Exercise the handler directly (and verify defense-in-depth even when allowAllPackets is enabled).
            EasyAuth.extendedConfig.allowAllPackets = true;
            player.setGameMode(GameType.SURVIVAL);

            PlayerAuth auth = (PlayerAuth) player;
            if (auth.easyAuth$isAuthenticated()) {
                throw new AssertionError("Fresh ServerPlayer should start unauthenticated");
            }

            ServerboundChangeGameModePacket creativePacket = new ServerboundChangeGameModePacket(GameType.CREATIVE);
            if (AuthEventHandler.isAllowedPacket(player, creativePacket)) {
                throw new AssertionError("ServerboundChangeGameModePacket must not be allowed for unauthenticated players");
            }

            // 1. Unauthenticated op sending ServerboundChangeGameModePacket must be blocked.
            player.connection.handleChangeGameMode(creativePacket);
            if (player.gameMode.getGameModeForPlayer() != GameType.SURVIVAL) {
                throw new AssertionError("Unauthenticated op changed game mode to " + player.gameMode.getGameModeForPlayer());
            }

            // 2. Once authenticated, ServerboundChangeGameModePacket must succeed normally.
            auth.easyAuth$setAuthenticated(true);
            player.connection.handleChangeGameMode(creativePacket);
            if (player.gameMode.getGameModeForPlayer() != GameType.CREATIVE) {
                throw new AssertionError("Authenticated op failed to change game mode to CREATIVE, got " + player.gameMode.getGameModeForPlayer());
            }

            // 3. After logging out, ServerboundChangeGameModePacket must be blocked again.
            auth.easyAuth$setAuthenticated(false);
            player.connection.handleChangeGameMode(new ServerboundChangeGameModePacket(GameType.SPECTATOR));
            if (player.gameMode.getGameModeForPlayer() != GameType.CREATIVE) {
                throw new AssertionError("Logged-out op changed game mode to " + player.gameMode.getGameModeForPlayer());
            }

            context.succeed();
        } finally {
            EasyAuth.extendedConfig.allowAllPackets = prevAllowAll;
            deopPlayer(playerList, profile);
        }
    }
    //?}

    private static ServerPlayer createPlayerWithCapturingConnection(
            MinecraftServer server, ServerLevel level, GameProfile profile, List<Packet<?>> sentPackets) {
        //? if >= 1.20.2 {
        ServerPlayer player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
        //?} else {
        /*ServerPlayer player = new ServerPlayer(server, level, profile);
        *///?}
        Connection connection = new Connection(PacketFlow.SERVERBOUND) {
            @Override
            public boolean isConnected() {
                return true;
            }

            //? if >= 1.21.6 {
            @Override
            public void send(Packet<?> packet, ChannelFutureListener listener, boolean flush) {
                sentPackets.add(packet);
            }
            //?} else if >= 1.20.2 {
            /*@Override
            public void send(Packet<?> packet, PacketSendListener listener, boolean flush) {
                sentPackets.add(packet);
            }
            *///?} else {
            /*@Override
            public void send(Packet<?> packet, PacketSendListener listener) {
                sentPackets.add(packet);
            }
            *///?}
        };
        //? if >= 1.20.5 {
        player.connection = new ServerGamePacketListenerImpl(server, connection, player, CommonListenerCookie.createInitial(profile, false));
        //?} else if >= 1.20.2 {
        /*player.connection = new ServerGamePacketListenerImpl(server, connection, player, CommonListenerCookie.createInitial(profile));
        *///?} else {
        /*player.connection = new ServerGamePacketListenerImpl(server, connection, player);
        *///?}
        return player;
    }

    private static void opPlayer(PlayerList playerList, GameProfile profile) {
        //? if >= 1.21.11 {
        playerList.op(new NameAndId(profile), Optional.of(LevelBasedPermissionSet.OWNER), Optional.of(false));
        //?} else if >= 1.21.9 {
        /*playerList.getOps().add(new ServerOpListEntry(new NameAndId(profile), 4, false));
        *///?} else {
        /*playerList.getOps().add(new ServerOpListEntry(profile, 4, false));
        *///?}
    }

    private static void deopPlayer(PlayerList playerList, GameProfile profile) {
        //? if >= 1.21.9 {
        playerList.deop(new NameAndId(profile));
        //?} else {
        /*playerList.deop(profile);
        *///?}
    }

    private static byte requireLastEntityEvent(List<Packet<?>> sentPackets, String phase) {
        Byte last = null;
        for (Packet<?> packet : sentPackets) {
            if (packet instanceof ClientboundEntityEventPacket entityEvent) {
                last = entityEvent.getEventId();
            }
        }
        if (last == null) {
            throw new AssertionError("No ClientboundEntityEventPacket sent during " + phase);
        }
        return last;
    }
}
