// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.js.types;

import dev.averagewebdev.ccpolyglot.doclet.ApiModel;
import dev.averagewebdev.ccpolyglot.doclet.Doc;
import dev.averagewebdev.ccpolyglot.doclet.FunctionDef;
import dev.averagewebdev.ccpolyglot.doclet.ModuleDef;
import dev.averagewebdev.ccpolyglot.doclet.ParamDef;
import dev.averagewebdev.ccpolyglot.doclet.RecordDef;
import dev.averagewebdev.ccpolyglot.doclet.Type;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import javax.lang.model.element.Element;

/**
 * The TypeScript backend: renders the {@link ApiModel} as ambient {@code .d.ts} declarations, one file per module,
 * object, record and enum, the {@code <Name>Promises} flavours and {@code EventMap.d.ts}; and, for each module loaded
 * by id, the reference part of its man page ({@code man/lib/<id>.md}).
 *
 * <p>The {@code @cc-r.*} Javadoc tags are this backend's overrides ({@link Doc#overrides()}), for what the Java
 * declaration cannot say in TypeScript:
 * <ul>
 *   <li>{@code @cc-r.return <type>}, {@code @cc-r.param <name> <type>} (on a method or a record component),
 *   {@code @cc-r.params <list>} and {@code @cc-r.overload <signature>} replace the derived types or signatures;</li>
 *   <li>{@code @cc-r.hide <name>…} leaves parameters out;</li>
 *   <li>{@code @cc-r.eventlistener} types a listener method over {@code EventMap};</li>
 *   <li>{@code @cc-r.union <type>} writes a record as a type alias, {@code @cc-r.options} makes it an options bag
 *   (as {@code @ScriptOptions} does), {@code @cc-r.interface} declares a record or enum nothing references;</li>
 *   <li>{@code @cc-r.extends <type>…} adds supertypes, {@code @cc-r.property <name> <type>} a read-only property.</li>
 * </ul>
 *
 * <p>A type the declaration cannot give precisely ({@code unknown}) without an override is an error.
 */
public final class TypeScriptBackend {
    /** The language whose {@code @ScriptName} overrides this backend uses. */
    public static final String LANGUAGE = "js";
    /** What a bytes parameter accepts: binary data, or a string (Latin-1). */
    private static final String BYTES_ARGUMENT = "string | ArrayBufferView | ArrayBuffer";
    /** The width the generated files wrap long doc comments at. */
    private static final int LINE_WIDTH = 120;

    /** A problem with the model this backend cannot render precisely. */
    public record Problem(Element element, String message) {
    }

    private final ApiModel model;
    private final Map<String, String> files = new LinkedHashMap<>();
    private final List<Problem> problems = new ArrayList<>();
    /** The records and enums the rendered declarations reference, by qualified name. */
    private final Set<String> referenced = new LinkedHashSet<>();
    /** Names of the script-object types, each of which has a promise flavour. */
    private final Set<String> objectTypes = new HashSet<>();
    private final Map<FunctionDef, List<String>> plainSignatures = new IdentityHashMap<>();

    private TypeScriptBackend(ApiModel model) {
        this.model = model;
    }

    /** The result of rendering: the files by name, and the problems found. */
    public record Output(Map<String, String> files, List<Problem> problems) {
    }

    public static Output render(ApiModel model) {
        var backend = new TypeScriptBackend(model);
        backend.renderAll();
        return new Output(backend.files, backend.problems);
    }

    private void renderAll() {
        // The base every peripheral interface extends. IPeripheral itself has no script functions.
        files.put("IPeripheral.d.ts", "interface IPeripheral {\n    type: string;\n}\n");
        for (var module : model.modules()) if (module.isObject()) objectTypes.add(module.name());
        for (var module : model.modules()) renderModule(module);
        renderEventMap();

        // Records and enums marked `@cc-r.interface` are declared even if nothing references them (a shape returned
        // only through an override, or used purely in TS).
        model.records().forEach((key, rec) -> {
            if (rec.doc().override("cc-r.interface") != null) referenced.add(key);
        });
        model.enums().forEach((key, en) -> {
            if (en.doc().override("cc-r.interface") != null) referenced.add(key);
        });
        // Each referenced record (and the records they reference, transitively), then the enums.
        var emitted = new HashSet<String>();
        for (var more = true; more; ) {
            more = false;
            for (var key : List.copyOf(referenced)) {
                var rec = model.records().get(key);
                if (rec != null && emitted.add(rec.name())) {
                    renderRecord(rec);
                    more = true;
                }
            }
        }
        for (var key : referenced) {
            var en = model.enums().get(key);
            if (en == null) continue;
            var values = en.values().stream().map(v -> "\"" + v + "\"").toList();
            files.putIfAbsent(en.name() + ".d.ts", "type " + en.name() + " = " + String.join(" | ", values) + ";\n");
        }
    }

