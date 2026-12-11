// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.doclet;

import com.sun.source.doctree.DocCommentTree;
import com.sun.source.doctree.DocTree;
import com.sun.source.doctree.EndElementTree;
import com.sun.source.doctree.InheritDocTree;
import com.sun.source.doctree.LinkTree;
import com.sun.source.doctree.LiteralTree;
import com.sun.source.doctree.ParamTree;
import com.sun.source.doctree.StartElementTree;
import com.sun.source.doctree.TextTree;
import com.sun.source.doctree.UnknownBlockTagTree;
import com.sun.source.util.DocTrees;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.lang.model.AnnotatedConstruct;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.AnnotationValue;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.RecordComponentElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.ElementFilter;
import javax.lang.model.util.Elements;

/**
 * Builds the {@link ApiModel} from the Java declarations and their Javadoc. Annotations are matched by simple name, so
 * the builder needs none of the API's classes.
 *
 * <p>Only the declarations shape the model. The {@code @cc-r.*} tags are collected as backend overrides
 * ({@link Doc#overrides()}) and never read here.
 */
public final class ModelBuilder {
    /** The prefix of the TypeScript backend's override tags. */
    private static final String OVERRIDE_PREFIX = "cc-r.";
    /** Reasons the backends require for an open object or a map with text keys ({@code @cc.open}, {@code @cc.map}). */
    private static final Set<String> REASON_TAGS = Set.of("cc.open", "cc.map");
    /** Parameters the runtime passes itself: no script argument. */
    private static final Set<String> CONTEXT_PARAMETERS = Set.of(
        "IComputerAccess", "IContext", "IComputerSystem", "IAPIEnvironment"
    );

    private final DocTrees docTrees;
    private final Elements elements;
    private final Map<String, RecordDef> records = new LinkedHashMap<>();
    private final Map<String, EnumDef> enums = new LinkedHashMap<>();
    private final Set<String> pendingRecords = new HashSet<>();

    public ModelBuilder(DocTrees docTrees, Elements elements) {
        this.docTrees = docTrees;
        this.elements = elements;
    }

    /** Build the model of the given types (the doclet's included types). */
    public ApiModel build(Collection<TypeElement> types) {
        var modules = new ArrayList<ModuleDef>();
        for (var type : types) {
            var module = module(type);
            if (module != null) modules.add(module);
        }
        // Records and enums the sources declare, also those no function uses: events, and shapes only an override
        // names. They are often nested in an API class.
        for (var type : types) {
            var nested = new ArrayList<TypeElement>();
            collectNestedTypes(type, nested);
            for (var element : nested) {
                if (element.getKind() == ElementKind.RECORD) record(element);
                else if (element.getKind() == ElementKind.ENUM) enumDef(element);
            }
        }
        return new ApiModel(List.copyOf(modules), Map.copyOf(records), Map.copyOf(enums));
    }

    // ── Modules and functions ───────────────────────────────────────────────────

    private ModuleDef module(TypeElement type) {
        var typeDoc = docTrees.getDocCommentTree(type);
        var id = blockTagText(typeDoc, "cc.module");
        if (id == null) return null;
        id = id.trim();

        var methods = new ArrayList<ExecutableElement>();
        collectScriptMethods(type, new HashSet<>(), methods);
        if (methods.isEmpty()) return null;

        ModuleDef.Kind kind;
        if (isAssignableTo(type, "IPeripheral")) {
            kind = ModuleDef.Kind.PERIPHERAL;
        } else if (isAssignableTo(type, "GenericPeripheral")) {
            kind = ModuleDef.Kind.PERIPHERAL_METHODS;
        } else if (id.matches("(internal/)?[a-z_]+")) {
            // Only a bare lowercase id (no dot, no bracket) names a require-able module, not a sub-handle like
            // `fs.ReadHandle`.
            kind = ModuleDef.Kind.MODULE;
        } else {
            kind = ModuleDef.Kind.OBJECT;
        }

        var functions = methods.stream().map(this::function).toList();
        return new ModuleDef(id, type.getSimpleName().toString(), kind, doc(typeDoc), functions, type);
    }

