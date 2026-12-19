import java.util.ArrayList;
import java.util.List;

// DictionaryParser is responsible for taking the raw HTML that WebFetcher
// downloaded and turning it into a structured WordData object (Requirement 2).
//
// All parsing is done manually with standard Java String methods like indexOf()
// and substring(). No regex library, no Jsoup, nothing external — just plain
// Java as required by the project.
//
// Why Wiktionary works well for this:
// Wiktionary pages are fully server-side rendered. When HttpURLConnection
// downloads the HTML, all the definition text is already in there. A lot of
// dictionary sites like Dictionary.com use JavaScript to inject content after
// the page loads, so plain HTTP downloads come back mostly empty. Wiktionary
// doesn't do that — everything is in the raw HTML.
//
// The Wiktionary page structure (simplified):
//   <h2> English </h2>
//     <h3> Etymology </h3>  <p>...</p>
//     <h3> Pronunciation </h3>  <ul><li>IPA: <span class="IPA">...</span></li></ul>
//     <h3> Adjective </h3>
//       <ol>
//         <li> definition text
//           <dl><dd><i>example sentence</i></dd></dl>
//         </li>
//       </ol>
//   <h2> French </h2>   <- next language section, we stop here
//
// Parsing strategy:
//   1. Strip all <script> blocks to remove JS and JSON-LD noise
//   2. Cut out just the English section (between its <h2> and the next <h2>)
//   3. Extract each field from that section using indexOf and substring

public class DictionaryParser {

    // All the part-of-speech labels that Wiktionary uses as section headings.
    // We scan for each of these to find where definitions start.
    private static final String[] POS_NAMES = {
        "Noun", "Verb", "Adjective", "Adverb", "Pronoun",
        "Preposition", "Conjunction", "Interjection", "Article",
        "Determiner", "Numeral", "Particle", "Phrase", "Idiom",
        "Proper noun", "Suffix", "Prefix"
    };

    // Checks whether the downloaded page is actually a valid English word page.
    // If there's no English section heading, the word probably wasn't found.
    public boolean isValidWordPage(String html) {
        if (html == null || html.isEmpty()) return false;
        return html.contains("id=\"English\"")
                || html.contains("id=\"English_1\"");
    }

    // Scans the page for /wiki/WORD links that might be suggestions when the
    // exact word wasn't found. Returns a list of up to 10 possible words.
    // We skip any link that contains a colon (special pages like "Help:IPA")
    // or is too long to be a real word.
    public List<String> parseSuggestions(String html) {
        List<String> results = new ArrayList<>();
        if (html == null) return results;

        int pos = 0;
        String wikiHref = "href=\"/wiki/";
        while (pos < html.length() && results.size() < 10) {
            int hrefPos = html.indexOf(wikiHref, pos);
            if (hrefPos == -1) break;

            int hrefStart = hrefPos + wikiHref.length();
            int hrefEnd   = html.indexOf("\"", hrefStart);
            if (hrefEnd == -1) { pos = hrefPos + 1; continue; }

            String wikiTarget = html.substring(hrefStart, hrefEnd);

            // Skip Wiktionary special pages (contain ":"), anchor links, and long paths
            if (wikiTarget.contains(":") || wikiTarget.contains("#")
                    || wikiTarget.isEmpty() || wikiTarget.length() > 35) {
                pos = hrefPos + 1;
                continue;
            }

            // Extract the visible text inside the anchor tag
            int closeTag = html.indexOf(">", hrefEnd);
            int endTag   = html.indexOf("</a>", closeTag);
            if (closeTag == -1 || endTag == -1) { pos = hrefPos + 1; continue; }

            String linkText = stripTags(
                    html.substring(closeTag + 1, endTag)).trim();

            if (!linkText.isEmpty() && linkText.length() < 35
                    && !results.contains(linkText)) {
                results.add(linkText);
            }
            pos = hrefPos + 1;
        }
        return results;
    }

