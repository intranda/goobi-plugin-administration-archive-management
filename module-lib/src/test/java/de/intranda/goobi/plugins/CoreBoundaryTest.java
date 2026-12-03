package de.intranda.goobi.plugins;

import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.Test;

/**
 * Guards the boundary between the model and the workflow core: apart from the listed classes, nothing in module-lib may import classes of the
 * workflow core. The listed classes are the glue to the core on purpose. A class that has to be added to the list needs a reason.
 */
public class CoreBoundaryTest {

    private static final List<String> CORE_PREFIXES = List.of("de.sub.goobi.", "org.goobi.beans.", "org.goobi.production.", "io.goobi.workflow.",
            "io.goobi.vocabulary.", "jakarta.faces.");

    private static final Set<String> GLUE_TO_THE_CORE = Set.of(
            // database access of the repository implementation
            "de/intranda/goobi/plugins/persistence/DbArchiveRepository.java",
            // reads and writes the metadata files of processes
            "de/intranda/goobi/plugins/process/ProcessMetadataSync.java",
            // vocabulary API of the workflow
            "de/intranda/goobi/plugins/vocabulary/ApiVocabularyFieldLoader.java",
            // norm data search, the field values are bound to the search dialogs of the core
            "de/intranda/goobi/plugins/model/FieldValue.java",
            "org/goobi/interfaces/IFieldValue.java",
            // plugin interface of the workflow
            "org/goobi/interfaces/IArchiveManagementAdministrationPlugin.java",
            // JSF validator, has to be visible to the web application
            "org/goobi/validation/NumberOfNodesValidator.java");

    @Test
    public void testOnlyTheGlueClassesImportTheCore() throws IOException {
        Path sources = Paths.get("src/main/java");
        List<String> violations = new ArrayList<>();
        try (Stream<Path> files = Files.walk(sources)) {
            for (Path file : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".java"))::iterator) {
                String relative = sources.relativize(file).toString();
                if (GLUE_TO_THE_CORE.contains(relative)) {
                    continue;
                }
                for (String line : Files.readAllLines(file)) {
                    if (line.startsWith("import ") && CORE_PREFIXES.stream().anyMatch(prefix -> line.startsWith("import " + prefix))) {
                        violations.add(relative + ": " + line);
                    }
                }
            }
        }
        assertTrue("classes that depend on the core: " + violations, violations.isEmpty());
    }

    @Test
    public void testTheGlueListHasNoStaleEntries() {
        for (String glue : GLUE_TO_THE_CORE) {
            assertTrue(glue + " does not exist anymore, remove it from the list", Files.exists(Paths.get("src/main/java").resolve(glue)));
        }
    }
}
