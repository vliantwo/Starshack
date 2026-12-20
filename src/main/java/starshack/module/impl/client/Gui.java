package starshack.module.impl.client;

import starshack.Stars;
import starshack.clickgui.StarsClickGui;
import starshack.module.Module;
import starshack.module.setting.impl.ButtonSetting;
import starshack.module.setting.impl.ColorSetting;
import starshack.module.setting.impl.SliderSetting;
import starshack.utility.Utils;
import starshack.utility.font.FontManager;
import starshack.utility.font.StarsFontRenderer;

public class Gui extends Module {
    private static final String[] GUI_FONT_OPTIONS = FontManager.getHudFontOptions();

    public static SliderSetting guiScale;
    public static SliderSetting font;
    public static SliderSetting starsDesign;
    public static SliderSetting backgroundBlur;
    public static SliderSetting scrollSpeed;
    public static SliderSetting useStarsGui;           // 0=Classic, 1=Stars
    public static SliderSetting starsTheme;
    public static ColorSetting starsAccent;
    public static ButtonSetting removePlayerModel;
    public static ButtonSetting darkBackground;
    public static ButtonSetting removeWatermark;
    public static ButtonSetting rainBowOutlines;

    public Gui() {
        super("Gui", category.configs, 54);
        this.registerSetting(guiScale = new SliderSetting("Gui scale", "x", 1.0, 0.5, 2.0, 0.01));
        this.registerSetting(starsDesign = new SliderSetting("Design", 0, new String[]{"Dropdown", "Legacy", "Material"}));
        this.registerSetting(font = new SliderSetting("Font", FontManager.getDefaultEclipseFontOptionIndex(), GUI_FONT_OPTIONS));
        this.registerSetting(backgroundBlur = new SliderSetting("Background blur", "%", 0, 0, 100, 1));
        this.registerSetting(scrollSpeed = new SliderSetting("Scroll speed", 20, 2, 90, 1));
        this.registerSetting(useStarsGui = new SliderSetting("GUI style", 1, new String[]{"Classic", "Stars"}));
        this.registerSetting(starsTheme = new SliderSetting("Stars theme", 0,
                new String[]{"Dark", "Midnight", "Light", "Custom"}));
        this.registerSetting(starsAccent = new ColorSetting("Custom accent", 79, 156, 255));
        this.registerSetting(darkBackground = new ButtonSetting("Dark background", true));
        this.registerSetting(rainBowOutlines = new ButtonSetting("Rainbow outlines", true));
        this.registerSetting(removePlayerModel = new ButtonSetting("Remove player model", false));
        this.registerSetting(removeWatermark = new ButtonSetting("Remove watermark", false));
    }

    @Override
    public void guiUpdate() {
        if (starsAccent != null && starsTheme != null) {
            starsAccent.setVisible((int) starsTheme.getInput() == 3, this);
        }
    }

    @Override
    public void onEnable() {
        guiUpdate();
        if (Utils.nullCheck() && mc.currentScreen == null) {
            if (useStarsGui != null && (int) useStarsGui.getInput() == 1) {
                // ★ 新界面：直接 new，不用 Stars.clickGui 单例
                mc.displayGuiScreen(new StarsClickGui());
            } else {
                // 兼容旧界面（保留，可随时切回对比）
                mc.displayGuiScreen(Stars.clickGui);
                if (Stars.clickGui != null) {
                    Stars.clickGui.initMain();
                }
            }
        }
        this.disable();
    }

    public static String getSelectedFontName() {
        if (font == null) {
            return GUI_FONT_OPTIONS[0];
        }
        int index = (int) Math.max(0, Math.min(font.getOptions().length - 1, font.getInput()));
        return font.getOptions()[index];
    }

    public static StarsFontRenderer getClickGuiHeaderFontRenderer() {
        return FontManager.getClickGuiHeaderRenderer(getSelectedFontName());
    }

    public static StarsFontRenderer getClickGuiSettingFontRenderer() {
        return FontManager.getClickGuiSettingRenderer(getSelectedFontName());
    }

    public static float getClickGuiScale() {
        if (guiScale == null) {
            return 1.0F;
        }
        return (float) Math.max(0.5D, Math.min(2.0D, guiScale.getInput()));
    }
}

