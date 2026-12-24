package xyz.nikitacartes.easyauth.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.PlayerList;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import xyz.nikitacartes.easyauth.event.AuthEventHandler;
import xyz.nikitacartes.easyauth.interfaces.PlayerAuth;
import xyz.nikitacartes.easyauth.utils.MigrationService;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.net.SocketAddress;

import static xyz.nikitacartes.easyauth.EasyAuth.*;
import static xyz.nikitacartes.easyauth.utils.EasyLogger.*;
import static xyz.nikitacartes.easyauth.utils.StoneCutterUtils.getId;
import static xyz.nikitacartes.easyauth.utils.StoneCutterUtils.getName;

@Mixin(PlayerList.class)
public abstract class PlayerListMixin {

    @Unique
    private final PlayerList playerManager = (PlayerList) (Object) this;

    @Final
    @Shadow
    private MinecraftServer server;

    @Inject(method = "placeNewPlayer(Lnet/minecraft/network/Connection;Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/server/network/CommonListenerCookie;)V", at = @At("HEAD"))
    private void onPlayerConnectHead(Connection connection, ServerPlayer player, CommonListenerCookie clientData, CallbackInfo ci) {
        // PrepareSpawnTask creates the player before it loads the saved data. Read the death state after the load.
        ((PlayerAuth) player).easyAuth$savePlayerInfo();
        AuthEventHandler.loadPlayerData(player, connection);

        if (config.hidePlayerCoords && !((PlayerAuth) player).easyAuth$isAuthenticated()) {
            try (ProblemReporter.ScopedCollector logging = new ProblemReporter.ScopedCollector(player.problemPath(), LOGGER)) {

                playerManager.loadPlayerData(new NameAndId(player.getGameProfile())).flatMap(compound -> compound.getCompound("RootVehicle")).ifPresent(rootVehicle -> {
                    CompoundTag rootRootVehicle = new CompoundTag();
                    rootRootVehicle.put("RootVehicle", rootVehicle);
                    ValueInput readView = TagValueInput.create(logging, player.registryAccess(), rootRootVehicle);
                    ((PlayerAuth) player).easyAuth$setRootVehicle(readView);

                    rootVehicle.read("Attach", UUIDUtil.CODEC).ifPresent(uUID -> {
                        ((PlayerAuth) player).easyAuth$setRidingEntityUUID(uUID);
                        LogDebug(String.format("Saving vehicle of player %s as %s", player.getScoreboardName(), uUID));
                    });
                });
            }
        }

        ((PlayerAuth) player).easyAuth$setSkipAuth();
    }

    @Inject(method = "placeNewPlayer(Lnet/minecraft/network/Connection;Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/server/network/CommonListenerCookie;)V", at = @At("RETURN"))
    private void onPlayerConnectReturn(Connection connection, ServerPlayer player, CommonListenerCookie clientData, CallbackInfo ci) {
        AuthEventHandler.onPlayerJoin(player);
    }

    @WrapOperation(method = "respawn",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;findRespawnPositionAndUseSpawnBlock(ZLnet/minecraft/world/level/portal/TeleportTransition$PostTeleportTransition;)Lnet/minecraft/world/level/portal/TeleportTransition;"))
    private TeleportTransition replaceRespawnTarget(ServerPlayer instance, boolean alive, TeleportTransition.PostTeleportTransition postDimensionTransition, Operation<TeleportTransition> original) {
        if (alive && config.hidePlayerCoords && !((PlayerAuth) instance).easyAuth$isAuthenticated()) {
            ResourceKey<Level> worldKey = ResourceKey.create(
                Registries.DIMENSION,
                Identifier.parse(config.worldSpawn.dimension)
            );
            ServerLevel serverLevel = this.server.getLevel(worldKey);
            return new TeleportTransition(
                serverLevel != null ? serverLevel : this.server.overworld(),
                new Vec3(config.worldSpawn.x, config.worldSpawn.y, config.worldSpawn.z),
                Vec3.ZERO, config.worldSpawn.yaw, config.worldSpawn.pitch, postDimensionTransition
            );
        }
        return original.call(instance, alive, postDimensionTransition);
    }

    @Inject(method = "remove(Lnet/minecraft/server/level/ServerPlayer;)V", at = @At("HEAD"))
    private void onPlayerLeave(ServerPlayer serverPlayerEntity, CallbackInfo ci) {
        AuthEventHandler.onPlayerLeave(serverPlayerEntity);
    }

    @Inject(method = "canPlayerLogin(Ljava/net/SocketAddress;Lnet/minecraft/server/players/NameAndId;)Lnet/minecraft/network/chat/Component;", at = @At("HEAD"), cancellable = true)
    private void checkCanJoin(SocketAddress address, NameAndId profile, CallbackInfoReturnable<Component> cir) {
        // Getting the player that is trying to join the server
        Component returnText = AuthEventHandler.checkCanPlayerJoinServer(profile, playerManager, address);

        if (returnText != null) {
            // Canceling player joining with the returnText message
            cir.setReturnValue(returnText);
        } else {
            MigrationService.copyOfflineData(server, getName(profile), getId(profile));
        }
    }
}
