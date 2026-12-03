package de.intranda.goobi.plugins.structure;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.easymock.EasyMock;
import org.goobi.interfaces.IEadEntry;
import org.goobi.interfaces.IMetadataField;
import org.goobi.interfaces.INodeType;
import org.goobi.interfaces.IParameter;
import org.junit.Before;
import org.junit.Test;

import de.intranda.goobi.plugins.model.ArchiveManagementConfiguration;
import de.intranda.goobi.plugins.model.DuplicationParameter;
import de.intranda.goobi.plugins.model.EadEntry;
import de.intranda.goobi.plugins.model.EadMetadataField;
import de.intranda.goobi.plugins.model.NodeType;

public class NodeFactoryTest {

    private INodeType collection;
    private INodeType file;
    private IEadEntry parent;
    private String defaultTitle = "Default title";
    private NodeFactory factory;

    @Before
    public void setUp() {
        collection = new NodeType("collection", "Collection", "icon", 1, true, false, false, null);
        file = new NodeType("file", "File", "icon", 1, false, false, false, null);
        parent = new EadEntry(0, 0);
        parent.setNodeType(collection);

        List<IMetadataField> fields = new ArrayList<>();
        fields.add(field("title", "unittitle", "input"));
        fields.add(field("shelfmark", "shelfmark", "input"));
        fields.add(field("author", "author", "person"));
        IMetadataField history = field("history", "history", "group");
        history.addSubfield(field("event", "event", "input"));
        fields.add(history);

        ArchiveManagementConfiguration config = EasyMock.createMock(ArchiveManagementConfiguration.class);
        EasyMock.expect(config.getConfiguredFields()).andReturn(fields).anyTimes();
        EasyMock.expect(config.getNodeDefaultTitle()).andAnswer(() -> defaultTitle).anyTimes();
        EasyMock.replay(config);
        factory = new NodeFactory(() -> config);
    }

    private static IMetadataField field(String name, String xpath, String type) {
        return new EadMetadataField(name, 1, xpath, "text", false, true, true, type, "metadataName", false, null, null, false, null, null,
                "group".equals(type), null);
    }

    private static String valueOf(IEadEntry entry, String field) {
        return entry.getFieldByName(field).getValues().get(0).getValue();
    }

    private static IParameter parameter(String field, String type, String prefix) {
        DuplicationParameter parameter = new DuplicationParameter(field);
        parameter.setFieldType(type);
        parameter.setPrefix(prefix);
        return parameter;
    }

    // a single child

    @Test
    public void testChildIsTheLastChildAndGetsTheTypeOfItsParent() {
        IEadEntry first = factory.createChild(parent);
        IEadEntry second = factory.createChild(parent);

        assertEquals(List.of(first, second), parent.getSubEntryList());
        assertEquals(Integer.valueOf(0), first.getOrderNumber());
        assertEquals(Integer.valueOf(1), second.getOrderNumber());
        assertEquals(Integer.valueOf(1), first.getHierarchy());
        assertSame(parent, first.getParentNode());
        assertSame(collection, first.getNodeType());
        assertTrue(first.getId().startsWith("id_"));
        assertNotEquals(first.getId(), second.getId());
        assertTrue(parent.isDisplayChildren());
        assertNotNull(parent.getFingerprint());
    }

    @Test
    public void testChildGetsTheDefaultTitleAsLabelAndInTheTitleField() {
        IEadEntry child = factory.createChild(parent);

        assertEquals("Default title", child.getLabel());
        assertEquals("Default title", valueOf(child, "title"));
    }

    @Test
    public void testFieldsWithoutAValueAreNotAttachedToTheNodeYet() {
        IEadEntry child = factory.createChild(parent);

        // they are added when the node is loaded after it was stored, groups are attached right away
        assertNull(child.getFieldByName("shelfmark"));
        assertNotNull(child.getFieldByName("history"));
    }

    @Test
    public void testWithoutDefaultTitleTheNodeHasNoLabel() {
        defaultTitle = " ";

        IEadEntry child = factory.createChild(parent);

        assertNull(child.getLabel());
        assertTrue(valueOf(child, "title") == null || valueOf(child, "title").isEmpty());
    }

    @Test
    public void testWithoutParentNothingIsCreated() {
        assertNull(factory.createChild(null));
    }

    // several children

    @Test
    public void testSeveralChildrenFollowTheExistingOnes() {
        factory.createChild(parent);

        List<IEadEntry> created = factory.createChildren(parent, file, 3, new ArrayList<>());

        assertEquals(3, created.size());
        assertEquals(4, parent.getSubEntryList().size());
        for (int i = 0; i < 3; i++) {
            IEadEntry node = created.get(i);
            assertEquals(Integer.valueOf(i + 1), node.getOrderNumber());
            assertSame(file, node.getNodeType());
            assertSame(parent, node.getParentNode());
        }
        Set<String> ids = new HashSet<>();
        created.forEach(n -> ids.add(n.getId()));
        assertEquals(3, ids.size());
    }

    @Test
    public void testCounterIsIncreasedFromNodeToNode() {
        DuplicationParameter counter = new DuplicationParameter("shelfmark");
        counter.setFieldType("counter");
        counter.setPrefix("A-");
        counter.setCounterFormat("%03d");
        counter.setCounterStartValue(5);

        List<IEadEntry> created = factory.createChildren(parent, file, 3, List.of(counter));

        assertEquals("A-005", valueOf(created.get(0), "shelfmark"));
        assertEquals("A-006", valueOf(created.get(1), "shelfmark"));
        assertEquals("A-007", valueOf(created.get(2), "shelfmark"));
    }

    @Test
    public void testTextAndGeneratedValues() {
        List<IEadEntry> created = factory.createChildren(parent, file, 2,
                List.of(parameter("shelfmark", "text", "same text"), parameter("title", "generated", "")));

        assertEquals("same text", valueOf(created.get(0), "shelfmark"));
        assertEquals("same text", valueOf(created.get(1), "shelfmark"));
        assertTrue(valueOf(created.get(0), "title").startsWith("id_"));
        assertNotEquals(valueOf(created.get(0), "title"), valueOf(created.get(1), "title"));
    }

    @Test
    public void testFieldWithoutParameterStaysEmpty() {
        List<IEadEntry> created = factory.createChildren(parent, file, 1, List.of(parameter("shelfmark", "text", "a")));

        String title = valueOf(created.get(0), "title");
        assertTrue(title == null || title.isEmpty());
    }

    @Test
    public void testPersonFieldGetsAPersonValue() {
        List<IEadEntry> created = factory.createChildren(parent, file, 1, List.of(parameter("author", "text", "Jane")));

        assertEquals("Jane", created.get(0).getFieldByName("author").getValues().get(0).getFirstname());
    }

    @Test
    public void testNoChildrenAreCreatedForACountOfZero() {
        assertTrue(factory.createChildren(parent, file, 0, new ArrayList<>()).isEmpty());
        assertTrue(parent.getSubEntryList().isEmpty());
    }
}
