package de.intranda.goobi.plugins.persistence;

public class InMemoryArchiveRepositoryTest extends ArchiveRepositoryContractTest {

    @Override
    protected ArchiveRepository createRepository() {
        return new InMemoryArchiveRepository();
    }
}
