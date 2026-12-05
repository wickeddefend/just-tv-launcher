package com.gathin.tvhome;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.JsonReader;
import android.util.JsonToken;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import javax.net.ssl.HttpsURLConnection;

/** Opt-in public catalog. Each asset comes from a validated path in the upstream theme folder. */
final class ThemeCatalog {
    private static final String BASE =
            "https://raw.githubusercontent.com/wickeddefend/just-tv-launcher/refs/heads/main/themes/";
    private static final String SCREENSHOT = "screenshot.png";
    private static final int TIMEOUT_MS = 8_000;
    private static final int MAX_INDEX = 64 * 1024;
    private static final int MAX_THEMES = 100;
    private static final int MAX_WALLPAPERS = 100;
    private static final int MAX_FILES = MAX_WALLPAPERS + 3;  // config, optional single image and captions
    private static final int MAX_THEME_BYTES = 48 * 1024 * 1024;
    private static final int MAX_PREVIEW_BYTES = 3 * 1024 * 1024;
    private static final Pattern SLUG = Pattern.compile("[a-z0-9][a-z0-9_-]{0,62}");
    private static final Pattern SHA = Pattern.compile("[0-9a-f]{64}");

    static final class Asset {
        final String path;
        final String sha256;
        final int byteLimit;

        Asset(String path, String sha256) throws IOException {
            byteLimit = assetLimit(path);
            if (sha256 == null || !SHA.matcher(sha256).matches()) throw new IOException("Invalid asset checksum");
            this.path = path;
            this.sha256 = sha256;
        }
    }

    static final class Entry {
        final String name;
        final String slug;
        final String preview;
        final List<Asset> files;

        Entry(String name, String slug, String preview, List<Asset> files) throws IOException {
            if (name == null || name.isEmpty() || name.length() > 80 || !name.trim().equals(name)
                    || name.codePoints().anyMatch(c -> Character.isISOControl(c)
                    || Character.getType(c) == Character.FORMAT)) {
                throw new IOException("Invalid catalog theme name");
            }
            if (slug == null || !SLUG.matcher(slug).matches()) throw new IOException("Invalid theme slug");
            if (preview != null && !preview.equals(slug + "/" + SCREENSHOT)) {
                throw new IOException("Invalid catalog preview path");
            }
            if (files == null || files.size() > MAX_FILES) throw new IOException("Invalid theme file count");
            Set<String> seen = new HashSet<>();
            int wallpapers = 0;
            for (Asset file : files) {
                if (!seen.add(file.path.toLowerCase(Locale.ROOT))) throw new IOException("Repeated theme asset");
                if (file.path.startsWith(ThemeFiles.WALLPAPERS + "/") && !isCaptions(file.path)
                        && ++wallpapers > MAX_WALLPAPERS) {
                    throw new IOException("Too many theme wallpapers");
                }
            }
            if (!seen.contains(Config.FILE_NAME)) throw new IOException("config.json is required");
            this.name = name;
            this.slug = slug;
            this.preview = preview;
            this.files = Collections.unmodifiableList(new ArrayList<>(files));
        }

        String fingerprint() {
            MessageDigest digest = sha256();
            digest.update((slug + "\n" + name + "\n").getBytes(StandardCharsets.UTF_8));
            // Reordering entries in the catalog does not invalidate already installed assets.
            files.stream().sorted(Comparator.comparing(asset -> asset.path)).forEach(asset ->
                    digest.update((asset.path + "\n" + asset.sha256 + "\n").getBytes(StandardCharsets.US_ASCII)));
            return hex(digest.digest());
        }
    }

    private ThemeCatalog() {}

    static List<Entry> fetch() throws IOException {
        HttpsURLConnection http = connect("index.json");
        try {
            int status = http.getResponseCode();
            if (status == HttpURLConnection.HTTP_NOT_FOUND) return Collections.emptyList();
            checkResponse(http, status, MAX_INDEX);
            try (InputStream source = http.getInputStream(); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
                copyBounded(source, bytes, MAX_INDEX);
                String text = StandardCharsets.UTF_8.newDecoder()
                        .decode(ByteBuffer.wrap(bytes.toByteArray())).toString();
                return parseIndex(text);
            }
        } finally {
            http.disconnect();
        }
    }

