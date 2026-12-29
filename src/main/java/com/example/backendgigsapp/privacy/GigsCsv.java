package com.example.backendgigsapp.privacy;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Table of the gigs that a spreadsheet opens with a double click, and that the import of the website reads back.
 * The titles and the separators are the ones that a spreadsheet expects in the language of the member.
 */
final class GigsCsv {

    /** Tells Excel that the file is in UTF-8. */
    private static final String BYTE_ORDER_MARK = "\uFEFF";
    private static final List<String> FRENCH = List.of("Artistes", "Date", "Lieu", "Ville", "Pays", "Prix", "Note", "Avis");
    private static final List<String> ENGLISH = List.of("Artists", "Date", "Venue", "City", "Country", "Price", "Rating", "Review");
    /** What separates two artists for the import (band-names.ts, on the website): such a name goes between quotes. */
    private static final Pattern ARTIST_SEPARATOR = Pattern.compile("\\s[+/]\\s|[,;\\n|]");
    /** A spreadsheet would run a text that starts like this as a formula. */
    private static final Pattern FORMULA = Pattern.compile("^\\s*[=+\\-@]");

    private final boolean french;

    GigsCsv(boolean french) {
        this.french = french;
    }

    String write(List<Map<String, Object>> gigs) {
        Stream<String> titles = Stream.of(line((french ? FRENCH : ENGLISH).stream()));
        return Stream.concat(titles, gigs.stream().map(this::line)).collect(Collectors.joining("", BYTE_ORDER_MARK, ""));
    }

    private String line(Map<String, Object> gig) {
        return line(Stream.of(text(artists((List<?>) gig.get("artists"))), text(gig.get("date")), text(gig.get("venue")),
                text(gig.get("city")), text(gig.get("country")), number(gig.get("price")), number(gig.get("rating")),
                text(gig.get("review"))));
    }

    private String line(Stream<String> cells) {
        return cells.map(cell -> "\"" + cell.replace("\"", "\"\"") + "\"")
                .collect(Collectors.joining(french ? ";" : ",", "", "\r\n"));
    }

    private static String artists(List<?> names) {
        return names.stream().map(String::valueOf)
                .map(name -> ARTIST_SEPARATOR.matcher(name).find() ? "\"" + name.replace("\"", "\"\"") + "\"" : name)
                .collect(Collectors.joining(" + "));
    }

    /** The tab keeps "-M-" a name: it does not show in a spreadsheet, and the import removes it. */
    private static String text(Object value) {
        String text = value == null ? "" : value.toString();
        return FORMULA.matcher(text).find() ? "\t" + text : text;
    }

    private String number(Object value) {
        String number = value == null ? "" : value.toString();
        return french ? number.replace('.', ',') : number;
    }
}