    private void error(Element element, String message) {
        problems.add(new Problem(element, message));
    }

    // ── Modules ─────────────────────────────────────────────────────────────────

    private void renderModule(ModuleDef module) {
        var body = new ArrayList<String>();
        for (var function : module.functions()) {
            checkReturn(function);
            body.addAll(renderFunction(function, false));
        }
        if (body.isEmpty()) return;

        var isPeripheral = module.kind() == ModuleDef.Kind.PERIPHERAL;
        var name = module.name();
        var id = module.id();

        var supers = new ArrayList<String>();
        if (isPeripheral) supers.add("IPeripheral");
        var extraSupers = module.doc().override("cc-r.extends");
        if (extraSupers != null) {
            for (var s : extraSupers.split(",")) if (!s.isBlank()) supers.add(s.trim());
        }

        // Ambient global declaration (no export/import) so it merges with the hand-written .d.ts files.
        var out = new StringBuilder("interface ").append(name);
        if (!supers.isEmpty()) out.append(" extends ").append(String.join(", ", supers));
        out.append(" {\n");
        if (isPeripheral) out.append("    type: '").append(id).append("';\n");
        var properties = new ArrayList<String>();
        for (var tag : module.doc().overrides("cc-r.property")) {
            var sp = tag.indexOf(' ');
            if (sp > 0) properties.add("readonly " + tag.substring(0, sp) + ": " + tag.substring(sp + 1).trim() + ";");
        }
        for (var line : properties) out.append("    ").append(line).append("\n");
        for (var line : body) out.append("    ").append(line).append("\n");
        out.append("}\n");

        // A module loaded by id gets a `require` overload plus an ambient `declare module` (so
        // `import x = require("x")` / `import * as x` also resolve). Native modules are `internal/<name>` (#62),
        // wrapped by a ROM module of the same name that has its own, hand-written declarations.
        var requireable = module.kind() == ModuleDef.Kind.MODULE;
        if (requireable) {
            var binding = bindingName(id);
            if (id.startsWith("internal/")) {
                out.append("/** Meant for ROM library code (`/rom/lib`); programs use the public module around it. */\n");
            }
            out.append("declare function require(id: \"").append(id).append("\"): ").append(name).append(";\n");
            out.append("declare module \"").append(id).append("\" { const ").append(binding)
                .append(": ").append(name).append("; export = ").append(binding).append("; }\n");
        }
        if (module.isObject()) renderPromises(module, supers, properties, requireable);
        if (requireable) renderManPage(module);

        files.put(name + ".d.ts", out.toString());
    }

    /** A JS identifier for a module's const binding: its last path segment ({@code internal/fs} → {@code fs}). */
    private static String bindingName(String module) {
        return module.substring(module.lastIndexOf('/') + 1);
    }