    /**
     * Collect every {@code @ScriptFunction} method of {@code type}, walking up its superclass chain and implemented
     * interfaces. {@code seen} holds the script names already taken; because the most derived type is visited first,
     * an override shadows the inherited declaration. Methods of one type that share a name are overloads of one script
     * function (#82): all of them are kept.
     */
    private void collectScriptMethods(TypeElement type, Set<String> seen, List<ExecutableElement> out) {
        var taken = new HashSet<String>();
        for (var method : ElementFilter.methodsIn(type.getEnclosedElements())) {
            var function = annotation(method.getAnnotationMirrors(), "ScriptFunction");
            if (function == null) continue;
            var names = new ArrayList<>(canonicalNames(method, function));
            languageNames(function).values().forEach(names::addAll);
            if (names.stream().anyMatch(seen::contains)) continue; // already provided by a more-derived type
            taken.addAll(names);
            out.add(method);
        }
        seen.addAll(taken);
        for (var supertype : supertypes(type)) collectScriptMethods(supertype, seen, out);
    }

    private FunctionDef function(ExecutableElement method) {
        var annotation = annotation(method.getAnnotationMirrors(), "ScriptFunction");
        var params = new ArrayList<ParamDef>();
        var parameters = method.getParameters();
        for (var index = 0; index < parameters.size(); index++) {
            var p = parameters.get(index);
            var javaName = p.getSimpleName().toString();
            var pType = p.asType();
            var simple = simpleName(pType);
            if (CONTEXT_PARAMETERS.contains(simple)) continue;
            if (simple.equals("IArguments")) {
                params.add(new ParamDef(javaName, "args", new Type.Opaque(simple), false, false, true, p));
                continue;
            }
            if (method.isVarArgs() && index == parameters.size() - 1 && pType instanceof ArrayType array) {
                params.add(new ParamDef(javaName, scriptParamName(javaName), constrained(p, typeOf(array.getComponentType())),
                    false, false, true, p));
                continue;
            }
            var optional = simple.equals("Optional");
            var type = optional && pType instanceof DeclaredType dt && !dt.getTypeArguments().isEmpty()
                ? typeOf(dt.getTypeArguments().get(0)) : typeOf(pType);
            if (type instanceof Type.Optional) optional = true;
            type = unwrapOptional(type);
            if (hasAnnotation(p.getAnnotationMirrors(), "Index")) type = indexed(type);
            params.add(new ParamDef(javaName, scriptParamName(javaName), constrained(p, type), optional,
                hasAnnotation(p.getAnnotationMirrors(), "Skippable"), false, p));
        }
        return new FunctionDef(
            canonicalNames(method, annotation), languageNames(annotation), methodDoc(method), List.copyOf(params),
            hasAnnotation(method.getAnnotationMirrors(), "Index") ? indexed(typeOf(method.getReturnType())) : typeOf(method.getReturnType()),
            isNullable(method), simpleName(method.getReturnType()).equals("Outcome"), method
        );
    }

    private static Type unwrapOptional(Type type) {
        return type instanceof Type.Optional optional ? optional.value() : type;
    }

    /** The canonical names of a script function: {@code @ScriptFunction(value)}, else the Java name. */
    private static List<String> canonicalNames(ExecutableElement method, AnnotationMirror function) {
        for (var entry : function.getElementValues().entrySet()) {
            if (!entry.getKey().getSimpleName().contentEquals("value")) continue;
            var names = new ArrayList<String>();
            collectStrings(entry.getValue().getValue(), names);
            if (!names.isEmpty()) return List.copyOf(names);
        }
        return List.of(method.getSimpleName().toString());
    }

    /** The names of {@code @ScriptFunction(names = @ScriptName(language = …, value = …))}, by language. */
    private static Map<String, List<String>> languageNames(AnnotationMirror function) {
        var out = new LinkedHashMap<String, List<String>>();
        for (var entry : function.getElementValues().entrySet()) {
            if (!entry.getKey().getSimpleName().contentEquals("names")) continue;
            if (!(entry.getValue().getValue() instanceof List<?> overrides)) continue;
            for (var item : overrides) {
                if (!(item instanceof AnnotationValue av) || !(av.getValue() instanceof AnnotationMirror name)) continue;
                String language = null;
                var names = new ArrayList<String>();
                for (var member : name.getElementValues().entrySet()) {
                    if (member.getKey().getSimpleName().contentEquals("language")) language = (String) member.getValue().getValue();
                    if (member.getKey().getSimpleName().contentEquals("value")) collectStrings(member.getValue().getValue(), names);
                }
                if (language != null && !names.isEmpty()) out.putIfAbsent(language, List.copyOf(names));
            }
        }
        return out;
    }