    // This is the main method called by SearchPanel. It takes the downloaded
    // HTML, runs all the extractors, fills in "N/A" for anything that wasn't
    // found, and returns a WordData object ready to be displayed or saved.
    public WordData parseWordPage(String html, String url, String addedBy) {
        if (html == null || html.isEmpty()) return null;

        // Strip script blocks first — Wiktionary embeds a lot of JSON-LD and
        // analytics JavaScript that would confuse the extractors if left in
        html = removeScriptBlocks(html);

        // Narrow down to just the English section so we don't accidentally
        // pick up definitions from the French or Spanish sections below
        String section = extractEnglishSection(html);

        // Get the word itself from the page's <h1> element or the URL as backup
        String word   = extractWord(html, url);
        String wordId = word.toLowerCase().replace(" ", "_");

        // Run each field extractor on the English section
        String pronunciation = extractPronunciation(section);
        String syllables     = extractSyllables(section, word);
        String partOfSpeech  = extractPartOfSpeech(section);
        String definition    = extractDefinition(section);
        String example       = extractExample(section);
        String etymology     = extractEtymology(section);

        // Replace anything blank with "N/A" so the display always shows something
        if (isBlank(pronunciation)) pronunciation = "N/A";
        if (isBlank(syllables))     syllables     = "N/A";
        if (isBlank(partOfSpeech))  partOfSpeech  = "N/A";
        if (isBlank(definition))    definition    = "N/A";
        if (isBlank(example))       example       = "N/A";
        if (isBlank(etymology))     etymology     = "N/A";

        return new WordData(wordId, word, partOfSpeech, syllables, pronunciation,
                definition, example, etymology, url, addedBy);
    }

    // Finds the English section of the page by looking for an h2 heading
    // with id="English". Wiktionary pages list every language the word appears in,
    // so we have to cut out just the English part before extracting anything.
    // We stop at the next <h2> tag, which is the start of the next language.
    private String extractEnglishSection(String html) {
        String[] engMarkers = { "id=\"English\"", "id=\"English_1\"" };
        int engPos = -1;
        for (String m : engMarkers) {
            engPos = html.indexOf(m);
            if (engPos != -1) break;
        }
        // If no English section, fall back to the whole page
        if (engPos == -1) return html;

        // Walk backwards to find the opening <h2> tag that contains this id
        int h2Start = html.lastIndexOf("<h2", engPos);
        if (h2Start == -1) h2Start = engPos;

        // Find where the next language section starts
        int nextH2 = html.indexOf("<h2", h2Start + 4);

        return (nextH2 == -1)
                ? html.substring(h2Start)
                : html.substring(h2Start, nextH2);
    }

    // Extracts the word from the page's main heading (<h1 id="firstHeading">).
    // Falls back to the URL's last path segment if the heading isn't found.
    private String extractWord(String html, String url) {
        // First try: look for the main heading element
        String marker = "id=\"firstHeading\"";
        int pos = html.indexOf(marker);
        if (pos != -1) {
            int close = html.indexOf(">", pos);
            int end   = html.indexOf("</", close);
            if (close != -1 && end != -1) {
                String raw = stripTags(html.substring(close + 1, end)).trim();
                if (!raw.isEmpty() && raw.length() < 60) return raw;
            }
        }

        // Second try: extract from the URL itself (e.g. /wiki/ephemeral -> "ephemeral")
        String wikiMarker = "/wiki/";
        int wikiPos = url.lastIndexOf(wikiMarker);
        if (wikiPos != -1) {
            String seg = url.substring(wikiPos + wikiMarker.length());
            int q = seg.indexOf('?');
            if (q != -1) seg = seg.substring(0, q);
            return seg.replace('_', ' ');
        }

        return "Unknown";
    }

    // Finds the IPA pronunciation by looking for a span with class="IPA".
    // Wiktionary sometimes uses class="IPA nowrap" so we match on the prefix.
    // We skip any spans that don't start with / or [ since those aren't real
    // IPA transcriptions (some rhyme and audio links also use the IPA class).
    private String extractPronunciation(String section) {
        String marker = "class=\"IPA";
        int pos = section.indexOf(marker);
        while (pos != -1) {
            int close = section.indexOf(">", pos);
            int end   = section.indexOf("</span>", close);
            if (close != -1 && end != -1) {
                String raw = section.substring(close + 1, end).trim();
                // IPA transcriptions always start with / or [
                if (!raw.isEmpty() && (raw.startsWith("/") || raw.startsWith("["))) {
                    return raw;
                }
            }
            pos = section.indexOf(marker, pos + 1);
        }
        return null;
    }

