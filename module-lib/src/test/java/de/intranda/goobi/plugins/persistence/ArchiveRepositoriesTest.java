package de.intranda.goobi.plugins.persistence;

import static org.junit.Assert.assertSame;

import org.junit.After;
import org.junit.Test;

public class ArchiveRepositoriesTest {

    @After
    public void reset() {
        ArchiveRepositories.setDefault(null);
    }

    @Test
    public void testTheReplacedRepositoryIsReturnedEveryTime() {
        ArchiveRepository repository = new InMemoryArchiveRepository();
        ArchiveRepositories.setDefault(repository);

        assertSame(repository, ArchiveRepositories.getDefault());
        assertSame(repository, ArchiveRepositories.getDefault());
    }
}
