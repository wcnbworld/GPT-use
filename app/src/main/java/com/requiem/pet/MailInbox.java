package com.requiem.pet;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.net.ssl.*;

/** The small read-only subset of IMAP needed to count arrivals. */
final class MailInbox {
    static final int PORT = 993;
    static final long MAX_UID = 4294967295L;
    private static final Pattern CURSOR = Pattern.compile("^\\*(?: OK)? \\[(UIDVALIDITY|UIDNEXT) ([0-9]{1,10})\\](?: .*)?$", Pattern.CASE_INSENSITIVE);
    record Cursor(long validity, long next, int arrivals) {}
    static final class LoginRejected extends IOException {}

    static Cursor check(String host, String address, String password, long validity, long next) throws IOException {
        try (Socket link = new Socket()) {
            link.connect(new InetSocketAddress(host, PORT), 8000);
            link.setSoTimeout(8000);
            try (SSLSocket tls = (SSLSocket)((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(link, host, PORT, true)) {
                SSLParameters parameters = tls.getSSLParameters();
                parameters.setEndpointIdentificationAlgorithm("HTTPS");
                tls.setSSLParameters(parameters);
                tls.startHandshake();
                return read(tls.getInputStream(), tls.getOutputStream(), address, password, validity, next);
            }
        }
    }

    static Cursor read(InputStream input, OutputStream output, String address, String password, long validity, long next) throws IOException {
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
        return new Cursor(markers[0], markers[1], found.size());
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
        private int remaining = 256 * 1024;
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
                    String value = new String(bytes.toByteArray(), StandardCharsets.US_ASCII);
                    if (!value.endsWith("\r")) throw new IOException("邮箱响应格式异常");
                    return value.substring(0, value.length()-1);
                }
                bytes.write(b);
            }
            throw new IOException("邮箱响应超时或过长");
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
    }
}
