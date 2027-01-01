package com.genecore.extension;

import com.genecore.api.AddonDescriptor;
import com.genecore.api.ApiVersion;
import com.genecore.api.Diagnostic;
import com.genecore.api.GeneCoreAddon;
import com.genecore.extension.ExtensionPlatform;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public final class DependencyResolver {
    private DependencyResolver() {
    }

    public static Resolution resolve(Map<String, Node> pending, ApiVersion host) {
        ArrayList<String> orderedIds = new ArrayList<String>(new TreeMap<String, Node>(pending).keySet());
        LinkedHashMap<String, List<Diagnostic>> diagnostics = new LinkedHashMap<String, List<Diagnostic>>();
        LinkedHashSet<String> blocked = new LinkedHashSet<String>();
        ArrayList<String> stack = new ArrayList<String>();
        ArrayList<String> order = new ArrayList<String>();
        LinkedHashMap<String, Integer> state = new LinkedHashMap<String, Integer>();
        for (String string : orderedIds) {
            Node node = pending.get(string);
            AddonDescriptor descriptor = node.descriptor();
            if (!ExtensionPlatform.isValidAddonId(string)) {
                DependencyResolver.add(diagnostics, string, Diagnostic.error("INVALID_ADDON_ID", string, "invalid addon id: " + string));
                blocked.add(string);
                continue;
            }
            if (ApiVersion.parseOrNull(descriptor.version()) == null) {
                DependencyResolver.add(diagnostics, string, Diagnostic.error("INVALID_ADDON_VERSION", string, "addon version is not semantic (major.minor.patch): " + descriptor.version()));
                blocked.add(string);
                continue;
            }
            if (descriptor.apiCompatibleWith(host)) continue;
            DependencyResolver.add(diagnostics, string, Diagnostic.error("API_INCOMPATIBLE", string, "addon requires API [" + descriptor.minApiVersion() + ", " + (descriptor.maxApiVersion().isBlank() ? host.toString() : descriptor.maxApiVersion()) + "] but host provides " + String.valueOf(host)));
            blocked.add(string);
        }
        for (String string : orderedIds) {
            if (blocked.contains(string) && state.containsKey(string)) continue;
            DependencyResolver.visit(string, pending, host, state, stack, order, blocked, diagnostics);
        }
        LinkedHashSet<String> visited = new LinkedHashSet<String>();
        for (String id : orderedIds) {
            if (blocked.contains(id) || !order.contains(id)) continue;
            visited.add(id);
        }
        LinkedHashSet<String> linkedHashSet = new LinkedHashSet<String>();
        for (String id : orderedIds) {
            if (visited.contains(id)) continue;
            linkedHashSet.add(id);
        }
        return new Resolution(order, linkedHashSet, diagnostics);
    }

    private static boolean visit(String id, Map<String, Node> pending, ApiVersion host, Map<String, Integer> state, List<String> stack, List<String> order, Set<String> blocked, Map<String, List<Diagnostic>> diagnostics) {
        if (blocked.contains(id)) {
            return false;
        }
        Integer currentState = state.get(id);
        if (currentState != null && currentState == 2) {
            return true;
        }
        if (currentState != null && currentState == 1) {
            int start = stack.indexOf(id);
            List<String> cycle = start >= 0 ? new ArrayList<String>(stack.subList(start, stack.size())) : new ArrayList<String>(List.of(id));
            cycle.add(id);
            for (String string : cycle) {
                blocked.add(string);
            }
            DependencyResolver.add(diagnostics, id, Diagnostic.error("DEPENDENCY_CYCLE", id, "circular addon dependency: " + String.join((CharSequence)" -> ", cycle)));
            return false;
        }
        Node node = pending.get(id);
        if (node == null) {
            return false;
        }
        state.put(id, 1);
        stack.add(id);
        boolean ok = true;
        ArrayList<AddonDescriptor.Dependency> dependencies = new ArrayList<AddonDescriptor.Dependency>(node.descriptor().dependencies());
        dependencies.sort((a, b) -> a.id().compareTo(b.id()));
        for (AddonDescriptor.Dependency dependency : dependencies) {
            if (dependency.id().equals(id)) {
                DependencyResolver.add(diagnostics, id, Diagnostic.error("DEPENDENCY_CYCLE", id, "addon depends on itself: " + id));
                blocked.add(id);
                ok = false;
                continue;
            }
            if (dependency.id().equals("genecore")) {
                if (dependency.satisfiedBy("1.0.0")) continue;
                DependencyResolver.add(diagnostics, id, Diagnostic.error("HOST_VERSION_MISMATCH", id, "host GeneCore 1.0.0 does not satisfy required range [" + DependencyResolver.range(dependency) + "]"));
                blocked.add(id);
                ok = false;
                continue;
            }
            Node target = pending.get(dependency.id());
            if (target == null) {
                DependencyResolver.add(diagnostics, id, Diagnostic.error("DEPENDENCY_MISSING", id, "missing dependency " + dependency.id() + (String)(dependency.minVersion().isEmpty() ? "" : " [" + DependencyResolver.range(dependency) + "]")));
                blocked.add(id);
                ok = false;
                continue;
            }
            if (!dependency.satisfiedBy(target.descriptor().version())) {
                DependencyResolver.add(diagnostics, id, Diagnostic.error("DEPENDENCY_VERSION", id, "dependency " + dependency.id() + " " + target.descriptor().version() + " does not satisfy required range [" + DependencyResolver.range(dependency) + "]"));
                blocked.add(id);
                ok = false;
                continue;
            }
            if (DependencyResolver.visit(dependency.id(), pending, host, state, stack, order, blocked, diagnostics)) continue;
            DependencyResolver.add(diagnostics, id, Diagnostic.error("DEPENDENCY_UNAVAILABLE", id, "dependency " + dependency.id() + " was rejected; addon cannot load"));
            blocked.add(id);
            ok = false;
        }
        stack.remove(stack.size() - 1);
        state.put(id, 2);
        if (!ok) {
            blocked.add(id);
            return false;
        }
        order.add(id);
        return true;
    }

    private static String range(AddonDescriptor.Dependency dependency) {
        String min = dependency.minVersion().isEmpty() ? "0.0.0" : dependency.minVersion();
        String max = dependency.maxVersion().isEmpty() ? "*" : dependency.maxVersion();
        return min + " .. " + max;
    }

    private static void add(Map<String, List<Diagnostic>> diagnostics, String source, Diagnostic diagnostic) {
        diagnostics.computeIfAbsent(source, ignored -> new ArrayList()).add(diagnostic);
    }

    public record Node(AddonDescriptor descriptor, GeneCoreAddon addon) {
    }

    public record Resolution(List<String> order, Set<String> rejected, Map<String, List<Diagnostic>> diagnostics) {
        public Resolution {
            order = List.copyOf(order);
            rejected = Set.copyOf(rejected);
            diagnostics = Map.copyOf(diagnostics);
        }
    }
}

