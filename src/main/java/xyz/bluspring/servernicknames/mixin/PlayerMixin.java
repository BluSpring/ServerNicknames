package xyz.bluspring.servernicknames.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import xyz.bluspring.servernicknames.ServerNicknames;

@Mixin(Player.class)
public abstract class PlayerMixin {
    @ModifyExpressionValue(method = "getDisplayName", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;getName()Lnet/minecraft/network/chat/Component;"))
    private Component useCustomNicknameIfPossible(Component original) {
        var nickname = ServerNicknames.Companion.getNickname((Player) (Object) this);
        if (nickname != null) {
            return nickname;
        }

        return original;
    }
}
