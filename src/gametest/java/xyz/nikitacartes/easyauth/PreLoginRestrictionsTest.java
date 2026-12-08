package xyz.nikitacartes.easyauth;

//? if >=26.4 {
/*import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import xyz.nikitacartes.easyauth.config.ExtendedConfigV1;
import xyz.nikitacartes.easyauth.event.AuthEventHandler;
import xyz.nikitacartes.easyauth.interfaces.PlayerAuth;
*///?}

public class PreLoginRestrictionsTest {
    //? if >=26.4 {
    /*@GameTest
    public void deniesGameplayUntilAuthenticated(GameTestHelper helper) {
        var player = helper.makeMockServerPlayerInLevel();
        var auth = (PlayerAuth) player;
        var previousConfig = EasyAuth.extendedConfig;
        var playerList = helper.getLevel().getServer().getPlayerList();
        try {
            // Keep the test independent of the persistent GameTest server config.
            EasyAuth.extendedConfig = new ExtendedConfigV1();
            // The helper makes a ServerPlayer subclass, which EasyAuth normally exempts.
            auth.easyAuth$canSkipAuth(false);
            auth.easyAuth$setAuthenticated(false);
            auth.easyAuth$setLoginDialogSuppressed(true);
            player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());

            assertCommandAndChat(helper, player, false);
            assertInteractions(helper, player, false);
            assertInventoryAndMovement(helper, player, false);
            assertPlayerProtection(helper, player, true);

            auth.easyAuth$setAuthenticated(true);
            assertCommandAndChat(helper, player, true);
            assertInteractions(helper, player, true);
            assertInventoryAndMovement(helper, player, true);
            assertPlayerProtection(helper, player, false);
        } finally {
            try {
                playerList.remove(player);
            } finally {
                EasyAuth.extendedConfig = previousConfig;
            }
        }
        helper.succeed();
    }

    private static void assertCommandAndChat(GameTestHelper helper, ServerPlayer player, boolean allowed) {
        boolean[] commandRan = {false};
        var source = player.createCommandSourceStack().withCallback((success, result) -> commandRan[0] = success);
        source.getServer().getCommands().performPrefixedCommand(source, "list");
        helper.assertTrue(commandRan[0] == allowed, "The ordinary /list command must " + (allowed ? "run" : "be blocked"));
        assertAllowed(helper, AuthEventHandler.onPlayerChat(player), allowed, "Chat hook");
        if (!allowed) {
            assertAllowed(helper, AuthEventHandler.onPlayerCommand(player, "login test"), true, "Login command gate");
            assertAllowed(helper, AuthEventHandler.onPlayerCommand(player, "register test test"), true, "Register command gate");
        }
    }

    private static void assertInteractions(GameTestHelper helper, ServerPlayer player, boolean allowed) {
        var level = helper.getLevel();
        var relativePos = new BlockPos(1, 1, 1);
        helper.setBlock(relativePos, Blocks.STONE);
        var pos = helper.absolutePos(relativePos);
        var blockHit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        var target = helper.spawn(EntityTypes.PIG, new BlockPos(1, 1, 2));
        try {
            var entityHit = new EntityHitResult(target);
            var hand = InteractionHand.MAIN_HAND;
            assertAllowed(helper, UseBlockCallback.EVENT.invoker().interact(player, level, hand, blockHit), allowed, "Block use callback");
            helper.assertTrue(player.gameMode.destroyBlock(pos) == allowed, "Block breaking authentication gate");
            helper.assertTrue(level.getBlockState(pos).isAir() == allowed,
                    "Breaking a block must change the world only after authentication");
            assertAllowed(helper, UseItemCallback.EVENT.invoker().interact(player, level, hand), allowed, "Item use callback");
            assertAllowed(helper, AttackEntityCallback.EVENT.invoker().interact(player, level, hand, target, entityHit), allowed, "Entity attack callback");
            assertAllowed(helper, UseEntityCallback.EVENT.invoker().interact(player, level, hand, target, entityHit), allowed, "Entity use callback");
        } finally {
            target.discard();
        }
    }

    private static void assertInventoryAndMovement(GameTestHelper helper, ServerPlayer player, boolean allowed) {
        var hand = InteractionHand.MAIN_HAND;
        player.setItemInHand(hand, new ItemStack(Items.STICK));
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        helper.assertTrue(player.inventoryMenu.getSlot(36).mayPickup(player) == allowed, "Hotbar slot pickup authentication gate");
        player.connection.handlePlayerAction(new ServerboundPlayerActionPacket(
                ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND, BlockPos.ZERO, Direction.DOWN));
        helper.assertTrue(player.getItemInHand(InteractionHand.OFF_HAND).is(Items.STICK) == allowed,
                "Offhand swap must change inventory only after authentication");

        player.setItemInHand(hand, new ItemStack(Items.STICK));
        player.drop(true);
        helper.assertTrue(player.getItemInHand(hand).isEmpty() == allowed,
                "Dropping the selected stack must remove it only after authentication");

        float requestedYaw = player.getYRot() == 45.0F ? -45.0F : 45.0F;
        player.connection.handleMovePlayer(new ServerboundMovePlayerPacket.Rot(requestedYaw, player.getXRot(), true, false));
        helper.assertTrue((player.getYRot() == requestedYaw) == allowed,
                "Movement packet must change rotation only after authentication");
    }

    private static void assertAllowed(GameTestHelper helper, InteractionResult result, boolean allowed, String action) {
        helper.assertTrue(result == (allowed ? InteractionResult.PASS : InteractionResult.FAIL),
                action + " should " + (allowed ? "pass" : "fail") + ", got " + result);
    }

    private static void assertPlayerProtection(GameTestHelper helper, ServerPlayer player, boolean protectedBeforeLogin) {
        var level = helper.getLevel();
        var damageSources = level.damageSources();
        helper.assertTrue(player.isInvisible() == protectedBeforeLogin, "Invisibility should apply only before authentication");
        helper.assertTrue(player.isInvulnerableTo(level, damageSources.generic()) == protectedBeforeLogin,
                "Invulnerability to ordinary damage should apply only before authentication");
        helper.assertTrue(!player.isInvulnerableTo(level, damageSources.fellOutOfWorld()),
                "Void damage must still bypass invulnerability");
    }
    *///?}
}
