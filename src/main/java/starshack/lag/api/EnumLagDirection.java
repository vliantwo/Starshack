package starshack.lag.api;

import starshack.utility.IMinecraftInstance;
import starshack.utility.Utils;
import net.minecraft.network.Packet;
import net.minecraft.network.ThreadQuickExitException;
import net.minecraft.network.play.INetHandlerPlayClient;
import org.jetbrains.annotations.NotNull;

import java.util.EnumSet;
import java.util.Set;
import java.util.function.Consumer;

@SuppressWarnings({"LambdaBodyCanBeCodeBlock", "unchecked"})
public enum EnumLagDirection implements IMinecraftInstance {
    INBOUND(
            packet -> {
                // 断线后 getNetHandler() 可能为 null，直接丢弃该包
                if (mc.getNetHandler() == null) return;
                try {
                    ((Packet<INetHandlerPlayClient>) packet).processPacket(mc.getNetHandler());
                } catch (final @NotNull ThreadQuickExitException ignored) {
                    // minecraft uses an exception to indicate something getting scheduled... why?
                } catch (final @NotNull Exception e) {
                    Utils.sendDebugMessage("error while handling packet: " + packet.getClass().getSimpleName());
                }
            }
    ),
    OUTBOUND(
            packet -> {
                // 断线后 getNetHandler() 可能为 null，没有 null 检查会在游戏线程抛出未捕获 NPE
                if (mc.getNetHandler() != null) {
                    mc.getNetHandler().addToSendQueue(packet);
                }
            }
    );

    public static final @NotNull Set<EnumLagDirection> ONLY_INBOUND = EnumSet.of(INBOUND);
    public static final @NotNull Set<EnumLagDirection> ONLY_OUTBOUND = EnumSet.of(OUTBOUND);
    public static final @NotNull Set<EnumLagDirection> BIDIRECTIONAL = EnumSet.allOf(EnumLagDirection.class);

    private final @NotNull Consumer<Packet<?>> channel;

    EnumLagDirection(
            final @NotNull Consumer<Packet<?>> channel
    ) {
        this.channel = channel;
    }

    public void passThroughChannel(final @NotNull Packet<?> packet) {
        channel.accept(packet);
    }

}