    /**
     * The script-facing name of a Java parameter. Upstream names a raw argument {@code fooArg} / {@code fooA} when the
     * method body validates it into a local {@code foo}; scripts should just see {@code foo}.
     */
    private static String scriptParamName(String name) {
        if (name.length() > 4 && name.endsWith("Arg")) return name.substring(0, name.length() - 3);
        if (name.length() > 2 && name.endsWith("A") && Character.isLowerCase(name.charAt(name.length() - 2))) {
            return name.substring(0, name.length() - 1);
        }
        return name;
    }

    // ── Records and enums ───────────────────────────────────────────────────────

    private void record(TypeElement rec) {
        var key = rec.getQualifiedName().toString();
        if (records.containsKey(key) || !pendingRecords.add(key)) return;

        var doc = docTrees.getDocCommentTree(rec);
        var componentDocs = new HashMap<String, String>();
        if (doc != null) {
            for (var tag : doc.getBlockTags()) {
                if (tag instanceof ParamTree param && !param.isTypeParameter()) {
                    var text = links(flatten(param.getDescription())).replace("*/", "*\\/");
                    if (!text.isEmpty()) componentDocs.put(param.getName().getName().toString(), text);
                }
            }
        }
        var components = new ArrayList<RecordDef.Component>();
        for (var comp : rec.getRecordComponents()) {
            var name = comp.getSimpleName().toString();
            components.add(new RecordDef.Component(
                name, constrained(comp, hasAnnotation(comp.getAnnotationMirrors(), "Index") ? indexed(typeOf(comp.asType())) : typeOf(comp.asType())),
                isNullableComponent(comp), componentDocs.get(name), comp
            ));
        }
        var varargs = ElementFilter.constructorsIn(rec.getEnclosedElements()).stream()
            .anyMatch(c -> c.isVarArgs() && c.getParameters().size() == components.size());
        records.put(key, new RecordDef(
            rec.getSimpleName().toString(), doc(doc), hasAnnotation(rec.getAnnotationMirrors(), "ScriptOptions"),
            List.copyOf(components), eventName(rec), varargs, rec, hasAnnotation(rec.getAnnotationMirrors(), "OpenFields")
        ));
        pendingRecords.remove(key);
    }

    private void enumDef(TypeElement en) {
        var key = en.getQualifiedName().toString();
        if (enums.containsKey(key)) return;
        var values = new ArrayList<String>();
        for (var c : en.getEnclosedElements()) {
            if (c.getKind() == ElementKind.ENUM_CONSTANT) values.add(c.getSimpleName().toString().toLowerCase(Locale.ROOT));
        }
        enums.put(key, new EnumDef(en.getSimpleName().toString(), doc(docTrees.getDocCommentTree(en)), List.copyOf(values)));
    }

    /** The name from a record's {@code @Event("…")} annotation, or {@code null} if absent. */
    private static String eventName(TypeElement type) {
        var event = annotation(type.getAnnotationMirrors(), "Event");
        if (event == null) return null;
        for (var entry : event.getElementValues().entrySet()) {
            if (entry.getKey().getSimpleName().contentEquals("value")) return entry.getValue().getValue().toString();
        }
        return null;
    }

    // ── Types ───────────────────────────────────────────────────────────────────

    private Type typeOf(TypeMirror t) {
        var type = plainTypeOf(t);
        return hasAnnotation(t.getAnnotationMirrors(), "Index") ? indexed(type) : type;
    }

    /** An index or position ({@code @Index}): counted from the language's base. */
    private static Type indexed(Type type) {
        return type instanceof Type.Indexed || type instanceof Type.Optional ? type : new Type.Indexed(type);
    }

    private Type plainTypeOf(TypeMirror t) {
        return switch (t.getKind()) {
            case BOOLEAN -> Type.BOOLEAN;
            case INT, LONG, SHORT, BYTE, DOUBLE, FLOAT, CHAR -> Type.NUMBER;
            case VOID, NONE -> Type.NOTHING;
            case ARRAY -> {
                var component = ((ArrayType) t).getComponentType();
                yield component.getKind() == TypeKind.BYTE ? Type.BYTES : new Type.ListOf(typeOf(component));
            }
            case DECLARED -> declared((DeclaredType) t);
            default -> new Type.Opaque(t.toString());
        };
    }

