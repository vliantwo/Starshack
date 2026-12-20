package starshack.script;

import starshack.Stars;

import java.net.URL;
import java.net.URLClassLoader;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Class loader used when loading runtime-compiled scripts.
 *
 * IMPORTANT: this is a best-effort class-reference filter, NOT a Java security
 * sandbox. Java code loaded in-process can reach capabilities through inherited
 * APIs, object graphs, method handles, native code, or classes already loaded by
 * the parent class loader. A class loader alone cannot safely execute hostile
 * Java source.
 *
 * Only load scripts that the user trusts. Do not treat this filter as protection
 * against malicious scripts or as a boundary for untrusted third-party code.
 */
public class SecureClassLoader extends URLClassLoader {
    /**
     * Broad package access is intentionally limited to APIs required by the
     * scripting surface. java.util and java.awt are NOT opened wholesale:
     * doing so would also expose unrelated utilities and subpackages.
     */
    private static final List<String> ALLOWED_PACKAGES = Arrays.asList(
            "java.lang.",
            "net.minecraft.",
            "org.lwjgl.",
            "com.google.gson.",
            "com.google.common.",
            "starshack.script.model.",
            "starshack.script.packet."
    );

    /**
     * Exact Java utility classes used by the built-in script imports and common
     * script data structures. Keep this list explicit instead of allowing all
     * of java.util (which includes concurrency and other capability-bearing APIs).
     */
    private static final Set<String> ALLOWED_CLASSES = new HashSet<>(Arrays.asList(
            "java.awt.Color",
            "java.util.ArrayList",
            "java.util.Arrays",
            "java.util.Collections",
            "java.util.Comparator",
            "java.util.HashMap",
            "java.util.HashSet",
            "java.util.Iterator",
            "java.util.LinkedHashMap",
            "java.util.LinkedHashSet",
            "java.util.List",
            "java.util.Map",
            "java.util.Random",
            "java.util.Set",
            "java.util.concurrent.ConcurrentHashMap",
            "java.util.concurrent.atomic.AtomicBoolean",
            "java.util.concurrent.atomic.AtomicInteger",
            "java.util.concurrent.atomic.AtomicLong",
            "java.util.regex.Matcher",
            "java.io.IOException",
            "java.io.FileNotFoundException",
            "java.io.UnsupportedEncodingException",
            "java.net.MalformedURLException",
            "java.net.SocketException",
            "java.net.UnknownHostException",
            "java.net.URISyntaxException"
    ));

    /** Classes that must never be reachable, even through an allowed package. */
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

        for (String denied : DENIED_PACKAGES) {
            if (name.startsWith(denied)) {
                return false;
            }
        }
        if (DENIED_CLASSES.contains(name)) {
            return false;
        }

        // The generated script class itself (e.g. "sc_MyScript_ab12c").
        if (name.startsWith("sc_") && name.indexOf('.') < 0) {
            return true;
        }

        // The base class and its nested API namespaces are required by generated scripts.
        if ("starshack.script.ScriptDefaults".equals(name)
                || name.startsWith("starshack.script.ScriptDefaults$")) {
            return true;
        }

        if (ALLOWED_CLASSES.contains(name)) {
            return true;
        }

        // Configured imports are exact classes, not implicit package grants.
        // Compare case-insensitively to preserve the existing import behaviour.
        if (Stars.scriptManager != null) {
            for (String imported : Stars.scriptManager.imports) {
                if (imported != null && name.equalsIgnoreCase(imported)) {
                    return true;
                }
            }
        }

        for (String allowed : ALLOWED_PACKAGES) {
            if (name.startsWith(allowed)) {
                return true;
            }
        }
        return false;
    }
}
