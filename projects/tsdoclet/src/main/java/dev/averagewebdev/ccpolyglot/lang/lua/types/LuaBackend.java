// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.lua.types;

import dev.averagewebdev.ccpolyglot.doclet.ApiModel;
import dev.averagewebdev.ccpolyglot.doclet.Doc;
import dev.averagewebdev.ccpolyglot.doclet.FunctionDef;
import dev.averagewebdev.ccpolyglot.doclet.ModuleDef;
import dev.averagewebdev.ccpolyglot.doclet.RecordDef;
import dev.averagewebdev.ccpolyglot.doclet.Type;

import javax.lang.model.element.Element;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * The Lua backend (Q31 of 20.L): renders the {@link ApiModel} as LuaLS stubs ({@code ---@meta}). A module loaded by id
 * is {@code <id>.lua} ({@code internal/fs.lua}, so that LuaLS resolves {@code require}), with its functions called
 * with {@code .}; every object, peripheral, record and enum is {@code <Name>.lua}, an object's and a peripheral's
 * methods called with {@code :} (Q27); the device types are {@code devices.lua} ({@code PeripheralTypeMap}), the native
 * events {@code events.lua}.
 *
 * <p>The model's types are rendered directly. The {@code @cc-r.*} overrides are TypeScript; where one replaces a type
 * or a signature, it is translated ({@link #fromTs}): primitives, literals, lists, records and the names of the model
 * keep their meaning, anything else becomes {@code any}; the TypeScript backend already refuses what cannot be typed.
 * Fails on a name that is a Lua keyword ({@code pipe:end()} would not parse): a function gets a Lua name with
 * {@code @ScriptFunction(names = @ScriptName(language = "lua", …))}, a record component another name. Positions and
 * indices (+1 in Lua, {@code @Index}) are not marked yet.
 */
public final class LuaBackend {
    /** The language whose {@code @ScriptName} overrides this backend uses. */
    public static final String LANGUAGE = "lua";
    /** What an index's documentation says in Lua: the binding shifts it. */
    private static final String INDEX_NOTE = "Counts from 1.";
    private static final Set<String> KEYWORDS = Set.of(
        "and", "break", "do", "else", "elseif", "end", "false", "for", "function", "goto", "if", "in", "local", "nil",
        "not", "or", "repeat", "return", "then", "true", "until", "while");

    private final ApiModel model;
    private final Map<String, String> files = new LinkedHashMap<>();
    private final List<Problem> problems = new ArrayList<>();
    /** The records and enums the rendered stubs reference, by qualified name. */
    private final Set<String> referenced = new LinkedHashSet<>();
    /** Every name a stub may use as a type: records, enums, script objects. */
    private final Set<String> names = new HashSet<>();
    /** Records and enums by simple name, for names in TS overrides. */
    private final Map<String, String> qualifiedNames = new HashMap<>();

    private LuaBackend(ApiModel model) {
        this.model = model;
    }

    /** A name this backend cannot render: a Lua keyword. */
    public record Problem(Element element, String message) {
    }

    /** The result of rendering: the stubs by file name, and the problems found. */
    public record Output(Map<String, String> files, List<Problem> problems) {
    }

    public static Output render(ApiModel model) {
        var backend = new LuaBackend(model);
        backend.renderAll();
        return new Output(backend.files, backend.problems);
    }

    private void error(Element element, String message) {
        problems.add(new Problem(element, message));
    }

    private void renderAll() {
        names.add("IPeripheral");
        for (var module : model.modules()) names.add(module.name());
        model.records().forEach((key, rec) -> {
            names.add(rec.name());
            qualifiedNames.put(rec.name(), key);
        });
        model.enums().forEach((key, en) -> {
            names.add(en.name());
            qualifiedNames.put(en.name(), key);
        });

        files.put("IPeripheral.lua", "---@meta\n\n---@class IPeripheral\n---@field type string\n");
        for (var module : model.modules()) renderModule(module);
        renderDevices();
        renderEvents();

        model.records().forEach((key, rec) -> {
            if (rec.doc().override("cc-r.interface") != null) referenced.add(key);
        });
        model.enums().forEach((key, en) -> {
            if (en.doc().override("cc-r.interface") != null) referenced.add(key);
        });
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
            var out = new StringBuilder("---@meta\n\n");
            summary(out, en.doc());
            out.append("---@alias ").append(en.name()).append(' ')
                .append(String.join("|", en.values().stream().map(LuaBackend::literal).toList())).append('\n');
            files.putIfAbsent(en.name() + ".lua", out.toString());
        }
    }

    // ── Modules ─────────────────────────────────────────────────────────────────

    private void renderModule(ModuleDef module) {
        if (module.functions().isEmpty()) return;
        var requireable = module.kind() == ModuleDef.Kind.MODULE;
        var name = module.name();
        var local = requireable ? identifier(module.id().substring(module.id().lastIndexOf('/') + 1)) : name;

        var out = new StringBuilder("---@meta");
        if (requireable) out.append(' ').append(module.id());
        out.append("\n\n");
        if (requireable && module.id().startsWith("internal/")) {
            out.append("---Meant for ROM library code (`/rom/lib`); programs use the public module around it.\n");
        }
        summary(out, module.doc());

        var supers = new ArrayList<String>();
        if (module.kind() == ModuleDef.Kind.PERIPHERAL) supers.add("IPeripheral");
        var extraSupers = module.doc().override("cc-r.extends");
        if (extraSupers != null) {
            for (var s : extraSupers.split(",")) if (names.contains(s.trim())) supers.add(s.trim());
        }
        out.append("---@class ").append(name);
        if (!supers.isEmpty()) out.append(": ").append(String.join(", ", supers));
        out.append('\n');
        if (module.kind() == ModuleDef.Kind.PERIPHERAL) out.append("---@field type ").append(literal(module.id())).append('\n');
        for (var tag : module.doc().overrides("cc-r.property")) {
            var sp = tag.indexOf(' ');
            if (sp > 0) out.append("---@field ").append(tag, 0, sp).append(' ').append(fromTs(tag.substring(sp + 1))).append('\n');
        }
        out.append("local ").append(local).append(" = {}\n");

        var separator = requireable ? "." : ":";
        for (var function : module.functions()) renderFunction(out, local + separator, function);
        if (requireable) out.append("\nreturn ").append(local).append('\n');
        files.put((requireable ? module.id() : name) + ".lua", out.toString());
    }

    /** A signature: its parameters ({@code name?: type}, {@code ...: type}) and its results. */
    private record Signature(List<Param> params, List<String> returns) {
    }

    private record Param(String name, String type, boolean optional, boolean rest) {
    }

    /** One function, a stub per name; overloads as {@code ---@overload}. */
    private void renderFunction(StringBuilder out, String prefix, FunctionDef function) {
        var signatures = signatures(function);
        var first = signatures.getFirst();
        for (var name : function.names(LANGUAGE)) {
            // `pipe:end()` would not even parse: such a function needs a Lua name of its own.
            if (KEYWORDS.contains(name)) {
                error(function.origin(), "The Lua name " + name + " is a keyword: give the function a Lua name with "
                    + "@ScriptFunction(names = @ScriptName(language = \"lua\", value = …))");
                continue;
            }
            out.append('\n');
            summary(out, function.doc());
            var indices = new java.util.HashSet<String>();
            for (var p : function.params()) if (p.type() instanceof Type.Indexed) indices.add(identifier(p.name()));
            for (var param : first.params()) {
                out.append("---@param ").append(param.rest() ? "..." : param.name() + (param.optional() ? "?" : ""))
                    .append(' ').append(param.type());
                if (indices.contains(param.name())) out.append(' ').append(INDEX_NOTE);
                out.append('\n');
            }
            for (var ret : first.returns()) {
                out.append("---@return ").append(ret);
                if (function.returns() instanceof Type.Indexed) out.append(" # ").append(INDEX_NOTE);
                out.append('\n');
            }
            for (var other : signatures.subList(1, signatures.size())) {
                out.append("---@overload fun(").append(String.join(", ", other.params().stream().map(LuaBackend::funParam).toList()))
                    .append(')');
                if (!other.returns().isEmpty()) out.append(": ").append(String.join(", ", other.returns()));
                out.append('\n');
            }
            out.append("function ").append(prefix).append(name).append('(')
                .append(String.join(", ", first.params().stream().map(p -> p.rest() ? "..." : p.name()).toList()))
                .append(") end\n");
        }
    }

    private static String funParam(Param param) {
        return param.rest() ? "...: " + param.type() : param.name() + (param.optional() ? "?" : "") + ": " + param.type();
    }

    private List<Signature> signatures(FunctionDef function) {
        var doc = function.doc();
        if (doc.override("cc-r.eventlistener") != null) {
            return List.of(new Signature(List.of(
                new Param("event", "string", false, false),
                new Param("listener", "fun(...: any)", false, false)), List.of()));
        }
        var overloads = doc.overrides("cc-r.overload");
        if (!overloads.isEmpty()) return overloads.stream().map(this::fromTsSignature).toList();

        var returns = returns(function);
        var params = doc.override("cc-r.params");
        if (params != null) return List.of(new Signature(fromTsParams(params), returns));

        var overrides = new HashMap<String, String>();
        for (var tag : doc.overrides("cc-r.param")) {
            var sp = tag.indexOf(' ');
            if (sp > 0) overrides.put(tag.substring(0, sp), tag.substring(sp + 1).trim());
        }
        var hidden = new HashSet<String>();
        for (var tag : doc.overrides("cc-r.hide")) {
            for (var n : tag.split("[\\s,]+")) if (!n.isEmpty()) hidden.add(n);
        }

        var all = new ArrayList<Param>();
        var skippable = new ArrayList<Param>();
        for (var p : function.params()) {
            if (hidden.contains(p.javaName())) continue;
            var override = overrides.get(p.javaName());
            String type;
            if (override != null) {
                type = fromTs(override);
            } else if (p.rest()) {
                type = p.type() instanceof Type.Opaque ? "any" : type(p.type());
            } else {
                type = type(p.type());
            }
            var param = new Param(identifier(p.name()), type, p.optional(), p.rest());
            all.add(param);
            if (p.skippable() && override == null) skippable.add(param);
        }

        var out = new ArrayList<Signature>();
        for (var mask = 0; mask < 1 << Math.min(skippable.size(), 4); mask++) {
            var taken = new ArrayList<Param>();
            for (var param : all) {
                var at = skippable.indexOf(param);
                if (at < 0 || (mask & 1 << at) == 0) taken.add(param);
            }
            out.add(new Signature(optionalTail(taken), returns));
        }
        return out;
    }

    /** Only the trailing optional parameters stay optional; an earlier one takes {@code nil}. */
    private static List<Param> optionalTail(List<Param> params) {
        var out = new ArrayList<Param>(params);
        var required = false;
        for (var i = out.size() - 1; i >= 0; i--) {
            var param = out.get(i);
            if (param.rest()) continue;
            if (!param.optional()) {
                required = true;
            } else if (required) {
                out.set(i, new Param(param.name(), param.type() + "|nil", false, false));
            }
        }
        return out;
    }

    /** The results: the value ({@code T?} if it may be absent), and for an {@code Outcome} the reason. */
    private List<String> returns(FunctionDef function) {
        var override = function.doc().override("cc-r.return");
        String ret;
        if (override != null) {
            ret = fromTs(override);
        } else if (function.returns().equals(Type.NOTHING)) {
            return List.of();
        } else {
            ret = type(function.returns());
            if ((function.returns() instanceof Type.Optional || function.nullable()) && !ret.endsWith("|nil")) ret += "|nil";
        }
        if (ret.equals("nil")) return List.of();
        return function.outcome() ? List.of(ret, "string|nil") : List.of(ret);
    }

    // ── Records and events ──────────────────────────────────────────────────────

    private void renderRecord(RecordDef rec) {
        var doc = rec.doc();
        var out = new StringBuilder("---@meta\n\n");
        summary(out, doc);
        var unionType = doc.override("cc-r.union");
        if (unionType != null) {
            out.append("---@alias ").append(rec.name()).append(' ').append(fromTs(unionType)).append('\n');
        } else {
            var overrides = new HashMap<String, String>();
            for (var tag : doc.overrides("cc-r.param")) {
                var sp = tag.indexOf(' ');
                if (sp > 0) overrides.put(tag.substring(0, sp), tag.substring(sp + 1).trim());
            }
            out.append("---@class ").append(rec.name()).append('\n');
            for (var comp : rec.components()) {
                if (KEYWORDS.contains(comp.name())) {
                    error(comp.origin(), "The field " + comp.name() + " is a Lua keyword: rename the record component");
                }
                var override = overrides.get(comp.name());
                var type = override != null ? fromTs(override) : type(comp.type());
                out.append("---@field ").append(comp.name()).append(comp.nullable() ? "? " : " ").append(type);
                if (comp.doc() != null) out.append(' ').append(comp.doc());
                if (comp.type() instanceof Type.Indexed) out.append(comp.doc() != null ? " " : " ").append(INDEX_NOTE);
                out.append('\n');
            }
            if (rec.open()) out.append("---@field [string] any Fields added by other mods' detail providers.\n");
        }
        files.put(rec.name() + ".lua", out.toString());
    }

    /**
     * {@code devices.lua}: the class {@code PeripheralTypeMap}, a field per device type with the class of its methods.
     * A peripheral's type is its id; generic methods ({@code inventory}) are a type of their own, which a device has
     * besides its own. Extras of a device for one of them ({@code turtle_equipment.inventory}, or a further set as
     * {@code turtle_equipment.fluid_storage.exchange}) make a device class of their own ({@code TurtleEquipmentDevice})
     * with the generic methods and the extras.
     */
    private void renderDevices() {
        var types = new TreeMap<String, String>();
        var composed = new TreeMap<String, List<String>>();
        var byId = new HashMap<String, String>();
        var genericIds = new HashSet<String>();
        for (var module : model.modules()) {
            if (module.functions().isEmpty()) continue;
            if (module.kind() == ModuleDef.Kind.PERIPHERAL || module.kind() == ModuleDef.Kind.PERIPHERAL_METHODS) {
                // Several classes may share a type (the wired modem extends the modem): pick one that does not depend
                // on the order the doclet lists them in.
                byId.merge(module.id(), module.name(), (a, b) -> a.compareTo(b) <= 0 ? a : b);
            }
            if (module.kind() == ModuleDef.Kind.PERIPHERAL_METHODS) genericIds.add(module.id());
        }
        // Extras for a set of generic methods: `<device>.<generic id>[.<name>]`.
        for (var module : model.modules()) {
            var dot = module.id().indexOf('.');
            if (!module.functions().isEmpty() && dot > 0 && genericIds.contains(genericOf(module.id(), dot))) {
                byId.put(module.id(), module.name());
            }
        }
        for (var entry : byId.entrySet()) {
            var id = entry.getKey();
            var dot = id.indexOf('.');
            if (dot < 0) {
                types.put(id, entry.getValue());
                continue;
            }
            var parts = composed.computeIfAbsent(id.substring(0, dot), k -> new ArrayList<>());
            var generic = byId.get(genericOf(id, dot));
            if (generic != null && !parts.contains(generic)) parts.add(generic);
            parts.add(entry.getValue());
        }
        if (types.isEmpty() && composed.isEmpty()) return;

        var out = new StringBuilder("---@meta\n");
        composed.forEach((id, parts) -> {
            var name = className(id) + "Device";
            parts.sort(null);
            out.append("\n---@class ").append(name).append(": IPeripheral, ").append(String.join(", ", parts)).append('\n');
            out.append("---@field type ").append(literal(id)).append('\n');
            types.put(id, name);
        });
        out.append("\n---The device types (`peripheral.find(\"monitor\")`): type → the class of its methods.\n");
        out.append("---@class PeripheralTypeMap\n");
        types.forEach((id, name) -> out.append("---@field ").append(id).append(' ').append(name).append('\n'));
        files.put("devices.lua", out.toString());
    }

    /** {@code turtle_equipment.fluid_storage.exchange} → {@code fluid_storage}. */
    private static String genericOf(String id, int dot) {
        var end = id.indexOf('.', dot + 1);
        return end < 0 ? id.substring(dot + 1) : id.substring(dot + 1, end);
    }

    /** {@code turtle_equipment} → {@code TurtleEquipment}. */
    private static String className(String id) {
        var out = new StringBuilder();
        for (var part : id.split("_")) {
            if (!part.isEmpty()) out.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return out.toString();
    }

    /** {@code events.lua}: the names of the native events, each with its summary and arguments. */
    private void renderEvents() {
        var events = new TreeMap<String, String>();
        for (var rec : model.events()) {
            var overrides = new HashMap<String, String>();
            for (var tag : rec.doc().overrides("cc-r.param")) {
                var sp = tag.indexOf(' ');
                if (sp > 0) overrides.put(tag.substring(0, sp), tag.substring(sp + 1).trim());
            }
            var args = new ArrayList<String>();
            for (var comp : rec.components()) {
                if (KEYWORDS.contains(comp.name())) {
                    error(comp.origin(), "The field " + comp.name() + " is a Lua keyword: rename the record component");
                }
                var override = overrides.get(comp.name());
                args.add(comp.name() + ": " + (override != null ? fromTs(override) : type(comp.type())));
            }
            var text = "(" + String.join(", ", args) + ")";
            if (rec.doc().summary() != null) text = rec.doc().summary() + " " + text;
            events.put(rec.event(), text);
        }
        if (events.isEmpty()) return;
        var out = new StringBuilder("---@meta\n\n---The native events, fired by the computer: name and arguments. Scripts cannot emit these.\n");
        out.append("---@alias NativeEvent\n");
        for (var e : events.entrySet()) out.append("---| ").append(literal(e.getKey())).append(" # ").append(e.getValue()).append('\n');
        files.put("events.lua", out.toString());
    }

    // ── Types ───────────────────────────────────────────────────────────────────

    /** A type in LuaLS syntax. The records and enums it names are rendered too. */
    private String type(Type type) {
        return switch (type) {
            case Type.Primitive p -> switch (p.kind()) {
                case BOOLEAN -> "boolean";
                case NUMBER -> "number";
                case TEXT, BYTES -> "string";
                case NOTHING -> "nil";
            };
            case Type.Any any -> "any";
            case Type.Opaque opaque -> "any";
            case Type.ListOf list -> {
                var element = type(list.element());
                yield (element.contains("|") ? "(" + element + ")" : element) + "[]";
            }
            case Type.MapOf map -> "table<" + (type(map.key()).equals("number") ? "number" : "string") + ", "
                + type(map.value()) + ">";
            // A set is a table mapping each item to true.
            case Type.SetOf set -> "table<" + type(set.element()) + ", true>";
            case Type.ObjectOf object -> "table<" + type(object.key()) + ", " + type(object.value()) + ">";
            case Type.Named named -> {
                if (model.records().containsKey(named.qualifiedName()) || model.enums().containsKey(named.qualifiedName())) {
                    referenced.add(named.qualifiedName());
                }
                yield named.name();
            }
            case Type.Literals literals -> String.join("|", literals.values().stream().map(LuaBackend::literal).toList());
            case Type.Union union -> {
                var variants = new LinkedHashSet<String>();
                for (var variant : union.variants()) variants.addAll(splitTopLevel(type(variant), '|'));
                yield String.join("|", variants);
            }
            case Type.Callback callback -> "fun(value: " + type(callback.argument()) + ")";
            case Type.Optional optional -> type(optional.value());
            case Type.Indexed indexed -> type(indexed.value());
        };
    }

    /**
     * A TypeScript type of an override in LuaLS syntax, as far as it has a meaning there: primitives, literals,
     * {@code null} / {@code undefined}, lists, {@code Record}s, binary data and the model's names; else {@code any}.
     */
    String fromTs(String ts) {
        var parts = new LinkedHashSet<String>();
        for (var part : splitTopLevel(ts.trim(), '|')) {
            var lua = fromTsPart(part.trim());
            if (lua.equals("any")) return "any";
            if (!lua.isEmpty()) parts.add(lua);
        }
        if (parts.isEmpty()) return "any";
        return String.join("|", parts);
    }

    private String fromTsPart(String part) {
        if (part.isEmpty()) return "";
        if (part.startsWith("readonly ")) part = part.substring("readonly ".length()).trim();
        if (part.endsWith("[]")) {
            var element = part.substring(0, part.length() - 2).trim();
            if (element.startsWith("(") && element.endsWith(")")) element = element.substring(1, element.length() - 1);
            var lua = fromTs(element);
            return lua.equals("any") ? "any[]" : (lua.contains("|") ? "(" + lua + ")" : lua) + "[]";
        }
        if (part.startsWith("(") && part.endsWith(")") && !part.contains("=>")) return fromTs(part.substring(1, part.length() - 1));
        if (part.startsWith("Record<") && part.endsWith(">")) {
            var args = splitTopLevel(part.substring("Record<".length(), part.length() - 1), ',');
            if (args.size() == 2) {
                var key = fromTs(args.get(0));
                return "table<" + (key.equals("number") ? "number" : "string") + ", " + fromTs(args.get(1)) + ">";
            }
            return "table";
        }
        if ((part.startsWith("'") && part.endsWith("'")) || (part.startsWith("\"") && part.endsWith("\""))) {
            return literal(part.substring(1, part.length() - 1));
        }
        if (part.matches("-?\\d+")) return part;
        return switch (part) {
            case "string" -> "string";
            case "number" -> "number";
            case "boolean" -> "boolean";
            case "true", "false" -> part;
            case "null", "undefined", "void" -> "nil";
            case "Uint8Array", "ArrayBuffer", "ArrayBufferView" -> "string";
            default -> {
                if (names.contains(part)) {
                    var qualified = qualifiedNames.get(part);
                    if (qualified != null) referenced.add(qualified);
                    yield part;
                }
                if (part.contains("=>")) yield "function";
                if (part.startsWith("{") || part.startsWith("[")) yield "table";
                yield "any";
            }
        };
    }

    /** A TS parameter list ({@code name?: T, ...rest: T[]}) as Lua parameters. */
    private List<Param> fromTsParams(String params) {
        var out = new ArrayList<Param>();
        for (var param : splitTopLevel(params.trim(), ',')) {
            param = param.trim();
            if (param.isEmpty()) continue;
            var colon = topLevelIndex(param, ':');
            var name = colon < 0 ? param : param.substring(0, colon).trim();
            var type = colon < 0 ? "any" : param.substring(colon + 1).trim();
            if (name.startsWith("...")) {
                var element = type.endsWith("[]") ? type.substring(0, type.length() - 2) : "any";
                if (element.startsWith("(") && element.endsWith(")")) element = element.substring(1, element.length() - 1);
                out.add(new Param("...", fromTs(element), false, true));
                continue;
            }
            var optional = name.endsWith("?");
            if (optional) name = name.substring(0, name.length() - 1);
            out.add(new Param(identifier(name), fromTs(type), optional, false));
        }
        return optionalTail(out);
    }

    /** A TS signature of {@code @cc-r.overload} ({@code <T>(params): ret}) in Lua. */
    private Signature fromTsSignature(String signature) {
        signature = signature.trim();
        if (signature.startsWith("<")) {
            var depth = 0;
            for (var i = 0; i < signature.length(); i++) {
                var c = signature.charAt(i);
                if (c == '<') depth++;
                if (c == '>' && --depth == 0) {
                    signature = signature.substring(i + 1).trim();
                    break;
                }
            }
        }
        var depth = 0;
        for (var i = 0; i < signature.length(); i++) {
            var c = signature.charAt(i);
            if (c == '(') depth++;
            if (c == ')' && --depth == 0) {
                var params = fromTsParams(signature.substring(1, i));
                var rest = signature.substring(i + 1).trim();
                var ret = rest.startsWith(":") ? fromTs(rest.substring(1)) : "nil";
                return new Signature(params, ret.equals("nil") ? List.of() : List.of(ret));
            }
        }
        return new Signature(List.of(new Param("...", "any", false, true)), List.of("any"));
    }

    /** The parts of a TS type or list between top-level separators (outside brackets, parentheses and strings). */
    private static List<String> splitTopLevel(String text, char separator) {
        var out = new ArrayList<String>();
        var depth = 0;
        var start = 0;
        char quote = 0;
        for (var i = 0; i < text.length(); i++) {
            var c = text.charAt(i);
            if (quote != 0) {
                if (c == quote) quote = 0;
            } else if (c == '\'' || c == '"') {
                quote = c;
            } else if (c == '(' || c == '[' || c == '{' || c == '<') {
                depth++;
            } else if (c == ')' || c == ']' || c == '}' || (c == '>' && (i == 0 || text.charAt(i - 1) != '='))) {
                depth--;
            } else if (c == separator && depth == 0) {
                out.add(text.substring(start, i));
                start = i + 1;
            }
        }
        out.add(text.substring(start));
        return out;
    }

    private static int topLevelIndex(String text, char wanted) {
        var parts = splitTopLevel(text, wanted);
        return parts.size() < 2 ? -1 : parts.getFirst().length();
    }

    // ── Text ────────────────────────────────────────────────────────────────────

    private static void summary(StringBuilder out, Doc doc) {
        if (doc.summary() != null) out.append("---").append(doc.summary()).append('\n');
    }

    private static String literal(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    /** A Lua name: a keyword gets a trailing {@code _}. */
    private static String identifier(String name) {
        return KEYWORDS.contains(name) ? name + "_" : name;
    }
}
