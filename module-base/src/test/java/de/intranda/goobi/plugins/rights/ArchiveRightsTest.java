package de.intranda.goobi.plugins.rights;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

public class ArchiveRightsTest {

    private static final String PREFIX = "Plugin_Administration_Archive_Management_";

    @Test
    public void testSuperAdminMayDoEverything() {
        ArchiveRights rights = ArchiveRights.of(true, List.of());

        assertFalse(rights.isReadOnly());
        assertTrue(rights.isAllowProcessCreation());
        assertTrue(rights.isAllowFileUpload());
        assertTrue(rights.isAllowCreation());
        assertTrue(rights.isAllowVocabularyEdition());
        assertTrue(rights.isAllowDeletion());
        assertTrue(rights.isAllowAllInventories());
        assertTrue(rights.mayAccessInventory("any inventory"));
    }

    @Test
    public void testWithoutRolesNothingIsAllowed() {
        ArchiveRights rights = ArchiveRights.of(false, List.of("Some_Other_Role"));

        assertTrue(rights.isReadOnly());
        assertFalse(rights.isAllowProcessCreation());
        assertFalse(rights.isAllowFileUpload());
        assertFalse(rights.isAllowCreation());
        assertFalse(rights.isAllowVocabularyEdition());
        assertFalse(rights.isAllowDeletion());
        assertFalse(rights.isAllowAllInventories());
        assertFalse(rights.mayAccessInventory("any inventory"));
    }

    @Test
    public void testEveryRoleGrantsExactlyItsOwnRight() {
        assertFalse(ArchiveRights.of(false, List.of(PREFIX + "Write")).isReadOnly());
        assertTrue(ArchiveRights.of(false, List.of(PREFIX + "Process")).isAllowProcessCreation());
        assertTrue(ArchiveRights.of(false, List.of(PREFIX + "Upload")).isAllowFileUpload());
        assertTrue(ArchiveRights.of(false, List.of(PREFIX + "New")).isAllowCreation());
        assertTrue(ArchiveRights.of(false, List.of(PREFIX + "Vocabulary")).isAllowVocabularyEdition());
        assertTrue(ArchiveRights.of(false, List.of(PREFIX + "Delete")).isAllowDeletion());

        ArchiveRights onlyUpload = ArchiveRights.of(false, List.of(PREFIX + "Upload"));
        assertTrue(onlyUpload.isReadOnly());
        assertFalse(onlyUpload.isAllowCreation());
        assertFalse(onlyUpload.isAllowDeletion());
    }

    @Test
    public void testInventoryRolesGrantAccessToTheNamedInventoriesOnly() {
        ArchiveRights rights = ArchiveRights.of(false, List.of(PREFIX + "Inventory_first", PREFIX + "Inventory_second"));

        assertTrue(rights.mayAccessInventory("first"));
        assertTrue(rights.mayAccessInventory("second"));
        assertFalse(rights.mayAccessInventory("third"));
        assertFalse(rights.isAllowAllInventories());
    }

    @Test
    public void testAllInventoriesRoleGrantsAccessToEveryInventory() {
        ArchiveRights rights = ArchiveRights.of(false, List.of(PREFIX + "All_Inventories"));

        assertTrue(rights.isAllowAllInventories());
        assertTrue(rights.mayAccessInventory("third"));
    }

    @Test
    public void testNoUserHasReadAccessOnly() {
        ArchiveRights rights = ArchiveRights.none();

        assertTrue(rights.isReadOnly());
        assertFalse(rights.isAllowCreation());
        assertFalse(rights.mayAccessInventory("first"));
    }
}
