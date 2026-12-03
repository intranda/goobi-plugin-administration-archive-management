package de.intranda.goobi.plugins.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.goobi.interfaces.IConfiguration;
import org.goobi.interfaces.IEadEntry;
import org.goobi.interfaces.IMetadataField;
import org.goobi.interfaces.IMetadataGroup;
import org.junit.Test;

import ugh.dl.DigitalDocument;
import ugh.dl.DocStruct;
import ugh.dl.Metadata;
import ugh.dl.Prefs;
import ugh.exceptions.UGHException;

public class EadEntryTest {

    @Test
    public void testConstructor() {
        IEadEntry entry = new EadEntry(0, 0);
        assertNotNull(entry);
    }

    @Test
    public void testParentNode() {
        EadEntry entry1 = new EadEntry(0, 0);
        EadEntry entry2 = new EadEntry(1, 1);
        entry2.setParentNode(entry1);
        assertEquals(entry1, entry2.getParentNode());
    }

    @Test
    public void testOrderNumber() {
        EadEntry entry = new EadEntry(1, 1);
        assertEquals(1, entry.getOrderNumber().intValue());
        entry.setOrderNumber(5);
        assertEquals(5, entry.getOrderNumber().intValue());
    }

    @Test
    public void testHierarchy() {
        EadEntry entry = new EadEntry(1, 1);
        assertEquals(1, entry.getHierarchy().intValue());
        entry.setHierarchy(5);
        assertEquals(5, entry.getHierarchy().intValue());
    }

    @Test
    public void testId() {
        EadEntry entry = new EadEntry(1, 1);
        entry.setId("fixture");
        assertEquals("fixture", entry.getId());
    }

    @Test
    public void testLabel() {
        EadEntry entry = new EadEntry(1, 1);
        entry.setLabel("fixture");
        assertEquals("fixture", entry.getLabel());
    }

    @Test
    public void testDisplayChildren() {
        EadEntry entry = new EadEntry(1, 1);
        assertFalse(entry.isDisplayChildren());
        entry.setDisplayChildren(true);
        assertTrue(entry.isDisplayChildren());
    }

    @Test
    public void testSelected() {
        EadEntry entry = new EadEntry(1, 1);
        assertFalse(entry.isSelected());
        entry.setSelected(true);
        assertTrue(entry.isSelected());
    }

    @Test
    public void testSearchFound() {
        EadEntry entry = new EadEntry(1, 1);
        assertFalse(entry.isSearchFound());
        entry.setSearchFound(true);
        assertTrue(entry.isSearchFound());
    }

    @Test
    public void testSelectable() {
        EadEntry entry = new EadEntry(1, 1);
        assertFalse(entry.isSelectable());
        entry.setSelectable(true);
        assertTrue(entry.isSelectable());
    }

    @Test
    public void testNodeType() {
        NodeType nt = new NodeType("fixture", "fixture", "fixture", 1, true, true, false, null);
        EadEntry entry = new EadEntry(1, 1);
        entry.setNodeType(nt);
        assertEquals("fixture", entry.getNodeType().getNodeName());
    }

    @Test
    public void testAddSubEntry() {
        EadEntry entry1 = new EadEntry(0, 0);
        EadEntry entry2 = new EadEntry(1, 1);
        assertFalse(entry1.isHasChildren());
        entry1.addSubEntry(entry2);
        assertTrue(entry1.isHasChildren());
        assertEquals(entry1, entry2.getParentNode());
        assertEquals(entry2, entry1.getSubEntryList().get(0));
    }

    @Test
    public void testRemoveSubEntry() {
        EadEntry entry1 = new EadEntry(0, 0);
        EadEntry entry2 = new EadEntry(1, 1);
        entry1.addSubEntry(entry2);
        assertTrue(entry1.isHasChildren());
        assertEquals(1, entry1.getSubEntryList().size());
        entry1.removeSubEntry(entry2);
        assertEquals(0, entry1.getSubEntryList().size());
        assertFalse(entry1.isHasChildren());
    }

    @Test
    public void testReOrderElements() {
        EadEntry entry1 = new EadEntry(0, 0);
        EadEntry entry2 = new EadEntry(3, 1);
        EadEntry entry3 = new EadEntry(5, 1);

        entry1.addSubEntry(entry2);
        entry1.addSubEntry(entry3);
        entry1.reOrderElements();
        assertEquals(0, entry1.getSubEntryList().get(0).getOrderNumber().intValue());
        assertEquals(1, entry1.getSubEntryList().get(1).getOrderNumber().intValue());
    }

    @Test
    public void testAllNodes() {

        EadEntry entry = new EadEntry(0, 0);
        EadEntry second = new EadEntry(0, 1);
        EadEntry third = new EadEntry(0, 2);
        entry.addSubEntry(second);
        second.addSubEntry(third);

        List<IEadEntry> list = entry.getAllNodes();
        assertEquals(3, list.size());
    }

    @Test
    public void testGetMoveToDestinationList() {
        EadEntry root = new EadEntry(0, 0);
        EadEntry firstRootChild = new EadEntry(0, 1);
        EadEntry secondRootChild = new EadEntry(1, 1);
        root.addSubEntry(firstRootChild);
        root.addSubEntry(secondRootChild);

        EadEntry sub1 = new EadEntry(0, 2);
        EadEntry sub2 = new EadEntry(1, 2);
        firstRootChild.addSubEntry(sub1);
        firstRootChild.addSubEntry(sub2);

        EadEntry sub3 = new EadEntry(0, 2);
        EadEntry sub4 = new EadEntry(1, 2);
        secondRootChild.addSubEntry(sub3);
        secondRootChild.addSubEntry(sub4);

        List<IEadEntry> firstRootChildDestinations = root.getMoveToDestinationList(firstRootChild);
        assertEquals(5, firstRootChildDestinations.size());

        List<IEadEntry> sub4Destinations = root.getMoveToDestinationList(sub4);
        assertEquals(7, sub4Destinations.size());
    }

