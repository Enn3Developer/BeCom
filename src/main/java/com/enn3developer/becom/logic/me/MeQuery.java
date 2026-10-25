package com.enn3developer.becom.logic.me;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.enn3developer.becom.logic.app.Values;

/**
 * A page of an ME network's stock, as {@code me.items} asks for it (docs/app-api.md §6.6): of one {@code kind} or
 * both, whose names have {@code search} in them, whatever case, craftable or not or either, the most first or by
 * name, its {@code page}th page from 0 of {@code perPage} entries.
 */
public record MeQuery(String kind, String search, Boolean craftable, boolean byName, int page, int perPage) {

    public static final int MAX_PER_PAGE = 64;
    public static final int PER_PAGE = 16;
    public static final int MAX_SEARCH = 64;

    public static final MeQuery ALL = new MeQuery(null, "", null, false, 0, PER_PAGE);

    private static final Set<String> FIELDS = Set.of("kind", "search", "craftable", "sort", "page", "per_page");

    /** A page of entries, which page it is from 0 of how many, and how many entries match in all. */
    public record Page(List<MeEntry> items, int page, int pages, int total) {

        /** It as the result of {@code me.items} carries it. */
        public Map<String, Object> plain() {
            List<Object> entries = new ArrayList<>(items.size());
            for (MeEntry entry : items) entries.add(entry.plain());
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("items", Values.sequence(entries));
            out.put("page", (long) page);
            out.put("pages", (long) pages);
            out.put("total", (long) total);
            return out;
        }
    }

    /**
     * A query as an effect carries it: a table of the fields it gives, or nil for every default.
     *
     * @throws IllegalArgumentException saying which field is wrong
     */
    public static MeQuery of(Object query) {
        if (query == null) return ALL;
        if (!(query instanceof Map<?, ?>q)) throw new IllegalArgumentException("a query is a table");
        for (Object field : q.keySet()) if (!(field instanceof String name) || !FIELDS.contains(name))
            throw new IllegalArgumentException("a query has no field " + field);
        Object kind = q.get("kind");
        if (kind != null && !MeEntry.ITEM.equals(kind) && !MeEntry.FLUID.equals(kind))
            throw new IllegalArgumentException("kind is \"item\" or \"fluid\"");
        Object search = q.get("search");
        if (search != null && !(search instanceof String s && s.length() <= MAX_SEARCH))
            throw new IllegalArgumentException("search is text of up to " + MAX_SEARCH + " characters");
        Object craftable = q.get("craftable");
        if (craftable != null && !(craftable instanceof Boolean))
            throw new IllegalArgumentException("craftable is true or false");
        Object sort = q.get("sort");
        if (sort != null && !"amount".equals(sort) && !"name".equals(sort))
            throw new IllegalArgumentException("sort is \"amount\" or \"name\"");
        Object page = q.get("page");
        if (page != null && !(page instanceof Long p && p >= 0 && p <= Integer.MAX_VALUE))
            throw new IllegalArgumentException("page is a whole number from 0");
        Object perPage = q.get("per_page");
        if (perPage != null && !(perPage instanceof Long n && n >= 1 && n <= MAX_PER_PAGE))
            throw new IllegalArgumentException("per_page is 1 to " + MAX_PER_PAGE);
        return new MeQuery(
            (String) kind,
            search == null ? "" : (String) search,
            (Boolean) craftable,
            "name".equals(sort),
            page == null ? 0 : (int) (long) (Long) page,
            perPage == null ? PER_PAGE : (int) (long) (Long) perPage);
    }

    /** Its page of {@code stock}; past the last page, the last. */
    public Page apply(List<MeEntry> stock) {
        String find = search.toLowerCase(Locale.ROOT);
        List<MeEntry> found = new ArrayList<>();
        for (MeEntry entry : stock) {
            if (kind != null && !kind.equals(entry.kind())) continue;
            if (craftable != null && craftable != entry.craftable()) continue;
            if (!find.isEmpty() && !entry.name()
                .toLowerCase(Locale.ROOT)
                .contains(find)) continue;
            found.add(entry);
        }
        Comparator<MeEntry> named = Comparator.comparing(
            (MeEntry e) -> e.name()
                .toLowerCase(Locale.ROOT))
            .thenComparing(MeEntry::key);
        found.sort(
            byName ? named
                : Comparator.comparingLong(MeEntry::amount)
                    .reversed()
                    .thenComparing(named));
        int pages = Math.max(1, (found.size() + perPage - 1) / perPage);
        int shown = Math.min(page, pages - 1);
        int from = shown * perPage;
        return new Page(
            List.copyOf(found.subList(from, Math.min(found.size(), from + perPage))),
            shown,
            pages,
            found.size());
    }
}
