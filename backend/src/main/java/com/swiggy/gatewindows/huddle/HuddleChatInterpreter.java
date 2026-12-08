package com.swiggy.gatewindows.huddle;

import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads ordinary group-chat messages with fixed English phrase rules (no AI model).
 * Anything it does not recognise is treated as small talk, so the bot stays quiet.
 */
@Component
public class HuddleChatInterpreter {

    public enum Intent { RATE, MESS_MENU, STATUS, CANCEL, SAME, OPEN_WINDOW, JOIN, OTHER }

    /** score: mess rating 1-5. detail: "food time" for OPEN_WINDOW, the extra words for SAME. */
    public record Reading(Intent intent, int score, String detail) {
        static Reading of(Intent intent) {
            return new Reading(intent, 0, "");
        }
    }

    /** orderCue: the sender clearly asked for something, so an unknown dish deserves a reply. */
    public record OrderText(boolean orderCue, List<String> items) {}

    private static final Pattern OUT_OF_FIVE = Pattern.compile("\\b([1-5])\\s*/\\s*5\\b");
    private static final Pattern MESS_WORD = Pattern.compile("\\b(mess|dal|canteen)\\b");
    private static final Pattern VERY_BAD = Pattern.compile("\\b(worst|inedible|pathetic|disgusting)\\b");
    private static final Pattern BAD = Pattern.compile(
            "\\b(bad|terrible|awful|cold|boring|again|hate|sad|bland|yuck|trash|skipping|skip|not good|not great)\\b");
    private static final Pattern GOOD = Pattern.compile("\\b(good|great|nice|tasty|awesome|love|loved|solid)\\b");
    private static final Pattern MESS_QUESTION = Pattern.compile("\\bwhat('?s| is)\\b.*\\b(mess|dinner)\\b");
    private static final Pattern STATUS = Pattern.compile(
            "\\b(how much (do i|will i|is (it|mine)|for me)|my (fee|share|total)|what do i (pay|owe))\\b|^status\\??$");
    private static final Pattern CANCEL = Pattern.compile(
            "\\b(cancel (my|the) order|cancel mine|remove (mine|my order)|count me out)\\b|\\bi'?m out[.!]*$");
    private static final Pattern SAME = Pattern.compile(
            "^(?:i'?ll have the )?(?:same|me too|\\+1)\\b((?: (?:here|pls|plz|please|as \\w+(?: teja)?|(?:\\w+ )?for me|biryani|pizza|roll|burger|noodles))*)$");
    private static final Pattern PROPOSAL = Pattern.compile(
            "\\b(let'?s (order|get)|shall we (order|get)|wanna (order|get)|huddle)\\b");
    /** "anyone ...?" only counts when it is about ordering. */
    private static final Pattern WHO_IS = Pattern.compile("\\b(anyone|who'?s (in|up))\\b");
    private static final Pattern ORDERING = Pattern.compile("\\b(order|ordering|hungry|up for)\\b");
    private static final Pattern TIME = Pattern.compile("(?:\\bat\\b|\\bby\\b|@)\\s*(\\d{1,2}(?::\\d{2})?\\s*(?:pm)?)(?!\\d)");
    private static final Pattern JOIN = Pattern.compile("^(i'?m in|count me in|me in|/join)$");
    private static final Pattern FOOD_WORD = Pattern.compile(
            "\\b(biryani|pizza|noodles|burgers?|rolls?|dosa|tiffins?|chai|momos?|waffles?|shawarma|meals|pasta)\\b");

