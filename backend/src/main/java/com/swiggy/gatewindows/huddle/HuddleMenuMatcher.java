package com.swiggy.gatewindows.huddle;

import com.swiggy.gatewindows.orders.MenuItemEntity;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class HuddleMenuMatcher {

    private static final Pattern QTY_PREFIX = Pattern.compile("^\\s*(\\d+)\\s*(?:x|×)?\\s+(.+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern NOTES_PATTERN = Pattern.compile("(.*?)\\b(no\\s+[a-z\\s]+|extra\\s+[a-z\\s]+|less\\s+[a-z\\s]+|spicy|mild)\\s*$", Pattern.CASE_INSENSITIVE);

    public record MatchResult(
            String status, // MATCHED, AMBIGUOUS, UNMATCHED
            int quantity,
            String notes,
            MenuItemEntity matchedItem,
            List<MenuItemEntity> candidates,
            String message,
            int score
    ) {}

    /**
     * Parses short natural student text such as "1 chicken biryani no raita" or "2 paneer biryani"
     * and matches tokens against actual catalog MenuItemEntity options. Falls back to AMBIGUOUS quick-picks.
     */
    public MatchResult matchTextOrder(String rawText, List<MenuItemEntity> catalog) {
        if (rawText == null || rawText.isBlank()) {
            return new MatchResult("UNMATCHED", 1, "", null, List.of(), "Empty order text.", 0);
        }
        String text = rawText.trim();
        int qty = 1;
        Matcher qtyM = QTY_PREFIX.matcher(text);
        if (qtyM.matches()) {
            try {
                qty = Math.max(1, Math.min(10, Integer.parseInt(qtyM.group(1))));
            } catch (NumberFormatException ignored) {}
            text = qtyM.group(2).trim();
        }

        String notes = "";
        Matcher notesM = NOTES_PATTERN.matcher(text);
        if (notesM.matches()) {
            String base = notesM.group(1).trim();
            if (!base.isBlank()) {
                notes = notesM.group(2).trim();
                text = base;
            }
        }

        if (catalog == null || catalog.isEmpty()) {
            return new MatchResult("UNMATCHED", qty, notes, null, List.of(), "No menu items available to match.", 0);
        }

        List<String> queryTokens = tokenize(text);
        if (queryTokens.isEmpty()) {
            return new MatchResult("AMBIGUOUS", qty, notes, null, catalog.stream().limit(4).toList(),
                    "Please pick an exact item from the menu buttons below.", 0);
        }

        List<ScoredItem> scored = new ArrayList<>();
        for (MenuItemEntity item : catalog) {
            String nameLower = item.getName().toLowerCase();
            int score = 0;
            if (nameLower.contains(text.toLowerCase())) {
                score += 100;
            }
            Set<String> itemTokens = new HashSet<>(tokenize(item.getName() + " " + item.getCategory()));
            for (String qt : queryTokens) {
                if (itemTokens.contains(qt)) {
                    score += 20;
                } else {
                    for (String it : itemTokens) {
                        if (Math.min(it.length(), qt.length()) >= 4 && (it.startsWith(qt) || qt.startsWith(it))) {
                            score += 10;
                            break;
                        }
                    }
                }
            }
            if (score > 0) {
                scored.add(new ScoredItem(item, score));
            }
        }

        if (scored.isEmpty()) {
            return new MatchResult("UNMATCHED", qty, notes, null, catalog.stream().limit(4).toList(),
                    "Could not find \"" + text + "\" on the menu. Pick a dish below:", 0);
        }

        scored.sort((a, b) -> Integer.compare(b.score, a.score));
        int topScore = scored.get(0).score;

        // If query is single generic word ("biryani") tying closely with multiple dishes, treat as AMBIGUOUS
        List<MenuItemEntity> closeCandidates = scored.stream()
                .filter(s -> s.score >= topScore - 10)
                .map(s -> s.item)
                .limit(4)
                .toList();

        if (closeCandidates.size() > 1 && (queryTokens.size() == 1 || scored.get(0).score - scored.get(1).score <= 10)) {
            return new MatchResult("AMBIGUOUS", qty, notes, null, closeCandidates,
                    "Multiple dishes match \"" + text + "\". Tap to pick exact item:", topScore);
        }

        return new MatchResult("MATCHED", qty, notes, scored.get(0).item, closeCandidates, "Matched to menu", topScore);
    }

    /** True when every word of the phrase belongs to the item, so a bare "paneer biryani" counts as an order. */
    public boolean namesOnly(String phrase, MenuItemEntity item) {
        List<String> words = tokenize(item.getName() + " " + item.getCategory());
        List<String> asked = tokenize(phrase.replaceAll("\\b(no|extra|less)\\b.*$", ""));
        return !asked.isEmpty() && asked.stream().allMatch(q -> q.matches("\\d+") || words.stream()
                .anyMatch(w -> w.equals(q) || (Math.min(w.length(), q.length()) >= 4 && (w.startsWith(q) || q.startsWith(w)))));
    }

    private List<String> tokenize(String s) {
        return Arrays.stream(s.toLowerCase().replaceAll("[^a-z0-9\\s]", " ").split("\\s+"))
                .filter(t -> t.length() >= 2 && !Set.of("with", "and", "the", "for", "one", "please").contains(t))
                .toList();
    }

    private record ScoredItem(MenuItemEntity item, int score) {}
}
