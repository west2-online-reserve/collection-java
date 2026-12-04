package org.west2.learning;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Builds the offline snapshot from OMEGA results and the entry list. */
public final class FetchData {
    private static final int EXPECTED_PLAYER_COUNT = 89;
    private static final int DOWNLOAD_ATTEMPTS = 2;
    private static final Duration RETRY_DELAY = Duration.ofSeconds(2);
    public static final String SOURCE =
            "https://www.omegatiming.com/File/00011A0102FFFFFFFFFFFFFFFFFFFFC0.xml";
    public static final String ENTRY_SOURCE =
            "https://www.omegatiming.com/File/00011A0102FFFFFFFFFFFFFFFFFFFF02.pdf";
    private static final Pattern ENTRY_LINE = Pattern.compile(
            "^(?<country>[A-Z]{3})(?<name>.+?) +\\d{1,2} [A-Z]{3} "
                    + "(?:19|20)\\d{2} .+(?<gender>[FM])$");
    private static final Map<String, String> EVENT_CODES = Map.of(
            "F3OF", "women 3m springboard",
            "F10OF", "women 10m platform",
            "F3SYNOF", "women 3m synchronised",
            "F10SYNOF", "women 10m synchronised",
            "M3OF", "men 3m springboard",
            "M10OF", "men 10m platform",
            "M3SYNOF", "men 3m synchronised",
            "M10SYNOF", "men 10m synchronised");
    private static final Map<String, String> COUNTRIES = Map.ofEntries(
            Map.entry("AUS", "Australia"), Map.entry("CAN", "Canada"),
            Map.entry("CHN", "China"), Map.entry("COL", "Colombia"),
            Map.entry("ESP", "Spain"), Map.entry("FRA", "France"),
            Map.entry("GBR", "Great Britain"), Map.entry("GER", "Germany"),
            Map.entry("ITA", "Italy"), Map.entry("JPN", "Japan"),
            Map.entry("MEX", "Mexico"), Map.entry("PRK", "North Korea"),
            Map.entry("RUS", "Russia"), Map.entry("SUI", "Switzerland"),
            Map.entry("UKR", "Ukraine"), Map.entry("USA", "United States"));

    private FetchData() {}