    private Type declared(DeclaredType d) {
        var element = (TypeElement) d.asElement();
        var simple = element.getSimpleName().toString();
        var args = d.getTypeArguments();
        return switch (simple) {
            case "Boolean" -> Type.BOOLEAN;
            case "Integer", "Long", "Short", "Byte", "Double", "Float", "Number" -> Type.NUMBER;
            case "String", "CharSequence" -> Type.TEXT;
            case "List", "Collection", "Iterable" -> new Type.ListOf(argument(args, 0, simple));
            case "Set" -> new Type.SetOf(argument(args, 0, simple));
            case "Map" -> args.size() == 2
                ? new Type.MapOf(typeOf(args.get(0)), typeOf(args.get(1)))
                : new Type.MapOf(Type.TEXT, new Type.Opaque(simple));
            case "Optional" -> new Type.Optional(argument(args, 0, simple));
            // A coerced argument is its value; an Outcome (D9) is its value too: "nothing to do" is a value, a failure
            // throws.
            case "Coerced", "Outcome" -> argument(args, 0, simple);
            // A record's fields plus the ones other mods add: the record's (open) interface.
            case "Detail" -> argument(args, 0, simple);
            case "ScriptObject" -> args.size() == 2
                ? new Type.ObjectOf(constrained(args.get(0), typeOf(args.get(0))), typeOf(args.get(1)))
                : new Type.ObjectOf(Type.TEXT, Type.ANY);
            case "ScriptValue", "Object" -> Type.ANY;
            case "MethodResult" -> new Type.Opaque(simple);
            case "ByteBuffer" -> Type.BYTES;
            case "ScriptCallback" -> new Type.Callback(argument(args, 0, simple));
            default -> {
                var union = union(element);
                if (union != null) yield union;
                if (element.getKind() == ElementKind.RECORD) record(element);
                else if (element.getKind() == ElementKind.ENUM) enumDef(element);
                yield new Type.Named(simple, element.getQualifiedName().toString());
            }
        };
    }

    private Type argument(List<? extends TypeMirror> args, int index, String owner) {
        return args.size() > index ? typeOf(args.get(index)) : new Type.Opaque(owner);
    }

    /**
     * A union (#82): a sealed interface of records is the union of its variants. A {@code @Wraps} record is its one
     * component's type, any other record an object.
     *
     * @return The union, or {@code null} if {@code el} is no union.
     */
    private Type union(TypeElement el) {
        if (el.getKind() != ElementKind.INTERFACE || !el.getModifiers().contains(Modifier.SEALED)) return null;
        var variants = new ArrayList<Type>();
        for (var permitted : el.getPermittedSubclasses()) {
            if (!(permitted instanceof DeclaredType pd) || pd.asElement().getKind() != ElementKind.RECORD) return null;
            var rec = (TypeElement) pd.asElement();
            if (hasAnnotation(rec.getAnnotationMirrors(), "Wraps") && rec.getRecordComponents().size() == 1) {
                var component = rec.getRecordComponents().get(0);
                variants.add(constrained(component, typeOf(component.asType())));
            } else {
                record(rec);
                variants.add(new Type.Named(rec.getSimpleName().toString(), rec.getQualifiedName().toString()));
            }
        }
        return new Type.Union(el.getSimpleName().toString(), List.copyOf(variants));
    }

    /** A text type narrowed by {@code @OneOf} on the element (a parameter or record component) to its values. */
    private static Type constrained(AnnotatedConstruct element, Type type) {
        if (!type.equals(Type.TEXT)) return type;
        var oneOf = annotation(element.getAnnotationMirrors(), "OneOf");
        if (oneOf == null) return type;
        var values = new ArrayList<String>();
        for (var entry : oneOf.getElementValues().entrySet()) {
            if (entry.getKey().getSimpleName().contentEquals("value")) collectStrings(entry.getValue().getValue(), values);
        }
        return values.isEmpty() ? type : new Type.Literals(List.copyOf(values));
    }

    // ── Documentation ───────────────────────────────────────────────────────────