    // Extracts the syllable-separated form of the word.
    // Wiktionary has a "Hyphenation:" label in the Pronunciation section that
    // shows this, for example: "Hyphenation: e‧phem‧er‧al"
    // If that label isn't there, we also check for a span with a lang attribute
    // that sometimes contains the hyphenated form.
    private String extractSyllables(String section, String word) {
        // Look for the Hyphenation label first
        String marker = "Hyphenation:";
        int pos = section.indexOf(marker);
        if (pos != -1) {
            int start = pos + marker.length();
            int end   = section.indexOf("\n", start);
            if (end == -1) end = Math.min(start + 120, section.length());
            String raw = stripTags(section.substring(start, end)).trim();
            // Strip any leading punctuation that might have survived tag removal
            raw = raw.replaceAll("^[\\s,;:]+", "").trim();
            if (!raw.isEmpty() && raw.length() < 60) return raw;
        }

        // Also check language-tagged spans in the Pronunciation section
        String[] langMarkers = {
            "class=\"Latn\" lang=\"en\"",
            "class=\"IPA\" lang=\"en\""
        };
        for (String lm : langMarkers) {
            pos = section.indexOf(lm);
            if (pos == -1) continue;
            int close = section.indexOf(">", pos);
            int end   = section.indexOf("</span>", close);
            if (close != -1 && end != -1) {
                String raw = stripTags(section.substring(close + 1, end)).trim();
                // Wiktionary uses the middle dot character (‧ or ·) as syllable separators
                if (!raw.isEmpty() && raw.length() < 60
                        && (raw.contains("‧") || raw.contains("·"))) {
                    return raw;
                }
            }
        }

        return null;
    }

    // Finds the first part-of-speech heading in the English section.
    // Wiktionary marks these with headings like:
    //   <h3><span class="mw-headline" id="Adjective">Adjective</span></h3>
    // We scan for each known POS name and return whichever appears first.
    private String extractPartOfSpeech(String section) {
        int firstIdx = Integer.MAX_VALUE;
        String foundPos = null;

        for (String pos : POS_NAMES) {
            // The id attribute uses underscores for multi-word POS labels
            String marker = "id=\"" + pos.replace(" ", "_") + "\"";
            int idx = section.indexOf(marker);
            if (idx != -1 && idx < firstIdx) {
                firstIdx = idx;
                foundPos = pos;
            }
        }
        return foundPos;
    }

    // Extracts the primary definition from the first numbered list item after
    // the part-of-speech heading. Wiktionary uses <ol> for definitions and
    // sometimes inserts empty <li class="mw-empty-elt"> items before the real
    // ones, so we skip those. We also strip out any nested <dl> (example text)
    // and <ul> (sub-sense lists) before reading the definition, otherwise they'd
    // bleed into the text. Finally, truncateAtCitation() removes any citation
    // text like ". 1526, William Tyndale..." that sometimes appears inline.
    private String extractDefinition(String section) {
        int posStart = findFirstPosHeading(section);
        String area  = (posStart >= 0) ? section.substring(posStart) : section;

        int olStart = area.indexOf("<ol");
        if (olStart == -1) return null;

        int searchFrom = olStart;
        int attempts   = 0;
        while (attempts++ < 20) {
            int liStart = area.indexOf("<li", searchFrom);
            if (liStart == -1) break;

            int liClose = area.indexOf(">", liStart);
            int liEnd   = area.indexOf("</li>", liClose);
            if (liClose == -1 || liEnd == -1) break;

            // Skip Wiktionary's placeholder empty list items
            String liTag = area.substring(liStart, liClose + 1);
            if (liTag.contains("mw-empty-elt")) {
                searchFrom = liEnd + 5;
                continue;
            }

            String liContent = area.substring(liClose + 1, liEnd);
            liContent = removeTagBlock(liContent, "dl"); // removes example sentences
            liContent = removeTagBlock(liContent, "ul"); // removes sub-sense bullets

            String raw = collapseWhitespace(stripTags(liContent));
            // Cut off any citation text that starts after a period followed by a year
            raw = truncateAtCitation(raw);
            if (raw.length() > 5) return raw;

            searchFrom = liEnd + 5;
        }
        return null;
    }