    /**
     * The promise flavour of a script object, {@code <Name>Promises}: for a module loaded by id, the
     * {@code <module>/promises} module; otherwise the object as returned through such a module. The same methods,
     * each returning a {@code Promise} of the blocking form's result, in which script objects are their promise
     * flavour too.
     */
    private void renderPromises(ModuleDef module, List<String> supers, List<String> properties, boolean requireable) {
        var name = module.name();
        var id = module.id();
        var promiseName = name + "Promises";
        var out = new StringBuilder();
        if (requireable) {
            out.append("/** The `").append(id).append("/promises` module: `").append(id)
                .append("` with every function returning a promise instead of blocking. */\n");
        } else {
            out.append("/** `").append(name).append("` as returned through a `/promises` module: every method returns a promise. */\n");
        }
        out.append("interface ").append(promiseName);
        var promiseSupers = supers.stream().filter(objectTypes::contains).map(s -> s + "Promises").toList();
        if (!promiseSupers.isEmpty()) out.append(" extends ").append(String.join(", ", promiseSupers));
        out.append(" {\n");
        for (var line : properties) out.append("    ").append(line).append("\n");
        for (var function : module.functions()) {
            for (var line : renderFunction(function, true)) out.append("    ").append(line).append("\n");
        }
        out.append("}\n");

        if (requireable) {
            var binding = bindingName(id) + "Promises";
            out.append("declare function require(id: \"").append(id).append("/promises\"): ").append(promiseName).append(";\n");
            out.append("declare module \"").append(id).append("/promises\" { const ").append(binding)
                .append(": ").append(promiseName).append("; export = ").append(binding).append("; }\n");
        }
        files.put(promiseName + ".d.ts", out.toString());
    }

    /** Replace every script-object type in a TS type with its {@code <Name>Promises} flavour. */
    private String promiseObjects(String type) {
        for (var name : objectTypes) {
            type = type.replaceAll("\\b" + Pattern.quote(name) + "\\b", name + "Promises");
        }
        return type;
    }

    /** {@code (params): ret} → {@code (params): Promise<ret>}, for a verbatim {@code @cc-r.overload} signature. */
    private String promiseSignature(FunctionDef function, String signature) {
        // The parameter list ends at the parenthesis matching the leading `(`.
        var depth = 0;
        for (var i = 0; i < signature.length(); i++) {
            var c = signature.charAt(i);
            if (c == '(') depth++;
            if (c == ')' && --depth == 0) {
                var rest = signature.substring(i + 1).trim();
                if (!rest.startsWith(":")) break;
                return signature.substring(0, i + 1) + ": Promise<" + promiseObjects(rest.substring(1).trim()) + ">";
            }
        }
        error(function.origin(), "Cannot parse @cc-r.overload signature " + signature);
        return signature;
    }

    // ── Functions ───────────────────────────────────────────────────────────────

    /**
     * The declarations of one function: one per name, each with every signature it has.
     *
     * @param promise For the {@code /promises} flavour: every return type is wrapped in a {@code Promise}.
     */
    private List<String> renderFunction(FunctionDef function, boolean promise) {
        var summary = function.doc().summary();
        var signatures = signatures(function, promise);
        var lines = new ArrayList<String>();
        for (var name : function.names(LANGUAGE)) {
            if (summary != null) lines.add("/** " + summary + " */");
            for (var signature : signatures) lines.add(name + signature + ";");
        }
        return lines;
    }

    /**
     * The signatures of one function, each what follows its name ({@code (params): ret}). The blocking form's are
     * computed once (the module and the man page share them).
     */
    private List<String> signatures(FunctionDef function, boolean promise) {
        if (promise) return computeSignatures(function, true);
        var signatures = plainSignatures.get(function);
        if (signatures == null) plainSignatures.put(function, signatures = computeSignatures(function, false));
        return signatures;
    }

    private List<String> computeSignatures(FunctionDef function, boolean promise) {
        var doc = function.doc();
        var voidRet = promise ? "Promise<void>" : "void";

        if (doc.override("cc-r.eventlistener") != null) {
            return List.of(
                "<E extends keyof EventMap>(event: E, listener: (...args: EventMap[E]) => void): " + voidRet,
                "<E extends keyof CustomEventMap>(event: E, listener: (...args: CustomEventMap[E]) => void): " + voidRet,
                // `any[]` (not `unknown[]`): a catch-all listener is contravariant, so a more specific handler like
                // `(id: number) => void` must remain assignable to it.
                "(event: string, listener: (...args: any[]) => void): " + voidRet
            );
        }

        var overloads = doc.overrides("cc-r.overload");
        if (!overloads.isEmpty()) {
            return overloads.stream()
                .map(signature -> promise ? promiseSignature(function, signature.trim()) : signature.trim()).toList();
        }

        var paramLists = new ArrayList<String>();
        var fullParams = doc.override("cc-r.params");
        if (fullParams != null) {
            paramLists.add(fullParams.trim());
        } else {
            paramLists.addAll(parameterLists(function));
        }

        var ret = doc.override("cc-r.return");
        if (ret != null) {
            ret = ret.trim();
        } else {
            ret = type(function.returns());
            if (ret.contains("unknown")) {
                error(function.origin(), "Return type maps to an imprecise TS type (" + ret + "); add @cc-r.return");
            }
            if (function.returns() instanceof Type.Optional) {
                // An absent result is `undefined`.
                if (!ret.contains("undefined")) ret = ret + " | undefined";
            } else if (!ret.equals("void") && !ret.contains("null") && function.nullable()) {
                ret = ret + " | null";
            }
        }
        if (promise) ret = "Promise<" + promiseObjects(ret) + ">";
        var returns = ret;
        return paramLists.stream().map(params -> "(" + params + "): " + returns).toList();
    }

