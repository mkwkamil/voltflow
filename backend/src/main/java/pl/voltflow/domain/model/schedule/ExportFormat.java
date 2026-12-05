package pl.voltflow.domain.model.schedule;

/**
 * Supported schedule export file formats.
 */
public enum ExportFormat {
    CSV("csv", "text/csv"),
    JSON("json", "application/json");

    private final String fileExtension;
    private final String mediaType;

    ExportFormat(String fileExtension, String mediaType) {
        this.fileExtension = fileExtension;
        this.mediaType = mediaType;
    }

    public String fileExtension() {
        return fileExtension;
    }

    public String mediaType() {
        return mediaType;
    }
}
