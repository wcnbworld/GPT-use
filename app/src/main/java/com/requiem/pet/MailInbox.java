package com.requiem.pet;

import java.io.*;
import java.net.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.net.ssl.*;

/** The small read-only subset of IMAP needed to count arrivals and preview new messages. */
final class MailInbox {
    static final int PORT = 993;
    static final long MAX_UID = 4294967295L;
    private static final int MAX_PREVIEW_COUNT = 3;
    private static final int MAX_LITERAL_BYTES = 32 * 1024;
    private static final Pattern CURSOR = Pattern.compile("^\\*(?: OK)? \\[(UIDVALIDITY|UIDNEXT) ([0-9]{1,10})\\](?: .*)?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern LITERAL_SUFFIX = Pattern.compile(".*\\{([0-9]{1,7})\\+?\\}$");
    private static final Pattern RFC2047 = Pattern.compile("=\\?([^?\\s]+)\\?([BbQq])\\?([^?\\s]*)\\?=");
    private static final Pattern CHARSET_PARAM = Pattern.compile("charset\\s*=\\s*\"?([A-Za-z0-9._\\-]+)\"?", Pattern.CASE_INSENSITIVE);
    private static final Pattern BOUNDARY_PARAM = Pattern.compile("boundary\\s*=\\s*(?:\"([^\"]+)\"|([^;\\s]+))", Pattern.CASE_INSENSITIVE);
    private static final Pattern HTML_BLOCK = Pattern.compile("<(style|script|head)[^>]*>[\\s\\S]*?</\\1>", Pattern.CASE_INSENSITIVE);
    private static final Pattern HTML_TAG = Pattern.compile("<[^>]+>");
    private static final Pattern NUM_ENTITY = Pattern.compile("&#(x?[0-9A-Fa-f]+);");
    private static final Pattern EXISTS_LINE = Pattern.compile("^\\* ([0-9]{1,10}) EXISTS$", Pattern.CASE_INSENSITIVE);
    private static final Pattern RECENT_LINE = Pattern.compile("^\\* ([0-9]{1,10}) RECENT$", Pattern.CASE_INSENSITIVE);

    record Cursor(long validity, long next, int arrivals) {}
    record Preview(long uid, String from, String subject, String snippet) {}
    record CheckResult(Cursor cursor, List<Preview> previews) {}
    enum IdleOutcome { NEW_MAIL, TIMEOUT, UNSUPPORTED, CLOSED }
    static final class LoginRejected extends IOException {}

    static Cursor check(String host, String address, String password, long validity, long next) throws IOException {
        return checkWithPreviews(host, address, password, validity, next, false).cursor();
    }

    static CheckResult checkWithPreviews(String host, String address, String password, long validity, long next) throws IOException {
        return checkWithPreviews(host, address, password, validity, next, true);
    }

    private static CheckResult checkWithPreviews(String host, String address, String password, long validity, long next, boolean fetchPreviews) throws IOException {
        try (Socket link = new Socket()) {
            link.connect(new InetSocketAddress(host, PORT), 8000);
            link.setSoTimeout(8000);
            try (SSLSocket tls = (SSLSocket)((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(link, host, PORT, true)) {
                SSLParameters parameters = tls.getSSLParameters();
                parameters.setEndpointIdentificationAlgorithm("HTTPS");
                tls.setSSLParameters(parameters);
                tls.startHandshake();
                return readInternal(tls.getInputStream(), tls.getOutputStream(), address, password, validity, next, fetchPreviews);
            }
        }
    }

    static Cursor read(InputStream input, OutputStream output, String address, String password, long validity, long next) throws IOException {
        return readInternal(input, output, address, password, validity, next, false).cursor();
    }

    static CheckResult readWithPreviews(InputStream input, OutputStream output, String address, String password, long validity, long next) throws IOException {
        return readInternal(input, output, address, password, validity, next, true);
    }

    static IdleOutcome idleWait(String host, String address, String password, int idleTimeoutMs,
                                AtomicReference<Socket> activeSocket, AtomicBoolean stopFlag) throws IOException {
        Socket link = new Socket();
        SSLSocket tls = null;
        try {
            if (activeSocket != null) activeSocket.set(link);
            link.connect(new InetSocketAddress(host, PORT), 8000);
            link.setSoTimeout(12000);
            tls = (SSLSocket)((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(link, host, PORT, true);
            if (activeSocket != null) activeSocket.set(tls);
            SSLParameters parameters = tls.getSSLParameters();
            parameters.setEndpointIdentificationAlgorithm("HTTPS");
            tls.setSSLParameters(parameters);
            tls.startHandshake();
            final SSLSocket finalTls = tls;
            return idleWaitStream(tls.getInputStream(), tls.getOutputStream(), address, password, () -> {
                try { finalTls.setSoTimeout(Math.max(30_000, idleTimeoutMs)); } catch (Exception ignored) { }
            }, stopFlag);
        } finally {
            if (activeSocket != null) activeSocket.set(null);
            try { if (tls != null) tls.close(); } catch (Exception ignored) { }
            try { link.close(); } catch (Exception ignored) { }
        }
    }

    static IdleOutcome idleWaitStream(InputStream input, OutputStream output, String address, String password,
                                      Runnable onIdleEntered, AtomicBoolean stopFlag) throws IOException {
        BufferedInputStream bin = new BufferedInputStream(input);
        String greeting = readLineRaw(bin, 16 * 1024);
        if (!greeting.startsWith("* OK ")) throw new IOException("邮箱 IMAP 服务不可用");

        writeAscii(output, "a1 LOGIN " + quote(address) + " " + quote(password) + "\r\n");
        for (;;) {
            String line = readLineRaw(bin, 16 * 1024);
            if (line.equals("a1 OK") || line.startsWith("a1 OK ")) break;
            if (line.startsWith("a1 NO")) throw new LoginRejected();
            if (line.startsWith("a1 ")) throw new IOException("邮箱登录失败");
        }

        long initialExists = -1;
        writeAscii(output, "a2 EXAMINE INBOX\r\n");
        for (;;) {
            String line = readLineRaw(bin, 16 * 1024);
            if (line.equals("a2 OK") || line.startsWith("a2 OK ")) break;
            if (line.startsWith("a2 ")) throw new IOException("无法打开收件箱");
            Matcher em = EXISTS_LINE.matcher(line);
            if (em.matches()) initialExists = Long.parseLong(em.group(1));
        }

        writeAscii(output, "a3 IDLE\r\n");
        for (;;) {
            String line = readLineRaw(bin, 16 * 1024);
            if (line.startsWith("+")) break;
            if (line.startsWith("a3 NO") || line.startsWith("a3 BAD")) return IdleOutcome.UNSUPPORTED;
            if (line.startsWith("a3 ")) return IdleOutcome.CLOSED;
            if (line.startsWith("* BYE")) return IdleOutcome.CLOSED;
        }

        if (onIdleEntered != null) onIdleEntered.run();
        for (;;) {
            if (stopFlag != null && stopFlag.get()) {
                try { writeAscii(output, "DONE\r\n"); } catch (Exception ignored) { }
                return IdleOutcome.CLOSED;
            }
            String line;
            try {
                line = readLineRaw(bin, 16 * 1024);
            } catch (SocketTimeoutException timeout) {
                try { writeAscii(output, "DONE\r\n"); } catch (Exception ignored) { }
                return IdleOutcome.TIMEOUT;
            }
            if (line.startsWith("* BYE")) return IdleOutcome.CLOSED;
            if (line.startsWith("a3 ")) return IdleOutcome.CLOSED;
            Matcher em = EXISTS_LINE.matcher(line);
            if (em.matches()) {
                long count = Long.parseLong(em.group(1));
                if (initialExists < 0 || count > initialExists) {
                    try { writeAscii(output, "DONE\r\n"); } catch (Exception ignored) { }
                    return IdleOutcome.NEW_MAIL;
                }
                initialExists = count;
                continue;
            }
            Matcher rm = RECENT_LINE.matcher(line);
            if (rm.matches() && Long.parseLong(rm.group(1)) > 0) {
                try { writeAscii(output, "DONE\r\n"); } catch (Exception ignored) { }
                return IdleOutcome.NEW_MAIL;
            }
        }
    }

    private static void writeAscii(OutputStream out, String text) throws IOException {
        out.write(text.getBytes(StandardCharsets.US_ASCII));
        out.flush();
    }

    private static String readLineRaw(InputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        int remaining = maxBytes;
        while (remaining-- > 0) {
            int b = in.read();
            if (b < 0) throw new EOFException();
            if (b == '\n') {
                String value = new String(bytes.toByteArray(), StandardCharsets.ISO_8859_1);
                if (value.endsWith("\r\n")) return value.substring(0, value.length() - 1);
                return value;
            }
            bytes.write(b);
        }
        throw new IOException("邮箱推送响应过长");
    }

    private static CheckResult readInternal(InputStream input, OutputStream output, String address, String password, long validity, long next, boolean fetchPreviews) throws IOException {
        Session session = new Session(input, output);
        if (!session.line().startsWith("* OK ")) throw new IOException("邮箱 IMAP 服务不可用");
        session.run("a1", "LOGIN " + quote(address) + " " + quote(password), line -> {});
        long[] markers = new long[2];
        session.run("a2", "EXAMINE INBOX", line -> {
            Matcher match = CURSOR.matcher(line);
            if (match.matches()) markers[match.group(1).equalsIgnoreCase("UIDVALIDITY") ? 0 : 1] = uid(match.group(2));
        });
        if (markers[0] == 0 || markers[1] == 0) throw new IOException("未读取到收件箱状态");
        Set<Long> found = new HashSet<>();
        if (validity == markers[0] && next > 0 && next < markers[1]) {
            session.run("a3", "UID SEARCH UID " + next + ":" + (markers[1]-1), line -> {
                if (!line.equals("* SEARCH") && !line.startsWith("* SEARCH ")) return;
                for (String value : line.substring(8).trim().split(" +")) {
                    if (value.isEmpty()) continue;
                    long id = uid(value);
                    if (id >= next && id < markers[1]) found.add(id);
                }
            });
            if (!session.searchReturned) throw new IOException("邮箱没有返回搜索结果");
        }
        Cursor cursor = new Cursor(markers[0], markers[1], found.size());
        List<Preview> previews = new ArrayList<>();
        if (fetchPreviews && !found.isEmpty()) {
            List<Long> sorted = new ArrayList<>(found);
            sorted.sort(Collections.reverseOrder());
            int limit = Math.min(sorted.size(), MAX_PREVIEW_COUNT);
            for (int i = 0; i < limit; i++) {
                long uidVal = sorted.get(i);
                try {
                    Preview preview = fetchPreview(session, "f" + (i + 1), uidVal);
                    if (preview != null) previews.add(preview);
                } catch (Exception ignored) {
                    break;
                }
            }
        }
        return new CheckResult(cursor, previews);
    }

    private static Preview fetchPreview(Session session, String tag, long uidVal) throws IOException {
        String cmd = "UID FETCH " + uidVal + " (BODY.PEEK[HEADER.FIELDS (FROM SUBJECT CONTENT-TYPE CONTENT-TRANSFER-ENCODING)] BODY.PEEK[TEXT]<0.4096>)";
        List<byte[]> literals = session.fetchLiterals(tag, cmd);
        if (literals.isEmpty()) return null;
        byte[] headerBytes = literals.get(0);
        byte[] bodyBytes = literals.size() >= 2 ? literals.get(1) : new byte[0];
        if (literals.size() >= 2) {
            String firstHead = new String(literals.get(0), StandardCharsets.ISO_8859_1);
            String secondHead = new String(literals.get(1), StandardCharsets.ISO_8859_1);
            if (!looksLikeHeaders(firstHead) && looksLikeHeaders(secondHead)) {
                headerBytes = literals.get(1);
                bodyBytes = literals.get(0);
            }
        }
        Map<String, String> headers = parseHeaders(new String(headerBytes, StandardCharsets.ISO_8859_1));
        String from = formatFrom(decodeHeaderWords(headers.getOrDefault("from", "")));
        String subject = cleanSingleLine(decodeHeaderWords(headers.getOrDefault("subject", "")), 64);
        String contentType = headers.getOrDefault("content-type", "text/plain; charset=utf-8");
        String transferEncoding = headers.getOrDefault("content-transfer-encoding", "");
        String snippet = extractSnippet(bodyBytes, contentType, transferEncoding);
        if (from.isEmpty() && subject.isEmpty() && snippet.isEmpty()) return null;
        return new Preview(uidVal, from, subject, snippet);
    }

    private static boolean looksLikeHeaders(String text) {
        String lower = text.toLowerCase(Locale.US);
        return lower.contains("subject:") || lower.contains("from:") || lower.contains("content-type:");
    }

    static Map<String, String> parseHeaders(String raw) {
        Map<String, String> map = new LinkedHashMap<>();
        String unfolded = raw.replaceAll("\r?\n[ \t]+", " ");
        for (String line : unfolded.split("\r?\n")) {
            int colon = line.indexOf(':');
            if (colon <= 0) continue;
            String key = line.substring(0, colon).trim().toLowerCase(Locale.US);
            String val = line.substring(colon + 1).trim();
            if (!map.containsKey(key)) map.put(key, val);
        }
        return map;
    }

    static String decodeHeaderWords(String input) {
        if (input == null || input.isEmpty()) return "";
        String collapsed = input.replaceAll("(\\?=)\\s+(=\\?)", "$1$2");
        Matcher m = RFC2047.matcher(collapsed);
        StringBuilder sb = new StringBuilder();
        int last = 0;
        while (m.find()) {
            sb.append(collapsed, last, m.start());
            String csName = m.group(1);
            String enc = m.group(2);
            String payload = m.group(3);
            try {
                Charset cs = resolveCharset(csName);
                byte[] decoded;
                if ("B".equalsIgnoreCase(enc)) {
                    decoded = Base64.getMimeDecoder().decode(payload);
                } else {
                    decoded = decodeQuotedPrintable(payload.replace('_', ' ').getBytes(StandardCharsets.US_ASCII));
                }
                sb.append(new String(decoded, cs));
            } catch (Exception ignored) {
                sb.append(m.group(0));
            }
            last = m.end();
        }
        sb.append(collapsed, last, collapsed.length());
        return sb.toString().trim();
    }

    static String formatFrom(String decodedFrom) {
        if (decodedFrom == null || decodedFrom.isEmpty()) return "";
        int lt = decodedFrom.indexOf('<');
        int gt = decodedFrom.indexOf('>', Math.max(0, lt));
        if (lt >= 0 && gt > lt) {
            String name = decodedFrom.substring(0, lt).trim();
            name = name.replaceAll("^[\"']+|[\"']+$", "").trim();
            if (!name.isEmpty()) return cleanSingleLine(name, 24);
            return cleanSingleLine(decodedFrom.substring(lt + 1, gt).trim(), 32);
        }
        return cleanSingleLine(decodedFrom.replaceAll("^[\"']+|[\"']+$", ""), 32);
    }

    static String extractSnippet(byte[] rawBody, String contentType, String transferEncoding) {
        if (rawBody == null || rawBody.length == 0) return "";
        String ct = contentType == null ? "" : contentType;
        String lowerCt = ct.toLowerCase(Locale.US);
        if (lowerCt.contains("multipart/")) {
            String boundary = extractParam(BOUNDARY_PARAM, ct);
            if (!boundary.isEmpty()) {
                String fromPart = extractFromMultipart(rawBody, boundary);
                if (!fromPart.isEmpty()) return fromPart;
            }
        }
        return decodePartToSnippet(rawBody, ct, transferEncoding);
    }

    private static String extractFromMultipart(byte[] rawBody, String boundary) {
        String raw = new String(rawBody, StandardCharsets.ISO_8859_1);
        String delimiter = "--" + boundary;
        String[] segments = raw.split(Pattern.quote(delimiter));
        String htmlFallback = "";
        for (int i = 1; i < segments.length; i++) {
            String seg = segments[i];
            if (seg.startsWith("--")) break;
            if (seg.startsWith("\r\n")) seg = seg.substring(2);
            else if (seg.startsWith("\n")) seg = seg.substring(1);
            int split = seg.indexOf("\r\n\r\n");
            int sepLen = 4;
            if (split < 0) {
                split = seg.indexOf("\n\n");
                sepLen = 2;
            }
            if (split < 0) continue;
            Map<String, String> partHeaders = parseHeaders(seg.substring(0, split));
            String partCt = partHeaders.getOrDefault("content-type", "text/plain; charset=utf-8");
            String partLower = partCt.toLowerCase(Locale.US);
            String partTe = partHeaders.getOrDefault("content-transfer-encoding", "");
            byte[] partBody = seg.substring(split + sepLen).getBytes(StandardCharsets.ISO_8859_1);
            if (partLower.contains("multipart/")) {
                String nestedBoundary = extractParam(BOUNDARY_PARAM, partCt);
                if (!nestedBoundary.isEmpty()) {
                    String nested = extractFromMultipart(partBody, nestedBoundary);
                    if (!nested.isEmpty()) return nested;
                }
            } else if (partLower.contains("text/plain")) {
                String text = decodePartToSnippet(partBody, partCt, partTe);
                if (!text.isEmpty()) return text;
            } else if (partLower.contains("text/html") && htmlFallback.isEmpty()) {
                htmlFallback = decodePartToSnippet(partBody, partCt, partTe);
            }
        }
        return htmlFallback;
    }

    private static String decodePartToSnippet(byte[] partBytes, String contentType, String transferEncoding) {
        String te = transferEncoding == null ? "" : transferEncoding.trim().toLowerCase(Locale.US);
        byte[] decoded = partBytes;
        if (te.contains("base64")) {
            decoded = decodeSafeBase64(partBytes);
        } else if (te.contains("quoted-printable")) {
            decoded = decodeQuotedPrintable(partBytes);
        }
        Charset cs = resolveCharset(extractParam(CHARSET_PARAM, contentType));
        String text = new String(decoded, cs);
        String lowerCt = contentType == null ? "" : contentType.toLowerCase(Locale.US);
        if (lowerCt.contains("text/html") || text.trim().startsWith("<")) {
            text = stripHtml(text);
        }
        text = text.replace("\uFEFF", "").replace('\u00A0', ' ');
        return cleanSingleLine(text, 96);
    }

    private static byte[] decodeSafeBase64(byte[] input) {
        StringBuilder b64 = new StringBuilder(input.length);
        for (byte b : input) {
            char c = (char) (b & 0xFF);
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '+' || c == '/' || c == '=') {
                b64.append(c);
            }
        }
        int len = b64.length();
        int usable = (len / 4) * 4;
        if (usable <= 0) return new byte[0];
        try {
            return Base64.getDecoder().decode(b64.substring(0, usable));
        } catch (IllegalArgumentException ignored) {
            return new byte[0];
        }
    }

    private static byte[] decodeQuotedPrintable(byte[] input) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(input.length);
        for (int i = 0; i < input.length; i++) {
            int b = input[i] & 0xFF;
            if (b == '=' && i + 1 < input.length) {
                int n1 = input[i + 1] & 0xFF;
                if (n1 == '\r' && i + 2 < input.length && (input[i + 2] & 0xFF) == '\n') {
                    i += 2;
                    continue;
                }
                if (n1 == '\n') {
                    i += 1;
                    continue;
                }
                if (i + 2 < input.length) {
                    int hi = Character.digit((char) n1, 16);
                    int lo = Character.digit((char) (input[i + 2] & 0xFF), 16);
                    if (hi >= 0 && lo >= 0) {
                        out.write((hi << 4) | lo);
                        i += 2;
                        continue;
                    }
                }
            }
            out.write(b);
        }
        return out.toByteArray();
    }

    private static String stripHtml(String html) {
        String s = HTML_BLOCK.matcher(html).replaceAll(" ");
        s = HTML_TAG.matcher(s).replaceAll(" ");
        s = s.replace("&nbsp;", " ")
             .replace("&amp;", "&")
             .replace("&lt;", "<")
             .replace("&gt;", ">")
             .replace("&quot;", "\"")
             .replace("&#39;", "'")
             .replace("&apos;", "'");
        Matcher m = NUM_ENTITY.matcher(s);
        StringBuilder sb = new StringBuilder();
        int last = 0;
        while (m.find()) {
            sb.append(s, last, m.start());
            String code = m.group(1);
            try {
                int cp = (code.startsWith("x") || code.startsWith("X"))
                    ? Integer.parseInt(code.substring(1), 16)
                    : Integer.parseInt(code, 10);
                if (Character.isValidCodePoint(cp)) sb.appendCodePoint(cp);
            } catch (Exception ignored) { }
            last = m.end();
        }
        sb.append(s, last, s.length());
        return sb.toString();
    }

    private static String extractParam(Pattern p, String text) {
        if (text == null || text.isEmpty()) return "";
        Matcher m = p.matcher(text);
        if (!m.find()) return "";
        for (int g = 1; g <= m.groupCount(); g++) {
            String v = m.group(g);
            if (v != null && !v.isEmpty()) return v.trim();
        }
        return "";
    }

    private static Charset resolveCharset(String name) {
        if (name == null || name.trim().isEmpty()) return StandardCharsets.UTF_8;
        String clean = name.trim().toLowerCase(Locale.US);
        if (clean.equals("gb2312") || clean.equals("gbk") || clean.equals("gb18030")) {
            try { return Charset.forName("GB18030"); } catch (Exception ignored) { }
        }
        try { return Charset.forName(name.trim()); } catch (Exception ignored) { return StandardCharsets.UTF_8; }
    }

    private static String cleanSingleLine(String text, int maxLen) {
        if (text == null) return "";
        String s = text.replaceAll("[\\r\\n\\t]+", " ").replaceAll(" {2,}", " ").trim();
        if (s.length() > maxLen) return s.substring(0, maxLen).trim() + "…";
        return s;
    }

    private static String quote(String value) {
        if (!value.matches("[ -~]{1,320}")) throw new IllegalArgumentException("邮箱或专用密码格式有误");
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static long uid(String value) throws IOException {
        if (!value.matches("[0-9]{1,10}")) throw new IOException("邮箱返回了无效编号");
        long id = Long.parseLong(value);
        if (id < 1 || id > MAX_UID) throw new IOException("邮箱返回了无效编号");
        return id;
    }

    private interface LineHandler { void accept(String line) throws IOException; }
    private static final class Session {
        private final InputStream input;
        private final OutputStream output;
        private final long deadline = System.nanoTime() + 20_000_000_000L;
        private int remaining = 512 * 1024;
        boolean searchReturned;

        Session(InputStream input, OutputStream output) {
            this.input = new BufferedInputStream(input);
            this.output = output;
        }

        String line() throws IOException {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            while (remaining-- > 0 && System.nanoTime() < deadline) {
                int b = input.read();
                if (b < 0) throw new EOFException();
                if (b == '\n') {
                    String value = new String(bytes.toByteArray(), StandardCharsets.ISO_8859_1);
                    if (!value.endsWith("\r")) throw new IOException("邮箱响应格式异常");
                    return value.substring(0, value.length()-1);
                }
                bytes.write(b);
            }
            throw new IOException("邮箱响应超时或过长");
        }

        byte[] readExact(int count) throws IOException {
            if (count < 0 || count > MAX_LITERAL_BYTES || count > remaining) {
                throw new IOException("邮件正文过大");
            }
            byte[] buf = new byte[count];
            int offset = 0;
            while (offset < count && System.nanoTime() < deadline) {
                int r = input.read(buf, offset, count - offset);
                if (r < 0) throw new EOFException();
                offset += r;
                remaining -= r;
            }
            if (offset < count) throw new IOException("读取邮件正文超时");
            return buf;
        }

        void run(String tag, String command, LineHandler handler) throws IOException {
            output.write((tag + " " + command + "\r\n").getBytes(StandardCharsets.US_ASCII));
            output.flush();
            for (;;) {
                String value = line();
                if (value.equals(tag + " OK") || value.startsWith(tag + " OK ")) return;
                if (value.startsWith(tag + " ")) {
                    if (tag.equals("a1") && value.startsWith(tag + " NO")) throw new LoginRejected();
                    throw new IOException("邮局未接受 IMAP 请求");
                }
                if (value.equals("* SEARCH") || value.startsWith("* SEARCH ")) searchReturned = true;
                if (!value.startsWith("* ") || value.startsWith("* BYE") || value.matches(".*\\{[0-9]+\\+?\\}$"))
                    throw new IOException("邮箱响应格式不兼容");
                handler.accept(value);
            }
        }

        List<byte[]> fetchLiterals(String tag, String command) throws IOException {
            output.write((tag + " " + command + "\r\n").getBytes(StandardCharsets.US_ASCII));
            output.flush();
            List<byte[]> literals = new ArrayList<>();
            for (;;) {
                String value = line();
                if (value.equals(tag + " OK") || value.startsWith(tag + " OK ")) return literals;
                if (value.startsWith(tag + " ")) throw new IOException("读取邮件摘要失败");
                if (value.startsWith("* BYE")) throw new IOException("邮箱连接已断开");
                Matcher m = LITERAL_SUFFIX.matcher(value);
                if (m.matches()) {
                    int size = Integer.parseInt(m.group(1));
                    literals.add(readExact(size));
                }
            }
        }
    }
}