    static void download(Entry entry, Path staging) throws IOException {
        int remaining = MAX_THEME_BYTES;
        long began = System.nanoTime();
        for (Asset asset : entry.files) {
            if (System.nanoTime() - began > 120_000_000_000L) throw new IOException("Theme install timed out");
            int limit = Math.min(remaining, asset.byteLimit);
            HttpsURLConnection http = connect(entry.slug + "/" + asset.path);
            try {
                checkResponse(http, http.getResponseCode(), limit);
                Path output = staging.resolve(asset.path);
                Files.createDirectories(output.getParent());
                MessageDigest digest = sha256();
                int size;
                try (InputStream source = http.getInputStream();
                     OutputStream target = new DigestOutputStream(
                             Files.newOutputStream(output, StandardOpenOption.CREATE_NEW), digest)) {
                    size = copyBounded(source, target, limit);
                }
                if ((size == 0 && !isCaptions(asset.path)) || !asset.sha256.equals(hex(digest.digest()))) {
                    throw new IOException("Catalog theme asset is empty or has a checksum mismatch");
                }
                remaining -= size;
            } finally {
                http.disconnect();
            }
        }
    }

    static Bitmap loadPreview(Entry entry) throws IOException {
        if (entry.preview == null) throw new IOException("No theme preview");
        byte[] image;
        HttpsURLConnection http = connect(entry.preview);
        try {
            checkResponse(http, http.getResponseCode(), MAX_PREVIEW_BYTES);
            try (InputStream source = http.getInputStream(); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
                copyBounded(source, bytes, MAX_PREVIEW_BYTES);
                image = bytes.toByteArray();
            }
        } finally {
            http.disconnect();
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(image, 0, image.length, options);
        if (!"image/png".equals(options.outMimeType) || options.outWidth < 1 || options.outHeight < 1
                || options.outWidth > 4096 || options.outHeight > 2304) {
            throw new IOException("Invalid theme preview image");
        }
        options.inSampleSize = options.outWidth > 1920 || options.outHeight > 1080 ? 2 : 1;
        options.inJustDecodeBounds = false;
        Bitmap preview = BitmapFactory.decodeByteArray(image, 0, image.length, options);
        if (preview == null) throw new IOException("Unreadable theme preview");
        return preview;
    }

    private static boolean isCaptions(String path) {
        return (ThemeFiles.WALLPAPERS + "/" + WallpaperCaptions.FILE_NAME).equals(path);
    }

    private static int assetLimit(String path) throws IOException {
        if (path == null || path.length() > 160) throw new IOException("Invalid theme asset path");
        String accepted = ThemeFiles.path(Arrays.asList(path.split("/", -1)));
        if (!path.equals(accepted) || "theme_revision".equals(path)) {
            throw new IOException("Invalid theme asset path");
        }
        if (Config.FILE_NAME.equals(path)) return 64 * 1024;
        if (isCaptions(path)) return 256 * 1024;
        return 10 * 1024 * 1024;
    }

    private static HttpsURLConnection connect(String path) throws IOException {
        if (!"index.json".equals(path)) {
            int slash = path.indexOf('/');
            if (slash < 0 || !SLUG.matcher(path.substring(0, slash)).matches()) throw new IOException("Invalid catalog path");
            String asset = path.substring(slash + 1);
            if (!SCREENSHOT.equals(asset)) assetLimit(asset);
        }
        HttpsURLConnection http = (HttpsURLConnection) new URL(BASE + path).openConnection();
        http.setInstanceFollowRedirects(false);
        http.setConnectTimeout(TIMEOUT_MS);
        http.setReadTimeout(TIMEOUT_MS);
        http.setRequestProperty("Accept-Encoding", "identity");
        return http;
    }

    private static void checkResponse(HttpsURLConnection http, int status, int limit) throws IOException {
        if (status != HttpURLConnection.HTTP_OK) throw new IOException("Catalog HTTP status " + status);
        if (http.getContentLengthLong() > limit) throw new IOException("Catalog response is too large");
        String encoding = http.getContentEncoding();
        if (encoding != null && !"identity".equalsIgnoreCase(encoding)) {
            throw new IOException("Unexpected catalog content encoding");
        }
    }

    static int copyBounded(InputStream source, OutputStream output, int limit) throws IOException {
        byte[] buffer = new byte[8192];
        int total = 0;
        long began = System.nanoTime();
        for (int n; (n = source.read(buffer)) != -1; ) {
            total += n;
            if (total > limit) throw new IOException("Catalog response is too large");
            if (System.nanoTime() - began > 30_000_000_000L) throw new IOException("Catalog transfer timed out");
            output.write(buffer, 0, n);
        }
        return total;
    }

    private static List<Entry> parseIndex(String json) throws IOException {
        try (JsonReader reader = new JsonReader(new StringReader(json))) {
            reader.setLenient(false);
            reader.beginObject();
            boolean version = false;
            List<Entry> list = null;
            while (reader.hasNext()) {
                switch (reader.nextName()) {
                    case "version":
                        if (version || reader.peek() != JsonToken.NUMBER || !"1".equals(reader.nextString())) {
                            throw new IOException("Unsupported catalog version");
                        }
                        version = true;
                        break;
                    case "themes":
                        if (list != null) throw new IOException("Duplicate catalog theme list");
                        list = readEntries(reader);
                        break;
                    default:
                        throw new IOException("Unexpected catalog field");
                }
            }
            reader.endObject();
            if (!version || list == null || reader.peek() != JsonToken.END_DOCUMENT) {
                throw new IOException("Incomplete catalog");
            }
            return list;
        } catch (IllegalStateException e) {
            throw new IOException("Invalid catalog index", e);
        }
    }

    private static String readString(JsonReader reader, String previous) throws IOException {
        if (previous != null || reader.peek() != JsonToken.STRING) throw new IOException("Invalid catalog string field");
        return reader.nextString();
    }

    private static List<Entry> readEntries(JsonReader reader) throws IOException {
        List<Entry> list = new ArrayList<>();
        Set<String> slugs = new HashSet<>();
        reader.beginArray();
        while (reader.hasNext()) {
            if (list.size() >= MAX_THEMES) throw new IOException("Too many catalog themes");
            String name = null;
            String slug = null;
            String preview = null;
            List<Asset> assets = null;
            reader.beginObject();
            while (reader.hasNext()) {
                switch (reader.nextName()) {
                    case "name":
                        name = readString(reader, name);
                        break;
                    case "slug":
                        slug = readString(reader, slug);
                        break;
                    case "preview":
                        preview = readString(reader, preview);
                        break;
                    case "files":
                        if (assets != null) throw new IOException("Duplicate theme file list");
                        assets = readAssets(reader);
                        break;
                    default:
                        throw new IOException("Unexpected theme field");
                }
            }
            reader.endObject();
            Entry entry = new Entry(name, slug, preview, assets);
            if (!slugs.add(entry.slug)) throw new IOException("Repeated catalog theme slug");
            list.add(entry);
        }
        reader.endArray();
        return list;
    }

    private static List<Asset> readAssets(JsonReader reader) throws IOException {
        List<Asset> assets = new ArrayList<>();
        reader.beginArray();
        while (reader.hasNext()) {
            if (assets.size() >= MAX_FILES) throw new IOException("Too many theme assets");
            String path = null;
            String sha = null;
            reader.beginObject();
            while (reader.hasNext()) {
                switch (reader.nextName()) {
                    case "path":
                        path = readString(reader, path);
                        break;
                    case "sha256":
                        sha = readString(reader, sha);
                        break;
                    default:
                        throw new IOException("Unexpected asset field");
                }
            }
            reader.endObject();
            assets.add(new Asset(path, sha));
        }
        reader.endArray();
        return assets;
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }

    private static String hex(byte[] value) {
        char[] result = new char[value.length * 2];
        char[] digits = "0123456789abcdef".toCharArray();
        for (int i = 0; i < value.length; i++) {
            result[i * 2] = digits[(value[i] & 0xF0) >>> 4];
            result[i * 2 + 1] = digits[value[i] & 0x0F];
        }
        return new String(result);
    }
}
