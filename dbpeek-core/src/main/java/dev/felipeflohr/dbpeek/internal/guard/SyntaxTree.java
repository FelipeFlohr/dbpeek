package dev.felipeflohr.dbpeek.internal.guard;

import org.jspecify.annotations.Nullable;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

final class SyntaxTree {

    private static final String PARSER_PACKAGE = "net.sf.jsqlparser";
    private static final String PARSER_INTERNALS_PACKAGE = PARSER_PACKAGE + ".parser";

    private final List<Object> nodes = new ArrayList<>();
    private final Set<String> uninspectable = new TreeSet<>();
    private final Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Deque<Object> pending = new ArrayDeque<>();

    private SyntaxTree() {
    }

    static SyntaxTree of(Object root) {
        SyntaxTree tree = new SyntaxTree();
        tree.walk(root);
        return tree;
    }

    List<Object> nodes() {
        return List.copyOf(nodes);
    }

    List<String> uninspectable() {
        return List.copyOf(uninspectable);
    }

    private void walk(Object root) {
        pending.push(root);
        while (!pending.isEmpty()) {
            Object next = pending.pop();
            if (seen.add(next)) {
                expand(next);
            }
        }
    }

    private void expand(Object value) {
        if (isPlainValue(value) || isParserInternal(value)) {
            return;
        }
        if (value instanceof Collection<?> collection) {
            collection.forEach(this::enqueue);
        } else if (value instanceof Map<?, ?> map) {
            map.forEach((key, entry) -> {
                enqueue(key);
                enqueue(entry);
            });
        } else if (value instanceof Map.Entry<?, ?> entry) {
            enqueue(entry.getKey());
            enqueue(entry.getValue());
        } else if (value instanceof Optional<?> optional) {
            optional.ifPresent(this::enqueue);
        } else if (value.getClass().isArray()) {
            expandArray(value);
        } else if (isSyntaxNode(value)) {
            nodes.add(value);
            expandFields(value);
        } else {
            uninspectable.add(value.getClass().getName());
        }
    }

    private void expandArray(Object array) {
        if (array.getClass().getComponentType().isPrimitive()) {
            return;
        }
        for (int index = 0; index < Array.getLength(array); index++) {
            enqueue(Array.get(array, index));
        }
    }

    private void expandFields(Object node) {
        for (Class<?> type = node.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers()) && !field.getType().isPrimitive()) {
                    enqueue(read(field, node));
                }
            }
        }
    }

    private @Nullable Object read(Field field, Object node) {
        if (!field.trySetAccessible()) {
            uninspectable.add(field.getDeclaringClass().getName() + "." + field.getName());
            return null;
        }
        try {
            return field.get(node);
        } catch (IllegalAccessException e) {
            uninspectable.add(field.getDeclaringClass().getName() + "." + field.getName());
            return null;
        }
    }

    private void enqueue(@Nullable Object value) {
        if (value != null) {
            pending.push(value);
        }
    }

    private static boolean isPlainValue(Object value) {
        return value instanceof CharSequence || value instanceof Number || value instanceof Boolean
                || value instanceof Character || value instanceof Enum<?>;
    }

    private static boolean isParserInternal(Object value) {
        return value.getClass().getPackageName().equals(PARSER_INTERNALS_PACKAGE);
    }

    private static boolean isSyntaxNode(Object value) {
        String packageName = value.getClass().getPackageName();
        return packageName.equals(PARSER_PACKAGE) || packageName.startsWith(PARSER_PACKAGE + ".");
    }
}
