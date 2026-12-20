package starshack.script.model;

import starshack.script.ScriptDefaults;

import starshack.utility.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityFishHook;
import net.minecraft.item.ItemBlock;
import net.minecraft.potion.PotionEffect;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

public class Entity {
    public net.minecraft.entity.Entity entity;
    public String type;
    public int entityId;
    public boolean isLiving;
    public boolean isPlayer;
    public boolean isUser;
    private static HashMap<Integer, Entity> cache = new HashMap<>();

    public Entity(net.minecraft.entity.Entity entity) {
        ScriptDefaults.assertMinecraftThread("Entity");
        this.entity = entity;
        if (entity == null) {
            return;
        }
        this.type = entity.getClass().getSimpleName();
        this.entityId = entity.getEntityId();
        this.isLiving = entity instanceof EntityLivingBase;
        this.isPlayer = entity instanceof EntityPlayer;
        if (this.isPlayer && Minecraft.getMinecraft().thePlayer != null && entity.getUniqueID().equals(Minecraft.getMinecraft().thePlayer.getUniqueID())) {
            this.isUser = true;
        }
    }

    public static Entity convert(net.minecraft.entity.Entity entity) {
        ScriptDefaults.assertMinecraftThread("Entity");
        if (entity == null) {
            return null;
        }
        int id = entity.getEntityId() + System.identityHashCode(entity);
        Entity cachedEntity = cache.get(id);

        if (cachedEntity == null) {
            cachedEntity = new Entity(entity);
            cache.put(id, cachedEntity);
        }

        return cachedEntity;
    }

    public static void clearCache() {
        ScriptDefaults.assertMinecraftThread("Entity");
        cache.clear();
    }

    public boolean allowEditing() {
        ScriptDefaults.assertMinecraftThread("Entity");
        if (!(entity instanceof EntityPlayer)) {
            return false;
        }
        return (((EntityPlayer) entity).capabilities.allowEdit);
    }

    public double distanceTo(Vec3 position) {
        ScriptDefaults.assertMinecraftThread("Entity");
        return entity.getDistance(position.x, position.y, position.z);
    }

    public double distanceToSq(Vec3 position) {
        ScriptDefaults.assertMinecraftThread("Entity");
        return entity.getDistanceSq(position.x, position.y, position.z);
    }

