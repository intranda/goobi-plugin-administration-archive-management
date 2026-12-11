package de.intranda.goobi.plugins.persistence;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import org.goobi.interfaces.IEadEntry;
import org.goobi.interfaces.IFieldValue;
import org.goobi.interfaces.IMetadataField;
import org.junit.Before;
import org.junit.Test;

import de.intranda.goobi.plugins.model.EadEntry;
import de.intranda.goobi.plugins.model.EadMetadataField;

public class NodeSaveServiceTest {

    private static final Integer CONTAINER = 7;

    private List<String> calls;

    private NodeSaveService service;

    private EadEntry node;
    private IMetadataField status;
    private IMetadataField history;
    private IMetadataField editor;

    @Before
    public void setUp() {
        calls = new ArrayList<>();
        ArchiveRepository repository = (ArchiveRepository) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { ArchiveRepository.class }, (proxy, method, args) -> {
                    calls.add(method.getName());
                    return null;
                });
        Clock clock = Clock.fixed(Instant.parse("2026-12-03T10:15:30Z"), ZoneId.of("UTC"));
        service = new NodeSaveService(repository, clock);

        node = new EadEntry(0, 1);
        status = field("maintenancestatus", false);
        status.addValue();
        history = field("maintenancehistory", true);
        for (String name : new String[] { "eventtype", "eventdatetime", "agent" }) {
            history.addSubfield(field(name, false));
        }
        editor = field("editorName", false);
        editor.addValue();
        List<IMetadataField> identity = new ArrayList<>();
        identity.add(status);
        identity.add(history);
        node.setIdentityStatementAreaList(identity);
        List<IMetadataField> control = new ArrayList<>();
        control.add(editor);
        node.setDescriptionControlAreaList(control);
    }

    private static IMetadataField field(String name, boolean group) {
        return new EadMetadataField(name, 1, "xpath", "text", true, true, true, group ? "group" : "input", "metadataName", false, "required", "regex",
                true, "viaf", "viaf", group, null);
    }

    /** the values of a field without the empty placeholder value every field starts with */
    private static List<String> filledValues(IMetadataField field) {
        List<String> values = new ArrayList<>();
        for (IFieldValue value : field.getValues()) {
            if (value.getValue() != null && !value.getValue().isEmpty()) {
                values.add(value.getValue());
            }
        }
        return values;
    }

    private String historyValue(String subfield) {
        IMetadataField sub = history.getGroups()
                .get(history.getGroups().size() - 1)
                .getFields()
                .stream()
                .filter(f -> subfield.equals(f.getName()))
                .findFirst()
                .orElseThrow();
        return sub.getValues().get(0).getValue();
    }

    @Test
    public void testSaveWritesTheNodeUnchanged() {
        service.save(CONTAINER, node);

        assertEquals(List.of("saveNode"), calls);
        assertTrue(history.getGroups().isEmpty());
    }

    @Test
    public void testSaveEditedRecordsHistoryWhenContentChangedAndSavesOnce() {
        node.calculateFingerprint();
        // change the content after the fingerprint was taken
        status.getValues().get(0).setValue("changed");

        service.saveEdited(CONTAINER, node, "Jane Doe");

        assertEquals(List.of("saveNode"), calls);
        assertEquals(1, history.getGroups().size());
        assertEquals("revised", historyValue("eventtype"));
        assertEquals("2026-12-03 10:15:30", historyValue("eventdatetime"));
        assertEquals("Jane Doe", historyValue("agent"));
    }

    @Test
    public void testSaveEditedWithoutChangeOnlySaves() {
        node.calculateFingerprint();

        service.saveEdited(CONTAINER, node, "Jane Doe");

        assertEquals(List.of("saveNode"), calls);
        assertTrue(history.getGroups().isEmpty());
    }

    @Test
    public void testSaveEditedOfNodeWithoutFingerprintDoesNotRecordHistory() {
        // a node that was never fingerprinted is new, not changed
        service.saveEdited(CONTAINER, node, "Jane Doe");

        assertEquals(List.of("saveNode"), calls);
        assertTrue(history.getGroups().isEmpty());
    }

    @Test
    public void testRecordChangeAndSaveSetsStatusAndEditorAndSavesOnce() {
        service.recordChangeAndSave(CONTAINER, node, "Jane Doe");

        assertEquals(List.of("saveNode"), calls);
        assertEquals("revised", status.getValues().get(0).getValue());
        assertEquals(1, history.getGroups().size());
        assertEquals(List.of("Jane Doe"), filledValues(editor));
    }

    @Test
    public void testRecordChangeKeepsAnExistingStatus() {
        status.getValues().get(0).setValue("approved");

        service.recordChangeAndSave(CONTAINER, node, "Jane Doe");

        assertEquals("approved", status.getValues().get(0).getValue());
    }

    @Test
    public void testEditorIsListedOnlyOnce() {
        service.recordChangeAndSave(CONTAINER, node, "Jane Doe");
        service.recordChangeAndSave(CONTAINER, node, "Jane Doe");
        service.recordChangeAndSave(CONTAINER, node, "John Roe");

        assertEquals(List.of("Jane Doe", "John Roe"), filledValues(editor));
        assertEquals(3, history.getGroups().size());
    }

    @Test
    public void testSaveAllAndProcessLink() {
        List<IEadEntry> nodes = new ArrayList<>();
        nodes.add(node);

        service.saveAll(CONTAINER, nodes);
        service.saveProcessLink(node);

        assertEquals(List.of("saveNodes", "updateProcessLink"), calls);
    }

    @Test
    public void testStorageErrorIsReportedToTheCaller() {
        ArchiveRepository failing =
                (ArchiveRepository) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { ArchiveRepository.class },
                        (proxy, method, args) -> {
                            throw new ArchiveStorageException("database is gone", new RuntimeException());
                        });
        NodeSaveService failingService = new NodeSaveService(failing);

        try {
            failingService.saveEdited(CONTAINER, node, "Jane Doe");
            fail("the error of the storage has to reach the caller");
        } catch (ArchiveStorageException expected) {
            assertEquals("database is gone", expected.getMessage());
        }
    }
}