    /**
     * The documentation of a method, falling back to the methods it overrides (so {@code {@inheritDoc}} and inherited
     * tags work).
     */
    private Doc methodDoc(ExecutableElement method) {
        var chain = new ArrayList<DocCommentTree>();
        chain.add(docTrees.getDocCommentTree(method));
        var owner = (TypeElement) method.getEnclosingElement();
        var seen = new HashSet<TypeElement>();
        var queue = new ArrayDeque<>(supertypes(owner));
        while (!queue.isEmpty()) {
            var type = queue.removeFirst();
            if (!seen.add(type)) continue;
            for (var candidate : ElementFilter.methodsIn(type.getEnclosedElements())) {
                if (candidate.getSimpleName().equals(method.getSimpleName()) && elements.overrides(method, candidate, owner)) {
                    chain.add(docTrees.getDocCommentTree(candidate));
                }
            }
            queue.addAll(supertypes(type));
        }
        return doc(chain);
    }

    private Doc doc(DocCommentTree doc) {
        return doc(doc == null ? List.of() : List.of(doc));
    }

    /**
     * The documentation from a chain of doc comments, most derived first: the first summary and text there are, and
     * each override tag from the first comment that has it.
     */
    private Doc doc(List<DocCommentTree> chain) {
        String summary = null;
        String text = "";
        var overrides = new LinkedHashMap<String, List<String>>();
        for (var doc : chain) {
            if (doc == null) continue;
            if (summary == null) summary = firstSentence(doc);
            if (text.isEmpty()) text = fullText(doc);
            var tags = new LinkedHashMap<String, List<String>>();
            for (var tag : doc.getBlockTags()) {
                if (tag instanceof UnknownBlockTagTree u && (u.getTagName().startsWith(OVERRIDE_PREFIX) || REASON_TAGS.contains(u.getTagName()))) {
                    tags.computeIfAbsent(u.getTagName(), k -> new ArrayList<>()).add(tagValue(u.getContent()));
                }
            }
            tags.forEach((name, values) -> overrides.putIfAbsent(name, List.copyOf(values)));
        }
        return summary == null && text.isEmpty() && overrides.isEmpty() ? Doc.EMPTY : new Doc(summary, text, Map.copyOf(overrides));
    }

    /** First sentence of a doc comment, flattened to one line. */
    private static String firstSentence(DocCommentTree doc) {
        var text = links(flatten(doc.getFirstSentence())).replace("*/", "*\\/").trim();
        return text.isEmpty() ? null : text;
    }

    /** The whole description of a doc comment: its paragraphs ({@code <p>}) separated by blank lines. */
    private static String fullText(DocCommentTree doc) {
        var paragraphs = new ArrayList<String>();
        var current = new ArrayList<DocTree>();
        for (var tree : doc.getFullBody()) {
            if (tree instanceof StartElementTree start && start.getName().contentEquals("p")) {
                paragraphs.add(links(flatten(current)));
                current.clear();
            } else if (!(tree instanceof EndElementTree end && end.getName().contentEquals("p"))) {
                current.add(tree);
            }
        }
        paragraphs.add(links(flatten(current)));
        return String.join("\n\n", paragraphs.stream().filter(p -> !p.isEmpty()).toList());
    }

    /** Upstream (illuaminate) reference links: {@code [label][`ref`]} → label, {@code [`ref`]} → ref. */
    private static String links(String text) {
        return text.replaceAll("\\[([^\\[\\]]+)]\\[`[^`]*`]", "$1").replaceAll("\\[`([^`]+)`]", "$1");
    }

    /** The text content of the first {@code @<name>} block tag. */
    private static String blockTagText(DocCommentTree doc, String tagName) {
        if (doc == null) return null;
        for (var tag : doc.getBlockTags()) {
            if (tag instanceof UnknownBlockTagTree u && u.getTagName().equals(tagName)) return tagValue(u.getContent());
        }
        return null;
    }

    /**
     * Extract a single-line type/parameter value from a block tag's content: only the first line is taken (so a
     * following {@code <pre>} example or prose isn't slurped in), {@code {@code …}} is unwrapped, and a stray trailing
     * {@code ;} / {@code ,} is dropped.
     */
    private static String tagValue(List<? extends DocTree> content) {
        var sb = new StringBuilder();
        for (var tree : content) {
            if (tree instanceof LiteralTree lit) {
                sb.append(lit.getBody().getBody());
            } else if (tree instanceof TextTree txt) {
                var s = txt.getBody();
                var nl = s.indexOf('\n');
                if (nl >= 0) {
                    sb.append(s, 0, nl);
                    break;
                }
                sb.append(s);
            } else {
                break; // an HTML element (e.g. <pre>) or inline tag — not part of the value
            }
        }
        return sb.toString().replaceAll("\\s+", " ").trim().replaceAll("[;,.]\\s*$", "");
    }

