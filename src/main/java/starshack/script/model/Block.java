package starshack.script.model;

import starshack.script.ScriptDefaults;

import starshack.utility.BlockUtils;
import starshack.utility.Utils;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.BlockPos;

public class Block {
    public String type;
    public String name;
    public boolean interactable;
    public int variant;
    public double height;
    public double width;
    public double length;
    public double x;
    public double y;
    public double z;

    public Block(net.minecraft.block.Block block, BlockPos blockPos) {
        ScriptDefaults.assertMinecraftThread("Block");
        this.type = block.getClass().getSimpleName();
        this.name = block.getRegistryName().replace("minecraft:", "");
        this.interactable = BlockUtils.isInteractable(block);
        this.variant = block.getMetaFromState(BlockUtils.getBlockState(blockPos));
        this.height = block.getBlockBoundsMaxY() - block.getBlockBoundsMinY();
        this.width = block.getBlockBoundsMaxX() - block.getBlockBoundsMinX();
        this.length = block.getBlockBoundsMaxZ() - block.getBlockBoundsMinZ();
        this.x = blockPos.getX();
        this.y = blockPos.getY();
        this.z = blockPos.getZ();
    }

    public Block(IBlockState state, BlockPos blockPos) {
        // Packet-backed block snapshots are safe to construct on the Netty event thread.
        final net.minecraft.block.Block block = state.getBlock();
        this.type = block.getClass().getSimpleName();
        this.name = block.getRegistryName().replace("minecraft:", "");
        this.interactable = BlockUtils.isInteractable(block);
        this.variant = block.getMetaFromState(state);
        this.height = block.getBlockBoundsMaxY() - block.getBlockBoundsMinY();
        this.width = block.getBlockBoundsMaxX() - block.getBlockBoundsMinX();
        this.length = block.getBlockBoundsMaxZ() - block.getBlockBoundsMinZ();
        this.x = blockPos.getX();
        this.y = blockPos.getY();
        this.z = blockPos.getZ();
    }

    public Block(int x, int y, int z) {
        ScriptDefaults.assertMinecraftThread("Block");
        this(BlockUtils.getBlock(x, y, z), new BlockPos(x, y, z));
    }

    protected Block(String name, Vec3 position) {
        this(Utils.getBlockFromName(name), Vec3.getBlockPos(position));
    }

    public Block(String name) {
        ScriptDefaults.assertMinecraftThread("Block");
        this(name, new Vec3(-1, -1, -1));
    }

    public Block(Vec3 position) {
        ScriptDefaults.assertMinecraftThread("Block");
        this(BlockUtils.getBlock(position.x, position.y, position.z), new BlockPos(position.x, position.y, position.z));
    }
}
