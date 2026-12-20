package starshack.script.packet.clientbound;

import starshack.script.model.Block;
import starshack.script.model.Vec3;
import starshack.script.ScriptDefaults;
import net.minecraft.client.Minecraft;
import net.minecraft.network.play.server.S25PacketBlockBreakAnim;
import net.minecraft.util.BlockPos;

public class S25 extends SPacket {
    public int entityId;
    public Block block;
    public Vec3 position;
    public int progress;

    public S25(S25PacketBlockBreakAnim packet) {
        super(packet);
        this.entityId = packet.getBreakerId();
        this.position = Vec3.convert(packet.getPosition());
        this.progress = packet.getProgress();
        if (Minecraft.getMinecraft().isCallingFromMinecraftThread()) {
            this.block = new Block(position);
        } else {
            // The packet arrives on Netty's event loop. Resolve world-backed block
            // metadata later on the Minecraft thread; position/progress are safe now.
            ScriptDefaults.runOnMainThread(() -> {
                if (Minecraft.getMinecraft().theWorld != null) this.block = new Block(position);
            });
        }
    }

    public S25(int entityId, Block block, int progress) {
        super(new S25PacketBlockBreakAnim(entityId, new BlockPos(block.x, block.y, block.z), progress));
        this.entityId = entityId;
        this.block = block;
        this.position = new Vec3(block.x, block.y, block.z);
        this.progress = progress;
    }

    public S25(int entityId, Vec3 position, int progress) {
        super(new S25PacketBlockBreakAnim(entityId, Vec3.getBlockPos(position), progress));
        this.entityId = entityId;
        this.position = position;
        this.block = new Block(position);
        this.progress = progress;
    }
}