    public double distanceToGround() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return Utils.distanceToGround(entity);
    }

    public boolean isHoldingBlock() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return this.isLiving && ((EntityLivingBase) this.entity).getHeldItem() != null && ((EntityLivingBase) this.entity).getHeldItem().getItem() instanceof ItemBlock;
    }

    public boolean isHoldingWeapon() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return this.isLiving && Utils.holdingWeapon((EntityLivingBase) this.entity);
    }

    public float getAbsorption() {
        ScriptDefaults.assertMinecraftThread("Entity");
        if (!(entity instanceof EntityLivingBase)) {
            return -1;
        }
        return (((EntityLivingBase) entity).getAbsorptionAmount());
    }

    public Vec3 getBlockPosition() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return new Vec3(entity.getPosition().getX(), entity.getPosition().getY(), entity.getPosition().getZ());
    }

    public String getDisplayName() {
        ScriptDefaults.assertMinecraftThread("Entity");
        if (this.entity instanceof EntityItem) {
            return ((EntityItem) this.entity).getEntityItem().getDisplayName();
        }
        return this.entity.getDisplayName().getUnformattedText();
    }

    public Entity getRidingEntity() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return Entity.convert(this.entity.ridingEntity);
    }

    public Entity getRiddenByEntity() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return Entity.convert(this.entity.riddenByEntity);
    }

    public Vec3 getServerPosition() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return new Vec3(entity.serverPosX, entity.serverPosY, entity.serverPosZ);
    }

    public int getExperienceLevel() {
        ScriptDefaults.assertMinecraftThread("Entity");
        if (!(entity instanceof EntityPlayer)) {
            return 0;
        }
        return ((EntityPlayer) entity).experienceLevel;
    }

    public float getExperience() {
        ScriptDefaults.assertMinecraftThread("Entity");
        if (!(entity instanceof EntityPlayer)) {
            return 0;
        }
        return ((EntityPlayer) entity).experience;
    }

    public float getFallDistance() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return entity.fallDistance;
    }

    public String getUUID() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return this.entity.getUniqueID().toString();
    }

    public String getCustomNameTag() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return this.entity.getCustomNameTag();
    }

    public double getBPS() {
        ScriptDefaults.assertMinecraftThread("Entity");
        if (!this.isLiving) {
            return 0.0;
        }
        double x = this.entity.posX - this.entity.prevPosX;
        double z = this.entity.posZ - this.entity.prevPosZ;
        return Math.sqrt(x * x + z * z) * 20.0;
    }

    public String getFacing() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return this.entity.getHorizontalFacing().name();
    }

    public float getHealth() {
        ScriptDefaults.assertMinecraftThread("Entity");
        if (!(entity instanceof EntityLivingBase)) {
            return -1;
        }
        return ((EntityLivingBase) entity).getHealth();
    }

    public boolean isSleeping() {
        ScriptDefaults.assertMinecraftThread("Entity");
        if (this.isPlayer) {
            return ((EntityPlayer) this.entity).isPlayerSleeping();
        }
        return false;
    }

    public float getEyeHeight() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return entity.getEyeHeight();
    }

    public float getHeight() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return entity.height;
    }

    public float getWidth() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return entity.width;
    }

    public boolean isBurning() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return entity.isBurning();
    }

    public ItemStack getHeldItem() {
        ScriptDefaults.assertMinecraftThread("Entity");
        if (entity instanceof EntityItem) {
            net.minecraft.item.ItemStack item = ((EntityItem) entity).getEntityItem();
            if (item == null) {
                return null;
            }
            return new ItemStack(item, (byte) 0);
        } else if (!(entity instanceof EntityLivingBase)) {
            return null;
        }
        net.minecraft.item.ItemStack stack = ((EntityLivingBase) entity).getHeldItem();
        if (stack == null) {
            return null;
        }
        return new ItemStack(stack, (byte) 0);
    }

    public int getHurtTime() {
        ScriptDefaults.assertMinecraftThread("Entity");
        if (!(entity instanceof EntityLivingBase)) {
            return -1;
        }
        return ((EntityLivingBase) entity).hurtTime;
    }

    public boolean isConsuming() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return Utils.isConsuming(this.entity);
    }

    public Vec3 getLastPosition() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return new Vec3(this.entity.lastTickPosX, this.entity.lastTickPosY, this.entity.lastTickPosZ);
    }

    public float getMaxHealth() {
        ScriptDefaults.assertMinecraftThread("Entity");
        if (!(entity instanceof EntityLivingBase)) {
            return -1;
        }
        return ((EntityLivingBase) entity).getMaxHealth();
    }

    public int getMaxHurtTime() {
        ScriptDefaults.assertMinecraftThread("Entity");
        if (!(entity instanceof EntityLivingBase)) {
            return -1;
        }
        return ((EntityLivingBase) entity).maxHurtTime;
    }

    public String getName() {
        ScriptDefaults.assertMinecraftThread("Entity");
        if (entity instanceof EntityItem) {
            return ((EntityItem) entity).getEntityItem().getItem().getRegistryName().substring(10);
        }
        return entity.getName();
    }

    public NetworkPlayer getNetworkPlayer() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return NetworkPlayer.convert(Minecraft.getMinecraft().getNetHandler().getPlayerInfo(this.entity.getUniqueID()));
    }

    public float getPitch() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return entity.rotationPitch;
    }

    public Vec3 getPosition() {
        ScriptDefaults.assertMinecraftThread("Entity");
        if (entity == null) {
            return null;
        }
        return new Vec3(entity.posX, entity.posY, entity.posZ);
    }

    public List<Object[]> getPotionEffects() {
        ScriptDefaults.assertMinecraftThread("Entity");
        List<Object[]> potionEffects = new ArrayList<>();
        if (!(entity instanceof EntityLivingBase)) {
            return potionEffects;
        }
        for (PotionEffect potionEffect : ((EntityLivingBase) entity).getActivePotionEffects()) {
            Object[] potionData = new Object[]{potionEffect.getPotionID(), potionEffect.getEffectName(), potionEffect.getAmplifier(), potionEffect.getDuration()};
            potionEffects.add(potionData);
        }
        return potionEffects;
    }

    public ItemStack getArmorInSlot(final int slot) {
        ScriptDefaults.assertMinecraftThread("Entity");
        return (this.isPlayer && slot >= 0 && slot <= 3) ? ItemStack.convert(((EntityPlayer) this.entity).inventory.armorInventory[slot]) : null;
    }

    public double getSpeed() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return Utils.getHorizontalSpeed(entity);
    }

    public int getSwingProgress() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return this.isLiving ? ((EntityLivingBase) this.entity).swingProgressInt : -1;
    }

    public float getPrevSwingProgress() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return this.isLiving ? ((EntityLivingBase) this.entity).prevSwingProgress : -1f;
    }

    public int getTicksExisted() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return entity.ticksExisted;
    }

    public float getYaw() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return entity.rotationYaw;
    }

    public int getFireResistance() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return this.entity.fireResistance;
    }

    public float getPrevYaw() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return entity.prevRotationYaw;
    }

    public float getPrevPitch() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return entity.prevRotationPitch;
    }

    public boolean isCreative() {
        ScriptDefaults.assertMinecraftThread("Entity");
        if (!(entity instanceof EntityPlayer)) {
            return false;
        }
        return (((EntityPlayer) entity).capabilities.isCreativeMode);
    }

    public boolean isCollided() {
        ScriptDefaults.assertMinecraftThread("Entity");
        if (!(entity instanceof EntityPlayer)) {
            return Minecraft.getMinecraft().theWorld.checkBlockCollision(this.entity.getEntityBoundingBox().expand(0.05, 0.0, 0.05));
        }
        return entity.isCollided;
    }

    public boolean isCollidedHorizontally() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return entity.isCollidedHorizontally;
    }

    public boolean isCollidedVertically() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return entity.isCollidedVertically;
    }

    public boolean isDead() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return this.entity.isDead || (this.isLiving && ((EntityLivingBase) this.entity).deathTime > 0);
    }

    public int getHunger() {
        ScriptDefaults.assertMinecraftThread("Entity");
        if (!this.isPlayer || ((EntityPlayer) this.entity).getFoodStats() == null) {
            return 0;
        }
        return ((EntityPlayer) this.entity).getFoodStats().getFoodLevel();
    }

    public float getSaturation() {
        ScriptDefaults.assertMinecraftThread("Entity");
        if (!this.isPlayer || ((EntityPlayer) this.entity).getFoodStats() == null) {
            return 0.0f;
        }
        return ((EntityPlayer) this.entity).getFoodStats().getSaturationLevel();
    }

    public float getAir() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return this.entity.getAir();
    }

    public boolean isInvisible() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return entity.isInvisible();
    }

    public boolean isInWater() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return entity.isInWater();
    }

    public boolean isInLava() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return entity.isInLava();
    }

    public Entity getFisher() {
        ScriptDefaults.assertMinecraftThread("Entity");
        if (this.entity instanceof EntityFishHook) {
            return convert(((EntityFishHook) this.entity).angler);
        }
        return null;
    }

    public boolean isInLiquid() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return !this.entity.isOffsetPositionInLiquid(0, 0, 0);
    }

    public boolean isOnLadder() {
        ScriptDefaults.assertMinecraftThread("Entity");
        if (this.isLiving) {
            if (((EntityLivingBase) this.entity).isOnLadder()) {
                return true;
            }
        }
        return false;
    }

    public boolean isOnEdge() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return Utils.onEdge(this.entity);
    }

    public boolean isSprinting() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return entity.isSprinting();
    }

    public boolean isSneaking() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return entity.isSneaking();
    }

    public boolean isUsingItem() {
        ScriptDefaults.assertMinecraftThread("Entity");
        if (!(entity instanceof EntityPlayer)) {
            return false;
        }
        return (((EntityPlayer) entity).isUsingItem());
    }

    public boolean onGround() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return entity.onGround;
    }

    public void setMotion(double x, double y, double z) {
        ScriptDefaults.assertMinecraftThread("Entity");
        entity.motionX = x;
        entity.motionY = y;
        entity.motionZ = z;
    }

    public Vec3 getMotion() {
        ScriptDefaults.assertMinecraftThread("Entity");
        return new Vec3(entity.motionX, entity.motionY, entity.motionZ);
    }

    public void setPitch(float pitch) {
        ScriptDefaults.assertMinecraftThread("Entity");
        entity.rotationPitch = pitch;
    }

    public void setYaw(float yaw) {
        ScriptDefaults.assertMinecraftThread("Entity");
        entity.rotationYaw = yaw;
    }

    public void setPosition(Vec3 position) {
        ScriptDefaults.assertMinecraftThread("Entity");
        entity.setPosition(position.x, position.y, position.z);
    }

    public void setPosition(double x, double y, double z) {
        ScriptDefaults.assertMinecraftThread("Entity");
        entity.setPosition(x, y, z);
    }
}
