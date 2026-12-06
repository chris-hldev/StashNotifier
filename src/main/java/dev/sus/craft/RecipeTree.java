package dev.sus.craft;

import dev.sus.util.Names;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

public final class RecipeTree {
	public static final int MAX_DEPTH = 4;
	private static final int MAX_TIERS = 5;

	public record Tier(String name, double perTop) {}

	public record Node(String id, String name, double perParent, double coinsPerCraft, List<Tier> tiers, List<Node> children) {
		public boolean leaf() {
			return children.isEmpty();
		}
	}

	public record Built(RecipeService.Status status, Node root) {}

	private static final Map<String, Built> cache = new ConcurrentHashMap<>();

	private RecipeTree() {}

	public static Built forItem(String itemName) {
		String key = Names.key(itemName);
		Built cached = cache.get(key);
		if (cached != null) return cached;
		String id = RecipeService.neuIdForName(itemName);
		if (id == null) {
			RecipeService.Resolved r = RecipeService.resolve(itemName);
			return new Built(r.status() == RecipeService.Status.LOADING ? RecipeService.Status.LOADING : RecipeService.Status.UNKNOWN_ITEM, null);
		}
		Built b = build(id, RecipeService::info);
		if (b.status() != RecipeService.Status.LOADING && !hasPlaceholderNames(b.root())) cache.put(key, b);
		return b;
	}

	private static boolean hasPlaceholderNames(Node n) {
		if (n == null) return false;
		if (n.name().equals(RecipeService.prettify(n.id()))) return true;
		for (Node c : n.children()) if (hasPlaceholderNames(c)) return true;
		return false;
	}

	static Built build(String rootId, Function<String, Optional<RecipeService.ItemInfo>> source) {
		Builder b = new Builder(source);
		Optional<RecipeService.ItemInfo> root = source.apply(rootId);
		if (root == null) return new Built(RecipeService.Status.LOADING, null);
		if (root.isEmpty()) return new Built(RecipeService.Status.UNKNOWN_ITEM, null);
		NeuRecipe recipe = root.get().recipe();
		if (recipe == null || recipe.inputs().isEmpty()) return new Built(RecipeService.Status.NONE, null);

		Set<String> path = new HashSet<>();
		path.add(rootId);
		List<Node> children = b.children(recipe, 1, path);
		Node node = new Node(rootId, root.get().name(), 1, recipe.coins() / recipe.outputCount(),
			List.of(new Tier(root.get().name(), 1)), children);
		return new Built(b.loading ? RecipeService.Status.LOADING : RecipeService.Status.FOUND, node);
	}

	private static final class Builder {
		final Function<String, Optional<RecipeService.ItemInfo>> source;
		boolean loading;

		Builder(Function<String, Optional<RecipeService.ItemInfo>> source) {
			this.source = source;
		}

		List<Node> children(NeuRecipe recipe, int depth, Set<String> path) {
			List<Node> out = new ArrayList<>();
			for (Map.Entry<String, Double> in : recipe.inputs().entrySet()) {
				out.add(node(in.getKey(), in.getValue() / recipe.outputCount(), depth, path));
			}
			return out;
		}

		Node node(String id, double perParent, int depth, Set<String> path) {
			Optional<RecipeService.ItemInfo> info = source.apply(id);
			if (info == null) loading = true;
			if (info == null || info.isEmpty()) {
				String name = RecipeService.prettify(id);
				return new Node(id, name, perParent, 0, List.of(new Tier(name, 1)), List.of());
			}
			RecipeService.ItemInfo item = info.get();
			NeuRecipe recipe = item.recipe();
			List<Tier> tiers = tiers(item);

			boolean expand = recipe != null && !item.vanilla() && recipe.inputs().size() >= 2
				&& (recipe.type().equals("crafting") || recipe.type().equals("forge"))
				&& depth < MAX_DEPTH && !path.contains(id);
			if (!expand) return new Node(id, item.name(), perParent, 0, tiers, List.of());

			path.add(id);
			List<Node> kids = children(recipe, depth + 1, path);
			path.remove(id);
			return new Node(id, item.name(), perParent, recipe.coins() / recipe.outputCount(), tiers, kids);
		}

		List<Tier> tiers(RecipeService.ItemInfo top) {
			List<Tier> out = new ArrayList<>();
			out.add(new Tier(top.name(), 1));
			Set<String> seen = new HashSet<>();
			seen.add(top.id());
			RecipeService.ItemInfo cur = top;
			double mult = 1;
			while (out.size() < MAX_TIERS && isCompression(cur)) {
				Map.Entry<String, Double> in = cur.recipe().inputs().entrySet().iterator().next();
				if (!seen.add(in.getKey())) break;
				mult *= in.getValue() / cur.recipe().outputCount();
				Optional<RecipeService.ItemInfo> next = source.apply(in.getKey());
				if (next == null) {
					loading = true;
					break;
				}
				String name = next.map(RecipeService.ItemInfo::name).orElse(RecipeService.prettify(in.getKey()));
				out.add(new Tier(name, mult));
				if (next.isEmpty()) break;
				cur = next.get();
			}
			return out;
		}

		static boolean isCompression(RecipeService.ItemInfo item) {
			NeuRecipe r = item.recipe();
			return r != null && !item.vanilla() && r.type().equals("crafting") && r.inputs().size() == 1;
		}
	}
}
