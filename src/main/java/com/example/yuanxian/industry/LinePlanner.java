package com.example.yuanxian.industry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Pure batch expansion. All lines in a request draw on the same virtual stock, including co-products. */
public final class LinePlanner {
    public enum Route {
        AUTO("按库存"), DEEP("全工序"), WASH("浮选增产"), SAND("精砂直投"), MANUAL("只做本步");
        public final String label;
        Route(String label) { this.label = label; }
    }
    public record Request(IndustrialRecipe recipe, int amount) {
        public Request {
            if (recipe == null || amount <= 0 || amount > 4096) throw new IllegalArgumentException("Invalid work order");
        }
    }
    public record Plan(Map<IndustrialRecipe,Integer> batches, Map<String,Integer> missing,
                       Map<String,Integer> surplus, Map<String,Integer> supplied) {
        public int energy() {
            int total = 0;
            for (var entry : batches.entrySet()) {
                var step = entry.getKey();
                total = Math.addExact(total, Math.multiplyExact(step.seconds() * step.watts(), entry.getValue()));
            }
            return total;
        }
    }

    private final Map<String,List<IndustrialRecipe>> producers = new LinkedHashMap<>();

    public LinePlanner(List<IndustrialRecipe> book) {
        for (var step : book) {
            for (String id : step.outputs().keySet()) {
                // Empty containers and spent coolant are returns, never a reason to order another main product.
                if (!id.equals(step.product()) && (id.startsWith("minecraft:") || id.equals(IndustryRules.WARM))) continue;
                producers.computeIfAbsent(id, ignored -> new ArrayList<>()).add(step);
            }
        }
    }

    public List<IndustrialRecipe> producers(String id) {
        return List.copyOf(producers.getOrDefault(id, List.of()));
    }

    public Plan plan(List<Request> orders, Map<String,Integer> inventory, Route route) {
        int realm = orders.stream().mapToInt(order -> order.recipe().realm()).max().orElse(0);
        boolean recycle = producers(IndustryRules.COLD).stream().anyMatch(r -> r.route().equals("return") && r.realm() <= realm);
        return plan(orders, inventory, route, recycle);
    }

    Plan plan(List<Request> orders, Map<String,Integer> inventory, Route route, boolean recycle) {
        var state = new Expansion(inventory, route, recycle);
        for (var order : orders) {
            var recipe = order.recipe();
            state.make(recipe, Math.ceilDiv(order.amount(), recipe.count()));
            state.take(recipe.product(), order.amount());
        }
        // Unused customer inventory is not a by-product of the order.
        state.original.forEach((key, count) -> state.stock.computeIfPresent(key, (k,n) -> n - count));
        state.stock.values().removeIf(v -> v <= 0);
        return new Plan(Collections.unmodifiableMap(state.batches), Collections.unmodifiableMap(state.missing),
                Collections.unmodifiableMap(state.stock), Collections.unmodifiableMap(state.supplied));
    }

    private final class Expansion {
        private final Map<String,Integer> supplied = new LinkedHashMap<>();
        private final Map<String,Integer> original;
        private final Route route;
        private final boolean recycle;
        private final Map<String,Integer> stock;
        private final Set<String> visiting = new HashSet<>();
        private final Map<IndustrialRecipe,Integer> batches = new LinkedHashMap<>();
        private final Map<String,Integer> missing = new LinkedHashMap<>();

        Expansion(Map<String,Integer> inventory, Route route, boolean recycle) {
            this.recycle = recycle;
            original = new LinkedHashMap<>(inventory);
            this.stock = new LinkedHashMap<>(inventory);
            this.route = route;
        }

        int available(String id) { return Math.max(0, stock.getOrDefault(id, 0)); }
        int take(String id, int count) {
            int used = Math.min(available(id), count);
            if (used > 0) stock.put(id, available(id) - used);
            return count - used;
        }

        IndustrialRecipe choose(String id) {
            if (route == Route.MANUAL) return null;
            var choices = producers.get(id);
            if (choices == null) return null;
            IndustrialRecipe best = null;
            int bestScore = Integer.MIN_VALUE;
            for (var candidate : choices) {
                if (visiting.contains(candidate.id())) continue;
                if (candidate.route().equals("return")) {
                    if (recycle && available(IndustryRules.WARM) > 0) return candidate;
                    continue;
                }
                boolean ready = candidate.inputs().entrySet().stream()
                        .allMatch(e -> available(e.getKey()) >= e.getValue());
                int score = switch (candidate.route()) {
                    case "sand" -> route == Route.SAND || route == Route.WASH && candidate.station().equals("blast") ? 8 : -2;
                    case "direct" -> route == Route.AUTO ? 3 : -1;
                    case "substitute", "core" -> -1;
                    default -> 1;
                };
                if (ready && route == Route.AUTO) score += 16;
                if (score > bestScore) {
                    best = candidate;
                    bestScore = score;
                }
            }
            return best;
        }

        void need(String id, int units) {
            int left = take(id, units);
            int used = Math.min(units - left, original.getOrDefault(id, 0));
            if (used > 0) {
                supplied.merge(id, used, Math::addExact);
                original.put(id, original.get(id)-used);
            }
            while (left > 0) {
                var recipe = choose(id);
                if (recipe == null) {
                    missing.merge(id, left, Math::addExact);
                    return;
                }
                int count = Math.ceilDiv(left, recipe.outputs().get(id));
                if (recipe.route().equals("return")) count = Math.min(count, available(IndustryRules.WARM));
                make(recipe, count);
                int next = take(id, left);
                if (next >= left) throw new IllegalStateException("Unproductive step " + recipe.id());
                left = next;
            }
        }

        void make(IndustrialRecipe step, int count) {
            if (!visiting.add(step.id())) throw new IllegalStateException("Circular production " + step.id());
            // Recycling a warmed charge between batches avoids buying the entire run up front.
            int chunk = step.outputs().containsKey(IndustryRules.WARM) ? 1 : count;
            for (int i = 0; i < count; i += chunk) {
                step.inputs().forEach((id, amount) -> need(id, Math.multiplyExact(amount, chunk)));
                batches.merge(step, chunk, Math::addExact);
                step.outputs().forEach((id, amount) -> stock.merge(id, Math.multiplyExact(amount, chunk), Math::addExact));
            }
            visiting.remove(step.id());
        }
    }
}
