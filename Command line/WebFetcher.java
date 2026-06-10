import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

// WebFetcher handles all the HTTP communication with en.wiktionary.org.
// This is how the program downloads word pages to parse (Requirement 1 and 2).
//
// The workflow is:
//   1. buildSearchUrl(word) turns the user's word into a Wiktionary URL
//   2. fetchPage(url) opens an HTTP GET connection and downloads the HTML
//   3. The HTML is written to a temp file on disk (temp_page.html), then
//      read back as a String — this is what Requirement 2 asks for
//   4. That String gets handed to DictionaryParser to extract the word fields
//   5. cleanupTempFile() deletes the temp file once we're done with it
//
// I chose Wiktionary because it's fully server-side rendered — the HTML we
// get back from HttpURLConnection already contains all the definition text.
// Sites like Dictionary.com use JavaScript to inject content at runtime,
// which plain HttpURLConnection can't handle. Wiktionary just works.

public class WebFetcher {

    // The base domain — used for building absolute URLs from relative hrefs
    public static final String DICT_BASE = "https://en.wiktionary.org";

    // Every word entry is at this URL with the word appended at the end
    public static final String DICT_BROWSE = "https://en.wiktionary.org/wiki/";

    // The temporary file where we save the downloaded HTML before parsing
    private static final String TEMP_FILE = "temp_page.html";

    // How long to wait before giving up on a connection (15 seconds)
    private static final int TIMEOUT_MS = 15000;

    // Tracks the final URL after following any redirects, so the parser can
    // record where the page actually came from
    private String lastFetchedUrl = "";

    // A real browser User-Agent header — helps avoid any edge-case blocking
    // even though Wiktionary is open access
    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/120.0.0.0 Safari/537.36";

    // This is the main method — it opens the URL, downloads the HTML, saves it
    // to the temp file, reads it back, and returns the full HTML as a String.
    // Returns null if the connection fails or the server returns a non-200 status.
    public String fetchPage(String urlString) {
        lastFetchedUrl = urlString;
        try {
            URL url = new URL(urlString);
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();

            // Set up headers to look like a real browser request
            connection.setRequestMethod("GET");
            connection.setRequestProperty("User-Agent", USER_AGENT);
            connection.setRequestProperty("Accept",
                    "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8");
            connection.setRequestProperty("Accept-Language", "en-US,en;q=0.5");
            connection.setRequestProperty("Connection", "keep-alive");
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            // Don't follow redirects automatically — we want to track the final URL
            connection.setInstanceFollowRedirects(false);

            int responseCode = connection.getResponseCode();

            // If the server redirects us (e.g. case-folding), follow it manually
            // so we can record the actual URL that served the page
            if (responseCode == HttpURLConnection.HTTP_MOVED_TEMP
                    || responseCode == HttpURLConnection.HTTP_MOVED_PERM
                    || responseCode == 307
                    || responseCode == 308) {
                String location = connection.getHeaderField("Location");
                if (location != null && !location.isEmpty()) {
                    connection.disconnect();
                    // Make relative URLs absolute before recursing
                    if (!location.startsWith("http")) {
                        location = DICT_BASE + location;
                    }
                    return fetchPage(location); // follow the redirect
                }
            }

            // Anything other than 200 OK means the word wasn't found
            if (responseCode != HttpURLConnection.HTTP_OK) {
                System.err.println("WebFetcher: HTTP " + responseCode + " for " + urlString);
                connection.disconnect();
                return null;
            }

            // Write the HTML to disk, then read it back as a String
            lastFetchedUrl = urlString;
            writeToTempFile(connection.getInputStream());
            connection.disconnect();
            return readTempFile();

        } catch (IOException e) {
            System.err.println("WebFetcher.fetchPage: " + e.getMessage());
            return null;
        }
    }

    // Returns the URL that was actually fetched (after any redirects).
    // SearchPanel uses this to store the correct source URL in WordData.
    public String getLastFetchedUrl() {
        return lastFetchedUrl;
    }

    // Reads the HTTP response stream line by line and writes it to temp_page.html.
    // This is the "download to file" step mentioned in Requirement 2.
    private void writeToTempFile(InputStream inputStream) throws IOException {
        try (BufferedReader reader =
                     new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8));
             BufferedWriter writer =
                     new BufferedWriter(new FileWriter(TEMP_FILE))) {
            String line;
            while ((line = reader.readLine()) != null) {
                writer.write(line);
                writer.newLine();
            }
        }
    }

    // Reads the temp file back into a single String so the parser can work on it.
    // Returns null if something goes wrong reading the file.
    private String readTempFile() {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new FileReader(TEMP_FILE))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append("\n");
            }
        } catch (IOException e) {
            System.err.println("WebFetcher.readTempFile: " + e.getMessage());
            return null;
        }
        return sb.toString();
    }

    // Builds the full Wiktionary URL for a word by appending it to the base URL.
    // Spaces become underscores because that's how Wiktionary formats its URLs.
    // The word is lowercased so "Ephemeral" and "ephemeral" go to the same page.
    public String buildSearchUrl(String word) {
        String cleaned = word.trim().toLowerCase().replace(" ", "_");
        return DICT_BROWSE + cleaned;
    }

    // Turns a relative href from the page into an absolute URL.
    // Used when we want to store the source URL properly.
    public String buildFullUrl(String href) {
        if (href == null || href.isEmpty()) return DICT_BASE;
        if (href.startsWith("http")) return href;
        return DICT_BASE + (href.startsWith("/") ? href : "/" + href);
    }

    // Removes the temp HTML file from disk once we're done parsing.
    // Called by SearchPanel after the parse is finished.
    public void cleanupTempFile() {
        File temp = new File(TEMP_FILE);
        if (temp.exists()) {
            temp.delete();
        }
    }
}
