package starshack.module.impl.render;

import starshack.font.StarsFonts;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;

import java.io.IOException;

/**
 * Drag handles for the independently positioned HUD panels.
 */
public final class HudEditor extends GuiScreen {
    private Element dragged;
    private int lastMouseX;
    private int lastMouseY;

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawRect(0, 0, width, height, 0xB5000000);
        drawEditorGrid();
        HudRenderer.drawEditorPreview();
        NotificationManager.drawEditorPreview();

        drawHandle("MODULE LIST", HUD.posX, HUD.posY, 120, 44, Element.MODULES, mouseX, mouseY);
        drawHandle("INVENTORY", (float) HUD.starsInventoryX.getInput(), (float) HUD.starsInventoryY.getInput(),
                HudRenderer.getInventoryWidth(), HudRenderer.getInventoryHeight(), Element.INVENTORY, mouseX, mouseY);
        drawHandle("TARGETS", (float) HUD.starsTargetsX.getInput(), (float) HUD.starsTargetsY.getInput() - 13,
                HudRenderer.getTargetsWidth(), HudRenderer.getTargetsHeight() + 13, Element.TARGETS, mouseX, mouseY);
        drawHandle("NOTIFICATION", NotificationManager.getEditorX(), NotificationManager.getEditorY(),
                NotificationManager.getEditorWidth(), NotificationManager.getEditorHeight(), Element.NOTIFICATION, mouseX, mouseY);

        starshack.utility.RenderUtils.drawRoundedRectangle(8, 8, 244, 48, 6.0f, 0xD910141C);
        StarsFonts.bold(18).drawString("STARSHACK  /  HUD EDITOR", 18, 14, 0xFFFFFFFF, true);
        StarsFonts.thin(14).drawString("Drag panels to reposition", 18, 32, 0xFF9EADBF, false);

        starshack.utility.RenderUtils.drawRoundedRectangle(width - 184, 8,
                width - 8, 30, 5.0f, 0xD910141C);
        StarsFonts.thin(12).drawCenteredString(width + " x " + height + "  /  DRAG TO MOVE",
                width - 96, 14, 0xFF9EADBF);

        starshack.utility.RenderUtils.drawRoundedRectangle(width - 108, height - 30,
                width - 8, height - 8, 5.0f, 0xD910141C);
        StarsFonts.thin(14).drawCenteredString("ESC  CLOSE", width - 58, height - 23, 0xFFB9C8D8);
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private void drawEditorGrid() {
        for (int x = 0; x < width; x += 24) {
            drawRect(x, 0, x + 1, height, 0x12FFFFFF);
        }
        for (int y = 0; y < height; y += 24) {
            drawRect(0, y, width, y + 1, 0x12FFFFFF);
        }
        // Stronger center guides make it easier to balance HUD elements on screen.
        drawRect(width / 2 - 1, 0, width / 2 + 1, height, 0x1C64D2FF);
        drawRect(0, height / 2 - 1, width, height / 2 + 1, 0x1C64D2FF);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (mouseButton != 0) return;
        dragged = at(mouseX, mouseY);
        lastMouseX = mouseX;
        lastMouseY = mouseY;
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int button, long elapsed) {
        super.mouseClickMove(mouseX, mouseY, button, elapsed);
        if (button != 0 || dragged == null) return;
        int deltaX = mouseX - lastMouseX;
        int deltaY = mouseY - lastMouseY;
        switch (dragged) {
            case MODULES:
                HUD.setAbsolutePosition(HUD.posX + deltaX, HUD.posY + deltaY);
                break;
            case INVENTORY:
                HUD.starsInventoryX.setValue(HUD.starsInventoryX.getInput() + deltaX);
                HUD.starsInventoryY.setValue(HUD.starsInventoryY.getInput() + deltaY);
                break;
            case TARGETS:
                HUD.starsTargetsX.setValue(HUD.starsTargetsX.getInput() + deltaX);
                HUD.starsTargetsY.setValue(HUD.starsTargetsY.getInput() + deltaY);
                break;
            case NOTIFICATION:
                // Stored as right/bottom offsets so the chosen anchor survives resolution changes.
                HUD.starsNotificationsX.setValue(HUD.starsNotificationsX.getInput() - deltaX);
                HUD.starsNotificationsY.setValue(HUD.starsNotificationsY.getInput() - deltaY);
                break;
            default:
                break;
        }
        lastMouseX = mouseX;
        lastMouseY = mouseY;
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        super.mouseReleased(mouseX, mouseY, state);
        if (state == 0) dragged = null;
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(null);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private void drawHandle(String label, float x, float y, float elementWidth, float elementHeight,
                            Element element, int mouseX, int mouseY) {
        float left = x - 3.0f;
        float top = y - 3.0f;
        float right = x + elementWidth + 3.0f;
        float bottom = y + elementHeight + 3.0f;
        boolean active = dragged == element;
        boolean hovered = contains(mouseX, mouseY, left, top, right - left, bottom - top);
        int color = active || hovered ? 0xFF8AD8FF : 0xFF4F9CFF;
        int fill = active ? 0x354FCBFF : (hovered ? 0x284FCBFF : 0x163F9FFF);
        starshack.utility.RenderUtils.drawRoundedRectangle(left, top, right, bottom, 5.0f, fill);
        starshack.utility.RenderUtils.drawRoundedRectangle(left, top, right, top + 2.0f, 1.0f, color);
        starshack.utility.RenderUtils.drawRoundedRectangle(left + 2.0f, top - 17.0f,
                left + 2.0f + StarsFonts.thin(13).stringWidth(label) + 12.0f, top - 2.0f,
                4.0f, 0xE5101722);
        StarsFonts.thin(13).drawString(label, left + 8.0f, top - 13.0f, 0xFFF2F6FC, true);
    }

    private Element at(int mouseX, int mouseY) {
        if (contains(mouseX, mouseY, HUD.posX, HUD.posY, 120, 44)) return Element.MODULES;
        if (contains(mouseX, mouseY, HUD.starsInventoryX.getInput(), HUD.starsInventoryY.getInput(),
                HudRenderer.getInventoryWidth(), HudRenderer.getInventoryHeight()))
            return Element.INVENTORY;
        if (contains(mouseX, mouseY, HUD.starsTargetsX.getInput(), HUD.starsTargetsY.getInput() - 13,
                HudRenderer.getTargetsWidth(), HudRenderer.getTargetsHeight() + 13))
            return Element.TARGETS;
        if (contains(mouseX, mouseY, NotificationManager.getEditorX(), NotificationManager.getEditorY(),
                NotificationManager.getEditorWidth(), NotificationManager.getEditorHeight()))
            return Element.NOTIFICATION;
        return null;
    }

    private static boolean contains(int mouseX, int mouseY, double x, double y, double width, double height) {
        return mouseX >= x - 2 && mouseX <= x + width + 2 && mouseY >= y - 2 && mouseY <= y + height + 2;
    }

    private enum Element {MODULES, INVENTORY, TARGETS, NOTIFICATION}
}