    private static final Pattern NEGATED = Pattern.compile("\\b(don'?t|dont|do not|not|never) (want|order|getting|having)\\b");
    private static final Pattern POLITE_QUESTION = Pattern.compile("^(?:ok |okay )?(can (i|you|we)|could (i|you))\\b");
    private static final Pattern ORDER_CUE = Pattern.compile(
            "\\b(get me|i'?ll (have|take|get)|i will (have|take)|i want|i need|can i (get|have)|can you add|add|order me"
                    + "|for me|please|pls|plz|count me in|i'?m in)\\b|^(\\d+|one|two|three|a|an)\\s");
    private static final Pattern FILLER = Pattern.compile(
            "\\b(get me|i'?ll (have|take|get)|i will (have|take)|i want|i need|can i (get|have)|can you add|could i (get|have)"
                    + "|count me in|i'?m in|order me|add|order|for me|please|pls|plz|bro|guys|too|also|as well|then|okay|ok|yeah|ooh|some)\\b");

    public Reading read(String raw) {
        String text = normalise(raw);
        Matcher outOfFive = OUT_OF_FIVE.matcher(text);
        if (outOfFive.find()) {
            return new Reading(Intent.RATE, Integer.parseInt(outOfFive.group(1)), "");
        }
        boolean question = text.endsWith("?");
        if (MESS_QUESTION.matcher(text).find()) return Reading.of(Intent.MESS_MENU);
        if (STATUS.matcher(text).find()) return Reading.of(Intent.STATUS);
        if (CANCEL.matcher(text).find()) return Reading.of(Intent.CANCEL);

        String bare = text.replaceAll("[.!?]+$", "").trim();
        Matcher same = SAME.matcher(bare);
        if (same.find()) return new Reading(Intent.SAME, 0, same.group(1).trim());

        Matcher time = TIME.matcher(text);
        boolean hasTime = time.find();
        Matcher food = FOOD_WORD.matcher(text);
        boolean hasFood = food.find();
        boolean askingTheGroup = WHO_IS.matcher(text).find() && (hasFood || ORDERING.matcher(text).find());
        if (PROPOSAL.matcher(text).find() || askingTheGroup || (question && hasTime && hasFood)) {
            String detail = (hasFood ? food.group() : "") + (hasTime ? " " + time.group(1).replace(" ", "") : "");
            return new Reading(Intent.OPEN_WINDOW, 0, detail.trim());
        }
        if (JOIN.matcher(bare).find()) return Reading.of(Intent.JOIN);

        if (!question && MESS_WORD.matcher(text).find() && !ORDER_CUE.matcher(text).find()) {
            if (VERY_BAD.matcher(text).find()) return new Reading(Intent.RATE, 1, "");
            if (BAD.matcher(text).find()) return new Reading(Intent.RATE, 2, "");
            if (GOOD.matcher(text).find()) return new Reading(Intent.RATE, 4, "");
        }
        return Reading.of(Intent.OTHER);
    }

    /** Splits "get me 2 paneer biryani and a coke" into item phrases. Empty when it is plainly not an order. */
    public OrderText order(String raw) {
        String text = normalise(raw);
        if (NEGATED.matcher(text).find() || (text.endsWith("?") && !POLITE_QUESTION.matcher(text).find())) {
            return new OrderText(false, List.of());
        }
        boolean cue = ORDER_CUE.matcher(text).find();
        List<String> items = new ArrayList<>();
        for (String part : text.split("\\s*(?:,|\\+|\\band\\b|\\bplus\\b)\\s*")) {
            String item = FILLER.matcher(part).replaceAll(" ")
                    .replaceAll("[.!?]", " ")
                    .replaceAll("\\s+", " ").trim()
                    .replaceFirst("^(one|a|an) ", "1 ")
                    .replaceFirst("^two ", "2 ")
                    .replaceFirst("^three ", "3 ");
            if (item.isBlank()) continue;
            // "no onion and no raita": the second half is still a note on the same dish.
            if (!items.isEmpty() && item.matches("^(no|extra|less) .*")) {
                items.set(items.size() - 1, items.get(items.size() - 1) + " " + item);
            } else {
                items.add(item);
            }
        }
        return new OrderText(cue, items);
    }

    private static String normalise(String raw) {
        return raw.toLowerCase(Locale.ROOT)
                .replace('’', '\'')
                .replaceAll("[^\\p{ASCII}]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }
}
