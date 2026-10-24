package dev.jidnesh.arp.monitoring;

import dev.jidnesh.arp.exception.BadRequestException;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parsed expected-status spec. Comma-separated terms, each an exact code ({@code 200}), a class
 * ({@code 2xx}) or an inclusive range ({@code 200-299}). Codes must be 100–599.
 */
public final class StatusMatcher {

    private static final Pattern EXACT = Pattern.compile("[1-5]\\d\\d");
    private static final Pattern CLASS = Pattern.compile("([1-5])xx");
    private static final Pattern RANGE = Pattern.compile("([1-5]\\d\\d)-([1-5]\\d\\d)");

    private record Range(int from, int to) {
    }

    private final String spec;
    private final List<Range> ranges;

    private StatusMatcher(String spec, List<Range> ranges) {
        this.spec = spec;
        this.ranges = ranges;
    }

    /** @throws BadRequestException if the spec is malformed */
    public static StatusMatcher parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BadRequestException("Expected status is required");
        }
        List<Range> ranges = new ArrayList<>();
        List<String> terms = new ArrayList<>();
        for (String part : raw.toLowerCase(Locale.ROOT).split(",")) {
            String term = part.strip();
            if (term.isEmpty()) {
                continue;
            }
            Matcher m;
            if (EXACT.matcher(term).matches()) {
                int code = Integer.parseInt(term);
                ranges.add(new Range(code, code));
            } else if ((m = CLASS.matcher(term)).matches()) {
                int base = Integer.parseInt(m.group(1)) * 100;
                ranges.add(new Range(base, base + 99));
            } else if ((m = RANGE.matcher(term)).matches()) {
                int from = Integer.parseInt(m.group(1));
                int to = Integer.parseInt(m.group(2));
                if (from > to) {
                    throw new BadRequestException("Invalid status range '" + term + "'");
                }
                ranges.add(new Range(from, to));
            } else {
                throw new BadRequestException(
                        "Invalid expected status '" + term + "'. Use codes like 200, classes like 2xx, or ranges like 200-299");
            }
            terms.add(term);
        }
        if (ranges.isEmpty()) {
            throw new BadRequestException("Expected status is required");
        }
        return new StatusMatcher(String.join(",", terms), List.copyOf(ranges));
    }

    public boolean matches(int status) {
        for (Range r : ranges) {
            if (status >= r.from() && status <= r.to()) {
                return true;
            }
        }
        return false;
    }

    /** Normalised form: lower-case, no spaces, e.g. {@code 200,2xx,300-302}. */
    public String spec() {
        return spec;
    }

    @Override
    public String toString() {
        return spec;
    }
}
