package bertil.orchestrator.web;

import org.apache.commons.io.FilenameUtils;

import java.util.Locale;

public enum ContentType {

    // text
    HTML("text/html", true, "html", "htm"),
    TXT("text/plain", true, "txt"),
    CSS("text/css", true, "css"),
    JAVASCRIPT("text/javascript", true, "js", "mjs"),
    JSON("application/json", true, "json", "map"),
    XML("text/xml", true, "xml"),
    CSV("text/csv", true, "csv"),
    ICAL("text/calendar", true, "ics"),
    WEBMANIFEST("application/manifest+json", true, "webmanifest"),
    // fonts
    WOFF("font/woff", false, "woff"),
    WOFF2("font/woff2", false, "woff2"),
    TTF("font/ttf", false, "ttf"),
    OTF("font/otf", false, "otf"),
    EOT("application/vnd.ms-fontobject", false, "eot"),
    // images
    ICO("image/x-icon", false, "ico"),
    SVG("image/svg+xml", true, "svg"),
    JPG("image/jpeg", false, "jpg", "jpeg"),
    GIF("image/gif", false, "gif"),
    PNG("image/png", false, "png"),
    WEBP("image/webp", false, "webp"),
    AVIF("image/avif", false, "avif"),
    // video
    MP4("video/mp4", false, "mp4"),
    OGG("video/ogg", false, "ogg"),
    WEBM("video/webm", false, "webm"),
    // audio
    MP3("audio/mpeg", false, "mp3"),
    WAV("audio/wav", false, "wav"),
    // other
    PDF("application/pdf", false, "pdf"),
    ZIP("application/zip", false, "zip"),
    WASM("application/wasm", false, "wasm"),
    // for any file extension not listed above
    OCTET_STREAM("application/octet-stream", false);

    private final String mime;
    // Whether the content is text, so the Content-Type header should say it is UTF-8
    private final boolean text;
    private final String[] fileExtensions;

    // A content type with its MIME type, whether it is text, and the file extensions (lowercase, without the dot) that map to it.
    ContentType(String mime, boolean text, String... fileExtensions) {
        this.mime = mime;
        this.text = text;
        this.fileExtensions = fileExtensions;
    }

    // The content type for a file name by its extension (ignoring case), or OCTET_STREAM for an unknown one.
    public static ContentType getByFileName(String fileName) {
        String extension = FilenameUtils.getExtension(fileName).toLowerCase(Locale.ROOT);
        for (ContentType type : ContentType.values()) {
            for (String fileExtension : type.fileExtensions) {
                if (fileExtension.equals(extension)) {
                    return type;
                }
            }
        }
        return OCTET_STREAM;
    }

    // The value for the Content-Type header, such as "text/html; charset=UTF-8" or "image/png".
    public String getHeaderValue() {
        return this.text ? this.mime + "; charset=UTF-8" : this.mime;
    }

}
