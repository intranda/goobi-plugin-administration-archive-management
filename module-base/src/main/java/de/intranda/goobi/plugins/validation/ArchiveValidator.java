package de.intranda.goobi.plugins.validation;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.apache.commons.lang3.StringUtils;
import org.goobi.interfaces.IEadEntry;
import org.goobi.interfaces.IFieldValue;
import org.goobi.interfaces.IMetadataField;

import de.sub.goobi.validator.ExtendedDateTimeFormatLexer;
import de.sub.goobi.validator.ExtendedDateTimeFormatParser;

/**
 * Checks the metadata of a tree of nodes against the validation types that are configured for the fields: date, unique, required, regex and list. The
 * result is stored in the nodes and fields, a field is marked as invalid and so is every node that contains an invalid field.
 */
public class ArchiveValidator implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * Validate a node and all of its children. The uniqueness of a value is checked across the whole tree.
     *
     * @param root the node to start with, usually the root node
     */
    public void validate(IEadEntry root) {
        Map<String, List<String>> valueMap = new HashMap<>();

        validateNode(root, valueMap);
    }

    private void validateNode(IEadEntry node, Map<String, List<String>> valueMap) {
        node.setValid(true);
        for (IMetadataField emf : node.getIdentityStatementAreaList()) {
            validateMetadataField(node, valueMap, emf);
        }
        for (IMetadataField emf : node.getContextAreaList()) {
            validateMetadataField(node, valueMap, emf);
        }
        for (IMetadataField emf : node.getContentAndStructureAreaAreaList()) {
            validateMetadataField(node, valueMap, emf);
        }
        for (IMetadataField emf : node.getAccessAndUseAreaList()) {
            validateMetadataField(node, valueMap, emf);
        }
        for (IMetadataField emf : node.getAlliedMaterialsAreaList()) {
            validateMetadataField(node, valueMap, emf);
        }
        for (IMetadataField emf : node.getNotesAreaList()) {
            validateMetadataField(node, valueMap, emf);
        }
        for (IMetadataField emf : node.getDescriptionControlAreaList()) {
            validateMetadataField(node, valueMap, emf);
        }

        for (IEadEntry child : node.getSubEntryList()) {
            validateNode(child, valueMap);
        }

    }

    private void validateMetadataField(IEadEntry node, Map<String, List<String>> valueMap, IMetadataField emf) {
        emf.setValid(true);
        if (emf.getValidationType() != null) {
            if (emf.getValidationType().contains("date")) {
                for (IFieldValue fv : emf.getValues()) {
                    if (StringUtils.isNotBlank(fv.getValue())) {
                        CharStream in = CharStreams.fromString(fv.getValue());
                        ExtendedDateTimeFormatLexer lexer = new ExtendedDateTimeFormatLexer(in);
                        lexer.removeErrorListeners();
                        CommonTokenStream tokens = new CommonTokenStream(lexer);
                        ExtendedDateTimeFormatParser parser = new ExtendedDateTimeFormatParser(tokens);
                        parser.removeErrorListeners();
                        parser.edtf();
                        if (parser.getNumberOfSyntaxErrors() > 0) {
                            emf.setValid(false);
                            node.setValid(false);
                        }
                    }
                }
            }
            if (emf.getValidationType().contains("unique")) {
                for (IFieldValue fv : emf.getValues()) {
                    if (StringUtils.isNotBlank(fv.getValue())) {
                        List<String> values = valueMap.get(emf.getName());
                        if (values == null) {
                            values = new ArrayList<>();
                            valueMap.put(emf.getName(), values);
                        }
                        if (values.contains(fv.getValue())) {
                            emf.setValid(false);
                            node.setValid(false);
                        } else {
                            values.add(fv.getValue());
                        }
                    }
                }

            }
            if (emf.getValidationType().contains("required")) {
                boolean filled = false;
                for (IFieldValue fv : emf.getValues()) {
                    if (StringUtils.isNotBlank(fv.getValue())) {
                        filled = true;
                    }
                }
                if (!filled) {
                    emf.setValid(false);
                    node.setValid(false);
                }
            }
            if (emf.getValidationType().contains("regex")) {
                String regex = emf.getRegularExpression();
                for (IFieldValue fv : emf.getValues()) {
                    if (StringUtils.isNotBlank(fv.getValue()) && !fv.getValue().matches(regex)) {
                        emf.setValid(false);
                        node.setValid(false);
                    }
                }
            }

            // list validation
            if (emf.getValidationType().contains("list")) {
                List<String> possibleValues = emf.getSelectItemList();

                for (IFieldValue fv : emf.getValues()) {

                    if (!fv.getMultiselectSelectedValues().isEmpty()) {
                        for (String value : fv.getMultiselectSelectedValues()) {
                            if (!possibleValues.contains(value)) {
                                emf.setValid(false);
                                node.setValid(false);
                            }
                        }
                    } else if (StringUtils.isNotBlank(fv.getValue()) && !possibleValues.contains(fv.getValue())) {
                        emf.setValid(false);
                        node.setValid(false);
                    }

                }
            }
        }

    }
}
