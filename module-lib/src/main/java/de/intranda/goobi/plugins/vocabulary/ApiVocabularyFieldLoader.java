package de.intranda.goobi.plugins.vocabulary;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.apache.commons.lang3.StringUtils;
import org.goobi.interfaces.IMetadataField;

import de.intranda.goobi.plugins.model.VocabularyFieldLoader;
import de.sub.goobi.helper.Helper;
import io.goobi.vocabulary.exchange.FieldDefinition;
import io.goobi.vocabulary.exchange.VocabularySchema;
import io.goobi.workflow.api.vocabulary.APIException;
import io.goobi.workflow.api.vocabulary.VocabularyAPIManager;
import io.goobi.workflow.api.vocabulary.helper.ExtendedVocabulary;
import lombok.extern.log4j.Log4j2;

/**
 * Loads the values of vocabulary fields through the vocabulary API of the workflow.
 */
@Log4j2
public class ApiVocabularyFieldLoader implements VocabularyFieldLoader {

    private final VocabularyAPIManager vocabularyAPI;

    public ApiVocabularyFieldLoader() {
        this.vocabularyAPI = VocabularyAPIManager.getInstance();
    }

    @Override
    public void load(IMetadataField field) {
        List<String> iFieldValueList = Collections.emptyList();
        if (vocabularyAPI != null && StringUtils.isNotBlank(field.getVocabularyName())) {
            try {
                ExtendedVocabulary vocabulary = vocabularyAPI.vocabularies().findByName(field.getVocabularyName());
                if (field.getSearchParameter().isEmpty()) {
                    iFieldValueList = vocabularyAPI.vocabularyRecords()
                            .getRecordMainValues(vocabulary.getId());
                } else {
                    if (field.getSearchParameter().size() > 1) {
                        Helper.setFehlerMeldung("plugin_administration_archive_vocabularyMultipleFields");
                        return;
                    }

                    String[] parts = field.getSearchParameter().get(0).trim().split("=");
                    if (parts.length != 2) {
                        Helper.setFehlerMeldung("plugin_administration_archive_vocabularyWrongFieldFormat");
                        return;
                    }

                    String searchFieldName = parts[0];
                    String searchFieldValue = parts[1];

                    VocabularySchema schema = vocabularyAPI.vocabularySchemas().get(vocabulary.getSchemaId());
                    Optional<FieldDefinition> searchField = schema.getDefinitions()
                            .stream()
                            .filter(d -> d.getName().equals(searchFieldName))
                            .findFirst();

                    if (searchField.isEmpty()) {
                        Helper.setFehlerMeldung(Helper.getTranslation("plugin_administration_archive_vocabularyFieldNotFound", searchFieldName,
                                vocabulary.getName()));
                        return;
                    }

                    iFieldValueList = vocabularyAPI.vocabularyRecords()
                            .getRecordMainValues(vocabularyAPI.vocabularyRecords()
                                    .list(vocabulary.getId())
                                    .search(searchField.get().getId() + ":" + searchFieldValue));
                }
            } catch (APIException e) {
                log.error(e.getMessage(), e);
                field.setVocabularyName(null);
            }
        } else {
            field.setVocabularyName(null);
        }
        field.setSelectItemList(iFieldValueList);
    }
}
