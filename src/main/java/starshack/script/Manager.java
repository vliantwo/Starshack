package starshack.script;

import starshack.Stars;
import starshack.module.Module;
import starshack.module.setting.impl.ButtonSetting;
import starshack.module.setting.impl.DescriptionSetting;
import starshack.module.setting.impl.TextSetting;
import starshack.script.model.Entity;
import starshack.script.model.Image;
import starshack.script.model.NetworkPlayer;
import starshack.utility.Utils;
import org.lwjgl.Sys;

import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

public class Manager extends Module {
    public static ButtonSetting enableHttpRequests;
    public static ButtonSetting enableWebSockets;
    private final TextSetting createScriptName;

    public final String DOCUMENTATION_URL = "https://github.com/vliantwo/Starshack";
    private final String CONFIG_DIR = mc.mcDataDir + File.separator + "keystrokes" + File.separator + "settings.txt";
    private final String SEPARATOR = ":";
    private final String SEPARATOR_FULL = SEPARATOR + " ";

    private long lastLoad = 0;

    public Manager() {
        super("Manager", category.scripts);
        this.registerSetting(createScriptName = new TextSetting("Script name", "", "Type a script name...", 32, this::createScript));
        this.registerSetting(new ButtonSetting("Create script", this::createScript));
        this.registerSetting(new ButtonSetting("Load scripts", () -> {
            if (Stars.scriptManager.compiler == null) {
                Utils.sendMessage("&cCompiler error, JDK not found");
            } else {
                final long currentTimeMillis = System.currentTimeMillis();
                if (Utils.timeBetween(this.lastLoad, currentTimeMillis) > 1500) {
                    this.lastLoad = currentTimeMillis;
                    Stars.scriptManager.loadScripts();
                    if (Stars.scriptManager.scripts.isEmpty()) {
                        Utils.sendMessage("&7No scripts found.");
                    } else {
                        double timeTaken = Utils.round((System.currentTimeMillis() - currentTimeMillis) / 1000.0, 1);
                        Utils.sendMessage("&7Loaded &b" + Stars.scriptManager.scripts.size() + " &7script" + ((Stars.scriptManager.scripts.size() == 1) ? "" : "s") + " in &b" + Utils.asWholeNum(timeTaken) + "&7s.");
                    }
                    Entity.clearCache();
                    NetworkPlayer.clearCache();
                    Image.clearCache();
                    ScriptDefaults.reloadModules();
                    if (Stars.currentProfile != null && Stars.currentProfile.getModule() != null) {
                        Stars.currentProfile.getModule().saved = false;
                    }
                } else {
                    Utils.sendMessage("&cYou are on cooldown.");
                }
            }
        }));
        this.registerSetting(new ButtonSetting("Open folder", () -> {
            try {
                Desktop.getDesktop().open(Stars.scriptManager.directory);
            } catch (IOException ex) {
                Stars.scriptManager.directory.mkdirs();
                Utils.sendMessage("&cError locating folder, recreated.");
            }
        }));
        this.registerSetting(new ButtonSetting("View documentation", () -> {
            try {
                Desktop.getDesktop().browse(new URI(DOCUMENTATION_URL));
            } catch (Throwable t) {
                Sys.openURL(DOCUMENTATION_URL);
            }
        }));
        this.registerSetting(new DescriptionSetting("Privacy"));
        this.registerSetting(enableHttpRequests = new ButtonSetting("Enable http requests", false));
        this.registerSetting(enableWebSockets = new ButtonSetting("Enable websockets", false));
        this.canBeEnabled = false;
        this.ignoreOnSave = true;

        retrieveSettings();
    }

    @Override
    public void guiButtonToggled(ButtonSetting s) {
        updateSettingFile();
    }

    private boolean updateSettingFile() {
        return set("enable-http-requests", String.valueOf(enableHttpRequests.isToggled())) & set("enable-websockets", String.valueOf(enableWebSockets.isToggled()));
    }

    private void ensureConfigFileExists() throws IOException {
        final Path configPath = Paths.get(CONFIG_DIR);
        if (Files.notExists(configPath)) {
            Files.createDirectories(configPath.getParent());
            Files.createFile(configPath);
        }
    }

    private boolean set(String key, String value) {
        if (key == null || key.isEmpty()) {
            return false;
        }
        key = key.replace(SEPARATOR, "");
        final String entry = key + SEPARATOR_FULL + value;
        try {
            ensureConfigFileExists();
            final Path configPath = new File(CONFIG_DIR).toPath();
            final List<String> lines = new ArrayList<>(Files.readAllLines(configPath));
            boolean keyExists = false;
            for (int i = 0; i < lines.size(); ++i) {
                final String line = lines.get(i);
                if (line.startsWith(key + SEPARATOR_FULL)) {
                    lines.set(i, entry);
                    keyExists = true;
                    break;
                }
            }
            if (!keyExists) {
                lines.add(entry);
            }
            Files.write(configPath, lines);
            return true;
        } catch (IOException ex) {
            return false;
        }
    }

    private void retrieveSettings() {
        String requestState = retrieveSetting("enable-http-requests");
        String webSocketsState = retrieveSetting("enable-websockets");
        if (requestState != null) {
            enableHttpRequests.setEnabled(parseBoolean(requestState, false));
        }
        if (webSocketsState != null) {
            enableWebSockets.setEnabled(parseBoolean(webSocketsState, false));
        }
    }

    private boolean parseBoolean(String parse, boolean defaultVal) {
        try {
            return Boolean.parseBoolean(parse);
        } catch (Exception e) {
            return defaultVal;
        }
    }

    private String retrieveSetting(String key) {
        try {
            ensureConfigFileExists();
            final Path configPath = new File(CONFIG_DIR).toPath();
            final List<String> lines = Files.readAllLines(configPath);
            for (final String line : lines) {
                if (line.startsWith(key + SEPARATOR_FULL)) {
                    return line.substring((key + SEPARATOR_FULL).length());
                }
            }
        } catch (IOException ex) {
        }
        return null;
    }

    private void createScript() {
        if (Stars.scriptManager == null) {
            return;
        }

        String scriptName = Stars.scriptManager.createScript(createScriptName.getText());
        if (scriptName != null) {
            createScriptName.setText("");
            Utils.sendMessage("&7Created script: &b" + scriptName);
        }
    }
}
