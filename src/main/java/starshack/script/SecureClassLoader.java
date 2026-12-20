package starshack.script;

import starshack.Stars;

import java.net.URL;
import java.net.URLClassLoader;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Class loader used for runtime-compiled scripts.
 *
 * Security model: a script may only reference classes from a small set of safe
 * packages, plus the classes explicitly configured in {@link ScriptManager#imports}.
 * Dangerous escape hatches inside otherwise-safe packages (Runtime, System,
 * ProcessBuilder, ClassLoader, reflection, ...) are denied by exact name.
 *
 * Note: the script's superclass ScriptDefaults and everything it uses internally
 * are loaded by the parent class loader and therefore never pass through here;
 * the sanctioned API surface is ScriptDefaults itself, not raw JVM classes.
 */
public class SecureClassLoader extends URLClassLoader {
    /** Packages whose classes scripts may reference by name. */
    private static final List<String> ALLOWED_PACKAGES = Arrays.asList(
            "java.lang.",
            "java.util.",
            "java.awt.",
            "net.minecraft.",
            "org.lwjgl.",
            "com.google.gson.",
            "com.google.common.",
            "starshack.script."
    );

    /** Exact classes that are safe to reference even though their package is otherwise blocked. */
    private static final Set<String> ALLOWED_CLASSES = new HashSet<>(Arrays.asList(
            "java.io.IOException",
            "java.io.FileNotFoundException",
            "java.io.UnsupportedEncodingException",
            "java.net.MalformedURLException",
            "java.net.SocketException",
            "java.net.UnknownHostException",
            "java.net.URISyntaxException"
    ));

    /** Classes that must never be reachable, even though their package is allowed. */
    private static final Set<String> DENIED_CLASSES = new HashSet<>(Arrays.asList(
            "java.lang.Runtime",
            "java.lang.System",
            "java.lang.ProcessBuilder",
            "java.lang.Process",
            "java.lang.ClassLoader",
            "java.lang.Class",
            "java.lang.Thread",
            "java.lang.ThreadGroup",
            "java.lang.SecurityManager",
            "java.lang.Compiler",
            "java.lang.Package",
            "java.lang.Runtime$Version",
            "java.lang.Module",
            "java.lang.ModuleLayer",
            "java.lang.Module$Layer",
            "java.nio.file.Files",
            "java.nio.file.Paths",
            "java.nio.file.Path",
            "java.io.File",
            "java.io.FileInputStream",
            "java.io.FileOutputStream",
            "java.io.FileReader",
            "java.io.FileWriter",
            "java.io.RandomAccessFile",
            "java.net.URL",
            "java.net.URLConnection",
            "java.net.HttpURLConnection",
            "java.net.Socket",
            "java.net.ServerSocket",
            "java.net.InetAddress",
            "java.awt.Desktop",
            "java.util.ServiceLoader"
    ));

    /** Subpackages denied even when their parent package is allowed. */
    private static final List<String> DENIED_PACKAGES = Arrays.asList(
            "java.lang.reflect.",
            "java.lang.invoke.",
            "java.lang.management.",
            "java.lang.instrument.",
            "java.lang.module."
    );

    public SecureClassLoader(URL[] urls, ClassLoader parent) {
        super(urls, parent);
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        if (!isClassSafe(name)) {
            throw new ClassNotFoundException("Unsafe class detected: " + name);
        }
        return super.loadClass(name, resolve);
    }

    private boolean isClassSafe(String name) {
        if (name == null || name.isEmpty()) {
            return false;
        }
        // Normalise JVM array descriptors ("[[Ljava.lang.String;" -> "java.lang.String").
        while (name.charAt(0) == '[') {
            name = name.substring(1);
        }
        if (name.length() > 2 && name.charAt(0) == 'L' && name.charAt(name.length() - 1) == ';') {
            name = name.substring(1, name.length() - 1);
        }
        if (name.isEmpty()) {
            return false;
        }

        // Highest priority: explicit denials, including whole subpackages.
        for (String denied : DENIED_PACKAGES) {
            if (name.startsWith(denied)) {
                return false;
            }
        }
        if (DENIED_CLASSES.contains(name)) {
            return false;
        }

        // The script's own generated class (e.g. "sc_MyScript_ab12c").
        if (name.startsWith("sc_") && name.indexOf('.') < 0) {
            return true;
        }

        if (ALLOWED_CLASSES.contains(name)) {
            return true;
        }

        // Configured imports. Compare case-insensitively on both sides: the
        // original code lower-cased only the class name, so mixed-case entries
        // such as "java.util.ArrayList" could never match.
        if (Stars.scriptManager != null) {
            String lowerName = name.toLowerCase();
            for (String imported : Stars.scriptManager.imports) {
                String lowerImport = imported.toLowerCase();
                if (lowerName.equals(lowerImport) || lowerName.startsWith(lowerImport + ".")) {
                    return true;
                }
            }
        }

        // Allowed packages.
        for (String allowed : ALLOWED_PACKAGES) {
            if (name.startsWith(allowed)) {
                return true;
            }
        }
        return false;
    }
}
