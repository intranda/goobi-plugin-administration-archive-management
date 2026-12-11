package de.intranda.goobi.plugins.model;

import org.goobi.interfaces.IMetadataField;

/**
 * Fills the list of selectable values of a field from its vocabulary.
 */
public interface VocabularyFieldLoader {

    /**
     * Load the values of the vocabulary configured for the field and set them as the select items of the field. If the vocabulary cannot be used, the
     * vocabulary of the field is removed.
     *
     * @param field the field to fill
     */
    void load(IMetadataField field);
}