    @Test
    public void testGetAsFlatList() {
        EadEntry root = new EadEntry(0, 0);
        EadEntry firstRootChild = new EadEntry(0, 1);
        EadEntry secondRootChild = new EadEntry(1, 1);
        root.addSubEntry(firstRootChild);
        root.addSubEntry(secondRootChild);

        EadEntry sub1 = new EadEntry(0, 2);
        EadEntry sub2 = new EadEntry(1, 2);
        firstRootChild.addSubEntry(sub1);
        firstRootChild.addSubEntry(sub2);

        EadEntry sub3 = new EadEntry(0, 2);
        EadEntry sub4 = new EadEntry(1, 2);
        secondRootChild.addSubEntry(sub3);
        secondRootChild.addSubEntry(sub4);
        List<IEadEntry> flatList = root.getAsFlatList();
        assertEquals(1, flatList.size());
        root.setDisplayChildren(true);
        flatList = root.getAsFlatList();
        assertEquals(3, flatList.size());
        firstRootChild.setDisplayChildren(true);
        flatList = root.getAsFlatList();
        assertEquals(5, flatList.size());
    }

    @Test
    public void testEadMetadataFieldAddValue() {
        EadEntry entry = new EadEntry(0, 0);
        EadMetadataField title =
                new EadMetadataField("input", 1, "unittitle", "element", false, true, true, "input", null, false, null, null, false, null, null,
                        false, null);
        title.setEadEntry(entry);
        assertFalse(title.isFilled());
        title.addValue();
        assertEquals(1, title.getValues().size());
        // add another value
        title.addValue();
        // value list is still 1, because field is not repeatable
        assertEquals(1, title.getValues().size());
        assertFalse(title.isFilled());
        assertNull(entry.getLabel());
        title.getValues().get(0).setValue("title");
        assertTrue(title.isFilled());
        assertEquals("title", entry.getLabel());

        assertEquals("input", title.getName());
        assertEquals(1, title.getLevel().intValue());
        assertEquals("unittitle", title.getXpath());
        assertEquals("element", title.getXpathType());
        assertFalse(title.isRepeatable());
        assertTrue(title.isVisible());
        assertTrue(title.isShowField());
        assertEquals("input", title.getFieldType());
        assertNull(title.getMetadataName());
        assertFalse(title.isImportMetadataInChild());
        assertNull(title.getValidationType());
        assertNull(title.getRegularExpression());

        EadMetadataField repeatable =
                new EadMetadataField("input", 1, "something", "element", true, true, true, "input", null, false, null, null, false, null, null,
                        false, null);
        repeatable.setEadEntry(entry);
        assertFalse(repeatable.isFilled());
        repeatable.addValue();
        assertEquals(1, repeatable.getValues().size());
        repeatable.addValue();
        assertEquals(2, repeatable.getValues().size());
    }

    @Test
    public void testEadMetadataFieldAddFieldValue() {
        IEadEntry entry = new EadEntry(0, 0);
        EadMetadataField title =
                new EadMetadataField("input", 1, "something", "element", false, true, true, "input", null, false, null, null, false, null, null,
                        false, null);
        title.setEadEntry(entry);
        assertFalse(title.isFilled());
        title.addFieldValue(new FieldValue(title));
        assertEquals(1, title.getValues().size());
        // add another value
        title.addFieldValue(new FieldValue(title));
        // value list is still 1, because field is not repeatable
        assertEquals(1, title.getValues().size());

        EadMetadataField repeatable =
                new EadMetadataField("dropdown", 1, "something", "element", true, true, true, "dropdown", null, false, null, null, false, null, null,
                        false, null);
        repeatable.setEadEntry(entry);
        assertFalse(repeatable.isFilled());
        repeatable.addFieldValue(new FieldValue(repeatable));
        assertEquals(1, repeatable.getValues().size());
        repeatable.addFieldValue(new FieldValue(repeatable));
        assertEquals(2, repeatable.getValues().size());
    }

    @Test
    public void testEquals() {
        IEadEntry entry = new EadEntry(0, 0);

        // same object
        assertEquals(entry, entry);

        // different classes
        assertNotEquals(entry, "string class");

        // different hierarchy
        assertNotEquals(entry, new EadEntry(0, 1));

        // different order
        assertNotEquals(entry, new EadEntry(1, 0));

        // same hierarchy and order
        assertEquals(entry, new EadEntry(0, 0));
    }

    @Test
    public void testHashCode() {
        EadEntry entry = new EadEntry(1, 1);
        assertEquals(954273, entry.hashCode());
    }