    // Extracts an example sentence from the first definition list item.
    // Modern Wiktionary pages wrap examples in <div class="h-usage-example">,
    // so we look for that first. As a fallback we scan <dd> elements.
    // In both cases we skip anything that starts with a 4-digit year because
    // those are old historical citations (like "1611, King James Bible..."),
    // not the kind of practical modern examples we want to show.
    private String extractExample(String section) {
        int posStart = findFirstPosHeading(section);
        String area  = (posStart >= 0) ? section.substring(posStart) : section;

        int olStart = area.indexOf("<ol");
        if (olStart == -1) return null;

        // Find the first real (non-empty) <li> that contains the definition
        int searchFrom = olStart;
        String liContent = null;
        int attempts = 0;
        while (attempts++ < 20) {
            int liStart = area.indexOf("<li", searchFrom);
            if (liStart == -1) break;
            int liClose = area.indexOf(">", liStart);
            int liEnd   = area.indexOf("</li>", liClose);
            if (liClose == -1 || liEnd == -1) break;
            String liTag = area.substring(liStart, liClose + 1);
            if (!liTag.contains("mw-empty-elt")) {
                liContent = area.substring(liClose + 1, liEnd);
                break;
            }
            searchFrom = liEnd + 5;
        }
        if (liContent == null) return null;

        // Method 1: look for the modern Wiktionary usage example div
        String exMarker = "h-usage-example";
        int exPos = liContent.indexOf(exMarker);
        while (exPos != -1) {
            int exClose = liContent.indexOf(">", exPos);
            int exEnd   = liContent.indexOf("</div>", exClose);
            if (exClose != -1 && exEnd != -1) {
                String raw = collapseWhitespace(
                        stripTags(liContent.substring(exClose + 1, exEnd)));
                // Skip historical citations — we only want modern sentences
                if (raw.length() > 5 && !startsWithYear(raw)) return raw;
            }
            exPos = liContent.indexOf(exMarker, exPos + 1);
        }

        // Method 2: fall back to <dd> elements inside the list item
        int ddFrom = 0;
        int ddAttempts = 0;
        while (ddAttempts++ < 10) {
            int ddStart = liContent.indexOf("<dd", ddFrom);
            if (ddStart == -1) break;
            int ddClose = liContent.indexOf(">", ddStart);
            int ddEnd   = liContent.indexOf("</dd>", ddClose);
            if (ddClose == -1 || ddEnd == -1) break;

            String ddContent = liContent.substring(ddClose + 1, ddEnd);
            String ddText = collapseWhitespace(stripTags(ddContent));
            // Skip synonym/antonym lines and anything that looks like a historical citation
            if (!ddText.toLowerCase().contains("synonym")
                    && !ddText.toLowerCase().contains("antonym")
                    && !ddText.toLowerCase().contains("thesaurus")
                    && !startsWithYear(ddText)
                    && ddText.length() > 5) {
                return ddText.replaceAll("^[:\\-\\s]+", "").trim();
            }
            ddFrom = ddEnd + 5;
        }
        return null;
    }

