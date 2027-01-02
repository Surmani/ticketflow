package io.github.surmani.ticketflow.event.web;

/**
 * Patterns for free text in requests. Control characters are refused, so nothing stored can break log lines or terminal
 * output when shown later. Each pattern is a single character class matched possessively: no backtracking, whatever the
 * input length.
 */
public final class TextRules {

    /** Names, cities, addresses: no control characters at all. */
    public static final String SINGLE_LINE = "\\P{Cntrl}*+";

    /** Descriptions: line breaks and tabs allowed, other control characters refused. */
    public static final String MULTI_LINE = "[\\P{Cntrl}\\r\\n\\t]*+";

    private TextRules() {}
}