    /**
     * Flatten doc trees to text. {@code {@code …}} / {@code {@literal …}} bodies are taken verbatim, so types with
     * {@code <>}, {@code |} or {@code =>} survive javadoc's HTML handling.
     */
    private static String flatten(List<? extends DocTree> trees) {
        var sb = new StringBuilder();
        for (var tree : trees) {
            if (tree instanceof LiteralTree lit) {
                sb.append(lit.getBody().getBody());
            } else if (tree instanceof LinkTree link) {
                // `{@link Foo#bar() label}` reads as its label; a bare `{@link Foo#bar}` as `Foo.bar`/`bar`.
                var label = flatten(link.getLabel());
                if (label.isEmpty()) {
                    label = link.getReference().getSignature().replaceAll("\\(.*\\)", "");
                    if (label.startsWith("#")) label = label.substring(1);
                    label = label.replace('#', '.');
                }
                sb.append(label);
            } else if (tree instanceof TextTree text) {
                // toString() would print non-ASCII characters as Java unicode escapes.
                sb.append(text.getBody());
            } else if (!(tree instanceof InheritDocTree)) {
                // {@inheritDoc} is resolved by the doc chain, which falls back to the overridden method.
                sb.append(tree);
            }
        }
        return sb.toString().replaceAll("\\s+", " ").trim();
    }

    // ── Element helpers ─────────────────────────────────────────────────────────

    /** A type and every type nested within it (transitively). */
    private static void collectNestedTypes(TypeElement type, List<TypeElement> out) {
        out.add(type);
        for (var nested : ElementFilter.typesIn(type.getEnclosedElements())) collectNestedTypes(nested, out);
    }

    /** The directly-extended class (unless {@code Object}/{@code Record}) and implemented interfaces, as elements. */
    private static List<TypeElement> supertypes(TypeElement type) {
        var out = new ArrayList<TypeElement>();
        var sup = type.getSuperclass();
        if (sup instanceof DeclaredType d && d.asElement() instanceof TypeElement se
            && !se.getQualifiedName().contentEquals("java.lang.Object")
            && !se.getQualifiedName().contentEquals("java.lang.Record")) {
            out.add(se);
        }
        for (var iface : type.getInterfaces()) {
            if (iface instanceof DeclaredType d && d.asElement() instanceof TypeElement ie) out.add(ie);
        }
        return out;
    }

    /** Whether {@code type} is, extends, or implements (transitively) a type with the given simple name. */
    private static boolean isAssignableTo(TypeElement type, String simple) {
        if (type.getSimpleName().contentEquals(simple)) return true;
        for (var supertype : supertypes(type)) {
            if (isAssignableTo(supertype, simple)) return true;
        }
        return false;
    }

    private static void collectStrings(Object value, List<String> into) {
        if (value instanceof String s) {
            into.add(s);
        } else if (value instanceof List<?> list) {
            for (var item : list) {
                if (item instanceof AnnotationValue av) collectStrings(av.getValue(), into);
            }
        }
    }

    /** Whether a record component is {@code @Nullable} (annotation on the component or its type). */
    private static boolean isNullableComponent(RecordComponentElement comp) {
        return hasAnnotation(comp.getAnnotationMirrors(), "Nullable")
            || hasAnnotation(comp.asType().getAnnotationMirrors(), "Nullable");
    }

    private static boolean isNullable(ExecutableElement method) {
        return hasAnnotation(method.getAnnotationMirrors(), "Nullable")
            || hasAnnotation(method.getReturnType().getAnnotationMirrors(), "Nullable");
    }

    private static AnnotationMirror annotation(List<? extends AnnotationMirror> annotations, String simple) {
        for (var am : annotations) {
            if (simpleName(am.getAnnotationType()).equals(simple)) return am;
        }
        return null;
    }

    private static boolean hasAnnotation(List<? extends AnnotationMirror> annotations, String simple) {
        return annotation(annotations, simple) != null;
    }

    private static String simpleName(TypeMirror t) {
        return t instanceof DeclaredType d ? ((TypeElement) d.asElement()).getSimpleName().toString() : t.toString();
    }
}