    // ── Man pages ───────────────────────────────────────────────────────────────

    /**
     * {@code man/lib/<module id>.md}: the reference part of a module's man page, its functions with their signatures
     * and summaries. The ROM build appends it to the hand-written page of the ROM module around it (the tsconfig's
     * {@code ccPolyglot.manModules}).
     */
    private void renderManPage(ModuleDef module) {
        var out = new StringBuilder("## Functions\n\n");
        out.append("Generated from the declarations of the native module `").append(module.id()).append("`.\n\n");
        for (var function : module.functions()) {
            for (var name : function.names(LANGUAGE)) {
                var signatures = signatures(function, false).stream().map(s -> "`" + name + s + "`").toList();
                out.append("- ").append(String.join(", ", signatures));
                var summary = function.doc().summary();
                if (summary != null) out.append(": ").append(summary.replace("*\\/", "*/"));
                out.append("\n");
            }
        }
        files.put("man/lib/" + module.id() + ".md", out.toString());
    }

    /**
     * What a function returns must say why it is no record: an open object ({@code ScriptObject}) needs
     * {@code @cc.open <reason>}, a map with text keys (usually an object in disguise) {@code @cc.map <reason>}. An
     * override that gives exactly the derived type is redundant.
     */
    private void checkReturn(FunctionDef function) {
        var doc = function.doc();
        if (doc.override("cc-r.overload") != null || doc.override("cc-r.return") == null && function.returns() instanceof Type.Opaque) return;
        if (contains(function.returns(), t -> t instanceof Type.ObjectOf) && doc.override("cc.open") == null) {
            error(function.origin(), "Returns an open object (ScriptObject): give the reason with @cc.open, or return a record");
        }
        if (contains(function.returns(), TypeScriptBackend::isTextMap) && doc.override("cc.map") == null) {
            error(function.origin(), "Returns a map with text keys (a JS Map): give the reason with @cc.map, or return a record");
        }
        var override = doc.override("cc-r.return");
        if (override != null && !(function.returns() instanceof Type.Opaque)) {
            var derived = type(function.returns());
            if (function.returns() instanceof Type.Optional) derived += " | undefined";
            else if (function.nullable() && !derived.contains("null")) derived += " | null";
            if (override.trim().equals(derived)) error(function.origin(), "@cc-r.return " + override.trim() + " is the derived type: remove it");
        }
    }

    /** Whether a type is a map with text keys. */
    private static boolean isTextMap(Type type) {
        return type instanceof Type.MapOf map && map.key().equals(Type.TEXT);
    }

    /** Whether {@code type} or a type in it matches. */
    private static boolean contains(Type type, java.util.function.Predicate<Type> test) {
        if (test.test(type)) return true;
        return switch (type) {
            case Type.ListOf list -> contains(list.element(), test);
            case Type.SetOf set -> contains(set.element(), test);
            case Type.MapOf map -> contains(map.key(), test) || contains(map.value(), test);
            case Type.ObjectOf object -> contains(object.value(), test);
            case Type.Optional optional -> contains(optional.value(), test);
            case Type.Indexed indexed -> contains(indexed.value(), test);
            case Type.Union union -> union.variants().stream().anyMatch(v -> contains(v, test));
            case Type.Callback callback -> false;
            default -> false;
        };
    }

    /** A parameter of a TS signature. */
    private record Param(String name, String type, boolean optional, boolean skippable, boolean rest) {
    }