    public static void main(String[] args) throws Exception {
        if (args.length != 0 && (args.length != 3 || !args[0].equals("--files"))) {
            System.err.println("用法: java -cp target/DWASearch.jar org.west2.learning.FetchData [--files 成绩.xml 名单.pdf]");
            System.exit(2);
        }
        byte[] xml = args.length == 0 ? download(SOURCE) : Files.readAllBytes(Path.of(args[1]));
        byte[] pdf = args.length == 0 ? download(ENTRY_SOURCE) : Files.readAllBytes(Path.of(args[2]));
        ContestData data = parse(xml, pdf, Instant.now().toString());
        Path destination = Path.of("data.json");
        new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT).writeValue(destination.toFile(), data);
        System.out.println("已生成 " + destination.toAbsolutePath() + "，选手 "
                + data.players().size() + " 人，决赛 " + data.events().size() + " 项。");
    }

    static byte[] download(String url) throws IOException, InterruptedException {
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15))
                .version(HttpClient.Version.HTTP_1_1).followRedirects(HttpClient.Redirect.NORMAL).build();
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(40))
                .header("User-Agent", "DWASearch-learning/1.0")
                .header("Accept", "application/xml, text/xml, application/pdf")
                .GET().build();
        IOException lastFailure = null;
        for (int attempt = 1; attempt <= DOWNLOAD_ATTEMPTS; attempt++) {
            if (attempt > 1) {
                Thread.sleep(RETRY_DELAY.toMillis());
            }

            HttpResponse<byte[]> response;
            try {
                response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
            } catch (IOException exception) {
                lastFailure = exception;
                continue;
            }

            int status = response.statusCode();
            if (status == 200) {
                return response.body();
            }
            if (status == 403 || status == 429) {
                throw new IOException("官网返回 HTTP " + status + "，请检查访问限制");
            }
            lastFailure = new IOException("官网返回 HTTP " + status);
        }
        throw lastFailure;
    }

    public static ContestData parse(byte[] xml, byte[] pdf, String capturedAt) throws IOException {
        XmlResults results = readResults(xml);
        List<ContestData.Player> roster = mergeRoster(results.playersById(), readEntryList(pdf));
        ContestData snapshot = new ContestData(SOURCE + " ; " + ENTRY_SOURCE,
                capturedAt, roster, results.finalsByEvent());
        DataLoader.validate(snapshot);
        return snapshot;
    }

    private static Element readResultsRoot(byte[] xml) throws IOException {
        final Document document;
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            document = factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
        } catch (ParserConfigurationException | SAXException exception) {
            throw new IOException("官方 XML 无法解析", exception);
        }
        Element root = document.getDocumentElement();
        if (!"diving".equals(root.getTagName())
                || !text(root, "title").contains("Super Final")
                || !"2026-05-01".equals(text(root, "startdate"))) {
            throw new IOException("XML 不是 2026 北京跳水世界杯超级总决赛");
        }
        return root;
    }

    private static XmlResults readResults(byte[] xml) throws IOException {
        Element root = readResultsRoot(xml);
        Map<String, ContestData.Player> playersById = new LinkedHashMap<>();
        Map<String, List<ContestData.Result>> finalsByEvent = new LinkedHashMap<>();
        for (Element event : children(root, "event")) {
            String finalEventName = EVENT_CODES.get(event.getAttribute("name"));
            Element divers = child(event, "divers");
            if (divers == null) {
                continue;
            }

            // Earlier rounds still contribute athletes to the roster.
            List<ContestData.Result> finalResults = new ArrayList<>();
            for (Element diver : children(divers, "diver")) {
                boolean hasPartner = !text(diver, "id2").isBlank();
                addPlayer(playersById, diver, "1");
                if (hasPartner) {
                    addPlayer(playersById, diver, "2");
                }
                String rank = text(diver, "rank");
                if (finalEventName != null && !rank.isBlank()) {
                    finalResults.add(readFinalResult(diver, rank, hasPartner));
                }
            }
            if (finalEventName != null) {
                finalsByEvent.put(finalEventName, finalResults);
            }
        }
        return new XmlResults(playersById, finalsByEvent);
    }

    private static ContestData.Result readFinalResult(Element diver, String rank, boolean hasPartner)
            throws IOException {
        String name = fullName(diver, "1");
        if (hasPartner) {
            name += " / " + fullName(diver, "2");
        }
        Element dives = child(diver, "results");
        if (dives == null) {
            throw new IOException("缺少逐跳成绩: " + name);
        }
        List<String> scores = new ArrayList<>();
        for (Element dive : children(dives, "dive")) {
            scores.add(text(dive, "points"));
        }
        try {
            return new ContestData.Result(name, Integer.parseInt(rank), scores, text(diver, "score"));
        } catch (NumberFormatException exception) {
            throw new IOException("排名无效: " + name, exception);
        }
    }

    private record XmlResults(Map<String, ContestData.Player> playersById,
                              Map<String, List<ContestData.Result>> finalsByEvent) {}

    private static List<ContestData.Player> readEntryList(byte[] pdf) throws IOException {
        String content;
        try (PDDocument document = Loader.loadPDF(pdf)) {
            content = new PDFTextStripper().getText(document);
        }
        if (!content.contains("Entry List by Name") || !content.contains("Super Final 2026")) {
            throw new IOException("PDF 不是本届官方报名名单");
        }

        List<ContestData.Player> entries = parseEntryLines(content);
        if (entries.size() != EXPECTED_PLAYER_COUNT) {
            throw new IOException("报名名单应有 " + EXPECTED_PLAYER_COUNT
                    + " 人，实际读取 " + entries.size() + " 人；请检查 PDF 格式");
        }
        return entries;
    }

    private static List<ContestData.Player> mergeRoster(
            Map<String, ContestData.Player> resultsById, List<ContestData.Player> entries) throws IOException {
        Map<String, ContestData.Player> resultsByName = indexByName(resultsById.values(), "成绩 XML");
        Map<String, ContestData.Player> entriesByName = indexByName(entries, "报名 PDF");

        // Use XML display names for athletes also listed in the results.
        List<ContestData.Player> roster = new ArrayList<>(resultsById.values());
        for (ContestData.Player player : resultsById.values()) {
            if (!entriesByName.containsKey(normalizeName(player.fullName()))) {
                throw new IOException("成绩 XML 的选手未出现在报名名单: " + player.fullName());
            }
        }
        for (ContestData.Player entry : entries) {
            ContestData.Player resultPlayer = resultsByName.get(normalizeName(entry.fullName()));
            if (resultPlayer == null) {
                roster.add(entry);
            } else if (!resultPlayer.gender().equals(entry.gender())
                    || !resultPlayer.country().equals(entry.country())) {
                throw new IOException("报名名单与成绩 XML 的选手信息冲突: " + entry.fullName());
            }
        }
        return roster;
    }

    private static Map<String, ContestData.Player> indexByName(
            Iterable<ContestData.Player> players, String source) throws IOException {
        Map<String, ContestData.Player> byName = new LinkedHashMap<>();
        for (ContestData.Player player : players) {
            String key = normalizeName(player.fullName());
            if (key.isEmpty() || byName.putIfAbsent(key, player) != null) {
                throw new IOException(source + " 中有无法唯一匹配的姓名: " + player.fullName());
            }
        }
        return byName;
    }

    /** Converts PDFBox's compact text lines into roster records. */
    static List<ContestData.Player> parseEntryLines(String content) throws IOException {
        List<ContestData.Player> entries = new ArrayList<>();
        for (String line : content.split("\\R")) {
            Matcher match = ENTRY_LINE.matcher(line.strip());
            if (!match.matches()) continue;
            String countryCode = match.group("country");
            String country = COUNTRIES.get(countryCode);
            if (country == null) throw new IOException("报名名单有未知国家代码: " + countryCode);

            String pdfName = match.group("name").trim();
            String[] nameParts = pdfName.split(" ", 2);
            String lastName = nameParts[0].toUpperCase(Locale.ROOT);
            String fullName = nameParts.length == 1 ? lastName : lastName + " " + nameParts[1];
            String gender = match.group("gender").equals("F") ? "Female" : "Male";
            entries.add(new ContestData.Player(fullName, lastName, gender, country));
        }
        return entries;
    }

    private static String normalizeName(String name) {
        return Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replaceAll("[^A-Za-z]", "")
                .toLowerCase(Locale.ROOT);
    }

    private static void addPlayer(Map<String, ContestData.Player> players, Element diver, String suffix)
            throws IOException {
        String id = text(diver, "id" + suffix);
        String countryCode = text(diver, "nation" + suffix);
        String country = COUNTRIES.get(countryCode);
        if (id.isBlank() || country == null) throw new IOException("选手 ID 或国家代码缺失: " + countryCode);
        String gender = switch (text(diver, "gender" + suffix)) {
            case "F" -> "Female";
            case "M" -> "Male";
            default -> throw new IOException("选手性别缺失: " + id);
        };
        String lastName = text(diver, "surname" + suffix);
        ContestData.Player player = new ContestData.Player(fullName(diver, suffix),
                lastName, gender, country);
        ContestData.Player existing = players.putIfAbsent(id, player);
        if (existing != null && !existing.equals(player)) {
            throw new IOException("同一选手在官方 XML 中有冲突记录: " + id);
        }
    }

    private static String fullName(Element diver, String suffix) {
        String surname = text(diver, "surname" + suffix);
        String given = text(diver, "name" + suffix).toLowerCase(Locale.ROOT);
        StringBuilder title = new StringBuilder();
        boolean upper = true;
        for (char c : given.toCharArray()) {
            title.append(upper ? Character.toUpperCase(c) : c);
            upper = c == ' ' || c == '-';
        }
        return surname + " " + title;
    }

    private static Element child(Element parent, String name) {
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element element && name.equals(element.getTagName())) return element;
        }
        return null;
    }

    private static List<Element> children(Element parent, String name) {
        List<Element> result = new ArrayList<>();
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element element && name.equals(element.getTagName())) result.add(element);
        }
        return result;
    }

    private static String text(Element parent, String name) {
        Element child = child(parent, name);
        return child == null ? "" : child.getTextContent().trim();
    }
}

