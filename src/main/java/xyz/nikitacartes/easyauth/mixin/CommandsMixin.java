package xyz.nikitacartes.easyauth.mixin;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.ParseBox;
import net.minecraft.world.InteractionResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.nikitacartes.easyauth.event.AuthEventHandler;

import static xyz.nikitacartes.easyauth.EasyAuth.langConfig;

@Mixin(Commands.class)
public class CommandsMixin {
    @Inject(method = "performCommand(Lnet/minecraft/commands/CommandSourceStack;Lnet/minecraft/commands/ParseBox$Result;Ljava/lang/String;)V", at = @At("HEAD"), cancellable = true)
    private static void checkCanUseCommands(CommandSourceStack source, ParseBox.Result command, String commandString, CallbackInfo ci) {
        InteractionResult result = AuthEventHandler.onPlayerCommand(source.getPlayer(), commandString);
        if (result == InteractionResult.FAIL) {
            langConfig.loginRequired.send(source);
            ci.cancel();
        }
    }
}