    /**
     * The parameter lists of a declared signature. Each is one overload: a {@code @Skippable} parameter may be left
     * out (#82), so every combination of them taken or left out is one.
     */
    private List<String> parameterLists(FunctionDef function) {
        var doc = function.doc();
        var overrides = new HashMap<String, String>();
        for (var tag : doc.overrides("cc-r.param")) {
            var sp = tag.indexOf(' ');
            if (sp > 0) overrides.put(tag.substring(0, sp), tag.substring(sp + 1).trim());
        }
        var hidden = new HashSet<String>();
        for (var tag : doc.overrides("cc-r.hide")) {
            for (var n : tag.split("[\\s,]+")) if (!n.isEmpty()) hidden.add(n);
        }

        var params = new ArrayList<Param>();
        for (var p : function.params()) {
            if (hidden.contains(p.javaName())) continue;
            if (overrides.containsKey(p.javaName())) {
                // The override is the type; an optional parameter stays optional.
                params.add(new Param(p.javaName(), overrides.get(p.javaName()), p.optional(), false, false));
                continue;
            }
            if (p.type() instanceof Type.Opaque opaque && opaque.javaName().equals("IArguments")) {
                error(function.origin(), "IArguments parameter needs @cc-r.params or @cc-r.overload to describe the TS signature");
                params.add(new Param(p.name(), "unknown[]", false, false, true));
                continue;
            }
            params.add(param(p));
        }

        var skippable = params.stream().filter(Param::skippable).toList();
        if (skippable.size() > 4) error(function.origin(), "Too many @Skippable parameters to describe as overloads");
        var lists = new ArrayList<String>();
        for (var mask = 0; mask < 1 << Math.min(skippable.size(), 4); mask++) {
            var taken = new ArrayList<Param>();
            for (var param : params) {
                var at = skippable.indexOf(param);
                if (at < 0 || (mask & 1 << at) == 0) taken.add(param);
            }
            lists.add(renderParams(taken));
        }
        return lists;
    }

    private Param param(ParamDef p) {
        var type = input(() -> type(p.type()));
        if (p.rest()) {
            return new Param(p.name(), type.contains(" ") ? "(" + type + ")[]" : type + "[]", false, false, true);
        }
        if (p.type().equals(Type.BYTES)) type = BYTES_ARGUMENT;
        // An `Any` parameter deliberately takes any value (e.g. a modem payload); anything else that maps to
        // `unknown` is a gap the Java signature cannot express.
        if (type.contains("unknown") && !(p.type() instanceof Type.Any)) {
            error(p.origin(), "Parameter " + p.javaName() + " maps to an imprecise TS type (" + type + "); add @cc-r.param");
        }
        return new Param(p.name(), type, p.optional(), p.skippable(), false);
    }

    /**
     * A TS parameter list. An optional parameter before a required one cannot be left out in TS, so it is written as
     * {@code name: T | undefined} (the script passes {@code undefined} to skip it).
     */
    private static String renderParams(List<Param> params) {
        var out = new ArrayList<String>();
        for (var i = 0; i < params.size(); i++) {
            var param = params.get(i);
            if (param.rest()) {
                out.add("..." + param.name() + ": " + param.type());
                continue;
            }
            var laterRequired = params.subList(i + 1, params.size()).stream().anyMatch(p -> !p.optional() && !p.rest());
            if (!param.optional()) {
                out.add(param.name() + ": " + param.type());
            } else if (laterRequired) {
                out.add(param.name() + ": " + param.type() + (param.type().contains("undefined") ? "" : " | undefined"));
            } else {
                out.add(param.name() + "?: " + param.type());
            }
        }
        return String.join(", ", out);
    }

    // ── Records and events ──────────────────────────────────────────────────────