    // Extracts the etymology from the Etymology section of the page.
    // Strategy: find the Etymology heading, then find the next h2/h3 to mark the
    // end of that section, then look for a <p> paragraph inside that window.
    // We try three marker IDs because Wiktionary sometimes uses Etymology_1,
    // Etymology_2 etc. when a word has multiple origins.
    private String extractEtymology(String section) {
        String[] etMarkers = { "id=\"Etymology\"", "id=\"Etymology_1\"",
                               "id=\"Etymology_2\"" };
        for (String marker : etMarkers) {
            int etPos = section.indexOf(marker);
            if (etPos == -1) continue;

            // Find where the Etymology section ends (next heading tag)
            int nextHeading = Integer.MAX_VALUE;
            for (String tag : new String[]{"<h2", "<h3", "<h4"}) {
                int idx = section.indexOf(tag, etPos + marker.length());
                if (idx != -1 && idx < nextHeading) nextHeading = idx;
            }
            String etSection = (nextHeading == Integer.MAX_VALUE)
                    ? section.substring(etPos)
                    : section.substring(etPos, nextHeading);

            // Look for the first <p> inside this section
            int pStart = etSection.indexOf("<p");
            if (pStart == -1) continue;
            int pClose = etSection.indexOf(">", pStart);
            int pEnd   = etSection.indexOf("</p>", pClose);
            if (pClose == -1 || pEnd == -1) continue;

            // Cap at 800 chars to avoid reading in too much
            String raw = collapseWhitespace(
                    stripTags(etSection.substring(pClose + 1,
                            Math.min(pEnd, pClose + 800))));
            if (raw.length() > 5) return raw;
        }
        return null;
    }

    // Returns the position of the first POS heading found in the section.
    // Used by the definition and example extractors to know where to start looking.
    private int findFirstPosHeading(String section) {
        int first = Integer.MAX_VALUE;
        for (String pos : POS_NAMES) {
            String marker = "id=\"" + pos.replace(" ", "_") + "\"";
            int idx = section.indexOf(marker);
            if (idx != -1 && idx < first) first = idx;
        }
        return (first == Integer.MAX_VALUE) ? -1 : first;
    }

    // Removes all <script>...</script> blocks from the HTML.
    // Wiktionary embeds a lot of JSON-LD structured data and analytics code
    // in script tags, which would confuse our text extractors if left in.
    private String removeScriptBlocks(String html) {
        if (html == null) return "";
        StringBuilder sb   = new StringBuilder(html.length());
        String openTag     = "<script";
        String closeTag    = "</script>";
        int pos = 0;
        while (pos < html.length()) {
            int start = html.toLowerCase().indexOf(openTag, pos);
            if (start == -1) { sb.append(html, pos, html.length()); break; }
            sb.append(html, pos, start);
            int end = html.toLowerCase().indexOf(closeTag, start);
            if (end == -1) break;
            pos = end + closeTag.length();
        }
        return sb.toString();
    }

    // Removes all occurrences of a specific tag and its content from a fragment.
    // Used to strip <dl> (which contains example sentences) from the definition
    // text, and <ul> blocks which contain sub-sense lists we don't want.
    private String removeTagBlock(String html, String tagName) {
        String open  = "<" + tagName;
        String close = "</" + tagName + ">";
        StringBuilder sb = new StringBuilder(html);
        int pos = 0;
        while (true) {
            int start = sb.indexOf(open, pos);
            if (start == -1) break;
            int end = sb.indexOf(close, start);
            if (end == -1) break;
            sb.delete(start, end + close.length());
            // Don't advance pos — there might be another block at the same position
        }
        return sb.toString();
    }

    // Removes all HTML tags from a string by walking through character by character.
    // Everything inside < > angle brackets gets dropped, everything outside is kept.
    private String stripTags(String html) {
        if (html == null) return "";
        StringBuilder sb = new StringBuilder(html.length());
        boolean inTag    = false;
        for (int i = 0; i < html.length(); i++) {
            char c = html.charAt(i);
            if      (c == '<') inTag = true;
            else if (c == '>') inTag = false;
            else if (!inTag)   sb.append(c);
        }
        return sb.toString();
    }

    // Collapses all runs of whitespace down to a single space and trims the ends.
    // Also calls decodeEntities() so any leftover HTML entities get converted
    // to their real characters before we return the cleaned string.
    private String collapseWhitespace(String s) {
        if (s == null) return "";
        return decodeEntities(s).replaceAll("\\s+", " ").trim();
    }

