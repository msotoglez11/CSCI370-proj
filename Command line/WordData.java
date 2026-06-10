import java.io.Serializable;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

// This class represents a single dictionary entry that the program fetches
// from Wiktionary. Every word the user looks up and saves becomes one WordData
// object. It holds all the information for that word: the definition, part of
// speech, pronunciation, syllables, an example sentence, etymology, where it
// came from, who saved it, and when.
//
// Requirement 3 says the storage structure needs to save and load data from a
// text file. The toCSV() and fromCSV() methods handle that — each WordData
// gets turned into one pipe-delimited line in storage.txt.
//
// I use pipe (|) as the separator instead of commas because definitions and
// examples contain commas all the time, which would break a comma-separated file.
//
// The class implements Serializable just so Java doesn't complain about it
// being stored in collections — the actual persistence uses plain text, not
// Java binary serialization.

public class WordData implements Serializable {

    private static final long serialVersionUID = 1L;

    // This formatter is used when generating the timestamp at save time
    // and when reading timestamps back from the file
    private static final DateTimeFormatter FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // wordId is the HashMap key — always lowercase so lookups are consistent
    // (e.g. "Ephemeral" and "ephemeral" map to the same entry)
    private String wordId;

    // word is the display form as it appears on Wiktionary
    private String word;

    // Linguistic fields pulled from the Wiktionary page
    private String partOfSpeech;  // e.g. "noun", "verb", "adjective"
    private String syllables;     // e.g. "e·phem·er·al"
    private String pronunciation; // IPA transcription, e.g. "/ɪˈfɛm.ər.əl/"
    private String definition;    // the first definition listed on the page
    private String example;       // an example sentence from the page
    private String etymology;     // word origin / history

    // Metadata — where it came from and who saved it
    private String dictionaryUrl; // the Wiktionary URL we fetched
    private String timestamp;     // when this record was created
    private String addedBy;       // the username of whoever saved it

    // This is the main constructor. It takes all the parsed fields and fills
    // in the object. The timestamp is generated automatically right now so we
    // always know exactly when the word was looked up.
    public WordData(String wordId, String word, String partOfSpeech,
                    String syllables, String pronunciation,
                    String definition, String example, String etymology,
                    String dictionaryUrl, String addedBy) {
        this.wordId        = wordId;
        this.word          = word;
        this.partOfSpeech  = partOfSpeech;
        this.syllables     = syllables;
        this.pronunciation = pronunciation;
        this.definition    = definition;
        this.example       = example;
        this.etymology     = etymology;
        this.dictionaryUrl = dictionaryUrl;
        this.addedBy       = addedBy;
        this.timestamp     = LocalDateTime.now().format(FORMATTER);
    }

    // Getters — these are used everywhere in the GUI to display the word info

    // wordId is the lowercase HashMap key, used internally for lookups
    public String getWordId()        { return wordId; }

    // word is the display name shown in the UI
    public String getWord()          { return word; }

    public String getPartOfSpeech()  { return partOfSpeech; }
    public String getSyllables()     { return syllables; }
    public String getPronunciation() { return pronunciation; }
    public String getDefinition()    { return definition; }
    public String getExample()       { return example; }
    public String getEtymology()     { return etymology; }
    public String getDictionaryUrl() { return dictionaryUrl; }
    public String getTimestamp()     { return timestamp; }
    public String getAddedBy()       { return addedBy; }

    // Setters — used if someone modifies a field on an existing record

    public void setPartOfSpeech(String partOfSpeech)   { this.partOfSpeech = partOfSpeech; }
    public void setSyllables(String syllables)         { this.syllables = syllables; }
    public void setPronunciation(String pronunciation) { this.pronunciation = pronunciation; }
    public void setDefinition(String definition)       { this.definition = definition; }
    public void setExample(String example)             { this.example = example; }
    public void setEtymology(String etymology)         { this.etymology = etymology; }

    // setTimestamp is used when loading from a file — we want to restore the
    // original timestamp, not overwrite it with right now
    public void setTimestamp(String timestamp)         { this.timestamp = timestamp; }
    public void setAddedBy(String addedBy)             { this.addedBy = addedBy; }

    // Converts this object into a single pipe-delimited line for writing to
    // storage.txt. There are 11 fields total. The safe() helper makes sure
    // we write an empty string instead of "null" if a field wasn't filled in.
    public String toCSV() {
        return String.join("|",
                safe(wordId), safe(word), safe(partOfSpeech),
                safe(syllables), safe(pronunciation),
                safe(definition), safe(example), safe(etymology),
                safe(dictionaryUrl), safe(addedBy), safe(timestamp));
    }

    // Reads one pipe-delimited line from storage.txt back into a WordData object.
    // If the line is missing fields or can't be parsed, it returns null so the
    // caller knows to skip it.
    public static WordData fromCSV(String csv) {
        if (csv == null || csv.trim().isEmpty()) return null;
        String[] parts = csv.split("\\|", -1);
        if (parts.length < 11) return null;
        try {
            WordData wd = new WordData(
                    parts[0].trim(), parts[1].trim(), parts[2].trim(),
                    parts[3].trim(), parts[4].trim(),
                    parts[5].trim(), parts[6].trim(), parts[7].trim(),
                    parts[8].trim(), parts[9].trim()
            );
            // Restore the original timestamp instead of using the current time
            wd.setTimestamp(parts[10].trim());
            return wd;
        } catch (Exception e) {
            System.err.println("WordData.fromCSV: parse error on line: " + csv);
            return null;
        }
    }

    // Returns the field value as-is, or an empty string if it's null.
    // This prevents "null" from being written literally into the text file.
    private String safe(String s) {
        return s != null ? s : "";
    }

    // toString gives a quick one-line summary, useful for debugging in the console
    @Override
    public String toString() {
        return String.format("%-20s [%-12s] %s",
                word, partOfSpeech, definition.length() > 60
                        ? definition.substring(0, 57) + "..." : definition);
    }
}