    /**
     * A record as an interface, one field per component, or (with {@code @cc-r.union}) as a type alias of the given
     * type.
     */
    private void renderRecord(RecordDef rec) {
        var doc = rec.doc();
        var out = new StringBuilder();
        if (doc.summary() != null) out.append("/** ").append(doc.summary()).append(" */\n");

        var unionType = doc.override("cc-r.union");
        if (unionType != null) {
            out.append("type ").append(rec.name()).append(" =\n    | ").append(unionType.replace(" | ", "\n    | ")).append(";\n");
        } else {
            // An options bag passed *into* a function, or an open object (which leaves null fields out): a nullable
            // component may be missing.
            var options = rec.options() || rec.open() || doc.override("cc-r.options") != null;
            var overrides = componentOverrides(doc);
            out.append("interface ").append(rec.name()).append(" {\n");
            var inputRecord = rec.options() || doc.override("cc-r.options") != null;
            if (!inputRecord) {
                var open = rec.open() || rec.components().stream().anyMatch(c -> contains(c.type(), t -> t instanceof Type.ObjectOf));
                if (open && doc.override("cc.open") == null) {
                    error(rec.origin(), "Record " + rec.name() + " has open fields: give the reason with @cc.open");
                }
                if (rec.components().stream().anyMatch(c -> contains(c.type(), TypeScriptBackend::isTextMap)) && doc.override("cc.map") == null) {
                    error(rec.origin(), "Record " + rec.name() + " holds a map with text keys (a JS Map): give the reason with @cc.map");
                }
            }
            for (var comp : rec.components()) {
                var derived = inputRecord ? input(() -> type(comp.type())) : type(comp.type());
                var type = overrides.getOrDefault(comp.name(), derived);
                var separator = ": ";
                if (comp.nullable()) {
                    if (options) {
                        separator = "?: ";
                    } else if (!type.contains("null")) {
                        type += " | null";
                    }
                }
                if (type.contains("unknown") && !(comp.type() instanceof Type.ObjectOf)) {
                    error(comp.origin(), "Record component " + comp.name() + " maps to an imprecise TS type (" + type + ")");
                }
                var compDoc = comp.type() instanceof Type.Indexed ? join(comp.doc(), INDEX_NOTE) : comp.doc();
                if (compDoc != null) out.append(fieldDoc(compDoc));
                out.append("    ").append(comp.name()).append(separator).append(type).append(";\n");
            }
            if (rec.open()) out.append("    /** Fields added by other mods' detail providers. */\n    [field: string]: unknown;\n");
            out.append("}\n");
        }
        files.put(rec.name() + ".d.ts", out.toString());
    }

    /** What an index's documentation says in JS. */
    private static final String INDEX_NOTE = "Counts from 0.";

    private static String join(String doc, String note) {
        return doc == null || doc.isEmpty() ? note : doc + " " + note;
    }

    /** A field's doc comment, indented for an interface: on one line if it fits, else wrapped. */
    private static String fieldDoc(String text) {
        var oneLine = "    /** " + text + " */\n";
        if (oneLine.length() <= LINE_WIDTH + 1) return oneLine;
        var out = new StringBuilder("    /**\n");
        var line = new StringBuilder("     *");
        for (var word : text.split(" ")) {
            if (line.length() + 1 + word.length() > LINE_WIDTH && line.length() > "     *".length()) {
                out.append(line).append('\n');
                line = new StringBuilder("     *");
            }
            line.append(' ').append(word);
        }
        return out.append(line).append("\n     */\n").toString();
    }

    /** {@code @cc-r.param <component> <type>} tags on a record: TS types for components the Java type can't express. */
    private static Map<String, String> componentOverrides(Doc doc) {
        var out = new HashMap<String, String>();
        for (var tag : doc.overrides("cc-r.param")) {
            var sp = tag.indexOf(' ');
            if (sp > 0) out.put(tag.substring(0, sp), tag.substring(sp + 1).trim());
        }
        return out;
    }