    // Converts HTML entities in a string back to real characters.
    // Wiktionary uses a lot of these — for example &#91; is "[", &#160; is a
    // non-breaking space, &mdash; is an em dash, etc.
    // We handle both decimal numeric entities (&#160;), hex entities (&#xA0;),
    // and the most common named entities (&amp;, &lt;, &gt;, &nbsp;, &mdash; etc.)
    private String decodeEntities(String s) {
        if (s == null || !s.contains("&")) return s == null ? "" : s;
        StringBuilder sb = new StringBuilder(s.length());
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == '&') {
                int semi = s.indexOf(';', i);
                // Only treat it as an entity if the semicolon is nearby (within 10 chars)
                if (semi != -1 && semi - i <= 10) {
                    String entity = s.substring(i + 1, semi);
                    if (entity.startsWith("#x") || entity.startsWith("#X")) {
                        // Hex numeric entity like &#x2019;
                        try {
                            int code = Integer.parseInt(entity.substring(2), 16);
                            sb.append((char) code);
                            i = semi + 1;
                            continue;
                        } catch (NumberFormatException ignore) {}
                    } else if (entity.startsWith("#")) {
                        // Decimal numeric entity like &#160;
                        try {
                            int code = Integer.parseInt(entity.substring(1));
                            sb.append((char) code);
                            i = semi + 1;
                            continue;
                        } catch (NumberFormatException ignore) {}
                    } else {
                        // Named entity — handle the most common ones
                        switch (entity) {
                            case "amp":   sb.append('&');  i = semi + 1; continue;
                            case "lt":    sb.append('<');  i = semi + 1; continue;
                            case "gt":    sb.append('>');  i = semi + 1; continue;
                            case "nbsp":  sb.append(' ');  i = semi + 1; continue;
                            case "quot":  sb.append('"');  i = semi + 1; continue;
                            case "apos":  sb.append('\''); i = semi + 1; continue;
                            case "mdash": sb.append('—');  i = semi + 1; continue;
                            case "ndash": sb.append('–');  i = semi + 1; continue;
                            case "lsquo": sb.append('\u2018'); i = semi + 1; continue;
                            case "rsquo": sb.append('\u2019'); i = semi + 1; continue;
                            case "ldquo": sb.append('\u201C'); i = semi + 1; continue;
                            case "rdquo": sb.append('\u201D'); i = semi + 1; continue;
                        }
                    }
                }
                sb.append(c);
            } else {
                sb.append(c);
            }
            i++;
        }
        return sb.toString();
    }

    // Wiktionary definitions sometimes include inline citations like:
    //   "capable of lasting only briefly. 1526, William Tyndale, The New Testament..."
    // This method finds the pattern ". YYYY" (a period followed by a 4-digit year)
    // and cuts the string there, so we only keep the actual definition text.
    private String truncateAtCitation(String raw) {
        if (raw == null) return "";
        for (int i = 0; i < raw.length() - 6; i++) {
            if (raw.charAt(i) == '.' && raw.charAt(i + 1) == ' '
                    && Character.isDigit(raw.charAt(i + 2))
                    && Character.isDigit(raw.charAt(i + 3))
                    && Character.isDigit(raw.charAt(i + 4))
                    && Character.isDigit(raw.charAt(i + 5))) {
                return raw.substring(0, i + 1).trim();
            }
        }
        return raw;
    }

    // Returns true if the string starts with a 4-digit year like "1611, " or "1526 ".
    // We use this to skip historical quotations in the example extractor since
    // those are old Bible verses or 16th-century texts, not useful modern examples.
    private boolean startsWithYear(String s) {
        if (s == null || s.length() < 5) return false;
        return Character.isDigit(s.charAt(0))
                && Character.isDigit(s.charAt(1))
                && Character.isDigit(s.charAt(2))
                && Character.isDigit(s.charAt(3))
                && (s.charAt(4) == ',' || s.charAt(4) == ' ');
    }

    // Returns true if the string is null or blank — used to decide whether to
    // fill in "N/A" for a field that couldn't be extracted
    private boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