    @Test
    public void testEqualsHashCodeContractWithDatabaseId() {
        // two nodes that are equal by databaseId, but differ in position
        EadEntry a = new EadEntry(0, 0);
        a.setDatabaseId(5);
        EadEntry b = new EadEntry(3, 2);
        b.setDatabaseId(5);

        assertEquals(a, b);
        // equal objects must have equal hash codes
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    public void testHashCodeWithParentWithoutOrder() {
        EadEntry parent = new EadEntry(null, null);
        EadEntry child = new EadEntry(0, 1);
        child.setParentNode(parent);

        // must not throw a NullPointerException when the parent has no order/hierarchy yet
        child.hashCode();
    }

    @Test
    public void testUpdateHierarchy() {
        EadEntry entry = new EadEntry(2, 2);
        EadEntry sub = new EadEntry(2, 2);
        entry.addSubEntry(sub);

        assertEquals(2, entry.getHierarchy().intValue());
        assertEquals(2, sub.getHierarchy().intValue());

        entry.updateHierarchy();

        assertEquals(0, entry.getHierarchy().intValue());
        assertEquals(1, sub.getHierarchy().intValue());
    }

    @Test
    public void testMarkAsFound() {
        EadEntry entry = new EadEntry(0, 0);
        EadEntry sub = new EadEntry(1, 0);
        EadEntry third = new EadEntry(2, 0);
        entry.addSubEntry(sub);
        sub.addSubEntry(third);

        // none is marked to be displayed
        assertFalse(entry.isDisplaySearch());
        assertFalse(sub.isDisplaySearch());
        assertFalse(third.isDisplaySearch());

        // now we 'find' the second entry
        sub.markAsFound();

        // the marked entry and the parent are displayed, the child is still hidden
        assertTrue(entry.isDisplaySearch());
        assertTrue(sub.isDisplaySearch());
        assertFalse(third.isDisplaySearch());

        // reset search list
        entry.resetFoundList();
        // none is marked to be displayed
        assertFalse(entry.isDisplaySearch());
        assertFalse(sub.isDisplaySearch());
        assertFalse(third.isDisplaySearch());
    }

    @Test
    public void testSearchList() {
        EadEntry entry = new EadEntry(0, 0);
        EadEntry sub = new EadEntry(1, 0);
        EadEntry third = new EadEntry(2, 0);
        entry.addSubEntry(sub);
        sub.addSubEntry(third);

        // nothing is marked, list is empty
        assertTrue(entry.getSearchList().isEmpty());

        // second record is marked
        sub.markAsFound();
        assertEquals(2, entry.getSearchList().size());
    }

    @Test
    public void testAreaVisible() {
        EadEntry entry = new EadEntry(0, 0);
        assertFalse(entry.isIdentityStatementAreaVisible());
        assertFalse(entry.isContextAreaVisible());
        assertFalse(entry.isContentAndStructureAreaAreaVisible());
        assertFalse(entry.isAccessAndUseAreaVisible());
        assertFalse(entry.isAlliedMaterialsAreaVisible());
        assertFalse(entry.isNotesAreaVisible());
        assertFalse(entry.isDescriptionControlAreaVisible());

        IMetadataField field = new EadMetadataField("name", 1, "xpath", "text", false, true, true, "input", "metadataName", false, "required",
                "regex", true, "viafSearchFields", "viafDisplayFields", false, null);
        field.addValue();
        List<IMetadataField> list = new ArrayList<>();
        list.add(field);
        entry.setIdentityStatementAreaList(list);
        entry.setContextAreaList(list);
        entry.setContentAndStructureAreaAreaList(list);
        entry.setAccessAndUseAreaList(list);
        entry.setAccessAndUseAreaList(list);
        entry.setAlliedMaterialsAreaList(list);
        entry.setNotesAreaList(list);
        entry.setDescriptionControlAreaList(list);

        assertTrue(entry.isIdentityStatementAreaVisible());
        assertTrue(entry.isContextAreaVisible());
        assertTrue(entry.isContentAndStructureAreaAreaVisible());
        assertTrue(entry.isAccessAndUseAreaVisible());
        assertTrue(entry.isAlliedMaterialsAreaVisible());
        assertTrue(entry.isNotesAreaVisible());
        assertTrue(entry.isDescriptionControlAreaVisible());
    }

    @Test
    public void testDeepCopy() {
        EadEntry entry = new EadEntry(4, 4);
        IMetadataField field = new EadMetadataField("name", 1, "xpath", "text", false, true, true, "input", "metadataName", false, "required",
                "regex", true, "viafSearchFields", "viafDisplayFields", false, null);
        field.addValue();
        List<IMetadataField> list = new ArrayList<>();
        list.add(field);
        entry.setIdentityStatementAreaList(list);
        entry.setContextAreaList(list);
        entry.setContentAndStructureAreaAreaList(list);
        entry.setAccessAndUseAreaList(list);
        entry.setAccessAndUseAreaList(list);

        entry.setAlliedMaterialsAreaList(list);
        entry.setNotesAreaList(list);
        entry.setDescriptionControlAreaList(list);

        IConfiguration configuration = new DuplicationConfiguration(entry);

        IEadEntry other = entry.deepCopy(configuration);
        assertEquals(entry.getHierarchy(), other.getHierarchy());
        assertEquals(entry.getOrderNumber(), other.getOrderNumber());
    }

    @Test
    public void testCompareTo() {
        EadEntry entry = new EadEntry(0, 0);
        EadEntry other = new EadEntry(1, 1);

        assertEquals(0, entry.compareTo(entry));
        assertEquals(-1, entry.compareTo(other));
        assertEquals(1, other.compareTo(entry));
    }

    @Test
    public void testSequence() {
        EadEntry entry = new EadEntry(0, 0);
        EadEntry sub = new EadEntry(0, 1);
        EadEntry third = new EadEntry(0, 2);
        entry.addSubEntry(sub);
        sub.addSubEntry(third);

        assertEquals("", entry.getSequence());
        assertEquals("0", sub.getSequence());
        assertEquals("0.0", third.getSequence());
    }

    @Test
    public void testDataAsXml() {
        EadEntry entry = new EadEntry(4, 4);
        IMetadataField field = new EadMetadataField("name", 1, "xpath", "text", false, true, true, "input", "metadataName", false, "required",
                "regex", true, "viafSearchFields", "viafDisplayFields", false, null);
        field.addValue();
        field.getValues().get(0).setValue("value");
        List<IMetadataField> list = new ArrayList<>();
        list.add(field);
        entry.setIdentityStatementAreaList(list);
        assertEquals("<xml><name>value</name></xml>", entry.getDataAsXml());
    }

    @Test
    public void testGroupDataAsXml() {
        EadEntry entry = new EadEntry(4, 4);

        IMetadataField grp = new EadMetadataField("group", 1, "xpath", "text", false, true, true, "input", "metadataName", false, "required",
                "regex", true, "viafSearchFields", "viafDisplayFields", true, null);

        IMetadataGroup group = grp.createGroup();

        List<IMetadataField> list = new ArrayList<>();
        list.add(grp);
        entry.setIdentityStatementAreaList(list);

        IMetadataField field = new EadMetadataField("name", 1, "xpath", "text", false, true, true,
                "input", "metadataName", false, "required",
                "regex", true, "viafSearchFields", "viafDisplayFields", false, null);
        field.addValue();
        field.getValues().get(0).setValue("value");
        group.getFields().add(field);

        assertEquals("<xml><group name='group'><field name='name'>value</field></group></xml>", entry.getDataAsXml());
    }

    @Test
    public void testMultiselectDataAsXml() {
        EadEntry entry = new EadEntry(4, 4);
        IMetadataField field = new EadMetadataField("name", 1, "xpath", "text", false, true, true, "multiselect", "metadataName", false, "required",
                "regex", true, "viafSearchFields", "viafDisplayFields", false, null);
        field.addValue();
        field.getValues().get(0).setMultiselectValue("first value");
        field.getValues().get(0).setMultiselectValue("second value");
        List<IMetadataField> list = new ArrayList<>();
        list.add(field);
        entry.setIdentityStatementAreaList(list);
        assertEquals("<xml><name>first value; second value</name></xml>", entry.getDataAsXml());
    }

    @Test
    public void testMultiselectGroupDataAsXml() {
        EadEntry entry = new EadEntry(4, 4);

        IMetadataField grp = new EadMetadataField("group", 1, "xpath", "text", false, true, true, "input", "metadataName", false, "required",
                "regex", true, "viafSearchFields", "viafDisplayFields", true, null);

        IMetadataGroup group = grp.createGroup();

        List<IMetadataField> list = new ArrayList<>();
        list.add(grp);
        entry.setIdentityStatementAreaList(list);

        IMetadataField field = new EadMetadataField("name", 1, "xpath", "text", false, true, true,
                "multiselect", "metadataName", false, "required",
                "regex", true, "viafSearchFields", "viafDisplayFields", false, null);
        field.addValue();
        field.getValues().get(0).setMultiselectValue("first value");
        field.getValues().get(0).setMultiselectValue("second value");
        group.getFields().add(field);

        assertEquals("<xml><group name='group'><field name='name'>first value; second value</field></group></xml>", entry.getDataAsXml());
    }

    @Test
    public void testFingerprint() {
        EadEntry entry = new EadEntry(4, 4);
        IMetadataField field = new EadMetadataField("name", 1, "xpath", "text", false, true, true, "input", "metadataName", false, "required",
                "regex", true, "viafSearchFields", "viafDisplayFields", false, null);
        field.addValue();
        field.getValues().get(0).setValue("value");

        IMetadataField grp = new EadMetadataField("group", 1, "xpath", "text", false, true, true, "input", "metadataName", false, "required", "regex",
                true, "viafSearchFields", "viafDisplayFields", true, null);

        IMetadataGroup group = grp.createGroup();
        group.getFields().add(field);
        List<IMetadataField> list = new ArrayList<>();
        list.add(grp);

        list.add(field);
        entry.setIdentityStatementAreaList(list);
        assertNull(entry.getFingerprint());
        entry.calculateFingerprint();
        assertEquals("namevaluenamevalue", entry.getFingerprint());
    }

    @Test
    public void testFingerprintWithMultiselectValues() {
        EadEntry entry = new EadEntry(4, 4);
        IMetadataField field = new EadMetadataField("name", 1, "xpath", "text", false, true, true, "multiselect", "metadataName", false, "required",
                "regex", true, "viafSearchFields", "viafDisplayFields", false, null);
        field.addValue();
        field.getValues().get(0).setMultiselectValue("first value");
        field.getValues().get(0).setMultiselectValue("second value");

        IMetadataField grp = new EadMetadataField("group", 1, "xpath", "text", false, true, true, "input", "metadataName", false, "required", "regex",
                true, "viafSearchFields", "viafDisplayFields", true, null);

        IMetadataGroup group = grp.createGroup();
        group.getFields().add(field);
        List<IMetadataField> list = new ArrayList<>();
        list.add(grp);

        list.add(field);
        entry.setIdentityStatementAreaList(list);
        entry.calculateFingerprint();
        assertEquals("namefirst value; second valuenamefirst value; second value", entry.getFingerprint());
    }

    @Test
    public void testDeleteGroup() {
        EadEntry entry = new EadEntry(4, 4);

        IMetadataField grp = new EadMetadataField("group", 1, "xpath", "text", false, true, true, "input", "metadataName", false, "required", "regex",
                true, "viafSearchFields", "viafDisplayFields", true, null);
        List<IMetadataField> list = new ArrayList<>();
        list.add(grp);
        entry.setIdentityStatementAreaList(list);
        IMetadataGroup group = grp.createGroup();

        IMetadataField field = new EadMetadataField("name", 1, "xpath", "text", false, true, true,
                "input", "metadataName", false, "required",
                "regex", true, "viafSearchFields", "viafDisplayFields", false, null);
        field.addValue();
        field.getValues().get(0).setValue("value");
        group.getFields().add(field);

        assertTrue(grp.isFilled());
        grp.deleteGroup(group);
        assertFalse(grp.isFilled());

    }

    @Test
    public void testEscapeString() {
        EadEntry entry = new EadEntry(0, 0);
        // XML special characters must actually be escaped in the returned value
        assertEquals("&lt;value&gt;", entry.escapeString("<value>"));
        assertEquals("a &amp; b", entry.escapeString("a & b"));
    }

    @Test
    public void testEscapeStringKeepsDoubleQuote() {
        EadEntry entry = new EadEntry(0, 0);
        // a double quote must round-trip unchanged (the reader does not unescape \"),
        // so escapeString must not turn it into \"
        assertEquals("a \"b\" c", entry.escapeString("a \"b\" c"));
    }

    @Test
    public void testEqualsWithParentWithoutOrder() {
        EadEntry parent1 = new EadEntry(null, null);
        EadEntry parent2 = new EadEntry(null, null);
        EadEntry a = new EadEntry(0, 1);
        EadEntry b = new EadEntry(0, 1);
        a.setParentNode(parent1);
        b.setParentNode(parent2);

        // structural fallback must not throw a NullPointerException on parents without order/hierarchy
        a.equals(b);
    }

    @Test
    public void testDeleteGroupWithMultipleValues() {
        EadEntry entry = new EadEntry(4, 4);

        IMetadataField grp = new EadMetadataField("group", 1, "xpath", "text", false, true, true, "input", "metadataName", false, "required", "regex",
                true, "viafSearchFields", "viafDisplayFields", true, null);
        // repeatable subfield so the group field may hold more than one value
        IMetadataField sub = new EadMetadataField("name", 1, "xpath", "text", true, true, true, "input", "metadataName", false, "required", "regex",
                true, "viafSearchFields", "viafDisplayFields", false, null);
        grp.addSubfield(sub);

        List<IMetadataField> list = new ArrayList<>();
        list.add(grp);
        entry.setIdentityStatementAreaList(list);

        IMetadataGroup group = grp.createGroup();
        IMetadataField groupField = group.getFields().get(0);
        // createGroup already added one value, add two more (>2 triggers the CME)
        groupField.addValue();
        groupField.addValue();
        groupField.getValues().get(0).setValue("a");
        groupField.getValues().get(1).setValue("b");
        groupField.getValues().get(2).setValue("c");
        assertEquals(3, groupField.getValues().size());

        // clearing the last group must not throw a ConcurrentModificationException
        // and must clear every value, so the group is no longer filled
        grp.deleteGroup(group);
        assertFalse(grp.isFilled());
    }

    @Test
    public void testChildrenHaveProcesses() {

        EadEntry entry = new EadEntry(0, 0);
        EadEntry second = new EadEntry(0, 1);
        EadEntry third = new EadEntry(0, 2);
        entry.addSubEntry(second);
        second.addSubEntry(third);

        // third one has no children and no process
        assertFalse(third.isChildrenHaveProcesses());
        // second has a child without process
        assertFalse(second.isChildrenHaveProcesses());
        // first one has no children with a process
        assertFalse(entry.isChildrenHaveProcesses());

        // now the third process has a process
        third.setGoobiProcessTitle("title");
        // still false as the node has a process itself
        assertFalse(third.isChildrenHaveProcesses());
        assertTrue(second.isChildrenHaveProcesses());
        assertTrue(entry.isChildrenHaveProcesses());

    }

    /**
     * Create a node with a single field named "origination" in the identity statement area.
     */
    private EadEntry createEntryWithOriginationField(int order, boolean inheritValueFromParent, String value) {
        EadEntry entry = new EadEntry(order, order);
        IMetadataField field = new EadMetadataField("origination", 1, "xpath", "text", false, true, true, "input", "Origination", false, null, null,
                false, null, null, false, null);
        field.setInheritValueFromParent(inheritValueFromParent);
        field.setEadEntry(entry);
        field.addValue();
        if (value != null) {
            field.getValues().get(0).setValue(value);
        }
        List<IMetadataField> list = new ArrayList<>();
        list.add(field);
        entry.setIdentityStatementAreaList(list);
        return entry;
    }

    @Test
    public void testResolveInheritedFieldIsNullWhenInheritanceIsDisabled() {
        EadEntry parent = createEntryWithOriginationField(0, false, "parent value");
        EadEntry child = createEntryWithOriginationField(1, false, null);
        parent.addSubEntry(child);

        assertNull(child.resolveInheritedField(child.getFieldByName("origination")));
    }

    @Test
    public void testResolveInheritedFieldIsNullWhenFieldIsFilled() {
        EadEntry parent = createEntryWithOriginationField(0, true, "parent value");
        EadEntry child = createEntryWithOriginationField(1, true, "own value");
        parent.addSubEntry(child);

        assertNull(child.resolveInheritedField(child.getFieldByName("origination")));
    }

    @Test
    public void testResolveInheritedFieldUsesParentValue() {
        EadEntry parent = createEntryWithOriginationField(0, true, "parent value");
        EadEntry child = createEntryWithOriginationField(1, true, null);
        parent.addSubEntry(child);

        IMetadataField resolved = child.resolveInheritedField(child.getFieldByName("origination"));
        assertNotNull(resolved);
        assertEquals("parent value", resolved.getValues().get(0).getValue());
    }

    @Test
    public void testResolveInheritedFieldSkipsEmptyAncestors() {
        EadEntry grandParent = createEntryWithOriginationField(0, true, "grand parent value");
        EadEntry parent = createEntryWithOriginationField(1, true, null);
        EadEntry child = createEntryWithOriginationField(2, true, null);
        grandParent.addSubEntry(parent);
        parent.addSubEntry(child);

        IMetadataField resolved = child.resolveInheritedField(child.getFieldByName("origination"));
        assertNotNull(resolved);
        assertEquals("grand parent value", resolved.getValues().get(0).getValue());
    }

    @Test
    public void testResolveInheritedFieldIsNullWhenNoAncestorIsFilled() {
        EadEntry parent = createEntryWithOriginationField(0, true, null);
        EadEntry child = createEntryWithOriginationField(1, true, null);
        parent.addSubEntry(child);

        assertNull(child.resolveInheritedField(child.getFieldByName("origination")));
    }

    @Test
    public void testResolveInheritedFieldIsNullForRootNode() {
        EadEntry root = createEntryWithOriginationField(0, true, null);

        assertNull(root.resolveInheritedField(root.getFieldByName("origination")));
    }

    @Test
    public void testResolveInheritedFieldAlsoWorksForFieldsImportedInChild() {
        EadEntry parent = createEntryWithOriginationField(0, true, "parent value");
        parent.getFieldByName("origination").setImportMetadataInChild(true);
        EadEntry child = createEntryWithOriginationField(1, true, null);
        parent.addSubEntry(child);

        IMetadataField resolved = child.resolveInheritedField(child.getFieldByName("origination"));
        assertNotNull(resolved);
        assertEquals("parent value", resolved.getValues().get(0).getValue());
    }

    @Test
    public void testCollectFieldsForProcessCreationAddsAnInheritedAncestorFieldOnlyOnce() {
        EadEntry parent = createEntryWithOriginationField(0, true, "parent value");
        parent.getFieldByName("origination").setImportMetadataInChild(true);
        EadEntry child = createEntryWithOriginationField(1, true, null);
        parent.addSubEntry(child);

        // the field is both inherited and imported into the child, it must not end up twice in the mets file
        List<IMetadataField> fields = child.collectFieldsForProcessCreation();
        assertEquals(1, fields.size());
        assertEquals("parent value", fields.get(0).getValues().get(0).getValue());
    }

    @Test
    public void testCollectFieldsForProcessCreationContainsOwnFields() {
        EadEntry entry = createEntryWithOriginationField(0, false, "own value");

        List<IMetadataField> fields = entry.collectFieldsForProcessCreation();
        assertEquals(1, fields.size());
        assertEquals("own value", fields.get(0).getValues().get(0).getValue());
    }

    @Test
    public void testCollectFieldsForProcessCreationUsesAncestorFieldForEmptyInheritingField() {
        EadEntry parent = createEntryWithOriginationField(0, true, "parent value");
        EadEntry child = createEntryWithOriginationField(1, true, null);
        parent.addSubEntry(child);

        List<IMetadataField> fields = child.collectFieldsForProcessCreation();
        assertEquals(1, fields.size());
        assertEquals("parent value", fields.get(0).getValues().get(0).getValue());
    }

    @Test
    public void testCollectFieldsForProcessCreationKeepsAncestorFieldsImportedInChild() {
        EadEntry parent = createEntryWithOriginationField(0, false, "parent value");
        parent.getFieldByName("origination").setImportMetadataInChild(true);
        EadEntry child = createEntryWithOriginationField(1, false, "own value");
        parent.addSubEntry(child);

        List<IMetadataField> fields = child.collectFieldsForProcessCreation();
        assertEquals(2, fields.size());
        assertEquals("own value", fields.get(0).getValues().get(0).getValue());
        assertEquals("parent value", fields.get(1).getValues().get(0).getValue());
    }

    @Test
    public void testCollectFieldsWithInheritedValuesUsesAncestorFieldForEmptyInheritingField() {
        EadEntry parent = createEntryWithOriginationField(0, true, "parent value");
        EadEntry child = createEntryWithOriginationField(1, true, null);
        parent.addSubEntry(child);

        List<IMetadataField> fields = child.collectFieldsWithInheritedValues();
        assertEquals(1, fields.size());
        assertEquals("parent value", fields.get(0).getValues().get(0).getValue());
    }

    @Test
    public void testCollectFieldsWithInheritedValuesExcludesAncestorFieldsImportedInChild() {
        EadEntry parent = createEntryWithOriginationField(0, false, "parent value");
        parent.getFieldByName("origination").setImportMetadataInChild(true);
        EadEntry child = createEntryWithOriginationField(1, false, "own value");
        parent.addSubEntry(child);

        // importMetadataInChild is only evaluated when a process is created, not when its metadata is updated
        List<IMetadataField> fields = child.collectFieldsWithInheritedValues();
        assertEquals(1, fields.size());
        assertEquals("own value", fields.get(0).getValues().get(0).getValue());
    }

    @Test
    public void testMetadataIsNotLoadedForNewNode() {
        EadEntry entry = new EadEntry(0, 0);

        assertFalse(entry.isMetadataLoaded());
    }

    @Test
    public void testMetadataIsLoadedWhenAnAreaContainsFields() {
        EadEntry entry = createEntryWithOriginationField(0, false, null);

        assertTrue(entry.isMetadataLoaded());
    }

    private NodeType createNodeType(String name, String documentType, boolean createProcessForParent) {
        return new NodeType(name, documentType, "icon", 1, false, true, createProcessForParent, null);
    }

    private EadEntry createParentWithImportedChild() {
        EadEntry parent = createEntryWithOriginationField(0, false, "parent value");
        parent.setId("parent");
        parent.setNodeType(createNodeType("file", "File", false));
        EadEntry child = createEntryWithOriginationField(1, false, "child value");
        child.setId("child");
        child.setNodeType(createNodeType("other", "Other", true));
        parent.addSubEntry(child);
        return parent;
    }

    private Prefs loadPrefs() throws UGHException {
        Prefs prefs = new Prefs();
        prefs.loadPrefs("src/test/resources/ruleset.xml");
        return prefs;
    }

    private String getMetadataValue(DocStruct ds, String metadataName) {
        for (Metadata md : ds.getAllMetadata()) {
            if (md.getType().getName().equals(metadataName)) {
                return md.getValue();
            }
        }
        return null;
    }

    @Test
    public void testGetChildrenForProcessCreationContainsOnlyConfiguredChildren() {
        EadEntry parent = createParentWithImportedChild();
        EadEntry otherChild = new EadEntry(2, 1);
        otherChild.setNodeType(createNodeType("file", "File", false));
        parent.addSubEntry(otherChild);
        EadEntry childWithoutType = new EadEntry(3, 1);
        parent.addSubEntry(childWithoutType);

        List<IEadEntry> children = parent.getChildrenForProcessCreation();
        assertEquals(1, children.size());
        assertEquals("child", children.get(0).getId());
    }

    @Test
    public void testIsPartOfParentProcessWhenLinkedToProcessOfParent() {
        EadEntry parent = createParentWithImportedChild();
        IEadEntry child = parent.getSubEntryList().get(0);
        parent.setGoobiProcessTitle("process");
        child.setGoobiProcessTitle("process");

        assertTrue(child.isPartOfParentProcess());
        assertFalse(parent.isPartOfParentProcess());
    }

    @Test
    public void testIsNotPartOfParentProcessWhenLinkedToOwnProcess() {
        EadEntry parent = createParentWithImportedChild();
        IEadEntry child = parent.getSubEntryList().get(0);
        parent.setGoobiProcessTitle("parent process");
        child.setGoobiProcessTitle("child process");

        assertFalse(child.isPartOfParentProcess());
    }

    @Test
    public void testIsNotPartOfParentProcessWithoutConfiguration() {
        EadEntry parent = createParentWithImportedChild();
        IEadEntry child = parent.getSubEntryList().get(0);
        child.getNodeType().setCreateProcessForParent(false);
        parent.setGoobiProcessTitle("process");
        child.setGoobiProcessTitle("process");

        assertFalse(child.isPartOfParentProcess());
    }

    @Test
    public void testCreateSubElementContainsOwnMetadataOfChild() throws UGHException {
        Prefs prefs = loadPrefs();
        EadEntry parent = createParentWithImportedChild();
        IEadEntry child = parent.getSubEntryList().get(0);
        DigitalDocument digDoc = new DigitalDocument();
        DocStruct logical = digDoc.createDocStruct(prefs.getDocStrctTypeByName("File"));
        digDoc.setLogicalDocStruct(logical);

        parent.createSubElement(prefs, digDoc, logical, child);

        assertEquals(1, logical.getAllChildren().size());
        DocStruct subElement = logical.getAllChildren().get(0);
        assertEquals("Other", subElement.getType().getName());
        assertEquals("child", getMetadataValue(subElement, "NodeId"));
        assertEquals("child value", getMetadataValue(subElement, "Origination"));
        assertEquals(2, subElement.getAllMetadata().size());
    }

    @Test
    public void testCreateSubElementSkipsUnknownStructureType() throws UGHException {
        Prefs prefs = loadPrefs();
        EadEntry parent = createParentWithImportedChild();
        IEadEntry child = parent.getSubEntryList().get(0);
        child.getNodeType().setDocumentType("Unknown");
        DigitalDocument digDoc = new DigitalDocument();
        DocStruct logical = digDoc.createDocStruct(prefs.getDocStrctTypeByName("File"));
        digDoc.setLogicalDocStruct(logical);

        parent.createSubElement(prefs, digDoc, logical, child);

        assertNull(logical.getAllChildren());
    }

    private DocStruct createLogicalElement(Prefs prefs, DigitalDocument digDoc) throws UGHException {
        DocStruct logical = digDoc.createDocStruct(prefs.getDocStrctTypeByName("File"));
        digDoc.setLogicalDocStruct(logical);
        return logical;
    }

    @Test
    public void testFindSubElement() throws UGHException {
        Prefs prefs = loadPrefs();
        EadEntry parent = createParentWithImportedChild();
        IEadEntry child = parent.getSubEntryList().get(0);
        DigitalDocument digDoc = new DigitalDocument();
        DocStruct logical = createLogicalElement(prefs, digDoc);

        assertNull(EadEntry.findSubElement(logical, "child"));

        parent.createSubElement(prefs, digDoc, logical, child);
        assertEquals(logical.getAllChildren().get(0), EadEntry.findSubElement(logical, "child"));
        assertNull(EadEntry.findSubElement(logical, "unknown"));
    }

    @Test
    public void testGetChildrenInSameProcessContainsOnlyLinkedChildren() {
        EadEntry parent = createParentWithImportedChild();
        parent.setGoobiProcessTitle("process");
        IEadEntry linkedChild = parent.getSubEntryList().get(0);
        linkedChild.setGoobiProcessTitle("process");
        EadEntry childWithOwnProcess = createEntryWithOriginationField(2, false, "value");
        childWithOwnProcess.setNodeType(createNodeType("other", "Other", true));
        childWithOwnProcess.setGoobiProcessTitle("other process");
        parent.addSubEntry(childWithOwnProcess);

        List<IEadEntry> children = parent.getChildrenInSameProcess();
        assertEquals(1, children.size());
        assertEquals("child", children.get(0).getId());
    }

    @Test
    public void testGetChildrenInSameProcessSkipsChildrenWithoutMetadata() {
        EadEntry parent = createParentWithImportedChild();
        parent.setGoobiProcessTitle("process");
        parent.getSubEntryList().get(0).setGoobiProcessTitle("process");
        EadEntry childWithoutMetadata = new EadEntry(2, 1);
        childWithoutMetadata.setNodeType(createNodeType("other", "Other", true));
        childWithoutMetadata.setGoobiProcessTitle("process");
        parent.addSubEntry(childWithoutMetadata);

        // the empty fields of a node without loaded metadata must not overwrite the process metadata
        assertEquals(1, parent.getChildrenInSameProcess().size());
    }

    @Test
    public void testWriteSubElementMetadataUpdatesExistingSubElement() throws UGHException {
        Prefs prefs = loadPrefs();
        EadEntry parent = createParentWithImportedChild();
        IEadEntry child = parent.getSubEntryList().get(0);
        DigitalDocument digDoc = new DigitalDocument();
        DocStruct logical = createLogicalElement(prefs, digDoc);
        parent.createSubElement(prefs, digDoc, logical, child);

        child.getFieldByName("origination").getValues().get(0).setValue("changed value");
        parent.writeSubElementMetadata(prefs, digDoc, logical, child);

        assertEquals(1, logical.getAllChildren().size());
        DocStruct subElement = logical.getAllChildren().get(0);
        assertEquals("changed value", getMetadataValue(subElement, "Origination"));
        assertEquals(2, subElement.getAllMetadata().size());
        // the logical element is not touched
        assertNull(logical.getAllMetadata());
    }

    @Test
    public void testWriteSubElementMetadataCreatesMissingSubElement() throws UGHException {
        Prefs prefs = loadPrefs();
        EadEntry parent = createParentWithImportedChild();
        IEadEntry child = parent.getSubEntryList().get(0);
        DigitalDocument digDoc = new DigitalDocument();
        DocStruct logical = createLogicalElement(prefs, digDoc);

        parent.writeSubElementMetadata(prefs, digDoc, logical, child);

        assertEquals(1, logical.getAllChildren().size());
        assertEquals("child value", getMetadataValue(logical.getAllChildren().get(0), "Origination"));
    }

    @Test
    public void testImportSubElementMetadataReadsValuesOfSubElement() throws UGHException {
        Prefs prefs = loadPrefs();
        EadEntry parent = createParentWithImportedChild();
        IEadEntry child = parent.getSubEntryList().get(0);
        DigitalDocument digDoc = new DigitalDocument();
        DocStruct logical = createLogicalElement(prefs, digDoc);
        Metadata parentValue = new Metadata(prefs.getMetadataTypeByName("Origination"));
        parentValue.setValue("value of logical element");
        logical.addMetadata(parentValue);
        parent.createSubElement(prefs, digDoc, logical, child);
        for (Metadata md : logical.getAllChildren().get(0).getAllMetadata()) {
            if ("Origination".equals(md.getType().getName())) {
                md.setValue("value of sub element");
            }
        }

        parent.importSubElementMetadata(prefs, logical, child);

        assertEquals("value of sub element", child.getFieldByName("origination").getValues().get(0).getValue());
        assertEquals("parent value", parent.getFieldByName("origination").getValues().get(0).getValue());
    }

    private EadEntry createParentAndChildLinkedToTheSameProcess() {
        EadEntry parent = createParentWithImportedChild();
        parent.setGoobiProcessTitle("process");
        parent.getSubEntryList().get(0).setGoobiProcessTitle("process");
        return parent;
    }

    @Test
    public void testWriteMetadataWritesNodeAndSubElementsIntoTheDocument() throws UGHException {
        Prefs prefs = loadPrefs();
        EadEntry parent = createParentAndChildLinkedToTheSameProcess();
        DigitalDocument digDoc = new DigitalDocument();
        DocStruct logical = createLogicalElement(prefs, digDoc);

        parent.writeMetadata(prefs, digDoc);

        assertEquals("parent value", getMetadataValue(logical, "Origination"));
        assertEquals(1, logical.getAllChildren().size());
        assertEquals("child value", getMetadataValue(logical.getAllChildren().get(0), "Origination"));
    }

    @Test
    public void testReadMetadataReplacesNodeAndSubElementValuesWithTheOnesOfTheDocument() throws UGHException {
        Prefs prefs = loadPrefs();
        EadEntry parent = createParentAndChildLinkedToTheSameProcess();
        IEadEntry child = parent.getSubEntryList().get(0);
        DigitalDocument digDoc = new DigitalDocument();
        DocStruct logical = createLogicalElement(prefs, digDoc);
        parent.writeMetadata(prefs, digDoc);
        setMetadataValue(logical, "Origination", "parent changed in process");
        setMetadataValue(logical.getAllChildren().get(0), "Origination", "child changed in process");

        parent.readMetadata(prefs, logical);

        assertEquals("parent changed in process", parent.getFieldByName("origination").getValues().get(0).getValue());
        assertEquals("child changed in process", child.getFieldByName("origination").getValues().get(0).getValue());
    }

    private void setMetadataValue(DocStruct ds, String metadataName, String value) {
        for (Metadata md : ds.getAllMetadata()) {
            if (md.getType().getName().equals(metadataName)) {
                md.setValue(value);
            }
        }
    }
}