    /**
     * {@code EventMap.d.ts} from every {@code @Event} record: name → labelled tuple of its components, documented with
     * the record's summary.
     */
    private void renderEventMap() {
        var events = new TreeMap<String, String>();
        var summaries = new HashMap<String, String>();
        for (var rec : model.events()) {
            var overrides = componentOverrides(rec.doc());
            var components = rec.components();
            // Trailing nullable arguments may be left out entirely by the queueing code: make them optional.
            var firstOptional = components.size();
            while (firstOptional > 0 && components.get(firstOptional - 1).nullable()) firstOptional--;
            var tuple = new StringBuilder("[");
            for (var i = 0; i < components.size(); i++) {
                var comp = components.get(i);
                if (i > 0) tuple.append(", ");
                var derived = type(comp.type());
                // A varargs record spreads its last component into the event's arguments: a rest element.
                if (rec.varargs() && i == components.size() - 1) {
                    tuple.append("...").append(comp.name()).append(": ").append(derived);
                    continue;
                }
                var compType = overrides.getOrDefault(comp.name(), derived);
                if (comp.nullable() && !compType.contains("null") && !compType.equals("unknown")) compType += " | null";
                tuple.append(comp.name()).append(i >= firstOptional ? "?: " : ": ").append(compType);
            }
            events.put(rec.event(), tuple.append("]").toString());
            if (rec.doc().summary() != null) summaries.put(rec.event(), rec.doc().summary());
        }
        if (events.isEmpty()) return;

        var out = new StringBuilder("/** The native events, fired by the computer: name → arguments. Scripts cannot emit these. */\n");
        out.append("interface EventMap {\n");
        for (var e : events.entrySet()) {
            var summary = summaries.get(e.getKey());
            if (summary != null) out.append("    /** ").append(summary).append(" */\n");
            out.append("    ").append(e.getKey()).append(": ").append(e.getValue()).append(";\n");
        }
        out.append("}\n\n");
        // Script-defined events (`events.emit`), declared by the program itself through declaration merging.
        out.append("""
            /**
             * Script-defined events sent with `events.emit`: name → arguments. Empty by default; declare your own events
             * by augmenting it (`declare global { interface CustomEventMap { my_event: [count: number]; } }` in a module),
             * which types `events.emit`, `on`, `once` and `off` for them.
             */
            interface CustomEventMap {
            }
            """);
        files.put("EventMap.d.ts", out.toString());
    }

    // ── Types ───────────────────────────────────────────────────────────────────

    /** Whether the type being rendered is passed in (a parameter, an options record) rather than returned. */
    private boolean input;

    private String input(java.util.function.Supplier<String> render) {
        var was = input;
        input = true;
        try {
            return render.get();
        } finally {
            input = was;
        }
    }

    /** A type in TS syntax. The records and enums it names are declared too. */
    private String type(Type type) {
        return switch (type) {
            case Type.Primitive p -> switch (p.kind()) {
                case BOOLEAN -> "boolean";
                case NUMBER -> "number";
                case TEXT -> "string";
                case BYTES -> "Uint8Array";
                case NOTHING -> "void";
            };
            case Type.Any any -> "unknown";
            case Type.Opaque opaque -> "unknown";
            case Type.ListOf list -> {
                var element = type(list.element());
                yield (element.contains("|") || element.contains("=>") ? "(" + element + ")" : element) + "[]";
            }
            // A Java map is a JS Map: numeric keys (e.g. slot → item) are numbers, anything else strings.
            case Type.MapOf map -> {
                var key = type(map.key()).equals("number") ? "number" : "string";
                var value = type(map.value());
                // A map passed in may also be a plain object.
                yield input ? "Record<" + key + ", " + value + "> | Map<" + key + ", " + value + ">" : "Map<" + key + ", " + value + ">";
            }
            case Type.SetOf set -> "Set<" + type(set.element()) + ">";
            case Type.ObjectOf object -> "Record<" + type(object.key()) + ", " + type(object.value()) + ">";
            case Type.Named named -> {
                if (model.records().containsKey(named.qualifiedName()) || model.enums().containsKey(named.qualifiedName())) {
                    referenced.add(named.qualifiedName());
                }
                yield named.name();
            }
            case Type.Literals literals -> String.join(" | ", literals.values().stream().map(v -> "\"" + v + "\"").toList());
            case Type.Union union -> {
                var variants = new LinkedHashSet<String>();
                for (var variant : union.variants()) {
                    var rendered = type(variant);
                    // A bytes variant accepts strings too: next to a text variant, name `string` once.
                    if (variant.equals(Type.BYTES)) rendered = BYTES_ARGUMENT;
                    variants.addAll(List.of(rendered.split(" \\| ")));
                }
                yield String.join(" | ", variants);
            }
            case Type.Callback callback -> "(value: " + type(callback.argument()) + ") => void";
            case Type.Optional optional -> type(optional.value());
            case Type.Indexed indexed -> type(indexed.value());
        };
    }
}
