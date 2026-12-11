package de.intranda.goobi.plugins.validation;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.goobi.interfaces.IEadEntry;
import org.goobi.interfaces.IMetadataField;
import org.junit.Before;
import org.junit.Test;

import de.intranda.goobi.plugins.model.EadEntry;
import de.intranda.goobi.plugins.model.EadMetadataField;

public class ArchiveValidatorTest {

    private ArchiveValidator validator;

    @Before
    public void setUp() {
        validator = new ArchiveValidator();
    }

    private static IMetadataField field(String name, String validationType, String regex, String... values) {
        IMetadataField field = new EadMetadataField(name, 1, "xpath", "text", true, true, true, "input", "metadataName", false, validationType,
                regex, false, null, null, false, null);
        for (String value : values) {
            field.addValue();
            field.getValues().get(field.getValues().size() - 1).setValue(value);
        }
        return field;
    }

    private static IEadEntry node(IEadEntry parent, IMetadataField... fields) {
        IEadEntry node = new EadEntry(parent == null ? 0 : parent.getSubEntryList().size(), parent == null ? 0 : parent.getHierarchy() + 1);
        List<IMetadataField> list = new ArrayList<>(List.of(fields));
        node.setIdentityStatementAreaList(list);
        if (parent != null) {
            parent.addSubEntry(node);
        }
        return node;
    }

    @Test
    public void testFieldsWithoutValidationTypeAreValid() {
        IMetadataField field = field("title", null, null, "");
        IEadEntry root = node(null, field);

        validator.validate(root);

        assertTrue(field.isValid());
        assertTrue(root.isValid());
    }

    @Test
    public void testRequiredFieldNeedsAValue() {
        IMetadataField empty = field("title", "required", null, "", "  ");
        IMetadataField filled = field("title", "required", null, "", "a value");
        IEadEntry root = node(null, empty);
        IEadEntry child = node(root, filled);

        validator.validate(root);

        assertFalse(empty.isValid());
        assertFalse(root.isValid());
        assertTrue(filled.isValid());
        // an invalid field marks only its own node
        assertTrue(child.isValid());
    }

    @Test
    public void testRegexIsCheckedForFilledValuesOnly() {
        IMetadataField matching = field("id", "regex", "[0-9]+", "123", "");
        IMetadataField notMatching = field("id", "regex", "[0-9]+", "12a");
        IEadEntry root = node(null, matching);
        IEadEntry child = node(root, notMatching);

        validator.validate(root);

        assertTrue(matching.isValid());
        assertTrue(root.isValid());
        assertFalse(notMatching.isValid());
        assertFalse(child.isValid());
    }

    @Test
    public void testDateMustBeAnExtendedDateTimeFormat() {
        IMetadataField valid = field("date", "date", null, "2020-01-02", "");
        IMetadataField invalid = field("date", "date", null, "not a date");
        IEadEntry root = node(null, valid);
        node(root, invalid);

        validator.validate(root);

        assertTrue(valid.isValid());
        assertFalse(invalid.isValid());
    }

    @Test
    public void testUniqueValuesAreCheckedAcrossTheWholeTree() {
        IMetadataField first = field("signature", "unique", null, "A 1");
        IMetadataField second = field("signature", "unique", null, "A 2");
        IMetadataField duplicate = field("signature", "unique", null, "A 1");
        IMetadataField sameValueOtherField = field("other", "unique", null, "A 1");
        IEadEntry root = node(null, first);
        IEadEntry child = node(root, second);
        IEadEntry grandChild = node(child, duplicate);
        node(root, sameValueOtherField);

        validator.validate(root);

        assertTrue(first.isValid());
        assertTrue(second.isValid());
        assertFalse(duplicate.isValid());
        assertFalse(grandChild.isValid());
        // the same value in a field with another name is no duplicate
        assertTrue(sameValueOtherField.isValid());
    }

    @Test
    public void testListValuesMustBePartOfTheSelectableValues() {
        IMetadataField inList = field("type", "list", null, "file");
        inList.setSelectItemList(List.of("file", "series"));
        IMetadataField notInList = field("type", "list", null, "item");
        notInList.setSelectItemList(List.of("file", "series"));
        IMetadataField blank = field("type", "list", null, "");
        blank.setSelectItemList(List.of("file", "series"));
        IEadEntry root = node(null, inList, blank);
        node(root, notInList);

        validator.validate(root);

        assertTrue(inList.isValid());
        assertTrue(blank.isValid());
        assertFalse(notInList.isValid());
    }

    @Test
    public void testEverySelectedValueOfAMultiselectMustBeSelectable() {
        IMetadataField allowed = field("languages", "list", null, "");
        allowed.getValues().get(0).setMultiselectValue("de");
        allowed.getValues().get(0).setMultiselectValue("en");
        allowed.setSelectItemList(List.of("de", "en", "fr"));
        IMetadataField oneUnknown = field("languages", "list", null, "");
        oneUnknown.getValues().get(0).setMultiselectValue("de");
        oneUnknown.getValues().get(0).setMultiselectValue("xx");
        oneUnknown.setSelectItemList(List.of("de", "en", "fr"));
        IEadEntry root = node(null, allowed);
        node(root, oneUnknown);

        validator.validate(root);

        assertTrue(allowed.isValid());
        assertFalse(oneUnknown.isValid());
    }

    @Test
    public void testSeveralValidationTypesCanBeCombined() {
        IMetadataField field = field("id", "required regex", "[0-9]+", "abc");
        IEadEntry root = node(null, field);

        validator.validate(root);

        assertFalse(field.isValid());
    }

    @Test
    public void testNodesAndFieldsAreValidAgainAfterTheValueWasFixed() {
        IMetadataField field = field("title", "required", null, "");
        IEadEntry root = node(null, field);
        validator.validate(root);
        assertFalse(root.isValid());

        field.getValues().get(0).setValue("now filled");
        validator.validate(root);

        assertTrue(field.isValid());
        assertTrue(root.isValid());
    }

    @Test
    public void testAllAreasOfANodeAreChecked() {
        IEadEntry root = node(null);
        IMetadataField control = field("editor", "required", null, "");
        root.setDescriptionControlAreaList(new ArrayList<>(List.of(control)));
        IMetadataField notes = field("note", "required", null, "");
        root.setNotesAreaList(new ArrayList<>(List.of(notes)));

        validator.validate(root);

        assertFalse(control.isValid());
        assertFalse(notes.isValid());
        assertFalse(root.isValid());
    }
}
