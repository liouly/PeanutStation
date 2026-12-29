package dev.peanuts.app;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.function.Consumer;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * A small WebDAV client for Nutstore, on the JDK (CloudWebDavJvmTest). Android's HttpURLConnection refuses
 * PROPFIND and MKCOL before the request leaves the device, so this speaks HTTP/1.1 over an SSLSocket directly:
 * HTTPS only, Basic Auth, the six methods Nutstore's dav.jianguoyun.com supports (MKCOL, PROPFIND, HEAD, GET,
 * PUT, DELETE), and the limits Nutstore publishes (600 requests / 30 min, 500 MB per file).
 * Nothing here reads or logs the password.
 */
public final class CloudWebDav {
    public static final String NUTSTORE = "https://dav.jianguoyun.com/dav/";

    private static final int CONNECT_MS = 15000, READ_MS = 30000;
    private static final String PROPFIND_BODY = "<?xml version=\"1.0\" encoding=\"utf-8\"?>"
            + "<d:propfind xmlns:d=\"DAV:\"><d:prop><d:getlastmodified/><d:getcontentlength/>"
            + "<d:resourcetype/><d:getetag/></d:prop></d:propfind>";
    private static final Pattern ETAG = Pattern.compile("<(?:d:)?getetag\\b[^>]*>(.*?)</(?:d:)?getetag>", Pattern.DOTALL);
    private static final Pattern RESPONSE = Pattern.compile("<(?:d:)?response\\b[^>]*>(.*?)</(?:d:)?response>", Pattern.DOTALL);
    private static final Pattern HREF = Pattern.compile("<(?:d:)?href\\b[^>]*>(.*?)</(?:d:)?href>", Pattern.DOTALL);
    private static final Pattern MODIFIED = Pattern.compile("<(?:d:)?getlastmodified\\b[^>]*>(.*?)</(?:d:)?getlastmodified>", Pattern.DOTALL);
    private static final Pattern LENGTH = Pattern.compile("<(?:d:)?getcontentlength\\b[^>]*>(.*?)</(?:d:)?getcontentlength>", Pattern.DOTALL);
    private static final Pattern COLLECTION = Pattern.compile("<(?:d:)?resourcetype\\b[^>]*>.*?<(?:d:)?collection\\b", Pattern.DOTALL);
    private static final Pattern HTTP_DATE = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}");

    /** Progress in bytes, called on the worker thread; total may be -1 when the server sends no length */
    public interface Progress { void update(long done, long total); }

    public static final class Info {
        public final long modified, length;
        public final String etag;

        Info(long modified, long length, String etag) {
            this.modified = modified;
            this.length = length;
            this.etag = etag;
        }
    }

    public static final class Entry {
        public final String path;
        final String etag;
        public final boolean folder;
        public final long modified, length;

        Entry(String path, boolean folder, long modified, long length, String etag) {
            this.etag = etag;
            this.path = path;
            this.folder = folder;
            this.modified = modified;
            this.length = length;
        }
    }

    private interface Body { long length(); void writeTo(OutputStream out) throws IOException; }

    private static final class Reply implements Closeable {
        final int code;
        final String method, path;
        final Map<String, String> headers;
        final SSLSocket socket;
        final InputStream in;

        Reply(int code, String method, String path, Map<String, String> headers, SSLSocket socket, InputStream in) {
            this.code = code;
            this.method = method;
            this.path = path;
            this.headers = headers;
            this.socket = socket;
            this.in = in;
        }

        String header(String name) { return headers.get(name.toLowerCase(Locale.ROOT)); }

        @Override public void close() throws IOException {
            try { in.close(); } finally { socket.close(); }
        }
    }

    private final String endpoint, auth;
    final String accountId;
    private final CloudText.Source text;
    private final Consumer<String> log;
    private BooleanSupplier active = () -> true;

    void guard(BooleanSupplier active) { this.active = active; }

    void checkActive() throws IOException {
        if (!active.getAsBoolean()) throw new java.io.InterruptedIOException(text.get("cloud_disabled"));
    }

    /** endpoint must be https and end with '/' */
    public CloudWebDav(String endpoint, String user, String password) throws IOException { this(endpoint, user, password, CloudText.KEY_ONLY, m -> {}); }

    public CloudWebDav(String endpoint, String user, String password, CloudText.Source text) throws IOException {
        this(endpoint, user, password, text, m -> {});
    }

    public CloudWebDav(String endpoint, String user, String password, CloudText.Source text, Consumer<String> log) throws IOException {
        if (endpoint == null || !endpoint.startsWith("https://") || !endpoint.endsWith("/"))
            throw new IOException(text.get("cloud_err_https"));
        if (user == null || user.trim().isEmpty() || password == null || password.isEmpty())
            throw new IOException(text.get("cloud_err_credentials"));
        this.endpoint = endpoint;
        this.accountId = java.util.UUID.nameUUIDFromBytes(user.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8)).toString();
        this.text = text;
        this.log = log;
        this.auth = "Basic " + Base64.getEncoder().encodeToString((user.trim() + ":" + password).getBytes(StandardCharsets.UTF_8));
    }

    /** PROPFIND on the root: checks the credentials before they are stored */
    public boolean check() throws IOException {
        try (Reply r = request("", "PROPFIND", "Depth: 0\r\nContent-Type: application/xml; charset=utf-8\r\n", bytes(PROPFIND_BODY))) {
            require(r, 207, 200);
            return true;
        } catch (IOException e) {
            if (e.getMessage() != null && e.getMessage().contains("401")) throw new IOException(text.get("cloud_login_refused"), e);
            throw e;
        }
    }

    /** Remote file info via PROPFIND Depth:0, or null when the file is not there. Nutstore answers HEAD with 409 even for existing files. */
    public Info head(String path) throws IOException {
        checkPath(path);
        try (Reply r = request(path, "PROPFIND", "Depth: 0\r\nContent-Type: application/xml; charset=utf-8\r\n", bytes(PROPFIND_BODY))) {
            if (r.code == 404 || r.code == 409) return null;
            require(r, 207, 200);
            for (Entry e : parse(text(r.in), path))
                if (e.path.equals(path) && !e.folder && e.length > 0) return new Info(e.modified, e.length, e.etag);
            throw new IOException(text.get("cloud_err_metadata"));
        }
    }

    /** PROPFIND Depth:1 on a collection, or null when it is not there (404) */
    public List<Entry> list(String path) throws IOException {
        checkPath(path);
        try (Reply r = request(path, "PROPFIND", "Depth: 1\r\nContent-Type: application/xml; charset=utf-8\r\n", bytes(PROPFIND_BODY))) {
            if (r.code == 404) return null;
            require(r, 207, 200);
            return parse(text(r.in), path);
        }
    }

    /** Makes each parent collection of path, ignoring 405/409 (already exists: Nutstore returns 409) */
    public void mkdirs(String path) throws IOException {
        checkPath(path);
        StringBuilder cur = new StringBuilder();
        for (String p : path.split("/")) {
            if (p.isEmpty()) continue;
            cur.append('/').append(p);
            try (Reply r = request(cur.toString(), "MKCOL", "", null)) {
                if (r.code == 405 || r.code == 409) log.accept("MKCOL " + cur + " -> " + r.code + " (already exists)");
                else if (r.code != 201 && r.code != 200) require(r);
            }
        }
    }

    /** GET into out; out is not closed */
    public void get(String path, OutputStream out, Progress progress) throws IOException {
        checkPath(path);
        try (Reply r = request(path, "GET", "", null)) {
            require(r, 200);
            long total = length(r.header("Content-Length"));
            byte[] buf = new byte[1 << 16];
            long done = 0;
            for (int n; (n = r.in.read(buf)) > 0; ) {
                checkActive();
                out.write(buf, 0, n);
                done += n;
                if (progress != null) progress.update(done, total);
            }
        }
    }

    /** PUT from in (length -1 when unknown); in is not closed */
    void put(String path, InputStream in, final long length, Progress progress, Info expected) throws IOException {
        checkPath(path);
        String head = length > 0 ? "Content-Length: " + length + "\r\n" : "Transfer-Encoding: chunked\r\n";
        if (expected == null) head += "If-None-Match: *\r\n";
        else if (expected.etag != null) head += "If-Match: " + expected.etag + "\r\n";
        else if (expected.modified > 0) {
            SimpleDateFormat fmt = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US);
            fmt.setTimeZone(TimeZone.getTimeZone("GMT"));
            head += "If-Unmodified-Since: " + fmt.format(new Date(expected.modified)) + "\r\n";
        }
        try (Reply r = request(path, "PUT", head, new Body() {
            @Override public long length() { return length; }
            @Override public void writeTo(OutputStream o) throws IOException {
                byte[] buf = new byte[1 << 16];
                long done = 0;
                for (int n; (n = in.read(buf)) > 0; ) {
                    checkActive();
                    if (length < 0) o.write((Integer.toHexString(n) + "\r\n").getBytes(StandardCharsets.US_ASCII));
                    o.write(buf, 0, n);
                    if (length < 0) o.write("\r\n".getBytes(StandardCharsets.US_ASCII));
                    done += n;
                    if (progress != null) progress.update(done, length);
                }
                if (length < 0) o.write("0\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                o.flush();
            }
        })) {
            require(r, 200, 201, 204);
        } catch (IOException e) {
            if (e.getMessage() != null && e.getMessage().matches(".*\\b(401|403|429|503|507|413)\\b.*")) throw e;
            throw new IOException(text.get("cloud_err_upload", e.getMessage()), e);
        }
    }

    /** DELETE a file or collection, or false when it was not there */
    public boolean delete(String path) throws IOException {
        checkPath(path);
        try (Reply r = request(path, "DELETE", "", null)) {
            if (r.code == 404) return false;
            require(r, 200, 202, 204);
            return true;
        }
    }

    private static Body bytes(String s) {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        return new Body() {
            @Override public long length() { return b.length; }
            @Override public void writeTo(OutputStream o) throws IOException { o.write(b); }
        };
    }

    /** One HTTP/1.1 request over TLS; the socket is always closed by the caller via Reply */
    private Reply request(String path, String method, String extraHeaders, Body body) throws IOException {
        checkActive();
        checkPath(path.isEmpty() ? "/" : path);
        URL u = new URL(endpoint + (path.startsWith("/") ? path.substring(1) : path));
        if (!"https".equals(u.getProtocol())) throw new IOException(text.get("cloud_err_https"));
        int port = u.getPort() > 0 ? u.getPort() : 443;
        String host = u.getHost();
        String resource = u.getFile().isEmpty() ? "/" : u.getFile();
        SSLSocketFactory sf = (SSLSocketFactory) SSLSocketFactory.getDefault();
        // createSocket(host, port) sets SNI on Android; createSocket() + connect() does not, and Nutstore's nginx then drops the connection
        SSLSocket s = (SSLSocket) sf.createSocket(host, port);
        boolean ok = false;
        try {
            s.setSoTimeout(CONNECT_MS);
            javax.net.ssl.SSLParameters params = s.getSSLParameters();
            params.setEndpointIdentificationAlgorithm("HTTPS");
            s.setSSLParameters(params);
            s.startHandshake();
            checkActive();
            s.setSoTimeout(READ_MS);
            OutputStream o = s.getOutputStream();
            StringBuilder req = new StringBuilder();
            req.append(method).append(' ').append(encode(resource)).append(" HTTP/1.1\r\n");
            req.append("Host: ").append(host).append(port == 443 ? "" : ":" + port).append("\r\n");
            req.append("Authorization: ").append(auth).append("\r\n");
            req.append("User-Agent: PeanutsNative-cloudsaves\r\n");
            req.append("Connection: close\r\n");
            req.append(extraHeaders);
            if (body != null && !extraHeaders.contains("Content-Length:") && !extraHeaders.contains("Transfer-Encoding:"))
                req.append("Content-Length: ").append(body.length()).append("\r\n");
            req.append("\r\n");   // end of headers, before any request body
            o.write(req.toString().getBytes(StandardCharsets.US_ASCII));
            if (body != null) body.writeTo(o);
            o.flush();

            BufferedInputStream in = new BufferedInputStream(s.getInputStream());
            String status = readLine(in);
            if (status == null) throw new IOException(text.get("cloud_err_no_answer"));
            Matcher m = Pattern.compile("^HTTP/\\d\\.\\d\\s+(\\d{3})").matcher(status);
            if (!m.find()) throw new IOException(text.get("cloud_err_bad_answer", status));
            int code = Integer.parseInt(m.group(1));
            log.accept(method + " " + resource + " -> " + code);
            Map<String, String> headers = new LinkedHashMap<>();
            for (String line; (line = readLine(in)) != null && !line.isEmpty(); ) {
                int c = line.indexOf(':');
                if (c > 0) headers.put(line.substring(0, c).trim().toLowerCase(Locale.ROOT), line.substring(c + 1).trim());
            }
            InputStream stream;
            if (method.equals("HEAD") || (code >= 100 && code < 200) || code == 204 || code == 304) stream = empty();
            else if ("chunked".equalsIgnoreCase(headers.get("transfer-encoding"))) stream = new Chunked(in);
            else if (headers.containsKey("content-length")) stream = new Limited(in, length(headers.get("content-length")));
            else stream = in;
            Reply r = new Reply(code, method, resource, headers, s, stream);
            ok = true;
            return r;
        } finally {
            if (!ok) s.close();
        }
    }

    private void require(Reply r, int... codes) throws IOException {
        for (int c : codes) if (r.code == c) return;
        String detail = r.code == 401 ? text.get("cloud_err_refused")
                : r.code == 403 || r.code == 429 || r.code == 503 ? text.get("cloud_err_rate_limit", r.code)
                : r.code == 507 || r.code == 413 ? text.get("cloud_err_space_limit", r.code)
                : r.code == 409 || r.code == 412 ? text.get("cloud_err_conflict", r.code)
                : text.get("cloud_err_status", r.code);
        detail += " (" + r.method + " " + r.path + ")";
        log.accept(detail);
        if (r.code >= 400) {
            byte[] b = new byte[512];
            try {
                int n = r.in.read(b);
                if (n > 0) {
                    String body = new String(b, 0, n, StandardCharsets.UTF_8).replaceAll("\\s+", " ").trim();
                    detail += " " + body;
                    log.accept("error body: " + body);
                }
            } catch (IOException ignored) { /* keep the status code */ }
        }
        throw new IOException(detail);
    }

    /** Only the path shapes our cloud layout uses; UTF-8 (game names) is encoded on the wire */
    public static void checkPath(String path) throws IOException {
        if ("/".equals(path)) return;   // PROPFIND on the root, to check the credentials
        if (path == null || !path.startsWith("/") || path.endsWith("/") || path.contains("//"))
            throw new IOException(CloudText.KEY_ONLY.get("cloud_err_unsafe_path", path));
        for (String p : path.substring(1).split("/")) {
            if (p.isEmpty() || p.equals(".") || p.equals(".."))
                throw new IOException(CloudText.KEY_ONLY.get("cloud_err_unsafe_path", path));
            for (int i = 0; i < p.length(); i++) {
                char c = p.charAt(i);
                if (c < 0x20 || c == 0x7f || c == '\\' || c == '?' || c == '#' || c == '%' || c == '<' || c == '>' || c == '"' || c == ':')
                    throw new IOException(CloudText.KEY_ONLY.get("cloud_err_unsafe_path", path));
            }
        }
    }

    /** Percent-encode the request target (UTF-8 for Chinese game names), leaving '/' intact */
    private static String encode(String s) {
        StringBuilder b = new StringBuilder();
        for (byte v : s.getBytes(StandardCharsets.UTF_8)) {
            int c = v & 0xff;
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || c == '-' || c == '_' || c == '.' || c == '~' || c == '/') b.append((char) c);
            else b.append('%').append(String.format(Locale.ROOT, "%02X", c));
        }
        return b.toString();
    }

    private static List<Entry> parse(String xml, String base) throws IOException {
        List<Entry> out = new ArrayList<>();
        Matcher m = RESPONSE.matcher(xml);
        while (m.find()) {
            String block = m.group(1);
            Matcher h = HREF.matcher(block);
            if (!h.find()) continue;
            String href = URLDecoder.decode(h.group(1).replace("&amp;", "&"), StandardCharsets.UTF_8.name());
            String path = href;
            int i = path.indexOf("/dav/");
            if (i >= 0) path = path.substring(i + 4);
            if (path.endsWith("/")) path = path.substring(0, path.length() - 1);
            if (path.isEmpty()) path = "/";
            if (!path.equals(base) && !path.startsWith(base + "/") && !base.equals("/")) continue;
            Matcher mod = MODIFIED.matcher(block), len = LENGTH.matcher(block);
            long modified = mod.find() ? date(mod.group(1).trim()) : 0;
            long length = len.find() ? length(len.group(1).trim()) : 0;
            Matcher tag = ETAG.matcher(block);
            String etag = tag.find() ? tag.group(1).trim().replace("&quot;", "\"") : "";
            if (!etag.matches("\"[!#-~]*\"")) etag = null;
            out.add(new Entry(path, COLLECTION.matcher(block).find(), modified, length, etag));
        }
        return out;
    }

    private static long length(String s) {
        if (s == null) return -1;
        try { return Long.parseLong(s.trim()); } catch (NumberFormatException e) { return -1; }
    }

    /** RFC 1123 (Nutstore) and ISO-8601 (other WebDAV servers) */
    static long date(String s) {
        if (s == null || s.isEmpty()) return 0;
        String v = s.trim();
        try {
            SimpleDateFormat f = new SimpleDateFormat(HTTP_DATE.matcher(v).find() ? "yyyy-MM-dd'T'HH:mm:ss'Z'" : "EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US);
            f.setTimeZone(TimeZone.getTimeZone("GMT"));
            Date d = f.parse(v);
            return d == null ? 0 : d.getTime();
        } catch (ParseException e) {
            return 0;
        }
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (int c; (c = in.read()) >= 0; ) {
            if (c == '\n') break;
            if (c != '\r') {
                if (o.size() > 8192) throw new IOException(CloudText.KEY_ONLY.get("cloud_err_header_line"));
                o.write(c);
            }
        }
        return o.size() == 0 && in.available() == 0 ? null : new String(o.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String text(InputStream in) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] buf = new byte[1 << 14];
        for (int n; (n = in.read(buf)) > 0; ) o.write(buf, 0, n);
        return new String(o.toByteArray(), StandardCharsets.UTF_8);
    }

    private static InputStream empty() { return new InputStream() { @Override public int read() { return -1; } }; }

    private static final class Limited extends InputStream {
        private final InputStream in;
        private long left;
        Limited(InputStream in, long n) { this.in = in; left = n; }
        @Override public int read() throws IOException {
            if (left <= 0) return -1;
            int b = in.read();
            if (b >= 0) left--;
            return b;
        }
        @Override public int read(byte[] b, int off, int len) throws IOException {
            if (left <= 0) return -1;
            int n = in.read(b, off, (int) Math.min(len, left));
            if (n > 0) left -= n;
            return n;
        }
    }

    static final class Chunked extends InputStream {
        private final InputStream in;
        private int left;
        private boolean done;
        Chunked(InputStream in) { this.in = in; }
        @Override public int read() throws IOException {
            byte[] b = new byte[1];
            return read(b, 0, 1) < 0 ? -1 : b[0] & 0xff;
        }
        @Override public int read(byte[] b, int off, int len) throws IOException {
            if (len == 0) return 0;
            if (done) return -1;
            if (left == 0) {
                String line = readLine(in);
                if (line == null) throw new IOException(CloudText.KEY_ONLY.get("cloud_err_truncated"));
                int semi = line.indexOf(';');
                if (semi >= 0) line = line.substring(0, semi);
                try { left = Integer.parseInt(line.trim(), 16); }
                catch (NumberFormatException e) { throw new IOException(CloudText.KEY_ONLY.get("cloud_err_chunk_size", line)); }
                if (left == 0) { done = true; return -1; }
            }
            int n = in.read(b, off, Math.min(len, left));
            if (n < 0) throw new IOException(CloudText.KEY_ONLY.get("cloud_err_truncated"));
            left -= n;
            if (left == 0 && (in.read() != '\r' || in.read() != '\n'))
                throw new IOException(CloudText.KEY_ONLY.get("cloud_err_truncated"));
            return n;
        }
    }
}
