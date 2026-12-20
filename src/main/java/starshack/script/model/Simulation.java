package starshack.script.model;

import starshack.script.ScriptDefaults;

import net.minecraft.client.Minecraft;
import net.minecraft.util.MovementInput;

public class Simulation {
    private final SimulatedPlayer raw;

    private Simulation(SimulatedPlayer raw) {
        this.raw = raw;
    }

    public static Simulation create() {
        ScriptDefaults.assertMinecraftThread("Simulation");
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null || mc.thePlayer.movementInput == null) {
            throw new IllegalStateException("Simulation requires an initialized client player");
        }
        MovementInput input = mc.thePlayer.movementInput;
        SimulatedPlayer sim = SimulatedPlayer.fromClientPlayer(input);
        return new Simulation(sim);
    }

    public void setForward(float forward) {
        ScriptDefaults.assertMinecraftThread("Simulation");
        raw.movementInput.moveForward = forward;
    }

    public void setStrafe(float strafe) {
        ScriptDefaults.assertMinecraftThread("Simulation");
        raw.movementInput.moveStrafe = strafe;
    }

    public void setJump(boolean jump) {
        ScriptDefaults.assertMinecraftThread("Simulation");
        raw.movementInput.jump = jump;
    }

    public void setSneak(boolean sneak) {
        ScriptDefaults.assertMinecraftThread("Simulation");
        raw.movementInput.sneak = sneak;
    }

    public void setYaw(float yaw) {
        ScriptDefaults.assertMinecraftThread("Simulation");
        raw.rotationYaw = yaw;
    }

    public void setPitch(float pitch) {
        ScriptDefaults.assertMinecraftThread("Simulation");
        raw.rotationPitch = pitch;
    }

    public void setSprinting(boolean sprinting) {
        ScriptDefaults.assertMinecraftThread("Simulation");
        raw.setSprintRequested(sprinting);
    }

    public void resetState(double x, double y, double z, boolean onGround) {
        ScriptDefaults.assertMinecraftThread("Simulation");
        raw.resetSimulationState(x, y, z, onGround);
    }

    public void tick() {
        ScriptDefaults.assertMinecraftThread("Simulation");
        raw.tick();
    }

    public Vec3 getPosition() {
        ScriptDefaults.assertMinecraftThread("Simulation");
        return raw.getPos();
    }

    public Vec3 getMotion() {
        ScriptDefaults.assertMinecraftThread("Simulation");
        return new Vec3(raw.motionX, raw.motionY, raw.motionZ);
    }

    public boolean onGround() {
        ScriptDefaults.assertMinecraftThread("Simulation");
        return raw.onGround;
    }
}
