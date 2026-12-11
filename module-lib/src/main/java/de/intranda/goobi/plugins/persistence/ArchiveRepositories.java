package de.intranda.goobi.plugins.persistence;

/**
 * The one place to get the {@link ArchiveRepository} of the running system. Code that has no bean to get it from (jobs, step plugins, importers,
 * other plugins using the archive management) asks here instead of creating an implementation itself, so the implementation can be replaced without
 * touching them.
 *
 * The repository is created and initialized (missing tables) once per class loader.
 */
public final class ArchiveRepositories {

    private static ArchiveRepository defaultRepository;

    private ArchiveRepositories() {
        // utility class
    }

    /**
     * @return the repository to use, never null
     */
    public static synchronized ArchiveRepository getDefault() {
        if (defaultRepository == null) {
            ArchiveRepository repository = new DbArchiveRepository();
            repository.initialize();
            defaultRepository = repository;
        }
        return defaultRepository;
    }

    /**
     * Replace the repository, intended for tests. Null resets to the database implementation on the next call of {@link #getDefault()}.
     *
     * @param repository the repository to use, null to reset
     */
    public static synchronized void setDefault(ArchiveRepository repository) {
        defaultRepository = repository;
    }
}
