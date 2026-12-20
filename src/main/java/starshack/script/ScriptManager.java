package starshack.script;

import starshack.Stars;
import starshack.clickgui.components.impl.CategoryComponent;
import starshack.module.Module;
import starshack.module.setting.impl.TextSetting;
import starshack.utility.NetworkUtils;
import starshack.utility.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiYesNo;
import net.minecraft.client.gui.GuiYesNoCallback;
import net.minecraftforge.common.MinecraftForge;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.awt.*;
import java.io.File;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.*;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.net.URL;
import java.util.regex.Matcher;

public class ScriptManager {
    private static final ExecutorService REMOTE_SCRIPT_EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "Starshack-RemoteScriptDownload");
        thread.setDaemon(true);
        return thread;
    });
    private static final char[] INVALID_SCRIPT_NAME_CHARS = new char[]{'\\', '/', ':', '*', '?', '"', '<', '>', '|'};
    private Minecraft mc = Minecraft.getMinecraft();
    public LinkedHashMap<Script, Module> scripts = new LinkedHashMap<>();
    public JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    public boolean deleteTempFiles = true;
    public File directory;
    public List<String> imports = Arrays.asList(Color.class.getName(), Collections.class.getName(), List.class.getName(), ArrayList.class.getName(), Arrays.class.getName(), Map.class.getName(), Set.class.getName(), HashMap.class.getName(), HashSet.class.getName(), ConcurrentHashMap.class.getName(), LinkedHashMap.class.getName(), LinkedHashSet.class.getName(), Iterator.class.getName(), Comparator.class.getName(), AtomicInteger.class.getName(), AtomicLong.class.getName(), AtomicBoolean.class.getName(), Random.class.getName(), Matcher.class.getName());
    public String COMPILED_DIR = Utils.getCompilerDirectory();
    public String jarPath = ((String[]) ScriptManager.class.getProtectionDomain().getCodeSource().getLocation().getPath().split("\\.jar!"))[0].substring(5) + ".jar";
    private Map<String, String> loadedHashes = new HashMap<>();
    private final Set<String> pendingTrustHashes = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
    private static final String TRUST_DIRECTORY = ".trusted";
    private static final int MAX_LOCAL_SCRIPT_BYTES = 1024 * 1024;
    private static final int MAX_EXPANDED_SCRIPT_BYTES = 5 * 1024 * 1024;
    private static final int MAX_REMOTE_LOAD_DEPTH = 5;
    private boolean remoteConfirmationPending;

    public ScriptManager() {
        directory = new File(mc.mcDataDir + File.separator + "keystrokes", "scripts");
    }

    public void onEnable(Script script) {
        if (script.event == null) {
            script.event = new ScriptEvents(getModule(script));
            MinecraftForge.EVENT_BUS.register(script.event);
        }
        script.invoke("onEnable");
    }

    public Module getModule(Script script) {
        for (Map.Entry<Script, Module> entry : snapshotScripts()) {
            if (entry.getKey().equals(script)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private List<Map.Entry<Script, Module>> snapshotScripts() {
        synchronized (scripts) {
            List<Map.Entry<Script, Module>> snapshot = new ArrayList<>();
            for (Map.Entry<Script, Module> entry : scripts.entrySet()) {
                snapshot.add(new AbstractMap.SimpleImmutableEntry<>(entry.getKey(), entry.getValue()));
            }
            return snapshot;
        }
    }

    private List<Module> snapshotModules() {
        synchronized (scripts) {
            return new ArrayList<>(scripts.values());
        }
    }

    public String createScript(String requestedName) {
        String scriptName = normalizeScriptName(requestedName);
        String validationError = validateScriptName(scriptName, null);
        if (validationError != null) {
            Utils.sendMessage("&c" + validationError);
            return null;
        }

        try {
            if (!directory.exists() && !directory.mkdirs()) {
                Utils.sendMessage("&cFailed to create scripts folder.");
                return null;
            }

            Files.write(new File(directory, scriptName + ".java").toPath(), buildDefaultScriptTemplate().getBytes(StandardCharsets.UTF_8));
            loadScripts();
            return scriptName;
        } catch (Exception e) {
            Utils.sendMessage("&cFailed to create script: &b" + scriptName);
            e.printStackTrace();
            return null;
        }
    }

    public void loadScripts() {
        for (Module module : snapshotModules()) {
            module.disable();
        }

        if (deleteTempFiles) {
            deleteTempFiles = false;
            File tempDirectory = new File(COMPILED_DIR);
            if (tempDirectory.exists() && tempDirectory.isDirectory()) {
                File[] tempFiles = tempDirectory.listFiles();
                if (tempFiles != null) {
                    for (File tempFile : tempFiles) {
                        if (!tempFile.delete()) {
                            System.err.println("Failed to delete temp file: " + tempFile.getAbsolutePath());
                        }
                    }
                }
            }
        } else {
            List<Map.Entry<Script, Module>> existingScripts = snapshotScripts();
            if (!existingScripts.isEmpty()) {
                for (Map.Entry<Script, Module> entry : existingScripts) {
                    String fileName = entry.getKey().file.getName();
                    String hash = calculateHash(entry.getKey().file);

                    String cachedHash = loadedHashes.get(fileName);
                    if (cachedHash != null && cachedHash.equals(hash) && !entry.getKey().error) {
                        continue; // no changes detected, skip loading
                    }
                    entry.getKey().delete();
                    synchronized (scripts) {
                        scripts.remove(entry.getKey());
                    }
                    loadedHashes.remove(fileName);
                }
            } else {
                loadedHashes.clear();
            }
        }

        File scriptDirectory = directory;
        if (scriptDirectory.exists() && scriptDirectory.isDirectory()) {
            File[] scriptFiles = scriptDirectory.listFiles();
            if (scriptFiles != null) {
                for (File scriptFile : scriptFiles) {
                    if (scriptFile.isFile() && scriptFile.getName().endsWith(".java")) {
                        String fileName = scriptFile.getName();
                        String hash = calculateHash(scriptFile);

                        String cachedHash = loadedHashes.get(fileName);
                        if (cachedHash != null && cachedHash.equals(hash)) {
                            continue; // No changes detected, skip parsing
                        }
                        if (parseFile(scriptFile)) {
                            loadedHashes.put(scriptFile.getName(), hash);
                        } else if (!pendingTrustHashes.isEmpty() || remoteConfirmationPending) {
                            // Pause discovery while the user reviews this script.
                            // The confirmation callback resumes loading afterwards.
                            break;
                        }
                    }
                }
            }
        } else {
            if (scriptDirectory.mkdirs()) {
                System.out.println("Created script directory: " + scriptDirectory.getAbsolutePath());
            } else {
                System.err.println("Failed to create script directory: " + scriptDirectory.getAbsolutePath());
            }
        }

        for (Module module : snapshotModules()) {
            module.disable();
        }

        refreshScriptModules();

        ScriptDefaults.reloadModules();

        File tempDirectory = new File(COMPILED_DIR);
        if (tempDirectory.exists() && tempDirectory.isDirectory()) {
            File[] tempFiles = tempDirectory.listFiles();
            if (tempFiles != null) {
                for (File tempFile : tempFiles) {
                    if (!tempFile.delete()) {
                        System.err.println("Failed to delete temp file: " + tempFile.getAbsolutePath());
                    }
                }
            }
        }
    }

    private boolean parseFile(File file) {
        if (file.getName().startsWith("_") || !file.getName().endsWith(".java")) {
            return false;
        }
        final byte[] sourceBytes;
        final String contents;
        try {
            sourceBytes = readScriptBytes(file);
            contents = new String(sourceBytes, StandardCharsets.UTF_8);
        } catch (Exception ex) {
            ex.printStackTrace();
            return false;
        }
        if (contents.trim().isEmpty()) {
            return false;
        }

        final String sourceHash = calculateHash(sourceBytes);
        if (sourceHash.isEmpty()) {
            Utils.sendMessage("&cCould not verify script contents; script was not loaded.");
            return false;
        }

        if (!isScriptTrusted(sourceHash)) {
            requestLocalScriptTrust(file, contents, sourceHash);
            return false;
        }
        return processScriptContents(file, contents, sourceHash);
    }

    /**
     * Local Java scripts are executable code. Require explicit approval for each
     * new source hash, and remember approval only for that exact content.
     */
    private boolean isScriptTrusted(String sourceHash) {
        File trustDirectory = new File(directory, TRUST_DIRECTORY);
        return new File(trustDirectory, sourceHash + ".approved").isFile();
    }

    private void requestLocalScriptTrust(final File file, final String contents, final String sourceHash) {
        final String pendingKey = file.getAbsolutePath() + ":" + sourceHash;
        if (!pendingTrustHashes.add(pendingKey)) {
            return;
        }

        final GuiScreen previousScreen = mc.currentScreen;
        final String displayName = file.getName();
        mc.displayGuiScreen(new GuiYesNo(new GuiYesNoCallback() {
            @Override
            public void confirmClicked(boolean accepted, int id) {
                mc.displayGuiScreen(previousScreen);
                pendingTrustHashes.remove(pendingKey);
                if (!accepted) {
                    Utils.sendMessage("&eScript was not loaded: user declined trust confirmation.");
                    loadedHashes.put(file.getName(), sourceHash);
                    loadScripts();
                    return;
                }

                final byte[] approvedBytes;
                try {
                    approvedBytes = readScriptBytes(file);
                } catch (Exception readError) {
                    Utils.sendMessage("&cCould not re-read script; it was not loaded.");
                    loadScripts();
                    return;
                }
                if (!sourceHash.equals(calculateHash(approvedBytes))) {
                    Utils.sendMessage("&eScript changed while awaiting approval. Please review the new version.");
                    loadScripts();
                    return;
                }
                final String approvedContents = new String(approvedBytes, StandardCharsets.UTF_8);

                try {
                    File trustDirectory = new File(directory, TRUST_DIRECTORY);
                    if (!trustDirectory.exists() && !trustDirectory.mkdirs()) {
                        Utils.sendMessage("&cCould not save script approval; script was not loaded.");
                        return;
                    }
                    File approval = new File(trustDirectory, sourceHash + ".approved");
                    if (!approval.exists()) {
                        Files.write(approval.toPath(), ("Approved SHA-256: " + sourceHash + "\n").getBytes(StandardCharsets.UTF_8));
                    }
                } catch (Exception ex) {
                    Utils.sendMessage("&cCould not save script approval; script was not loaded.");
                    ex.printStackTrace();
                    return;
                }

                if (processScriptContents(file, approvedContents, sourceHash)) {
                    loadedHashes.put(file.getName(), sourceHash);
                }
                if (!remoteConfirmationPending) {
                    loadScripts();
                }
            }
        }, "Trust local script?", "This local script can execute Java code and control the game:\n"
                + displayName + "\n\nOnly trust scripts from sources you control or understand. "
                + "Changing the file will require approval again.", 0));
    }

    /**
     * Remote source is never fetched or executed until the user confirms each URL.
     */
    private boolean processScriptContents(final File file, final String contents) {
        return processScriptContents(file, contents, calculateHash(file));
    }

    private boolean processScriptContents(final File file, final String contents, final String expectedSourceHash) {
        return processScriptContents(file, contents, expectedSourceHash, 0);
    }

    private boolean processScriptContents(final File file, final String contents,
                                          final String expectedSourceHash, final int remoteDepth) {
        if (expectedSourceHash == null || expectedSourceHash.isEmpty()
                || !expectedSourceHash.equals(calculateHash(file))) {
            Utils.sendMessage("&eScript changed during loading; it was not executed.");
            return false;
        }
        if (contents.getBytes(StandardCharsets.UTF_8).length > MAX_EXPANDED_SCRIPT_BYTES) {
            Utils.sendMessage("&cExpanded script exceeds the 5 MB limit.");
            return false;
        }
        List<String> topLevelLines = Utils.getTopLevelLines(contents);
        for (final String line : topLevelLines) {
            if (line.startsWith("load - \"") && line.endsWith("\"")) {
                if (remoteDepth >= MAX_REMOTE_LOAD_DEPTH) {
                    Utils.sendMessage("&cRemote script nesting exceeds the 5-level limit.");
                    return false;
                }
                final String url = line.substring("load - \"".length(), line.length() - 1).trim();
                try {
                    URL parsedUrl = new URL(url);
                    if (!"https".equalsIgnoreCase(parsedUrl.getProtocol()) || parsedUrl.getHost().isEmpty()) {
                        Utils.sendMessage("&cRemote scripts require a valid HTTPS URL.");
                        return false;
                    }
                } catch (Exception invalidUrl) {
                    Utils.sendMessage("&cInvalid remote script URL.");
                    return false;
                }

                final GuiScreen previousScreen = mc.currentScreen;
                final String displayUrl = url.length() > 100 ? url.substring(0, 97) + "..." : url;
                remoteConfirmationPending = true;
                mc.displayGuiScreen(new GuiYesNo(new GuiYesNoCallback() {
                    @Override
                    public void confirmClicked(boolean accepted, int id) {
                        remoteConfirmationPending = false;
                        mc.displayGuiScreen(previousScreen);
                        if (!accepted) {
                            Utils.sendMessage("&eRemote script was not loaded: user declined confirmation.");
                            if (expectedSourceHash.equals(calculateHash(file))) {
                                loadedHashes.put(file.getName(), expectedSourceHash);
                            }
                            loadScripts();
                            return;
                        }
                        REMOTE_SCRIPT_EXECUTOR.execute(new Runnable() {
                            @Override
                            public void run() {
                                final String externalContents = NetworkUtils.getTextFromHTTPSURL(url, true);
                                mc.addScheduledTask(new Runnable() {
                                    @Override
                                    public void run() {
                                        if (externalContents == null || externalContents.isEmpty()) {
                                            Utils.sendMessage("&cFailed to download remote script.");
                                            if (expectedSourceHash.equals(calculateHash(file))) {
                                                loadedHashes.put(file.getName(), expectedSourceHash);
                                            }
                                            loadScripts();
                                            return;
                                        }
                                        if (!expectedSourceHash.equals(calculateHash(file))) {
                                            Utils.sendMessage("&eLocal script changed during remote download; downloaded code was discarded.");
                                            loadScripts();
                                            return;
                                        }
                                        int loadIndex = contents.indexOf(line);
                                        if (loadIndex == -1) {
                                            Utils.sendMessage("&cCould not locate remote script directive.");
                                            if (expectedSourceHash.equals(calculateHash(file))) {
                                                loadedHashes.put(file.getName(), expectedSourceHash);
                                            }
                                            loadScripts();
                                            return;
                                        }
                                        String expandedContents = contents.substring(0, loadIndex)
                                                + externalContents
                                                + contents.substring(loadIndex + line.length());
                                        if (processScriptContents(file, expandedContents, expectedSourceHash, remoteDepth + 1)) {
                                            if (expectedSourceHash.equals(calculateHash(file))) {
                                                loadedHashes.put(file.getName(), expectedSourceHash);
                                            }
                                        }
                                        if (!remoteConfirmationPending) {
                                            loadScripts();
                                        }
                                    }
                                });
                            }
                        });
                    }
                }, "Allow remote script?", "This script wants to download and execute code from:\n"
                        + displayUrl + "\n\nOnly continue if you trust this source.", 0));
                return false;
            }
        }

        Script script = new Script(file.getName().substring(0, file.getName().length() - 5));
        script.file = file;
        script.setCode(contents);
        if (!expectedSourceHash.equals(calculateHash(file))) {
            Utils.sendMessage("&eScript changed before execution; it was not loaded.");
            return false;
        }
        script.run();
        Module module = new Module(script);
        attachManagerSettings(script, module);
        synchronized (Stars.scriptManager.scripts) {
            Stars.scriptManager.scripts.put(script, module);
        }
        ScriptDefaults.reloadModules();
        Stars.scriptManager.invoke("onLoad", module);
        return !script.error;
    }

    public void onDisable(Script script) {
        if (script.event != null) {
            MinecraftForge.EVENT_BUS.unregister(script.event);
            script.event = null;
        }
        script.invoke("onDisable");
    }

    public void invoke(String methodName, Module module, Object... args) {
        for (Map.Entry<Script, Module> entry : snapshotScripts()) {
            if (((entry.getValue().canBeEnabled() && entry.getValue().isEnabled()) || methodName.equals("onLoad")) && entry.getValue().equals(module)) {
                entry.getKey().invoke(methodName, args);
            }
        }
    }

    public int invokeBoolean(String methodName, Module module, Object... args) {
        for (Map.Entry<Script, Module> entry : snapshotScripts()) {
            if (entry.getValue().canBeEnabled() && entry.getValue().isEnabled() && entry.getValue().equals(module)) {
                int c = entry.getKey().getBoolean(methodName, args);
                if (c != -1) {
                    return c;
                }
            }
        }
        return -1;
    }


    public Float[] invokeFloatArray(String method, Module module, Object... args) {
        for (Map.Entry<Script, Module> entry : snapshotScripts()) {
            if (entry.getValue().canBeEnabled() && entry.getValue().isEnabled() && entry.getValue().equals(module)) {
                Float[] val = entry.getKey().getFloatArray(method, args);
                if (val != null) {
                    return val;
                }
            }
        }
        return null;
    }

    private byte[] readScriptBytes(File file) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        try (InputStream input = Files.newInputStream(file.toPath())) {
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (output.size() + count > MAX_LOCAL_SCRIPT_BYTES) {
                    throw new IOException("Local script exceeds the 1 MB source limit.");
                }
                output.write(buffer, 0, count);
            }
        }
        return output.toByteArray();
    }

    private String calculateHash(File file) {
        try {
            return calculateHash(readScriptBytes(file));
        } catch (Exception e) {
            return "";
        }
    }

    private String calculateHash(byte[] sourceBytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(sourceBytes);
            StringBuilder hexString = new StringBuilder();
            for (byte b : hashBytes) {
                hexString.append(String.format("%02x", b));
            }
            return hexString.toString();
        } catch (Exception e) {
            return "";
        }
    }

    public boolean renameScript(Script script, String requestedName) {
        if (script == null || script.file == null) {
            Utils.sendMessage("&cFailed to rename script.");
            return false;
        }

        String oldName = script.name;
        String newName = normalizeScriptName(requestedName);
        String validationError = validateScriptName(newName, oldName);
        if (validationError != null) {
            Utils.sendMessage("&c" + validationError);
            return false;
        }

        if (oldName.equals(newName)) {
            return true;
        }

        File newFile = new File(directory, newName + ".java");
        try {
            Files.move(script.file.toPath(), newFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            loadScripts();
            return true;
        } catch (Exception e) {
            Utils.sendMessage("&cFailed to rename script: &b" + oldName);
            e.printStackTrace();
            return false;
        }
    }

    private void refreshScriptModules() {
        for (CategoryComponent categoryComponent : Stars.clickGui.categories) {
            if (categoryComponent.category == Module.category.scripts) {
                categoryComponent.reloadModules(false);
                break;
            }
        }
    }

    private void attachManagerSettings(Script script, Module module) {
        final TextSetting[] scriptNameSetting = new TextSetting[1];
        scriptNameSetting[0] = new TextSetting("Script name", script.name, "Type a new script name...", 32, () -> renameScript(script, module, scriptNameSetting[0].getText()));
        module.registerSetting(scriptNameSetting[0]);
    }

    private void renameScript(Script script, Module module, String requestedName) {
        String oldName = module.getName();
        if (renameScript(script, requestedName)) {
            if (!oldName.equals(requestedName.trim())) {
                Utils.sendMessage("&7Renamed script: &b" + oldName + " &7to &b" + requestedName.trim());
            }
        }
    }

    private String validateScriptName(String scriptName, String currentName) {
        if (scriptName.isEmpty()) {
            return "Script name cannot be empty.";
        }
        if (scriptName.endsWith(".") || scriptName.endsWith(" ")) {
            return "Script name cannot end with a space or period.";
        }
        for (char c : scriptName.toCharArray()) {
            if (c < 32 || containsInvalidScriptChar(c)) {
                return "Script name contains invalid characters.";
            }
        }
        File scriptFile = new File(directory, scriptName + ".java");
        if ((currentName == null || !currentName.equalsIgnoreCase(scriptName)) && scriptFile.exists()) {
            return "Script already exists: " + scriptName;
        }
        return null;
    }

    private boolean containsInvalidScriptChar(char c) {
        for (char invalidChar : INVALID_SCRIPT_NAME_CHARS) {
            if (invalidChar == c) {
                return true;
            }
        }
        return false;
    }

    private String normalizeScriptName(String name) {
        return name == null ? "" : name.trim();
    }

    private String buildDefaultScriptTemplate() {
        return "// New Stars script\n"
                + "void onLoad() {\n"
                + "}\n\n"
                + "void onEnable() {\n"
                + "}\n\n"
                + "void onDisable() {\n"
                + "}\n";
    }
}
