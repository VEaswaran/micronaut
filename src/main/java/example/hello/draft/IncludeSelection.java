package example.hello.draft;

import io.micronaut.core.annotation.Nullable;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Parsed {@code include} value. A bare block name (e.g. {@code totals}) returns the whole block; a dotted token
 * (e.g. {@code totals.grandTotal}) returns only that child key. A bare block and dotted tokens for the same block
 * are unioned: the bare block's base fields plus the requested child keys.
 * Absent or blank input selects the whole draft.
 */
final class IncludeSelection {

    static final class InvalidIncludeException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        InvalidIncludeException(String message) {
            super(message);
        }
    }

    private final EnumSet<DraftBlock> wholeBlocks;
    private final Map<DraftBlock, Set<String>> childKeys;

    private IncludeSelection(EnumSet<DraftBlock> wholeBlocks, Map<DraftBlock, Set<String>> childKeys) {
        this.wholeBlocks = wholeBlocks;
        this.childKeys = childKeys;
    }

    static IncludeSelection all() {
        return new IncludeSelection(EnumSet.allOf(DraftBlock.class), new EnumMap<>(DraftBlock.class));
    }

    static IncludeSelection parse(@Nullable String include) {
        if (include == null || include.isBlank()) {
            return all();
        }
        EnumSet<DraftBlock> whole = EnumSet.noneOf(DraftBlock.class);
        Map<DraftBlock, Set<String>> keys = new EnumMap<>(DraftBlock.class);
        for (String raw : include.split(",", -1)) {
            String token = raw.trim();
            if (token.isEmpty()) {
                throw new InvalidIncludeException("Empty include token.");
            }
            int dot = token.indexOf('.');
            String blockName = dot < 0 ? token : token.substring(0, dot);
            DraftBlock block = DraftBlock.fromWireName(blockName)
                    .orElseThrow(() -> new InvalidIncludeException("Unknown include block: " + blockName));
            if (dot < 0) {
                whole.add(block);
                continue;
            }
            String child = token.substring(dot + 1);
            if (!block.childKeys().contains(child)) {
                throw new InvalidIncludeException("Unknown include key: " + token);
            }
            keys.computeIfAbsent(block, b -> new TreeSet<>()).add(child);
        }
        return new IncludeSelection(whole, keys);
    }

    boolean isWhole(DraftBlock block) {
        return wholeBlocks.contains(block);
    }

    boolean isRequested(DraftBlock block) {
        return wholeBlocks.contains(block) || childKeys.containsKey(block);
    }

    /** Child keys requested for a block that is not returned whole. Empty when the block is whole or absent. */
    Set<String> childKeys(DraftBlock block) {
        return childKeys.getOrDefault(block, Set.of());
    }
}
