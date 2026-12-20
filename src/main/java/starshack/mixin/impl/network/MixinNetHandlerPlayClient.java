package starshack.mixin.impl.network;

import starshack.event.PreEntityVelocityEvent;
import starshack.event.PreExplosionPacketEvent;
import starshack.module.ModuleManager;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S27PacketExplosion;
import net.minecraftforge.common.MinecraftForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NetHandlerPlayClient.class)
public class MixinNetHandlerPlayClient {

    @Inject(method = "handlePlayerPosLook", at = @At("HEAD"))
    public void handlePlayerPosLookPre(S08PacketPlayerPosLook packetIn, CallbackInfo ci) {
        if (ModuleManager.noRotate != null) {
            ModuleManager.noRotate.handlePlayerPosLookPre();
        }
    }

    @Inject(method = "handlePlayerPosLook", at = @At("RETURN"))
    public void handlePlayerPosLook(S08PacketPlayerPosLook packetIn, CallbackInfo ci) {
        if (ModuleManager.noRotate != null) {
            ModuleManager.noRotate.handlePlayerPosLook(packetIn);
        }
    }

    @Inject(method = "handleEntityVelocity", at = @At("HEAD"), cancellable = true)
    public void handleEntityVelocityInjection(S12PacketEntityVelocity packet, CallbackInfo ci) {
        PreEntityVelocityEvent preEntityVelocityEvent = new PreEntityVelocityEvent(packet);
        MinecraftForge.EVENT_BUS.post(preEntityVelocityEvent);
        if (preEntityVelocityEvent.isCanceled()) {
            ci.cancel();
        }
    }

    @Inject(method = "handleExplosion", at = @At("HEAD"), cancellable = true)
    public void handleExplosionInjection(S27PacketExplosion packet, CallbackInfo ci) {
        PreExplosionPacketEvent event = new PreExplosionPacketEvent(packet);
        MinecraftForge.EVENT_BUS.post(event);
        if (event.isCanceled()) {
            ci.cancel();
        }
    }
}
