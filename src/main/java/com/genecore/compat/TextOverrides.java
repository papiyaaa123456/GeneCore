package com.genecore.compat;

import com.genecore.extension.ExtensionHooks;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;

/**
 * Runtime description override helper. Addons can override any translation key through
 * {@code ExtensionOverrides.description(key, text)}; tooltips (via ItemTooltipEvent), the guide
 * screen, the embryo editor, machine titles and any integration code calling this helper see the
 * replacement immediately without a resource reload. Static UI labels that bypass these paths can
 * still be overridden with normal {@code assets/genecore/lang/*.json} resources.
 */
public final class TextOverrides {
    private TextOverrides() {
    }

    public static MutableComponent component(String key, Object... args) {
        String override = key == null ? null : ExtensionHooks.descriptionOrNull(key);
        if (override != null) {
            return literalFormatted(override, args);
        }
        return Component.translatable(key, args);
    }

    public static String string(String key, Object... args) {
        return component(key, args).getString();
    }

    /** Recursively rewrites a component tree, replacing translated keys that have overrides. */
    public static Component resolve(Component component) {
        if (component == null) {
            return null;
        }
        if (component.getContents() instanceof TranslatableContents translatable) {
            String override = ExtensionHooks.descriptionOrNull(translatable.getKey());
            if (override != null) {
                MutableComponent replacement = literalFormatted(override, translatable.getArgs());
                replacement.setStyle(component.getStyle());
                for (Component sibling : component.getSiblings()) {
                    replacement.append(resolve(sibling));
                }
                return replacement;
            }
        }
        if (component.getSiblings().isEmpty()) {
            return component;
        }
        MutableComponent copy = component.plainCopy();
        for (Component sibling : component.getSiblings()) {
            copy.append(resolve(sibling));
        }
        return copy;
    }

    /** In-place rewrite for tooltip lists. */
    public static void resolveAll(List<Component> components) {
        if (components == null) {
            return;
        }
        for (int i = 0; i < components.size(); i++) {
            components.set(i, resolve(components.get(i)));
        }
    }

    private static MutableComponent literalFormatted(String template, Object[] args) {
        return Component.literal(format(template == null ? "" : template, args));
    }

    private static String format(String template, Object[] args) {
        if (args == null || args.length == 0) {
            return template;
        }
        String out = template;
        for (Object arg : args) {
            int index = out.indexOf("%s");
            if (index < 0) {
                break;
            }
            String value = arg instanceof Component component ? component.getString() : String.valueOf(arg);
            out = out.substring(0, index) + value + out.substring(index + 2);
        }
        return out;
    }
}
