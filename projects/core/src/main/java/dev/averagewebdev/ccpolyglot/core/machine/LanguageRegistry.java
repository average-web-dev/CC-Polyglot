// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.machine;

import com.google.common.base.Splitter;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Which language runs a program, on one computer (D7). {@link #resolve} decides in this order:
 * <ol>
 *     <li>an explicit {@linkplain #register registration} of the program's path;</li>
 *     <li>the shebang line: {@code #!/usr/bin/env <name>} or {@code #!<name>},
 *     where {@code <name>} is a language's {@linkplain LanguageProvider#id() id} or one of its
 *     {@linkplain LanguageProvider#interpreterNames() interpreter names};</li>
 *     <li>the file extension;</li>
 *     <li>the main language.</li>
 * </ol>
 * A first line starting with {@code #!} that names no known language makes the program one that cannot be run
 * ({@link ExecFormatException}, {@code ENOEXEC}). Explicit registrations are kept per computer, as long as it runs.
 */
public final class LanguageRegistry {
    /** The main language until the firmware sets the language of the booted init ({@link #setMainLanguage}). */
    public static final String DEFAULT_MAIN_LANGUAGE = "js";

    private static final Pattern ID = Pattern.compile("[a-z][a-z0-9_-]*");
    private static final Pattern WHITESPACE = Pattern.compile("[ \t]+");
    private static final String ENV = "/usr/bin/env";
    private static final Splitter PATH = Splitter.on('/');

    private final Map<String, LanguageProvider> byId = new LinkedHashMap<>();
    private final Map<String, LanguageProvider> byExtension = new HashMap<>();
    /** Ids and interpreter names. */
    private final Map<String, LanguageProvider> byName = new HashMap<>();
    private final Map<String, LanguageProvider> registered = new HashMap<>();
    private volatile LanguageProvider mainLanguage;

    /**
     * @param providers    The languages it knows.
     * @param mainLanguage The id of the language of files nothing else decides for.
     * @throws IllegalStateException    If two languages share an id, an extension or a name, or one is malformed.
     * @throws IllegalArgumentException If {@code mainLanguage} is not one of them.
     */
    public LanguageRegistry(Collection<? extends LanguageProvider> providers, String mainLanguage) {
        check(providers);
        for (var provider : providers) {
            byId.put(provider.id(), provider);
            byName.put(provider.id(), provider);
            for (var name : provider.interpreterNames()) byName.put(name, provider);
            for (var extension : provider.extensions()) byExtension.put(extension, provider);
        }
        var main = byId.get(mainLanguage);
        if (main == null) throw new IllegalArgumentException("Unknown main language " + mainLanguage);
        this.mainLanguage = main;
    }

    /** A registry of the {@linkplain LanguageProviders#installed() installed} languages. */
    public static LanguageRegistry installed() {
        return new LanguageRegistry(LanguageProviders.installed(), DEFAULT_MAIN_LANGUAGE);
    }

    /** Check that {@code providers} can be in one registry. */
    static void check(Collection<? extends LanguageProvider> providers) {
        var names = new HashMap<String, String>();
        var extensions = new HashMap<String, String>();
        for (var provider : providers) {
            var id = provider.id();
            if (!ID.matcher(id).matches()) throw new IllegalStateException("Malformed language id '" + id + "'");
            claim(names, id, id, "id");
            for (var name : provider.interpreterNames()) {
                if (name.isEmpty() || name.contains("/") || WHITESPACE.matcher(name).find()) {
                    throw new IllegalStateException("Malformed interpreter name '" + name + "' of language " + id);
                }
                if (!name.equals(id)) claim(names, name, id, "name");
            }
            for (var extension : provider.extensions()) {
                if (extension.length() < 2 || extension.charAt(0) != '.' || extension.indexOf('/') >= 0
                    || extension.indexOf('.', 1) >= 0) {
                    throw new IllegalStateException("Malformed extension '" + extension + "' of language " + id);
                }
                claim(extensions, extension, id, "extension");
            }
        }
    }

    private static void claim(Map<String, String> claimed, String key, String id, String what) {
        var other = claimed.putIfAbsent(key, id);
        if (other != null) {
            throw new IllegalStateException("Languages " + other + " and " + id + " share the " + what + " '" + key + "'");
        }
    }

    /** The languages it knows, in the order they were given. */
    public Collection<LanguageProvider> providers() {
        return List.copyOf(byId.values());
    }

    /** The language {@code id}, or {@code null}. */
    public @Nullable LanguageProvider byId(String id) {
        return byId.get(id);
    }

    /** The language of files nothing else decides for. */
    public LanguageProvider mainLanguage() {
        return mainLanguage;
    }

    /**
     * Make {@code id} the main language: the firmware does so with the language of the init it boots, before the
     * computer's machine is made.
     *
     * @throws IllegalArgumentException If there is no language {@code id}.
     */
    public void setMainLanguage(String id) {
        var main = byId.get(id);
        if (main == null) throw new IllegalArgumentException("Unknown main language " + id);
        mainLanguage = main;
    }

    /**
     * Run the program at {@code path} in the language {@code id}, whatever its shebang line and extension say.
     *
     * @param path The program's absolute path (normalised: {@code /a/./b}, {@code a/b} and {@code /a/b} are the same).
     * @param id   The language's id.
     * @throws IllegalArgumentException If there is no language {@code id}.
     */
    public synchronized void register(String path, String id) {
        var provider = byId.get(id);
        if (provider == null) throw new IllegalArgumentException("Unknown language " + id);
        registered.put(normalise(path), provider);
    }

    /**
     * Drop the registration of {@code path}.
     *
     * @return Whether it was registered.
     */
    public synchronized boolean unregister(String path) {
        return registered.remove(normalise(path)) != null;
    }

    /**
     * The language that runs the program at {@code path}.
     *
     * @param path      The program's absolute path.
     * @param firstLine The program's first line (more is ignored), or {@code null} if it has none or cannot be read.
     * @return The language; the main language when nothing else decides.
     * @throws ExecFormatException If the first line is a shebang that names no known language.
     */
    public LanguageProvider resolve(String path, @Nullable String firstLine) throws ExecFormatException {
        var normalised = normalise(path);
        synchronized (this) {
            var provider = registered.get(normalised);
            if (provider != null) return provider;
        }

        if (firstLine != null && firstLine.startsWith("#!")) {
            var shebang = shebang(firstLine);
            if (shebang == null) throw new ExecFormatException(normalised, firstLine.lines().findFirst().orElse("#!").strip());
            return shebang;
        }

        var extension = extension(normalised);
        var provider = extension == null ? null : byExtension.get(extension);
        return provider != null ? provider : mainLanguage;
    }

    private @Nullable LanguageProvider shebang(String line) {
        var end = line.indexOf('\n');
        if (end >= 0) line = line.substring(0, end);
        var words = WHITESPACE.split(line.substring(2).strip());
        if (words.length == 0 || words[0].isEmpty()) return null;

        var interpreter = words[0];
        if (interpreter.equals(ENV)) {
            for (var i = 1; i < words.length; i++) {
                if (!words[i].startsWith("-")) return byName.get(words[i]);
            }
            return null;
        }
        return interpreter.indexOf('/') < 0 ? byName.get(interpreter) : null;
    }

    /** The extension of the path's file name with its dot, or {@code null}; a leading dot does not start one. */
    private static @Nullable String extension(String path) {
        var name = path.substring(path.lastIndexOf('/') + 1);
        var dot = name.lastIndexOf('.');
        return dot <= 0 ? null : name.substring(dot);
    }

    private static String normalise(String path) {
        var parts = new ArrayDeque<String>();
        for (var part : PATH.omitEmptyStrings().split(path)) {
            if (part.equals(".")) continue;
            if (part.equals("..")) {
                parts.pollLast();
            } else {
                parts.addLast(part);
            }
        }
        return "/" + String.join("/", parts);
    }
}
