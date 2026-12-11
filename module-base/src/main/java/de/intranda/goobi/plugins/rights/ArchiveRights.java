package de.intranda.goobi.plugins.rights;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import org.goobi.beans.User;

/**
 * What a user may do in the archive management, derived from the roles of the user. A super admin may do everything.
 *
 * <ul>
 * <li>Plugin_Administration_Archive_Management: read access</li>
 * <li>Plugin_Administration_Archive_Management_Write: write access</li>
 * <li>Plugin_Administration_Archive_Management_Upload: upload files</li>
 * <li>Plugin_Administration_Archive_Management_New: create inventories</li>
 * <li>Plugin_Administration_Archive_Management_Vocabulary: edit vocabularies</li>
 * <li>Plugin_Administration_Archive_Management_Process: create processes</li>
 * <li>Plugin_Administration_Archive_Management_Delete: delete inventories</li>
 * <li>Plugin_Administration_Archive_Management_All_Inventories: access all inventories</li>
 * <li>Plugin_Administration_Archive_Management_Inventory_XYZ: access the inventory 'XYZ'</li>
 * </ul>
 */
public final class ArchiveRights implements Serializable {

    private static final long serialVersionUID = 1L;

    private static final String ROLE_PREFIX = "Plugin_Administration_Archive_Management_";
    private static final String ROLE_WRITE = ROLE_PREFIX + "Write";
    private static final String ROLE_PROCESS = ROLE_PREFIX + "Process";
    private static final String ROLE_UPLOAD = ROLE_PREFIX + "Upload";
    private static final String ROLE_NEW = ROLE_PREFIX + "New";
    private static final String ROLE_VOCABULARY = ROLE_PREFIX + "Vocabulary";
    private static final String ROLE_DELETE = ROLE_PREFIX + "Delete";
    private static final String ROLE_ALL_INVENTORIES = ROLE_PREFIX + "All_Inventories";
    private static final String ROLE_INVENTORY_PREFIX = ROLE_PREFIX + "Inventory_";

    private final boolean readOnly;
    private final boolean allowProcessCreation;
    private final boolean allowFileUpload;
    private final boolean allowCreation;
    private final boolean allowVocabularyEdition;
    private final boolean allowDeletion;
    private final boolean allowAllInventories;
    private final List<String> inventories;

    private ArchiveRights(boolean superAdmin, Collection<String> roles) {
        readOnly = !(superAdmin || roles.contains(ROLE_WRITE));
        allowProcessCreation = superAdmin || roles.contains(ROLE_PROCESS);
        allowFileUpload = superAdmin || roles.contains(ROLE_UPLOAD);
        allowCreation = superAdmin || roles.contains(ROLE_NEW);
        allowVocabularyEdition = superAdmin || roles.contains(ROLE_VOCABULARY);
        allowDeletion = superAdmin || roles.contains(ROLE_DELETE);
        allowAllInventories = superAdmin || roles.contains(ROLE_ALL_INVENTORIES);
        List<String> accessible = new ArrayList<>();
        if (!allowAllInventories) {
            for (String role : roles) {
                if (role.startsWith(ROLE_INVENTORY_PREFIX)) {
                    accessible.add(role.replace(ROLE_INVENTORY_PREFIX, ""));
                }
            }
        }
        inventories = Collections.unmodifiableList(accessible);
    }

    /**
     * The rights of a user. The roles of a super admin are not looked at, they are read from the database.
     *
     * @param user the user
     * @return the rights of the user
     */
    public static ArchiveRights of(User user) {
        if (user.isSuperAdmin()) {
            return of(true, Collections.emptyList());
        }
        return of(false, user.getAllUserRoles());
    }

    /**
     * The rights of a user with the given roles.
     *
     * @param superAdmin true if the user is a super admin
     * @param roles the roles of the user
     * @return the rights for the given roles
     */
    public static ArchiveRights of(boolean superAdmin, Collection<String> roles) {
        return new ArchiveRights(superAdmin, roles);
    }

    /**
     * The rights if there is no user, for example for a request through the api: read access only and no right to access an inventory by itself.
     *
     * @return read only rights
     */
    public static ArchiveRights none() {
        return new ArchiveRights(false, Collections.emptyList());
    }

    public boolean isReadOnly() {
        return readOnly;
    }

    public boolean isAllowProcessCreation() {
        return allowProcessCreation;
    }

    public boolean isAllowFileUpload() {
        return allowFileUpload;
    }

    public boolean isAllowCreation() {
        return allowCreation;
    }

    public boolean isAllowVocabularyEdition() {
        return allowVocabularyEdition;
    }

    public boolean isAllowDeletion() {
        return allowDeletion;
    }

    public boolean isAllowAllInventories() {
        return allowAllInventories;
    }

    /**
     * Check if the user may open the inventory with the given title.
     *
     * @param title title of the inventory
     * @return true if access is allowed
     */
    public boolean mayAccessInventory(String title) {
        return allowAllInventories || inventories.contains(title);
    }
}
