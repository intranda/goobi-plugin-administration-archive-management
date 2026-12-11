package de.intranda.goobi.plugins.persistence;

/**
 * The stored archive data could not be read or written, for example because the database is not reachable. The operation did not complete: data that
 * was to be written may be missing, data that was to be read is not available.
 */
public class ArchiveStorageException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ArchiveStorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
